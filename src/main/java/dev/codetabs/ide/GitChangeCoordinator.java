package dev.codetabs.ide;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.vfs.VirtualFile;
import dev.codetabs.ide.git.GitChangeContext;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import dev.codetabs.ide.git.GitChangeRequests;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Application-owned demand scheduler. Native callbacks only invalidate and enqueue an EDT update. */
final class GitChangeCoordinator {
    private final GitChangeRequests requests = new GitChangeRequests();
    private final Map<Project, ProjectDemand> projects = new IdentityHashMap<Project, ProjectDemand>();
    private final Timer wake = new Timer(0, new ActionListener() { public void actionPerformed(ActionEvent e) { dispatch(); }});
    private boolean closed;

    GitChangeCoordinator() { wake.setRepeats(false); }
    static long now() { return System.nanoTime() / 1000000L; }

    private final class ProjectDemand {
        final Project project;
        final Disposable lifetime = Disposer.newDisposable();
        final Map<Document, Entry> documents = new IdentityHashMap<Document, Entry>();
        volatile Entry[] active = new Entry[0];
        volatile boolean released;
        boolean listeners, repositoryListener, repositoryUnavailable;
        String listenerFailure = "Project VCS event subscription unavailable";
        Disposable repositoryLifetime;
        ProjectDemand(Project project) { this.project = project; }
        void updateActive() { active = documents.values().toArray(new Entry[documents.size()]); }
        final Runnable changed = new Runnable() { public void run() {
            if (!released) for (Entry entry : active) entry.signal(false);
        }};
        void release() { if (released) return; released = true; active = new Entry[0]; if(repositoryLifetime!=null){Disposer.dispose(repositoryLifetime);repositoryLifetime=null;} Disposer.dispose(lifetime); }
    }

    final class Entry {
        final ProjectDemand owner;
        final Document document;
        final GitChangeRequests.Subscription demand;
        final Map<CodeTabsPanel, GitChangeRequests.Subscription> panels = new IdentityHashMap<CodeTabsPanel, GitChangeRequests.Subscription>();
        final AtomicLong epoch = new AtomicLong();
        final AtomicBoolean queued = new AtomicBoolean();
        final AtomicBoolean editPending = new AtomicBoolean();
        volatile boolean released;
        long publishedEpoch = -1;
        Object tracker;
        String detail = "Waiting for native VCS data";
        Disposable trackerLifetime;
        Entry(ProjectDemand owner, Document document, GitChangeRequests.Subscription demand) {
            this.owner = owner; this.document = document; this.demand = demand;
        }
        boolean visible() {
            if (released || publishedEpoch != epoch.get() || owner.project.isDisposed()) return false;
            GitChangeContext identity = demand.context(document.getModificationStamp());
            if (identity == null) return false;
            VirtualFile file = FileDocumentManager.getInstance().getFile(document);
            return file == identity.file && file.isValid() && identity.currentPath.equals(file.getPath())
                    && ((VirtualFile) identity.root).isValid() && publishedEpoch == epoch.get();
        }
        String status() {
            if (!owner.listeners) return owner.listenerFailure;
            if (released) return "Inactive";
            if (owner.repositoryUnavailable) return owner.listenerFailure;
            GitChangeRequests.State state = demand.state();
            if (state == GitChangeRequests.State.READY && !visible()) return "Refreshing";
            return state.name() + ": " + detail;
        }
        void signal(boolean edit) {
            if (released) return;
            epoch.incrementAndGet();
            if (edit) editPending.set(true);
            if (queued.compareAndSet(false, true)) SwingUtilities.invokeLater(new Runnable() { public void run() {
                queued.set(false);
                if (released || closed || owner.project.isDisposed() || !owner.listeners || owner.repositoryUnavailable) return;
                boolean edit = editPending.getAndSet(false);
                detail = "Waiting for native VCS data";
                requests.refreshPending(demand, document.getModificationStamp(), document.getTextLength(), document.getLineCount(), now(), edit);
                repaintPanels(); schedule();
            }});
        }
        final Runnable changed = new Runnable() { public void run() { signal(false); }};
        void repaintPanels() { for (CodeTabsPanel panel : panels.keySet()) panel.repaint(); }
        void detachTracker() {
            tracker = null;
            if (trackerLifetime != null) { Disposer.dispose(trackerLifetime); trackerLifetime = null; }
        }
        void release() {
            released = true; epoch.incrementAndGet(); detachTracker(); demand.close();
        }
    }

