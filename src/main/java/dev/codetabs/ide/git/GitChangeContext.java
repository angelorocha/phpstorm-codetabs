package dev.codetabs.ide.git;

/** Exact, in-process document and worktree identity supplied by a verified native adapter. */
public final class GitChangeContext {
    public enum Base { HEAD, NEW_FILE }
    public final Object project, document, file, root;
    public final String currentPath, committedPath, head;
    public final Base base;

    public GitChangeContext(Object project, Object document, Object file, Object root, String currentPath,
                            Base base, String committedPath, String head) {
        if (project == null || document == null || file == null || root == null || empty(currentPath) || base == null
                || (base == Base.HEAD ? empty(committedPath) || empty(head) : committedPath != null || head != null))
            throw new IllegalArgumentException("Incomplete comparison identity");
        this.project = project;
        this.document = document;
        this.file = file;
        this.root = root;
        this.currentPath = currentPath;
        this.base = base;
        this.committedPath = committedPath;
        this.head = head;
    }

    private static boolean empty(String value) { return value == null || value.length() == 0; }
    private static boolean same(String a, String b) { return a == null ? b == null : a.equals(b); }

    public boolean same(GitChangeContext other) {
        return other != null && project == other.project && document == other.document && file == other.file
                && root == other.root && base == other.base && currentPath.equals(other.currentPath)
                && same(committedPath, other.committedPath) && same(head, other.head);
    }
}
