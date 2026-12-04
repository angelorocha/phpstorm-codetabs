package dev.codetabs.ide.git;

import dev.codetabs.core.GitChangeSnapshot;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded acquisition state machine. The native integration owns event delivery, clock, workers and EDT dispatch.
 * No worker, listener, timer or native call is created here. A caller must finish every claimed request, even
 * on cancellation. All time arguments are monotonic milliseconds from the same clock.
 */
public final class GitChangeRequests {
    public static final int PROJECT_TRACKERS = 64, GLOBAL_TRACKERS = 256;
    public static final int PROJECT_RUNNING = 2, GLOBAL_RUNNING = 4;
    public static final int EDIT_DELAY = 250, VCS_DELAY = 100, DEADLINE = 2000;
    private static final long NONE = Long.MAX_VALUE;

    public enum State { DISABLED, UNSUPPORTED, LOADING, READY, FAILED }
    public enum Outcome { READY, PENDING, INELIGIBLE, UNSUPPORTED, UNAVAILABLE, CANCELED }
    public enum Source { NATIVE_HEAD_RANGES, NATIVE_HEAD_COMPARISON, VERIFIED_NEW_FILE }

    public static final class Request {
        private final Entry entry;
        public final GitChangeContext context;
        public final Object project, document;
        public final long stamp, generation, deadline;
        public final int textLength, logicalLines;
        private volatile boolean canceled;

        private Request(Entry entry, long now) {
            this.entry = entry; context = entry.context; project = entry.project.project; document = entry.document; stamp = entry.stamp; generation = entry.generation;
            textLength = entry.textLength; logicalLines = entry.logicalLines; deadline = now + DEADLINE;
        }
        public boolean isCanceled(long now) { return canceled || now >= deadline; }
    }

    /** READY requires actual adapter provenance, not just the requested identity or an empty list. */
    public static final class Result {
        public final Outcome outcome;
        public final GitChangeContext observedContext;
        public final long observedStamp;
        public final Source source;
        public final GitChangeSnapshot snapshot;

        private Result(Outcome outcome, GitChangeContext context, long stamp, Source source, GitChangeSnapshot snapshot) {
            this.outcome = outcome; observedContext = context; observedStamp = stamp; this.source = source; this.snapshot = snapshot;
        }
        public static Result ready(GitChangeContext observed, long stamp, Source source, GitChangeSnapshot snapshot) {
            if (observed == null || source == null || snapshot == null
                    || (observed.base == GitChangeContext.Base.NEW_FILE) != (source == Source.VERIFIED_NEW_FILE))
                throw new IllegalArgumentException("Unqualified comparison result");
            if (source == Source.VERIFIED_NEW_FILE) {
                if (snapshot.empty ? !snapshot.ranges.isEmpty() : snapshot.ranges.size() != 1
                        || snapshot.ranges.get(0).type != dev.codetabs.core.GitChangeType.ADDED
                        || snapshot.ranges.get(0).start != 0 || snapshot.ranges.get(0).end != snapshot.contentLines)
                    throw new IllegalArgumentException("Invalid empty-base comparison");
            }
            return new Result(Outcome.READY, observed, stamp, source, snapshot);
        }
        public static Result status(Outcome outcome) {
            if (outcome == null || outcome == Outcome.READY) throw new IllegalArgumentException("READY requires provenance");
            return new Result(outcome, null, 0, null, null);
        }
    }

    private static final class Publication {
        final Request request;
        final GitChangeSnapshot snapshot;
        final GitChangeContext context;
        Publication(Request request, GitChangeSnapshot snapshot, GitChangeContext context) { this.request = request; this.snapshot = snapshot; this.context = context; }
    }

    private static final class ProjectEntries {
        final Object project;
        final Map<Object, Entry> documents = new IdentityHashMap<Object, Entry>();
        int running;
        boolean closed;
        ProjectEntries(Object project) { this.project = project; }
    }

    private static final class Entry {
        final ProjectEntries project;
        final Object document;
        int subscribers, retries, textLength, logicalLines;
        long stamp, generation, due = NONE, order;
        GitChangeContext context;
        Request running;
        volatile State state = State.DISABLED;
        volatile Publication publication;
        Entry(ProjectEntries project, Object document) { this.project = project; this.document = document; }
    }

