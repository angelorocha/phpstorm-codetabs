package dev.codetabs.ide.git;

import dev.codetabs.core.GitChangeRange;
import dev.codetabs.core.GitChangeSnapshot;
import dev.codetabs.core.GitChangeType;
import java.util.ArrayList;
import java.util.List;

/** Validates native coordinates against the complete normalized text, without computing a diff. */
public final class GitNativeRanges {
    private GitNativeRanges() { }

    public static GitChangeSnapshot translate(CharSequence current, int logicalLines, CharSequence base,
                                               int baseLogicalLines, int[][] coordinates) {
        if (current == null || base == null || coordinates == null || coordinates.length > GitChangeSnapshot.MAX_RANGES
                || !GitChangeSnapshot.withinBudget(current.length(), logicalLines)
                || !GitChangeSnapshot.withinBudget(base.length(), baseLogicalLines)) return null;
        int[] a = offsets(current, logicalLines), b = offsets(base, baseLogicalLines);
        if (a == null || b == null) return null;
        int ac = a.length - 1, bc = b.length - 1;
        List<GitChangeRange> result = new ArrayList<GitChangeRange>();
        int lastA = 0, lastB = 0;
        for (int[] r : coordinates) {
            if (r == null || r.length != 4) return null;
            int s = r[0], e = r[1], bs = r[2], be = r[3];
            if (s < lastA || e < s || e > ac || bs < lastB || be < bs || be > bc || (s == e && bs == be)) return null;
            if (s - lastA != bs - lastB || !same(current, a[lastA], a[s], base, b[lastB], b[bs])) return null;
            if (same(current, a[s], a[e], base, b[bs], b[be])) return null;
            if (s == e) result.add(GitChangeRange.deletion(s, ac == 0 ? GitChangeRange.Boundary.EMPTY : s == 0
                    ? GitChangeRange.Boundary.BEFORE_FIRST : s == ac ? GitChangeRange.Boundary.AFTER_LAST : GitChangeRange.Boundary.BETWEEN, be - bs));
            else result.add(GitChangeRange.interval(bs == be ? GitChangeType.ADDED : GitChangeType.MODIFIED, s, e));
            lastA = e; lastB = be;
        }
        if (ac - lastA != bc - lastB || !same(current, a[lastA], a[ac], base, b[lastB], b[bc])) return null;
        return new GitChangeSnapshot(current.length(), logicalLines, ac, result);
    }

    private static int[] offsets(CharSequence text, int logicalLines) {
        int n = text.length();
        if (n == 0 && logicalLines != 1) return null;
        int content = n == 0 ? 0 : text.charAt(n - 1) == '\n' ? logicalLines - 1 : logicalLines;
        int[] offsets = new int[content + 1];
        int row = 0;
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\u0000' || c == '\ufffd') return null;
            if (c == '\n' || i == n - 1) {
                if (++row > content) return null;
                offsets[row] = i + 1;
            }
        }
        return row == content ? offsets : null;
    }

    private static boolean same(CharSequence a, int s, int e, CharSequence b, int bs, int be) {
        if (e - s != be - bs) return false;
        for (int i = s, j = bs; i < e; i++, j++) if (a.charAt(i) != b.charAt(j)) return false;
        return true;
    }
}
