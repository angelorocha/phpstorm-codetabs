package dev.codetabs.ide;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.VirtualFile;
import dev.codetabs.core.GitChangeSnapshot;
import dev.codetabs.ide.git.GitChangeContext;
import dev.codetabs.ide.git.GitChangeRequests;
import dev.codetabs.ide.git.GitNativeRanges;
import dev.codetabs.ide.git.NativeTopicAccess;
import dev.codetabs.ide.git.NativeMethodAccess;
import dev.codetabs.ide.git.GitBaseContent;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

/** Optional cached VCS adapter. No Git commands, content loads or tracker ownership. */
final class NativeGitProvider {
    private static final String MANAGER = "com.intellij.openapi.vcs.impl.LineStatusTrackerManager";
    private static final String TRACKER = "com.intellij.openapi.vcs.ex.ChangelistsLocalLineStatusTracker";
    private static final String SIMPLE_TRACKER = "com.intellij.openapi.vcs.ex.SimpleLocalLineStatusTracker";
    private static final String TRACKER_API = "com.intellij.openapi.vcs.ex.LineStatusTrackerI";
    private static final String RANGE_API = "com.intellij.openapi.vcs.ex.Range";
    private static final String CLM_EX = "com.intellij.openapi.vcs.changes.ChangeListManagerEx";
    private static final String VCS = "com.intellij.openapi.vcs.";
    private static final ClassLoader LOADER = NativeGitProvider.class.getClassLoader();

    static final class Sample {
        Object tracker;
        Class<?> repositoryType;
        String detail = "Waiting for native VCS data";
        GitChangeRequests.Result result = GitChangeRequests.Result.status(GitChangeRequests.Outcome.PENDING);
        Sample status(GitChangeRequests.Outcome outcome) { result = GitChangeRequests.Result.status(outcome); return this; }
    }