    public final class Subscription {
        private final Entry entry;
        private volatile boolean closed;
        private Subscription(Entry entry) { this.entry = entry; }
        public State state() { return closed ? State.DISABLED : entry.state; }
        /** Nonblocking paint/hit read. The caller supplies the current identity and document stamp. */
        public GitChangeSnapshot snapshot(GitChangeContext current, long stamp) {
            Publication p = entry.publication;
            if (closed || p == null || p.request.stamp != stamp || !p.context.same(current)) return null;
            return p == entry.publication && !closed ? p.snapshot : null;
        }
        /** For a demand whose identity is resolved by the worker, never by the paint path. */
        public GitChangeSnapshot snapshot(long stamp) {
            Publication p = entry.publication;
            if (closed || p == null || p.request.stamp != stamp) return null;
            return p == entry.publication && !closed ? p.snapshot : null;
        }
        public GitChangeContext context(long stamp) {
            Publication p = entry.publication;
            return closed || p == null || p.request.stamp != stamp || p != entry.publication ? null : p.context;
        }
        public void close() { release(this); }
    }

    private final Map<Object, ProjectEntries> projects = new IdentityHashMap<Object, ProjectEntries>();
    private final List<ProjectEntries> rotation = new ArrayList<ProjectEntries>();
    private int trackers, running;
    private long sequence;
    private boolean closed;

    /** Null denotes a closed service, closing project or exhausted admission budget. The caller must exclude disposed projects and retry admission on demand release. */
    public synchronized Subscription subscribe(GitChangeContext context, long stamp, int length, int lines, long now) {
        if (context == null) throw new IllegalArgumentException("Missing document identity");
        return subscribeInternal(context.project, context.document, context, stamp, length, lines, now);
    }

    /** Admit a demand before its native HEAD identity has been resolved. */
    public synchronized Subscription subscribePending(Object project, Object document, long stamp, int length, int lines, long now) {
        if (project == null || document == null) throw new IllegalArgumentException("Missing document identity");
        return subscribeInternal(project, document, null, stamp, length, lines, now);
    }

    private Subscription subscribeInternal(Object projectIdentity, Object documentIdentity, GitChangeContext context,
                                           long stamp, int length, int lines, long now) {
        if (closed) return null;
        ProjectEntries project = projects.get(projectIdentity);
        if (project != null && project.closed) return null;
        Entry entry = project == null ? null : project.documents.get(documentIdentity);
        if (entry == null) {
            if (trackers >= GLOBAL_TRACKERS || (project != null && project.documents.size() >= PROJECT_TRACKERS)) return null;
            if (project == null) {
                project = new ProjectEntries(projectIdentity); projects.put(projectIdentity, project); rotation.add(project);
            }
            entry = new Entry(project, documentIdentity); project.documents.put(documentIdentity, entry); trackers++;
        }
        if (entry.subscribers++ == 0 || (context != null && !context.same(entry.context)) || stamp != entry.stamp
                || length != entry.textLength || lines != entry.logicalLines)
            reset(entry, context, stamp, length, lines, now);
        return new Subscription(entry);
    }

    /** Clear immediately on any relevant event, even before native metadata has been re-resolved. */
    public synchronized void invalidate(Subscription subscription) {
        Entry e = active(subscription);
        if (e != null) {
            clear(e); e.context = null; e.state = State.LOADING;
        }
    }

    /** Rebind only the same project/document, after verified context resolution. */
    public synchronized void refresh(Subscription subscription, GitChangeContext context, long stamp,
                                     int length, int lines, long now, boolean edit) {
        Entry e = active(subscription);
        if (e == null) return;
        if (context == null || context.project != e.project.project || context.document != e.document)
            throw new IllegalArgumentException("Document identity changed");
        reset(e, context, stamp, length, lines, now + (edit ? EDIT_DELAY : VCS_DELAY));
    }

    public synchronized void refreshPending(Subscription subscription, long stamp, int length, int lines, long now, boolean edit) {
        Entry e = active(subscription);
        if (e != null) reset(e, null, stamp, length, lines, now + (edit ? EDIT_DELAY : VCS_DELAY));
    }

    /** Mark unresolved/ineligible native contexts without fabricating a clean snapshot. */
    public synchronized void unavailable(Subscription subscription) {
        Entry e = active(subscription);
        if (e != null) { clear(e); e.context = null; e.state = State.UNSUPPORTED; }
    }

    private Entry active(Subscription s) {
        if (s == null || s.closed || closed || s.entry.project.closed || s.entry.subscribers == 0
                || projects.get(s.entry.project.project) != s.entry.project) return null;
        return s.entry;
    }

    private void clear(Entry e) {
        e.publication = null; e.generation++; e.due = NONE; e.retries = 0;
        if (e.running != null) e.running.canceled = true;
    }

    private void reset(Entry e, GitChangeContext context, long stamp, int length, int lines, long due) {
        clear(e); e.context = context; e.stamp = stamp; e.textLength = length; e.logicalLines = lines;
        if (!GitChangeSnapshot.withinBudget(length, lines)) { e.state = State.UNSUPPORTED; return; }
        e.state = State.LOADING; e.due = due; e.order = sequence++;
    }

