package dev.codetabs.core;

import java.util.Arrays;
import java.util.Iterator;
import java.util.TreeSet;

/** Bounded projection and hit index for a single minimap geometry. */
public final class GitChangeLayout {
    public static final int MAX_HEIGHT = 8192;
    public static final int STRIP_WIDTH = 3;
    public static final int TOOLTIP_LIMIT = 6;
    private final GitChangeSnapshot snapshot;
    private final byte[] masks, deletionWidths;
    private final int[] counts, representatives;

    private GitChangeLayout(GitChangeSnapshot snapshot, int height) {
        this.snapshot = snapshot;
        masks = new byte[height];
        deletionWidths = new byte[height];
        counts = new int[height];
        representatives = new int[height * TOOLTIP_LIMIT];
    }

    /** Null means no drawable geometry; never independently rescale an oversized map. */
    public static GitChangeLayout project(GitChangeSnapshot snapshot, int width, int height) {
        if (snapshot == null || snapshot.ranges.isEmpty() || width < 5 || height <= 0 || height > MAX_HEIGHT) return null;
        GitChangeLayout layout = new GitChangeLayout(snapshot, height);
        layout.build();
        return layout;
    }

    private void build() {
        int h = height(), n = snapshot.ranges.size();
        int[] starts = new int[h + 1], ends = new int[h + 1];
        int[] nextStart = new int[n], nextEnd = new int[n];
        Arrays.fill(starts, -1);
        Arrays.fill(ends, -1);
        int[][] delta = new int[3][h + 1];
        for (int i = 0; i < n; i++) {
            GitChangeRange range = snapshot.ranges.get(i);
            int first, end;
            if (range.type == GitChangeType.DELETED) {
                int anchor;
                switch (range.boundary) {
                    case EMPTY: case BEFORE_FIRST: anchor = 0; break;
                    case AFTER_LAST: anchor = h - 1; break;
                    default: anchor = MinimapLayout.rowStart(range.start, snapshot.logicalLines, h);
                }
                first = Math.max(0, anchor - 2);
                end = Math.min(h, anchor + 3);
                // A deletion has at most five footprint rows, regardless of document size.
                for (int y = first; y < end; y++)
                    deletionWidths[y] = (byte) Math.max(deletionWidths[y], 3 - Math.abs(y - anchor));
            } else {
                first = MinimapLayout.rowStart(range.start, snapshot.logicalLines, h);
                end = MinimapLayout.rowEnd(range.end - 1, snapshot.logicalLines, h);
            }
            delta[range.type.ordinal()][first]++;
            delta[range.type.ordinal()][end]--;
            nextStart[i] = starts[first]; starts[first] = i;
            nextEnd[i] = ends[end]; ends[end] = i;
        }
        TreeSet<Integer> active = new TreeSet<Integer>();
        int[] totals = new int[3];
        for (int y = 0; y < h; y++) {
            for (int i = ends[y]; i >= 0; i = nextEnd[i]) active.remove(Integer.valueOf(i));
            for (int i = starts[y]; i >= 0; i = nextStart[i]) active.add(Integer.valueOf(i));
            for (int t = 0; t < 3; t++) {
                totals[t] += delta[t][y];
                if (totals[t] > 0) masks[y] |= 1 << t;
            }
            counts[y] = active.size();
            Iterator<Integer> iterator = active.iterator();
            for (int j = 0; j < TOOLTIP_LIMIT && iterator.hasNext(); j++)
                representatives[y * TOOLTIP_LIMIT + j] = iterator.next().intValue();
        }
    }

    public int height() { return masks.length; }
    public int maskAt(int row) { return row >= 0 && row < height() ? masks[row] : 0; }
    public int countAt(int row) { return row >= 0 && row < height() ? counts[row] : 0; }
    public int paintedWidthAt(int row) {
        int mask = maskAt(row);
        return mask == 0 ? 0 : mask == GitChangeType.DELETED.mask ? deletionWidths[row] : STRIP_WIDTH;
    }
    public static int stripX(int width) { return width - 5; }

    public static int laneWidth(int mask, GitChangeType type) {
        if (mask < 1 || mask > 7 || (mask & type.mask) == 0) return 0;
        int count = Integer.bitCount(mask);
        return STRIP_WIDTH / count + ((mask & (type.mask - 1)) == 0 ? STRIP_WIDTH % count : 0);
    }

    public boolean hit(int column, int row) { return column >= 0 && column < paintedWidthAt(row); }

    /** Includes every represented type even when the representative list is truncated. */
    public String tooltip(int column, int row) {
        if (!hit(column, row)) return null;
        StringBuilder text = new StringBuilder("Git: ");
        int count = counts[row], limit = Math.min(count, TOOLTIP_LIMIT);
        if (count > limit) {
            int mask = masks[row];
            boolean first = true;
            for (GitChangeType type : GitChangeType.values()) if ((mask & type.mask) != 0) {
                if (!first) text.append(" / ");
                text.append(type.label);
                first = false;
            }
            text.append("; ");
        }
        for (int i = 0; i < limit; i++) {
            if (i > 0) text.append("; ");
            text.append(snapshot.ranges.get(representatives[row * TOOLTIP_LIMIT + i]).description());
        }
        if (count > limit) text.append("; ... and ").append(count - limit).append(" more changes");
        return text.toString();
    }
}