    static Sample capture(Project project, Document document, GitChangeRequests.Request request) {
        Sample sample = new Sample();
        try {
            if (project.isDisposed() || document.getModificationStamp() != request.stamp) return sample.status(GitChangeRequests.Outcome.CANCELED);
            sample.detail = "Local file eligibility";
            VirtualFile file = FileDocumentManager.getInstance().getFile(document);
            if (file == null || !file.isValid() || file.getFileType().isBinary() || !Boolean.TRUE.equals(invoke(VirtualFile.class, file, "isInLocalFileSystem", new Class<?>[0])))
                return sample.status(GitChangeRequests.Outcome.INELIGIBLE);
            sample.detail = "Git root lookup";
            Class<?> vmType = type(VCS + "ProjectLevelVcsManager");
            Object vm = invoke(vmType, null, "getInstance", new Class<?>[]{Project.class}, project);
            Object vcs = invoke(vmType, vm, "getVcsFor", new Class<?>[]{VirtualFile.class}, file);
            if (vcs == null || !"Git".equals(invoke(type(VCS + "AbstractVcs"), vcs, "getName", new Class<?>[0]))) return sample.status(GitChangeRequests.Outcome.INELIGIBLE);
            Object root = invoke(vmType, vm, "getVcsRootFor", new Class<?>[]{VirtualFile.class}, file);
            if (!(root instanceof VirtualFile) || !((VirtualFile) root).isValid()) return sample;
            // Resolve the optional Git API through the installed VCS implementation's loader.
            sample.detail = "Git repository API";
            ClassLoader gitLoader = vcs.getClass().getClassLoader();
            Class<?> repoManagerType = Class.forName("git4idea.repo.GitRepositoryManager", false, gitLoader);
            Class<?> repoType = Class.forName("git4idea.repo.GitRepository", false, gitLoader);
            sample.repositoryType = repoType;
            sample.detail = "Git refresh readiness";
            Object changeProvider = invoke(type(VCS + "AbstractVcs"), vcs, "getChangeProvider", new Class<?>[0]);
            Class<?> providerType = Class.forName("git4idea.status.GitChangeProvider", false, gitLoader);
            if (!providerType.isInstance(changeProvider) || !Boolean.FALSE.equals(invoke(providerType, changeProvider, "isRefreshInProgress", new Class<?>[0]))) return sample;
            sample.detail = "Cached Git repository";
            Object repoManager = existing(project, repoManagerType);
            if (repoManager == null) return sample;
            Object repo = invoke(repoManagerType, repoManager, "getRepositoryForRootQuick", new Class<?>[]{VirtualFile.class}, root);
            if (!repoType.isInstance(repo) || invoke(repoType, repo, "getRoot", new Class<?>[0]) != root) return sample;
            sample.detail = "Cached HEAD revision";
            Object revision = invoke(repoType, repo, "getCurrentRevision", new Class<?>[0]);
            if (!(revision instanceof String) || !((String) revision).matches("[0-9a-fA-F]{40}|[0-9a-fA-F]{64}")) return sample;
            sample.detail = "Changelist metadata";
            Class<?> clmType = type(VCS + "changes.ChangeListManager");
            Object clm = invoke(clmType, null, "getInstance", new Class<?>[]{Project.class}, project);
            if (clm == null) return sample;
            Method update = NativeMethodAccess.readiness(clmType, clm, CLM_EX);
            if (!Boolean.FALSE.equals(call(update, clm))) return sample;
            sample.detail = "Tracked file status";
            Object status = invoke(clmType, clm, "getStatus", new Class<?>[]{VirtualFile.class}, file);
            Class<?> statusType = type(VCS + "FileStatus");
            if (status != statusType.getField("MODIFIED").get(null) && status != statusType.getField("NOT_CHANGED").get(null))
                return sample.status(GitChangeRequests.Outcome.INELIGIBLE);
            sample.detail = "Cached before revision";
            Object change = invoke(clmType, clm, "getChange", new Class<?>[]{VirtualFile.class}, file);
            Class<?> contentType = type(VCS + "changes.ContentRevision");
            Class<?> pathType = type(VCS + "FilePath");
            Class<?> revisionType = type(VCS + "history.VcsRevisionNumber");
            String currentPath = file.getPath();
            Object path;
            Object beforeRevision;
            if (change != null) {
                Object before = invoke(type(VCS + "changes.Change"), change, "getBeforeRevision", new Class<?>[0]);
                if (before == null) return sample.status(GitChangeRequests.Outcome.INELIGIBLE);
                if (!Class.forName("git4idea.GitContentRevision", false, gitLoader).isInstance(before))
                    return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
                path = invoke(contentType, before, "getFile", new Class<?>[0]);
                beforeRevision = invoke(contentType, before, "getRevisionNumber", new Class<?>[0]);
            } else {
                // A tracked, previously clean file can be edited before a Change exists.
                // A pinned native cache hit is still required; null metadata is not proof of HEAD.
                if (status != statusType.getField("NOT_CHANGED").get(null)) return sample;
                path = invoke(type("com.intellij.vcsUtil.VcsUtil"), null, "getFilePath", new Class<?>[]{VirtualFile.class}, file);
                Class<?> gitRevision = Class.forName("git4idea.GitRevisionNumber", false, gitLoader);
                try { beforeRevision = gitRevision.getConstructor(String.class).newInstance(revision); }
                catch (InstantiationException failure) { return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
                catch (InvocationTargetException failure) { throw invocationFailure(failure); }
            }
            if (path == null || !currentPath.equals(invoke(pathType, path, "getPath", new Class<?>[0])))
                return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
            if (beforeRevision == null || !revision.equals(invoke(revisionType, beforeRevision, "asString", new Class<?>[0]))) return sample;
            sample.detail = "Native tracker lookup";
            Class<?> managerType = type(MANAGER);
            Object manager = existing(project, managerType.getMethod("getInstance", Project.class).getReturnType());
            if (manager == null) return sample;
            Object tracker = invoke(managerType, manager, "getLineStatusTracker", new Class<?>[]{Document.class}, document);
            if (tracker == null) return sample;
            sample.detail = "Native tracker type";
            if (!TRACKER.equals(tracker.getClass().getName()) && !SIMPLE_TRACKER.equals(tracker.getClass().getName())) return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
            sample.tracker = tracker;
            sample.detail = "Native tracker readiness";
            if (!ready(managerType, manager, tracker, document)) return sample;
            sample.detail = "Cached tracker base";
            Class<?> trackerApi = type(TRACKER_API);
            Object base = invoke(trackerApi, tracker, "getVcsDocument", new Class<?>[0]);
            if (!(base instanceof Document)) return sample;
            Document baseDocument = (Document) base;
            long baseStamp = baseDocument.getModificationStamp();
            if (!GitChangeSnapshot.withinBudget(baseDocument.getTextLength(), baseDocument.getLineCount())
                    || !GitChangeSnapshot.withinBudget(document.getTextLength(), document.getLineCount())) return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
            sample.detail = "Pinned HEAD cache proof";
            Class<?> keyType = type(VCS + "VcsKey");
            Class<?> cacheType = type(VCS + "impl.ContentRevisionCache");
            Class<?> cacheKind = type(VCS + "impl.ContentRevisionCache$UniqueType");
            Class<?> gitVcsType = Class.forName("git4idea.GitVcs", false, gitLoader);
            Object key = invoke(gitVcsType, null, "getKey", new Class<?>[0]);
            Object bytes = invoke(cacheType, null, "getFromCache", new Class<?>[]{Project.class, pathType, revisionType, keyType, cacheKind},
                    project, path, beforeRevision, key, cacheKind.getField("REPOSITORY_CONTENT").get(null));
            if (!(bytes instanceof byte[])) return sample;
            // Cache lookup cannot load a revision. Cap the borrowed bytes before decoding.
            if (((byte[]) bytes).length > 4 * GitChangeSnapshot.MAX_TEXT_LENGTH)
                return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
            Object decoded = invoke(type("com.intellij.vcsUtil.VcsImplUtil"), null, "loadTextFromBytes",
                    new Class<?>[]{Project.class, byte[].class, pathType}, project, bytes, path);
            if (!(decoded instanceof CharSequence) || !GitBaseContent.matches((CharSequence) decoded, baseDocument.getCharsSequence())) return sample;
            if (request.isCanceled(GitChangeCoordinator.now())) return sample.status(GitChangeRequests.Outcome.CANCELED);
            sample.detail = "Native ranges";
            Object ranges = invoke(trackerApi, tracker, "getRanges", new Class<?>[0]);
            if (!(ranges instanceof List)) return sample;
            List<?> nativeRanges = (List<?>) ranges;
            if (nativeRanges.size() > GitChangeSnapshot.MAX_RANGES) return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
            int[][] coordinates = new int[nativeRanges.size()][4];
            int i = 0;
            for (Object range : nativeRanges) {
                if (range == null || request.isCanceled(GitChangeCoordinator.now())) return sample.status(GitChangeRequests.Outcome.CANCELED);
                Class<?> rangeType = type(RANGE_API);
                coordinates[i++] = new int[]{number(rangeType, range, "getLine1"), number(rangeType, range, "getLine2"), number(rangeType, range, "getVcsLine1"), number(rangeType, range, "getVcsLine2")};
            }
            sample.detail = "Range coordinate validation";
            GitChangeSnapshot snapshot = GitNativeRanges.translate(document.getCharsSequence(), document.getLineCount(), baseDocument.getCharsSequence(), baseDocument.getLineCount(), coordinates);
            if (snapshot == null) return sample.status(GitChangeRequests.Outcome.UNSUPPORTED);
            sample.detail = "Snapshot consistency";
            if (!ready(managerType, manager, tracker, document) || baseDocument.getModificationStamp() != baseStamp
                    || invoke(trackerApi, tracker, "getVcsDocument", new Class<?>[0]) != base || document.getModificationStamp() != request.stamp
                    || !revision.equals(invoke(repoType, repo, "getCurrentRevision", new Class<?>[0]))
                    || !currentPath.equals(file.getPath()) || !Boolean.FALSE.equals(invoke(providerType, changeProvider, "isRefreshInProgress", new Class<?>[0]))
                    || !Boolean.FALSE.equals(call(update, clm))
                    || !sameBefore(change, invoke(clmType, clm, "getChange", new Class<?>[]{VirtualFile.class}, file), currentPath, revision, gitLoader)
                    || invoke(clmType, clm, "getStatus", new Class<?>[]{VirtualFile.class}, file) != status
                    || invoke(vmType, vm, "getVcsRootFor", new Class<?>[]{VirtualFile.class}, file) != root
                    || invoke(repoManagerType, repoManager, "getRepositoryForRootQuick", new Class<?>[]{VirtualFile.class}, root) != repo) return sample;
            GitChangeContext context = new GitChangeContext(project, document, file, root, currentPath,
                    GitChangeContext.Base.HEAD, currentPath, (String) revision);
            sample.result = GitChangeRequests.Result.ready(context, request.stamp, GitChangeRequests.Source.NATIVE_HEAD_RANGES, snapshot);
            sample.detail = snapshot.ranges.size() + " validated change ranges";
            return sample;
        } catch (ClassNotFoundException ex) { sample.detail += " (" + ex.getClass().getSimpleName() + ")"; return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (NoSuchMethodException ex) { sample.detail += " (" + ex.getMessage() + ")"; return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (NoSuchFieldException ex) { sample.detail += " (" + ex.getClass().getSimpleName() + ")"; return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (IllegalAccessException ex) { sample.detail += " (" + ex.getClass().getSimpleName() + ")"; return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (SecurityException ex) { sample.detail += " (" + ex.getClass().getSimpleName() + ")"; return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (LinkageError ex) { sample.detail += " (" + ex.getClass().getSimpleName() + ")"; return sample.status(GitChangeRequests.Outcome.UNSUPPORTED); }
        catch (IllegalArgumentException ex) { sample.detail += " (" + ex.getClass().getSimpleName() + ")"; return sample.status(GitChangeRequests.Outcome.UNAVAILABLE); }
    }

    private static boolean sameBefore(Object original, Object current, String path, Object revision, ClassLoader gitLoader)
            throws ClassNotFoundException, NoSuchMethodException, IllegalAccessException {
        if (original == null || current == null) return original == current;
        Object before = invoke(type(VCS + "changes.Change"), current, "getBeforeRevision", new Class<?>[0]);
        if (!Class.forName("git4idea.GitContentRevision", false, gitLoader).isInstance(before)) return false;
        Class<?> content = type(VCS + "changes.ContentRevision");
        Object currentPath = invoke(content, before, "getFile", new Class<?>[0]);
        Object currentRevision = invoke(content, before, "getRevisionNumber", new Class<?>[0]);
        return currentPath != null && currentRevision != null
                && path.equals(invoke(type(VCS + "FilePath"), currentPath, "getPath", new Class<?>[0]))
                && revision.equals(invoke(type(VCS + "history.VcsRevisionNumber"), currentRevision, "asString", new Class<?>[0]));
    }

    private static boolean ready(Class<?> managerType, Object manager, Object tracker, Document document) throws NoSuchMethodException, IllegalAccessException, ClassNotFoundException {
        Class<?> trackerApi = type(TRACKER_API);
        return invoke(trackerApi, tracker, "getDocument", new Class<?>[0]) == document && Boolean.TRUE.equals(invoke(trackerApi, tracker, "isValid", new Class<?>[0]))
                && Boolean.TRUE.equals(invoke(trackerApi, tracker, "isOperational", new Class<?>[0]))
                && Boolean.FALSE.equals(invoke(managerType, manager, "hasPendingUpdate", new Class<?>[]{Document.class}, document))
                && invoke(managerType, manager, "getLineStatusTracker", new Class<?>[]{Document.class}, document) == tracker;
    }

    static void listenProject(Project project, Disposable lifetime, Runnable callback) throws Exception {
        Class<?> managerType = type(MANAGER);
        Class<?> listener = type(MANAGER + "$Listener");
        Object manager = existing(project, managerType.getMethod("getInstance", Project.class).getReturnType());
        if (manager != null) {
            invoke(managerType, manager, "addTrackerListener", new Class<?>[]{listener, Disposable.class}, proxy(listener, callback), lifetime);
        } else {
            // The project may still be initializing; subscribe to the same topic without creating the service.
            topic(project, lifetime, managerType, "TOPIC", listener, callback);
        }
        topic(project, lifetime, type(VCS + "changes.ChangeListListener"), "TOPIC", type(VCS + "changes.ChangeListListener"), callback);
        topic(project, lifetime, type(VCS + "FileStatusListener"), "TOPIC", type(VCS + "FileStatusListener"), callback);
        topic(project, lifetime, type(VCS + "ProjectLevelVcsManager"), "VCS_CONFIGURATION_CHANGED", null, callback);
    }

    static void listenRepository(Project project, Disposable lifetime, Class<?> repoType, Runnable callback) throws Exception {
        topic(project, lifetime, repoType, "GIT_REPO_CHANGE", Class.forName("git4idea.repo.GitRepositoryChangeListener", false, repoType.getClassLoader()), callback);
        Class<?> refresh = Class.forName("git4idea.status.GitRefreshListener", false, repoType.getClassLoader());
        topic(project, lifetime, refresh, "TOPIC", refresh, callback);
    }

    static void listenTracker(Object tracker, Disposable lifetime, Runnable callback) throws Exception {
        Class<?> listener = type(VCS + "ex.LineStatusTrackerListener");
        final Object subscription = proxy(listener, callback);
        if (SIMPLE_TRACKER.equals(tracker.getClass().getName())) {
            Class<?> owner = type(TRACKER_API);
            final Object target = tracker;
            // Resolve both methods before subscribing. The simple tracker has no lifetime overload.
            Method add = NativeMethodAccess.resolve(owner, "addListener", listener);
            final Method remove = NativeMethodAccess.resolve(owner, "removeListener", listener);
            call(add, target, subscription);
            boolean registered = false;
            try {
                Disposer.register(lifetime, new Disposable() {
                    public void dispose() {
                        try { call(remove, target, subscription); }
                        catch (IllegalAccessException failure) { Logger.getInstance(NativeGitProvider.class).warn("Unable to remove native tracker listener", failure); }
                        catch (RuntimeException failure) { Logger.getInstance(NativeGitProvider.class).warn("Unable to remove native tracker listener", failure); }
                        catch (LinkageError failure) { Logger.getInstance(NativeGitProvider.class).warn("Native tracker listener API unavailable", failure); }
                    }
                });
                registered = true;
            } finally {
                if (!registered) call(remove, target, subscription);
            }
        } else {
            invoke(type(TRACKER), tracker, "addListener", new Class<?>[]{listener, Disposable.class}, subscription, lifetime);
        }
    }

    private static final class TopicAccessFailure extends Exception {
        final String member;
        TopicAccessFailure(String member, Exception cause) { super(cause); this.member = member; }
    }

    static String failureLabel(Throwable failure) {
        if (failure instanceof TopicAccessFailure) {
            TopicAccessFailure access = (TopicAccessFailure) failure;
            return access.member + " (" + access.getCause().getClass().getSimpleName() + ")";
        }
        return failure.getClass().getSimpleName();
    }

    private static void topic(Project project, Disposable lifetime, Class<?> owner, String field, Class<?> listener, Runnable callback) throws Exception {
        Object topic;
        try { topic = NativeTopicAccess.read(owner, field); }
        catch (NoSuchFieldException failure) { throw new TopicAccessFailure(owner.getSimpleName() + "." + field, failure); }
        catch (NoSuchMethodException failure) { throw new TopicAccessFailure(owner.getSimpleName() + "." + field, failure); }
        catch (IllegalAccessException failure) { throw new TopicAccessFailure(owner.getSimpleName() + "." + field, failure); }
        Class<?> topicType = type("com.intellij.util.messages.Topic");
        Object actual = invoke(topicType, topic, "getListenerClass", new Class<?>[0]);
        if (!(actual instanceof Class) || !((Class<?>) actual).isInterface() || (listener != null && actual != listener))
            throw new IllegalArgumentException("Unexpected listener type");
        listener = (Class<?>) actual;
        Object bus = invoke(Project.class, project, "getMessageBus", new Class<?>[0]);
        Object connection = invoke(type("com.intellij.util.messages.MessageBus"), bus, "connect", new Class<?>[]{Disposable.class}, lifetime);
        invoke(type("com.intellij.util.messages.MessageBusConnection"), connection, "subscribe", new Class<?>[]{topicType, Object.class}, topic, proxy(listener, callback));
    }

    private static Object proxy(Class<?> listener, final Runnable callback) {
        return Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener}, new InvocationHandler() {
            public Object invoke(Object proxy, Method method, Object[] args) {
                if (method.getDeclaringClass() == Object.class) {
                    if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                    if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                    return "CodeTabs VCS listener";
                }
                if (method.getReturnType() == Void.TYPE) callback.run();
                return null;
            }
        });
    }

    private static Class<?> type(String name) throws ClassNotFoundException { return Class.forName(name, false, LOADER); }
    private static Object existing(Project project, Class<?> service) throws NoSuchMethodException, IllegalAccessException {
        return invoke(Project.class, project, "getServiceIfCreated", new Class<?>[]{Class.class}, service);
    }
    private static int number(Class<?> owner, Object object, String name) throws NoSuchMethodException, IllegalAccessException {
        Object value = invoke(owner, object, name, new Class<?>[0]);
        if (!(value instanceof Integer)) throw new IllegalArgumentException("Unexpected range coordinate");
        return ((Integer) value).intValue();
    }
    private static Object invoke(Class<?> owner, Object target, String name, Class<?>[] params, Object... args) throws NoSuchMethodException, IllegalAccessException {
        return call(NativeMethodAccess.resolve(owner, name, params), target, args);
    }
    private static Object call(Method method, Object target, Object... args) throws IllegalAccessException {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException failure) { throw invocationFailure(failure); }
    }
    private static RuntimeException invocationFailure(InvocationTargetException failure) {
        Throwable cause = failure.getCause();
        if (cause instanceof RuntimeException) return (RuntimeException) cause;
        if (cause instanceof Error) throw (Error) cause;
        return new IllegalArgumentException("Native VCS call failed", cause);
    }
}