    /** Claim only ready work, rotating projects and choosing the oldest due demand within a project. */
    public synchronized Request claim(long now) {
        if (closed) return null;
        expire(now);
        if (running >= GLOBAL_RUNNING) return null;
        for (int i = 0; i < rotation.size(); i++) {
            ProjectEntries project = rotation.get(i);
            if (project.closed || project.running >= PROJECT_RUNNING) continue;
            Entry best = null;
            for (Entry e : project.documents.values())
                if (e.subscribers > 0 && e.running == null && e.due != NONE && e.due <= now && (best == null || e.order < best.order)) best = e;
            if (best == null) continue;
            rotation.remove(i); rotation.add(project);
            best.due = NONE; best.running = new Request(best, now); project.running++; running++;
            return best.running;
        }
        return null;
    }

    /** Release the slot once, including canceled attempts; stale results never change the current state. */
    public synchronized boolean finish(Request request, Result result, long now) {
        if (request == null || request.entry.running != request || projects.get(request.entry.project.project) != request.entry.project) return false;
        Entry e = request.entry;
        boolean current = !closed && !e.project.closed && e.subscribers > 0 && request.generation == e.generation;
        e.running = null; e.project.running--; running--;
        boolean accepted = false;
        if (current) {
            if (request.isCanceled(now) || result == null) { e.state = State.FAILED; }
            else switch (result.outcome) {
                case READY:
                    if ((request.context == null ? result.observedContext.project == request.project && result.observedContext.document == request.document
                            : request.context.same(result.observedContext)) && request.stamp == result.observedStamp
                            && request.textLength == result.snapshot.textLength && request.logicalLines == result.snapshot.logicalLines) {
                        e.context = result.observedContext; e.publication = new Publication(request, result.snapshot, result.observedContext); e.state = State.READY; accepted = true;
                    } else e.state = State.FAILED;
                    break;
                case PENDING:
                    if (e.retries < 2) { e.due = now + (e.retries++ == 0 ? 250 : 750); e.order = sequence++; }
                    else e.state = State.FAILED;
                    break;
                case INELIGIBLE: case UNSUPPORTED: e.state = State.UNSUPPORTED; break;
                case CANCELED: e.state = State.LOADING; break;
                case UNAVAILABLE: e.state = State.FAILED; break;
                default: e.state = State.FAILED;
            }
        }
        prune(e);
        return accepted;
    }

    /** Mark expired jobs without freeing their in-flight slots. No polling is required. */
    public synchronized void expire(long now) {
        for (ProjectEntries project : rotation) for (Entry e : project.documents.values()) {
            Request request = e.running;
            if (request != null && now >= request.deadline && !request.canceled) {
                request.canceled = true;
                if (request.generation == e.generation) { e.publication = null; e.state = State.FAILED; }
            }
        }
    }

    /** Earliest eligible demand or uncanceled deadline, or Long.MAX_VALUE when no timed work remains. */
    public synchronized long nextWakeup() {
        long next = NONE;
        for (ProjectEntries project : rotation) for (Entry e : project.documents.values()) {
            if (e.running != null && !e.running.canceled) next = Math.min(next, e.running.deadline);
            if (!closed && !project.closed && running < GLOBAL_RUNNING && project.running < PROJECT_RUNNING
                    && e.running == null && e.subscribers > 0) next = Math.min(next, e.due);
        }
        return next;
    }

    private synchronized void release(Subscription subscription) {
        if (subscription.closed) return;
        subscription.closed = true;
        Entry e = subscription.entry;
        if (e.subscribers > 0 && --e.subscribers == 0) disable(e);
        prune(e);
    }

    private void disable(Entry e) { clear(e); e.context = null; e.state = State.DISABLED; }

    private void prune(Entry e) {
        if (e.subscribers != 0 || e.running != null || e.project.documents.get(e.document) != e) return;
        e.project.documents.remove(e.document); trackers--;
        if (e.project.documents.isEmpty()) { projects.remove(e.project.project); rotation.remove(e.project); }
    }

    public synchronized void closeProject(Object projectIdentity) {
        ProjectEntries p = projects.get(projectIdentity);
        if (p == null) return;
        p.closed = true;
        for (Entry e : new ArrayList<Entry>(p.documents.values())) { e.subscribers = 0; disable(e); prune(e); }
    }

    public synchronized void close() {
        if (closed) return;
        closed = true;
        for (ProjectEntries p : new ArrayList<ProjectEntries>(rotation)) closeProject(p.project);
    }

    public synchronized int trackerCount() { return trackers; }
    public synchronized int runningCount() { return running; }
}
