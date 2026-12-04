package dev.codetabs.core;

import dev.codetabs.ide.git.GitChangeOverlay;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static dev.codetabs.core.GitChangeType.*;
import static dev.codetabs.core.GitChangeRange.Boundary.*;

/** Deterministic range, projection, paint and preference tests; no IDE or Git repository required. */
public final class GitChangeTest {
    private static int assertions;
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
    private static void rejects(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException expected) { check(true, message); return; }
        check(false, message);
    }
    private static GitChangeRange a(int s, int e) { return GitChangeRange.interval(ADDED, s, e); }
    private static GitChangeRange m(int s, int e) { return GitChangeRange.interval(MODIFIED, s, e); }
    private static GitChangeRange d(int anchor, GitChangeRange.Boundary boundary, int count) {
        return GitChangeRange.deletion(anchor, boundary, count);
    }
    private static GitChangeSnapshot snapshot(int lines, GitChangeRange... ranges) {
        return new GitChangeSnapshot(lines * 4, lines, lines, Arrays.asList(ranges));
    }
    private static GitChangeLayout layout(int lines, int height, GitChangeRange... ranges) {
        return GitChangeLayout.project(snapshot(lines, ranges), 84, height);
    }
    private static void invariants() {
        rejects(new Runnable() { public void run() { a(-1, 2); } }, "negative start");
        rejects(new Runnable() { public void run() { a(2, 2); } }, "empty interval");
        rejects(new Runnable() { public void run() { m(2, 1); } }, "inverted interval");
        rejects(new Runnable() { public void run() { GitChangeRange.interval(DELETED, 0, 1); } }, "deletion is not interval");
        rejects(new Runnable() { public void run() { GitChangeRange.interval(null, 0, 1); } }, "missing type");
        rejects(new Runnable() { public void run() { d(-1, EMPTY, 1); } }, "negative anchor");
        rejects(new Runnable() { public void run() { d(0, EMPTY, 0); } }, "invalid removed count");
        rejects(new Runnable() { public void run() { d(0, null, 1); } }, "missing boundary");
        rejects(new Runnable() { public void run() { d(0, EMPTY, -2); } }, "negative known count");
        rejects(new Runnable() { public void run() { snapshot(3, a(2, 4)); } }, "stale range rejected");
        rejects(new Runnable() { public void run() { snapshot(3, d(3, BETWEEN, 1)); } }, "invalid interior anchor");
        rejects(new Runnable() { public void run() { snapshot(3, d(2, AFTER_LAST, 1)); } }, "invalid EOF anchor");
        rejects(new Runnable() { public void run() { snapshot(3, d(1, BEFORE_FIRST, 1)); } }, "invalid BOF anchor");
        rejects(new Runnable() { public void run() { snapshot(3, d(0, EMPTY, 1)); } }, "invalid empty boundary");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(0, 1, 0, Arrays.asList(a(0, 1))); } }, "no phantom empty row");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(4, 2, 1, Arrays.asList(a(1, 2))); } }, "no phantom trailing row");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(0, 2, 0, Collections.<GitChangeRange>emptyList()); } }, "empty geometry invariant");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(2, 3, 3, Collections.<GitChangeRange>emptyList()); } }, "impossible content count");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(10, 3, 1, Collections.<GitChangeRange>emptyList()); } }, "too many synthetic rows");
        rejects(new Runnable() { public void run() { snapshot(3, (GitChangeRange) null); } }, "null range rejected");
        ArrayList<GitChangeRange> input = new ArrayList<GitChangeRange>(Arrays.asList(m(1, 3), a(0, 1), a(0, 1)));
        GitChangeSnapshot immutable = new GitChangeSnapshot(12, 3, 3, input);
        input.clear();
        check(immutable.ranges.equals(Arrays.asList(a(0, 1), m(1, 3))), "ordered, deduplicated defensive copy");
        try { immutable.ranges.clear(); check(false, "mutable snapshot"); }
        catch (UnsupportedOperationException expected) { check(true, "unmodifiable snapshot"); }
        check(a(1, 3).hashCode() == a(1, 3).hashCode() && !a(1, 3).equals(m(1, 3)), "value equality");
        check(a(1, 2).description().equals("Added line 2"), "one-based single line");
        check(m(1, 3).description().equals("Modified lines 2\u20133"), "one-based interval");
        check(d(3, AFTER_LAST, -1).description().equals("Deleted lines after line 3 (count unavailable)"), "unknown count");
    }
    private static void geometry() {
        for (int width : new int[]{48, 84, 180}) {
            check(GitChangeLayout.stripX(width) == width - 5, "strip position " + width);
            GitChangeLayout l = GitChangeLayout.project(snapshot(3, a(0, 1), m(2, 3)), width, 9);
            for (int y = 0; y < 9; y++) check(l.maskAt(y) == (y < 3 ? 1 : y >= 6 ? 2 : 0), "half-open geometry " + y);
            check(l.tooltip(0, 0).equals("Git: Added line 1"), "first line tooltip");
            check(l.tooltip(2, 8).equals("Git: Modified line 3"), "last line tooltip");
            check(l.tooltip(0, 4) == null && l.tooltip(3, 0) == null && l.tooltip(0, 9) == null, "unpainted hit");
        }
        check(GitChangeLayout.project(snapshot(1, a(0, 1)), 4, 3) == null, "narrow map");
        check(GitChangeLayout.project(snapshot(1, a(0, 1)), 84, 0) == null, "zero height");
        check(GitChangeLayout.project(snapshot(1), 84, 3) == null, "clean map");
        check(GitChangeLayout.project(null, 84, 3) == null, "unavailable map");
        GitChangeLayout compressed = layout(100, 1, a(0, 1), m(99, 100));
        check(compressed.maskAt(0) == 3, "compressed first and last both visible");
        for (int h : new int[]{1, 2, 3, 15}) {
            GitChangeLayout before = layout(5, h, d(0, BEFORE_FIRST, 1));
            GitChangeLayout after = layout(5, h, d(5, AFTER_LAST, 2));
            check(before.maskAt(0) == 4 && after.maskAt(h - 1) == 4, "deletion edges " + h);
            check(before.tooltip(0, 0).contains("1 deleted line before line 1"), "BOF tooltip");
            check(after.tooltip(0, h - 1).contains("2 deleted lines after line 5"), "EOF tooltip");
            GitChangeLayout empty = GitChangeLayout.project(new GitChangeSnapshot(0, 1, 0, Arrays.asList(d(0, EMPTY, 5))), 84, h);
            check(empty.maskAt(0) == 4 && empty.tooltip(0, 0).contains("at empty document"), "empty deletion");
        }
        GitChangeLayout trailing = GitChangeLayout.project(new GitChangeSnapshot(4, 3, 2, Arrays.asList(d(2, AFTER_LAST, 1))), 84, 9);
        check(trailing.maskAt(8) == 4 && trailing.tooltip(0, 8).contains("after line 2"), "EOF with synthetic trailing row");
        GitChangeLayout middle = layout(5, 15, d(2, BETWEEN, -1));
        for (int y = 0; y < 15; y++) {
            int distance = Math.abs(y - 6), expected = Math.max(0, 3 - distance);
            check(middle.paintedWidthAt(y) == expected, "triangle width " + y);
            for (int x = 0; x < 3; x++) check(middle.hit(x, y) == (x < expected), "triangle hit " + x + "," + y);
        }
        check(middle.tooltip(1, 5).contains("before line 3 (count unavailable)"), "triangle footprint tooltip");
        check(middle.tooltip(2, 5) == null, "unpainted triangle corner");
    }
    private static void collisions() {
        for (int mask = 1; mask <= 7; mask++) {
            List<GitChangeRange> ranges = new ArrayList<GitChangeRange>();
            if ((mask & 1) != 0) ranges.add(a(0, 1));
            if ((mask & 2) != 0) ranges.add(m(1, 2));
            if ((mask & 4) != 0) ranges.add(d(2, BETWEEN, 2));
            GitChangeLayout l = GitChangeLayout.project(new GitChangeSnapshot(12, 3, 3, ranges), 84, 1);
            check(l.maskAt(0) == mask, "mask " + mask);
            int columns = 0;
            for (GitChangeType type : GitChangeType.values()) {
                int expected = (mask & type.mask) == 0 ? 0 : Integer.bitCount(mask) == 2 && (mask & (type.mask - 1)) == 0 ? 2 : 3 / Integer.bitCount(mask);
                int width = GitChangeLayout.laneWidth(mask, type);
                check(width == expected, "deterministic lane " + mask + " " + type);
                columns += width;
            }
            check(columns == 3, "full strip " + mask);
            check(l.countAt(0) == ranges.size(), "collision count");
            for (int x = 0; x < 3; x++) check(l.tooltip(x, 0).equals(l.tooltip(0, 0)), "all lane tooltips identical");
        }
        GitChangeLayout same = layout(5, 15, a(0, 4), a(1, 3), a(1, 3));
        check(same.maskAt(4) == 1 && same.countAt(4) == 2, "overlap preserves distinct intervals, not duplicates");
        GitChangeLayout overlap = layout(5, 15, a(1, 3), d(2, BETWEEN, 1), d(3, BETWEEN, 2));
        check(overlap.maskAt(7) == 5 && overlap.countAt(7) == 3, "triangle overlap and addition");
        ArrayList<GitChangeRange> many = new ArrayList<GitChangeRange>();
        for (int i = 0; i < 20; i++) many.add(a(i, i + 1));
        many.add(m(20, 21)); many.add(d(21, AFTER_LAST, 1));
        GitChangeLayout l = GitChangeLayout.project(new GitChangeSnapshot(100, 21, 21, many), 84, 1);
        String tooltip = l.tooltip(2, 0);
        check(l.maskAt(0) == 7 && l.countAt(0) == 22, "dense row count");
        check(tooltip.contains("Added / Modified / Deleted") && tooltip.contains("Added line 6") && !tooltip.contains("Added line 7") && tooltip.endsWith("16 more changes"), "bounded ordered representatives and full type summary");
    }
    private static void caps() {
        final ArrayList<GitChangeRange> ranges = new ArrayList<GitChangeRange>();
        for (int i = 0; i < GitChangeSnapshot.MAX_RANGES; i++) ranges.add(m(i, i + 1));
        GitChangeSnapshot s = new GitChangeSnapshot(1000000, 100000, 100000, ranges);
        GitChangeLayout dense = GitChangeLayout.project(s, 180, 8192);
        check(dense != null && dense.height() == 8192 && dense.maskAt(0) == 2, "all caps accepted");
        check(GitChangeLayout.project(s, 180, 8193) == null, "height cap+1");
        check(GitChangeLayout.project(s, 84, 1).countAt(0) == 8192, "exact compressed cap count");
        check(GitChangeLayout.project(s, 84, 1).tooltip(0, 0).endsWith("8186 more changes"), "exact omitted at cap");
        ranges.add(m(8192, 8193));
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(1000000, 100000, 100000, ranges); } }, "range cap+1");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(1000001, 1, 1, Collections.<GitChangeRange>emptyList()); } }, "text cap+1");
        rejects(new Runnable() { public void run() { new GitChangeSnapshot(1000000, 100001, 100001, Collections.<GitChangeRange>emptyList()); } }, "line cap+1");
        check(GitChangeSnapshot.withinBudget(1000000, 100000) && !GitChangeSnapshot.withinBudget(-1, 1), "input budget");
    }
    private static void paint() {
        int baseline = 0xff112233;
        for (int width : new int[]{48, 84, 180}) for (boolean dark : new boolean[]{false, true}) {
            BufferedImage image = new BufferedImage(width + 27, 40, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            g.setColor(new Color(baseline, true)); g.fillRect(0, 0, image.getWidth(), image.getHeight());
            Rectangle original = new Rectangle(0, 0, image.getWidth(), image.getHeight()); g.setClip(original);
            GitChangeOverlay.paint(g, null, width, 28, dark);
            check(image.getRGB(width - 5, 28) == baseline, "unavailable baseline pixel");
            GitChangeOverlay.paint(g, GitChangeLayout.project(snapshot(3), width, 9), width, 28, dark);
            check(image.getRGB(width - 5, 28) == baseline, "clean baseline pixel");
            GitChangeLayout l = GitChangeLayout.project(snapshot(3, a(0, 1), m(0, 1), d(0, BEFORE_FIRST, 1)), width, 9);
            GitChangeOverlay.paint(g, l, width, 28, dark);
            check(g.getColor().getRGB() == baseline && g.getClipBounds().equals(original), "caller graphics unchanged");
            g.dispose();
            int x = width - 5;
            check(image.getRGB(x, 28) == (dark ? 0xff78c98b : 0xff237a39), "added color");
            check(image.getRGB(x + 1, 28) == (dark ? 0xff679de8 : 0xff285faf), "modified color");
            check(image.getRGB(x + 2, 28) == (dark ? 0xffea7379 : 0xffb72f40), "deleted color");
            for (int y = 0; y < image.getHeight(); y++) for (int col = 0; col < image.getWidth(); col++) {
                boolean marked = y >= 28 && y < 28 + l.height() && l.hit(col - x, y - 28);
                check((image.getRGB(col, y) != baseline) == marked, "paint/clip/hit agreement");
            }
            String hint = "Click or drag to scroll \u2014 line 1";
            check(GitChangeOverlay.tooltip(l, width, 28, x, 28, hint).endsWith(hint), "navigation hint retained");
            check(GitChangeOverlay.tooltip(l, width, 28, x - 1, 28, hint).equals(hint), "outside strip original hint");
        }
    }
    private static void preferences() {
        Options defaults = new Options(), other = defaults.copy();
        check(defaults.gitChanges && defaults.same(other), "default enabled and copied");
        other.gitChanges = false;
        check(!defaults.same(other) && defaults.sameExceptGitChanges(other), "Git-only change isolated");
        check(!other.copy().gitChanges && defaults.gitChanges, "independent preference copy");
        other.bookmarks = false; check(!defaults.sameExceptGitChanges(other), "bookmark changes not ignored");
        other = defaults.copy(); other.minimap = false;
        check(other.gitChanges && !defaults.sameExceptGitChanges(other), "hidden minimap preserves Git preference");
        other.enabled = false; check(other.gitChanges, "global disable preserves Git preference");
    }
    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        invariants(); geometry(); collisions(); caps(); paint(); preferences();
        System.out.println("Git change core and overlay tests passed (" + assertions + " assertions).");
    }
}
