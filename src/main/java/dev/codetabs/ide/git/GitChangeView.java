package dev.codetabs.ide.git;

import dev.codetabs.core.GitChangeLayout;
import dev.codetabs.core.GitChangeSnapshot;

/** EDT-owned projection cache. Reads only already-published, currently valid data. */
public final class GitChangeView {
    private GitChangeRequests.Subscription subscription;
    private GitChangeContext context;
    private GitChangeSnapshot projected;
    private GitChangeLayout layout;
    private int width, height;

    /** Takes ownership of a panel subscription, not ownership of the native tracker. */
    public void bind(GitChangeRequests.Subscription next, GitChangeContext identity) {
        if (next == null && identity != null) throw new IllegalArgumentException("Incomplete view binding");
        if (subscription != null && subscription != next) subscription.close();
        subscription = next;
        context = identity;
        resetProjection();
    }

    public void clear() { bind(null, null); }

    public GitChangeLayout layout(long stamp, int textLength, int lines, int mapWidth, int mapHeight) {
        GitChangeSnapshot snapshot = subscription == null ? null : snapshot(stamp);
        if (snapshot == null || snapshot.textLength != textLength || snapshot.logicalLines != lines) {
            resetProjection();
            return null;
        }
        if (snapshot != projected || width != mapWidth || height != mapHeight) {
            projected = snapshot;
            width = mapWidth;
            height = mapHeight;
            layout = GitChangeLayout.project(snapshot, mapWidth, mapHeight);
        }
        // A VCS event can invalidate the publication while projection is in progress.
        if (snapshot(stamp) != snapshot) {
            resetProjection();
            return null;
        }
        return layout;
    }

    private GitChangeSnapshot snapshot(long stamp) {
        return subscription == null ? null : context == null ? subscription.snapshot(stamp) : subscription.snapshot(context, stamp);
    }

    private void resetProjection() { projected = null; layout = null; width = height = 0; }
}
