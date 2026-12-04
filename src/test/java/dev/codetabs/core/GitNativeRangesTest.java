package dev.codetabs.core;

import dev.codetabs.ide.git.GitNativeRanges;
import dev.codetabs.ide.git.GitNativeProbe;
import dev.codetabs.ide.git.GitChangeContext;
import dev.codetabs.ide.git.GitChangeRequests;
import dev.codetabs.ide.git.GitChangeView;

public final class GitNativeRangesTest {
    private static int assertions;
    private static void check(boolean condition) { assertions++; if (!condition) throw new AssertionError("Assertion " + assertions); }
    private static GitChangeSnapshot translate(String a, String b, int[][] r) {
        return GitNativeRanges.translate(a, lines(a), b, lines(b), r);
    }
    private static int lines(String s) { int n=1; for(int i=0;i<s.length();i++)if(s.charAt(i)=='\n')n++;return n; }
    public static void main(String[] args) {
        int[][] fixture = {{2,3,2,3},{4,5,4,4},{6,6,5,6}};
        GitChangeSnapshot snap = translate(GitNativeProbe.CHANGED, GitNativeProbe.BASE, fixture);
        check(snap != null && snap.ranges.size() == 3);
        check(snap.ranges.get(0).type == GitChangeType.MODIFIED);
        check(snap.ranges.get(1).type == GitChangeType.ADDED);
        check(snap.ranges.get(2).type == GitChangeType.DELETED);
        check(translate(GitNativeProbe.CHANGED, GitNativeProbe.BASE, new int[0][]) == null);
        check(translate("a\n", "a\n", new int[0][]).ranges.isEmpty());
        check(translate("", "", new int[0][]).ranges.isEmpty());
        check(translate("a\n", "", new int[][]{{0,1,0,0}}).ranges.get(0).type == GitChangeType.ADDED);
        check(translate("", "a\n", new int[][]{{0,0,0,1}}).ranges.get(0).boundary == GitChangeRange.Boundary.EMPTY);
        check(translate("a\n", "b\na\n", new int[][]{{0,0,0,1}}).ranges.get(0).boundary == GitChangeRange.Boundary.BEFORE_FIRST);
        check(translate("a\n", "a\nb\n", new int[][]{{1,1,1,2}}).ranges.get(0).boundary == GitChangeRange.Boundary.AFTER_LAST);
        check(translate("a", "a\n", new int[][]{{0,1,0,1}}).ranges.get(0).type == GitChangeType.MODIFIED);
        check(translate("a", "a\n", new int[][]{{1,1,1,2}}) == null);
        check(translate("a \n", "a\n", new int[0][]) == null);
        check(translate("a \n", "a\n", new int[][]{{0,1,0,1}}) != null);
        check(translate("a\n", "a\n", new int[][]{{0,1,0,1}}) == null);
        check(translate("a\n", "b\n", new int[][]{{-1,1,0,1}}) == null);
        check(translate("a\n", "b\n", new int[][]{{0,2,0,1}}) == null);
        check(translate("a\n", "b\n", new int[][]{{0,1,0,1},{0,1,0,1}}) == null);
        check(translate("a\r\n", "a\n", new int[0][]) == null);
        check(translate("\ufffd\n", "a\n", new int[][]{{0,1,0,1}}) == null);
        check(GitNativeRanges.translate("a\n", 1, "b\n", 2, new int[][]{{0,1,0,1}}) == null);
        Object project = new Object(), doc = new Object(), file = new Object(), root = new Object();
        GitChangeContext context = new GitChangeContext(project,doc,file,root,"a",GitChangeContext.Base.HEAD,"a","head");
        GitChangeRequests requests = new GitChangeRequests();
        GitChangeRequests.Subscription owner = requests.subscribePending(project,doc,1,snap.textLength,snap.logicalLines,0);
        GitChangeRequests.Subscription split = requests.subscribePending(project,doc,1,snap.textLength,snap.logicalLines,0);
        GitChangeRequests.Request request = requests.claim(0);
        check(request.context == null && request.project == project && request.document == doc);
        check(requests.claim(0) == null);
        check(requests.finish(request,GitChangeRequests.Result.ready(context,1,GitChangeRequests.Source.NATIVE_HEAD_RANGES,snap),1));
        check(owner.snapshot(1) == snap && split.snapshot(context,1) == snap);
        GitChangeView view = new GitChangeView(); view.bind(split,null);
        check(view.layout(1,snap.textLength,snap.logicalLines,84,100) != null);
        requests.refreshPending(owner,2,snap.textLength,snap.logicalLines,2,true);
        check(owner.snapshot(1) == null && view.layout(1,snap.textLength,snap.logicalLines,84,100) == null);
        check(requests.claim(251) == null);
        request = requests.claim(252);
        GitChangeContext wrong = new GitChangeContext(project,new Object(),file,root,"a",GitChangeContext.Base.HEAD,"a","head");
        check(!requests.finish(request,GitChangeRequests.Result.ready(wrong,2,GitChangeRequests.Source.NATIVE_HEAD_RANGES,snap),253));
        check(owner.snapshot(2) == null);
        requests.refreshPending(owner,3,snap.textLength,snap.logicalLines,254,false);
        request = requests.claim(354); owner.close(); view.clear();
        check(!requests.finish(request,GitChangeRequests.Result.ready(context,3,GitChangeRequests.Source.NATIVE_HEAD_RANGES,snap),355));
        check(requests.trackerCount() == 0 && requests.runningCount() == 0);
        System.out.println("GitNativeRangesTest: " + assertions + " assertions passed");
    }
}