    Entry attach(CodeTabsPanel panel, Project project, Document doc) {
        if (closed || project.isDisposed()) return null;
        ProjectDemand p = projects.get(project);
        Entry e = p == null ? null : p.documents.get(doc);
        if (e == null) {
            GitChangeRequests.Subscription demand = requests.subscribePending(project, doc, doc.getModificationStamp(), doc.getTextLength(), doc.getLineCount(), now());
            if (demand == null) return null;
            if (p == null) {
                p = new ProjectDemand(project); projects.put(project, p);
                try { NativeGitProvider.listenProject(project, p.lifetime, p.changed); p.listeners = true; }
                catch (ProcessCanceledException canceled) { p.release(); projects.remove(project); demand.close(); throw canceled; }
                catch (Exception unavailable) { p.listenerFailure = "Project VCS events: " + NativeGitProvider.failureLabel(unavailable); p.listeners = false; p.release(); }
                catch (LinkageError unavailable) { p.listenerFailure = "Project VCS events: " + NativeGitProvider.failureLabel(unavailable); p.listeners = false; p.release(); }
            }
            e = new Entry(p, doc, demand); p.documents.put(doc, e); p.updateActive();
        }
        GitChangeRequests.Subscription view = requests.subscribePending(project, doc, doc.getModificationStamp(), doc.getTextLength(), doc.getLineCount(), now());
        if (view == null) return null;
        e.panels.put(panel, view); panel.bindGitChanges(view, null);
        if (!p.listeners) requests.unavailable(e.demand);
        schedule(); return e;
    }

    void detach(CodeTabsPanel panel, Entry entry) {
        if (entry == null || entry.released) return;
        GitChangeRequests.Subscription view = entry.panels.remove(panel);
        if (view != null) view.close();
        if (entry.panels.isEmpty()) {
            ProjectDemand p = entry.owner;
            entry.release(); p.documents.remove(entry.document); p.updateActive();
            if (p.documents.isEmpty()) { p.release(); projects.remove(p.project); }
        }
        schedule();
    }

    private void schedule() {
        wake.stop();
        if (closed) return;
        long next = requests.nextWakeup();
        if (next != Long.MAX_VALUE) { wake.setInitialDelay((int) Math.min(Integer.MAX_VALUE, Math.max(0, next - now()))); wake.start(); }
    }

    private void dispatch() {
        if (closed) return;
        requests.expire(now());
        GitChangeRequests.Request request;
        while ((request = requests.claim(now())) != null) {
            ProjectDemand p = projects.get(request.project);
            Entry e = p == null ? null : p.documents.get(request.document);
            if (e == null || p.project.isDisposed() || !p.listeners || p.repositoryUnavailable) {
                requests.finish(request, GitChangeRequests.Result.status(GitChangeRequests.Outcome.UNSUPPORTED), now()); continue;
            }
            launch(e, request);
        }
        schedule();
    }

