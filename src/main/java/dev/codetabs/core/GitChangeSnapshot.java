package dev.codetabs.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/** Validated immutable render data. Native comparison provenance belongs to the acquisition layer. */
public final class GitChangeSnapshot {
    public static final int MAX_TEXT_LENGTH = 1000000;
    public static final int MAX_LINES = 100000;
    public static final int MAX_RANGES = 8192;

    public final int textLength, logicalLines, contentLines;
    public final boolean empty;
    public final List<GitChangeRange> ranges;

    /**
     * logicalLines includes the editor's synthetic empty/trailing row. contentLines does not.
     * The adapter must validate line normalization and the exact content count before constructing this value.
     */
    public GitChangeSnapshot(int textLength, int logicalLines, int contentLines, List<GitChangeRange> ranges) {
        if (!withinBudget(textLength, logicalLines) || contentLines < 0 || contentLines > logicalLines
                || (textLength == 0 ? contentLines != 0 || logicalLines != 1
                    : contentLines == 0 || contentLines > textLength || logicalLines - contentLines > 1))
            throw new IllegalArgumentException("Invalid or oversized current document");
        if (ranges == null || ranges.size() > MAX_RANGES)
            throw new IllegalArgumentException("Invalid or oversized range list");
        TreeSet<GitChangeRange> sorted = new TreeSet<GitChangeRange>();
        for (GitChangeRange range : ranges) {
            if (range == null) throw new IllegalArgumentException("Null change range");
            range.validate(contentLines);
            sorted.add(range);
        }
        this.textLength = textLength;
        this.logicalLines = logicalLines;
        this.contentLines = contentLines;
        this.empty = textLength == 0;
        this.ranges = Collections.unmodifiableList(new ArrayList<GitChangeRange>(sorted));
    }

    public static boolean withinBudget(int textLength, int logicalLines) {
        return textLength >= 0 && textLength <= MAX_TEXT_LENGTH && logicalLines >= 1 && logicalLines <= MAX_LINES;
    }
}
