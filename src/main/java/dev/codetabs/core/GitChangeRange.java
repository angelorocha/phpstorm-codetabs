package dev.codetabs.core;

/** A current-document interval or an explicitly classified deletion boundary. */
public final class GitChangeRange implements Comparable<GitChangeRange> {
    public enum Boundary { BEFORE_FIRST, BETWEEN, AFTER_LAST, EMPTY }

    public final GitChangeType type;
    public final int start, end;
    public final Boundary boundary;
    /** -1 means unknown; a verified removal count is strictly positive. */
    public final int removedLines;

    private GitChangeRange(GitChangeType type, int start, int end, Boundary boundary, int removedLines) {
        this.type = type;
        this.start = start;
        this.end = end;
        this.boundary = boundary;
        this.removedLines = removedLines;
    }

    public static GitChangeRange interval(GitChangeType type, int start, int end) {
        if (type == null || type == GitChangeType.DELETED || start < 0 || end <= start)
            throw new IllegalArgumentException("Invalid current-line interval");
        return new GitChangeRange(type, start, end, null, -1);
    }

    public static GitChangeRange deletion(int anchor, Boundary boundary, int removedLines) {
        if (anchor < 0 || boundary == null || (removedLines != -1 && removedLines <= 0))
            throw new IllegalArgumentException("Invalid deletion boundary or count");
        return new GitChangeRange(GitChangeType.DELETED, anchor, anchor, boundary, removedLines);
    }

    void validate(int contentLines) {
        if (type != GitChangeType.DELETED) {
            if (end > contentLines) throw new IllegalArgumentException("Interval outside current content");
            return;
        }
        boolean valid;
        switch (boundary) {
            case EMPTY: valid = contentLines == 0 && start == 0; break;
            case BEFORE_FIRST: valid = contentLines > 0 && start == 0; break;
            case BETWEEN: valid = start > 0 && start < contentLines; break;
            case AFTER_LAST: valid = contentLines > 0 && start == contentLines; break;
            default: valid = false;
        }
        if (!valid) throw new IllegalArgumentException("Deletion outside current content");
    }

    private static int compare(int a, int b) { return a < b ? -1 : a == b ? 0 : 1; }

    public int compareTo(GitChangeRange other) {
        int c = compare(start, other.start);
        if (c == 0) c = type.compareTo(other.type);
        if (c == 0) c = compare(end, other.end);
        if (c == 0 && boundary != null) c = boundary.compareTo(other.boundary);
        if (c == 0) c = compare(removedLines, other.removedLines);
        return c;
    }

    @Override public boolean equals(Object other) {
        return other instanceof GitChangeRange && compareTo((GitChangeRange) other) == 0;
    }

    @Override public int hashCode() {
        int h = ((start * 31 + end) * 31 + type.mask) * 31 + removedLines;
        return h * 31 + (boundary == null ? 0 : boundary.ordinal() + 1);
    }

    public String description() {
        if (type != GitChangeType.DELETED)
            return type.label + (end == start + 1 ? " line " + end : " lines " + (start + 1) + "\u2013" + end);
        String count = removedLines == -1 ? "Deleted lines" : removedLines + " deleted line" + (removedLines == 1 ? "" : "s");
        String location;
        switch (boundary) {
            case EMPTY: location = " at empty document"; break;
            case AFTER_LAST: location = " after line " + start; break;
            default: location = " before line " + (start + 1);
        }
        return count + location + (removedLines == -1 ? " (count unavailable)" : "");
    }
}