    private void launch(final Entry entry, final GitChangeRequests.Request request) {
        final long epoch = entry.epoch.get();
        try {
            ApplicationManager.getApplication().executeOnPooledThread(new Runnable() { public void run() {
                final NativeGitProvider.Sample[] sample = new NativeGitProvider.Sample[1];
                try {
                    if (!request.isCanceled(now()) && !entry.released) ApplicationManager.getApplication().runReadAction(new Runnable() { public void run() {
                        if (!request.isCanceled(now()) && !entry.released && entry.epoch.get() == epoch)
                            sample[0] = NativeGitProvider.capture(entry.owner.project, entry.document, request);
                    }});
                } catch (ProcessCanceledException canceled) { throw canceled; }
                catch (RuntimeException unavailable) { sample[0] = new NativeGitProvider.Sample().status(GitChangeRequests.Outcome.UNAVAILABLE); sample[0].detail = "Native capture: " + NativeGitProvider.failureLabel(unavailable); }
                catch (LinkageError unavailable) { sample[0] = new NativeGitProvider.Sample().status(GitChangeRequests.Outcome.UNSUPPORTED); sample[0].detail = "Native capture: " + NativeGitProvider.failureLabel(unavailable); }
                finally { SwingUtilities.invokeLater(new Runnable() { public void run() { completed(entry, request, epoch, sample[0]); }}); }
            }});
        } catch (RuntimeException failure) {
            requests.finish(request, GitChangeRequests.Result.status(GitChangeRequests.Outcome.UNAVAILABLE), now());
            if (failure instanceof ProcessCanceledException) throw failure;
        } catch (LinkageError failure) {
            requests.finish(request, GitChangeRequests.Result.status(GitChangeRequests.Outcome.UNSUPPORTED), now());
        }
    }

    private void completed(Entry e, GitChangeRequests.Request request, long epoch, NativeGitProvider.Sample sample) {
        GitChangeRequests.Result result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.CANCELED);
        try {
            if (!closed && !e.released && !e.owner.project.isDisposed() && e.epoch.get() == epoch
                    && e.document.getModificationStamp() == request.stamp && !request.isCanceled(now()) && sample != null) {
                result = sample.result;
                e.detail = sample.detail;
                boolean newListener = false;
                if (sample.repositoryType != null && !e.owner.repositoryListener) {
                    e.owner.repositoryLifetime = Disposer.newDisposable();
                    try {
                        NativeGitProvider.listenRepository(e.owner.project, e.owner.repositoryLifetime, sample.repositoryType, e.owner.changed);
                        e.owner.repositoryListener = true; newListener = true;
                    } catch (Exception unavailable) {
                        e.owner.listenerFailure = "Git repository events: " + NativeGitProvider.failureLabel(unavailable); throw unavailable;
                    } catch (LinkageError unavailable) {
                        e.owner.listenerFailure = "Git repository events: " + NativeGitProvider.failureLabel(unavailable); throw unavailable;
                    } finally {
                        if (!e.owner.repositoryListener) {
                            Disposer.dispose(e.owner.repositoryLifetime); e.owner.repositoryLifetime = null; e.owner.repositoryUnavailable = true;
                        }
                    }
                }
                if (sample.tracker != e.tracker) {
                    e.detachTracker();
                    if (sample.tracker != null) {
                        e.trackerLifetime = Disposer.newDisposable();
                        NativeGitProvider.listenTracker(sample.tracker, e.trackerLifetime, e.changed);
                        e.tracker = sample.tracker; newListener = true;
                    }
                }
                // Re-read after subscribing: a change between the worker read and registration cannot become visible.
                if (newListener || e.epoch.get() != epoch) { e.detail = "Rechecking after event subscription"; result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.PENDING); }
                if (result.outcome == GitChangeRequests.Outcome.READY && (!e.owner.repositoryListener || e.tracker == null))
                    result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.UNSUPPORTED);
            }
        } catch (ProcessCanceledException canceled) { result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.CANCELED); throw canceled; }
        catch (Exception unavailable) { e.detail = "VCS event subscription: " + NativeGitProvider.failureLabel(unavailable); e.detachTracker(); result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (LinkageError unavailable) { e.detail = "VCS event subscription: " + NativeGitProvider.failureLabel(unavailable); e.detachTracker(); result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        finally {
            if (requests.finish(request, result, now())) e.publishedEpoch = epoch;
            if (!e.released) e.repaintPanels();
            schedule();
        }
    }

    void close() {
        if (closed) return;
        closed = true; wake.stop();
        for (ProjectDemand p : new ArrayList<ProjectDemand>(projects.values())) {
            for (Entry e : p.documents.values()) e.release();
            p.release();
        }
        projects.clear(); requests.close();
    }
}
