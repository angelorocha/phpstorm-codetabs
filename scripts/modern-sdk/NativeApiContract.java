import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vcs.*;
import com.intellij.openapi.vcs.changes.*;
import com.intellij.openapi.vcs.ex.*;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.impl.ContentRevisionCache;
import com.intellij.openapi.vcs.impl.LineStatusTrackerManager;
import com.intellij.openapi.vcs.impl.LineStatusTrackerManagerI;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.vcsUtil.VcsImplUtil;
import com.intellij.vcsUtil.VcsUtil;
import com.intellij.util.messages.MessageBusConnection;
import git4idea.GitRevisionNumber;
import git4idea.GitVcs;
import git4idea.GitContentRevision;
import git4idea.repo.GitRepository;
import git4idea.repo.GitRepositoryManager;
import git4idea.repo.GitRepositoryChangeListener;
import git4idea.status.GitChangeProvider;
import git4idea.status.GitRefreshListener;

/** Compile-only contract against the modern IDE distribution; never packaged or executed. */
final class NativeApiContract {
    static void verify(Project project, Document document, VirtualFile file, Disposable lifetime,
                       LineStatusTrackerManager.Listener managerListener, LineStatusTrackerListener trackerListener,
                       ChangeListListener changes, FileStatusListener statuses,
                       GitRepositoryChangeListener repositories, GitRefreshListener refresh) {
        ProjectLevelVcsManager vcsManager = ProjectLevelVcsManager.getInstance(project);
        AbstractVcs vcs = vcsManager.getVcsFor(file);
        String name = vcs.getName();
        VirtualFile root = vcsManager.getVcsRootFor(file);
        boolean local = file.isInLocalFileSystem();
        GitChangeProvider provider = (GitChangeProvider) vcs.getChangeProvider();
        boolean refreshing = provider.isRefreshInProgress();
        GitRepositoryManager repositoryManager = project.getServiceIfCreated(GitRepositoryManager.class);
        GitRepository repository = repositoryManager.getRepositoryForRootQuick(root);
        VirtualFile actualRoot = repository.getRoot();
        String head = repository.getCurrentRevision();
        ChangeListManager clm = ChangeListManager.getInstance(project);
        boolean updating = ((ChangeListManagerEx) clm).isInUpdate();
        FileStatus status = clm.getStatus(file);
        Change change = clm.getChange(file);
        ContentRevision before = change.getBeforeRevision();
        boolean git = before instanceof GitContentRevision;
        FilePath path = before.getFile();
        String filePath = path.getPath();
        VcsRevisionNumber revision = before.getRevisionNumber();
        String hash = revision.asString();
        FilePath cleanPath = VcsUtil.getFilePath(file);
        VcsRevisionNumber cleanRevision = new GitRevisionNumber(head);
        LineStatusTrackerManager manager = (LineStatusTrackerManager) project.getServiceIfCreated(LineStatusTrackerManagerI.class);
        LineStatusTrackerI tracker = (LineStatusTrackerI) manager.getLineStatusTracker(document);
        Document current = tracker.getDocument();
        Document base = tracker.getVcsDocument();
        boolean ready = tracker.isValid() && tracker.isOperational() && !manager.hasPendingUpdate(document);
        for (Object value : tracker.getRanges()) {
            Range range = (Range) value;
            int[] coordinates = {range.getLine1(), range.getLine2(), range.getVcsLine1(), range.getVcsLine2()};
        }
        byte[] bytes = ContentRevisionCache.getFromCache(project, path, revision, GitVcs.getKey(), ContentRevisionCache.UniqueType.REPOSITORY_CONTENT);
        CharSequence text = VcsImplUtil.loadTextFromBytes(project, bytes, path);
        manager.addTrackerListener(managerListener, lifetime);
        if (tracker instanceof ChangelistsLocalLineStatusTracker)
            ((ChangelistsLocalLineStatusTracker) tracker).addListener(trackerListener, lifetime);
        if (tracker instanceof SimpleLocalLineStatusTracker) {
            tracker.addListener(trackerListener);
            Disposer.register(lifetime, () -> tracker.removeListener(trackerListener));
        }
        MessageBusConnection connection = project.getMessageBus().connect(lifetime);
        connection.subscribe(ChangeListListener.TOPIC, changes);
        connection.subscribe(FileStatusListener.TOPIC, statuses);
        connection.subscribe(GitRepository.GIT_REPO_CHANGE, repositories);
        connection.subscribe(GitRefreshListener.TOPIC, refresh);
    }
}
