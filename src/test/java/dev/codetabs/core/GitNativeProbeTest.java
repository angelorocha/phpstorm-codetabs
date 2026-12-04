package dev.codetabs.core;

import dev.codetabs.ide.git.GitChangeContext;
import dev.codetabs.ide.git.GitChangeRequests;
import dev.codetabs.ide.git.GitChangeView;
import dev.codetabs.ide.git.GitNativeProbe;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Fake native contracts and render binding checks; not a substitute for the IDE fixture run. */
public final class GitNativeProbeTest {
    private static int assertions;
    private static void check(boolean value, String message) {
        assertions++; if (!value) throw new AssertionError(message);
    }
    public static final class Doc {
        private final String text;
        public Doc(String text) { this.text = text; }
        public int getTextLength() { return text.length(); }
        public CharSequence getCharsSequence() { return text; }
    }
    public static final class Range {
        private final int s,e,bs,be;
        Range(int s,int e,int bs,int be) { this.s=s;this.e=e;this.bs=bs;this.be=be; }
        public int getLine1() { return s; }
        public int getLine2() { return e; }
        public int getVcsLine1() { return bs; }
        public int getVcsLine2() { return be; }
    }
    public static final class Tracker {
        final Doc doc,base; final List<Range> ranges; final boolean valid;
        Tracker(Doc doc,Doc base,List<Range> ranges,boolean valid) { this.doc=doc;this.base=base;this.ranges=ranges;this.valid=valid; }
        public Doc getDocument() { return doc; }
        public Doc getVcsDocument() { return base; }
        public boolean isValid() { return valid; }
        public boolean isOperational() { return valid; }
        public List<Range> getRanges() { return ranges; }
    }
    private static GitNativeProbe.Evidence probe(Tracker tracker,Doc doc,String text,boolean pending) {
        return GitNativeProbe.inspect(new StringBuilder(),tracker,Doc.class,doc,text,9,pending);
    }
    private static void checkStatus(GitNativeProbe.Evidence evidence,String status,boolean preview) {
        check(evidence.report.contains("Result: "+status+"\n"),"status "+status);
        check((evidence.preview!=null)==preview,"preview eligibility "+status);
        check(!evidence.report.contains("// old value")&&!evidence.report.contains("// new value"),"no source text in report");
    }
    private static void nativeContract() {
        Doc base=new Doc(GitNativeProbe.BASE), current=new Doc(GitNativeProbe.CHANGED);
        List<Range> ranges=Arrays.asList(new Range(2,3,2,3),new Range(4,5,4,4),new Range(6,6,5,6));
        Tracker tracker=new Tracker(current,base,ranges,true);
        GitNativeProbe.Evidence good=probe(tracker,current,GitNativeProbe.CHANGED,false);
        checkStatus(good,"FIXTURE_RANGES_MATCH",true);
        check(good.preview.ranges.size()==3,"all types");
        check(good.preview.ranges.get(0).type==GitChangeType.MODIFIED,"modified");
        check(good.preview.ranges.get(1).type==GitChangeType.ADDED,"added");
        check(good.preview.ranges.get(2).type==GitChangeType.DELETED,"deleted");
        checkStatus(probe(tracker,current,GitNativeProbe.CHANGED,true),"TRACKER_NOT_READY",false);
        checkStatus(probe(new Tracker(current,base,ranges,false),current,GitNativeProbe.CHANGED,false),"TRACKER_NOT_READY",false);
        checkStatus(probe(tracker,new Doc(GitNativeProbe.CHANGED),GitNativeProbe.CHANGED,false),"TRACKER_NOT_READY",false);
        checkStatus(probe(new Tracker(current,current,ranges,true),current,GitNativeProbe.CHANGED,false),"BASE_NOT_FIXTURE_HEAD",false);
        checkStatus(probe(new Tracker(current,base,null,true),current,GitNativeProbe.CHANGED,false),"RANGES_UNAVAILABLE",false);
        checkStatus(probe(new Tracker(current,base,Collections.<Range>emptyList(),true),current,GitNativeProbe.CHANGED,false),"FIXTURE_ORACLE_MISMATCH",false);
        checkStatus(probe(new Tracker(current,base,Arrays.asList(new Range(0,9,0,8)),true),current,GitNativeProbe.CHANGED,false),"INVALID_RANGE_COORDINATES",false);
        checkStatus(probe(new Tracker(base,base,Collections.<Range>emptyList(),true),base,GitNativeProbe.BASE,false),"FIXTURE_RANGES_MATCH",true);
        checkStatus(probe(tracker,current,"private project",false),"NOT_A_FIXTURE",false);
        check(!GitNativeProbe.isFixture("other.php",GitNativeProbe.BASE),"fixture name gate");
    }
    private static void presentation() {
        GitChangeRequests requests=new GitChangeRequests();
        GitChangeContext context=new GitChangeContext(new Object(),new Object(),new Object(),new Object(),"test.php",GitChangeContext.Base.HEAD,"test.php","head");
        GitChangeSnapshot snapshot=new GitChangeSnapshot(12,3,3,Arrays.asList(GitChangeRange.interval(GitChangeType.MODIFIED,1,2)));
        GitChangeRequests.Subscription first=requests.subscribe(context,1,12,3,0),second=requests.subscribe(context,1,12,3,0);
        GitChangeView view=new GitChangeView(),split=new GitChangeView();
        view.bind(first,context);split.bind(second,context);
        check(view.layout(1,12,3,84,30)==null,"pending has no pixels");
        GitChangeRequests.Request job=requests.claim(0);
        check(requests.finish(job,GitChangeRequests.Result.ready(context,1,GitChangeRequests.Source.NATIVE_HEAD_RANGES,snapshot),1),"published");
        GitChangeLayout initial=view.layout(1,12,3,84,30);
        check(initial!=null&&initial.maskAt(15)==GitChangeType.MODIFIED.mask,"ready projection");
        check(initial==view.layout(1,12,3,84,30),"same geometry cached");
        check(initial!=view.layout(1,12,3,84,60),"resize reprojects");
        check(split.layout(1,12,3,48,30)!=null,"split independent projection");
        check(view.layout(2,12,3,84,30)==null,"edit stale hidden");
        check(view.layout(1,13,3,84,30)==null,"length mismatch hidden");
        requests.invalidate(first);
        check(view.layout(1,12,3,84,30)==null&&split.layout(1,12,3,48,30)==null,"VCS invalidation shared");
        view.clear();view.clear();check(requests.trackerCount()==1,"split remains");
        split.clear();check(requests.trackerCount()==0,"final release");
        requests.close();
    }
    public static void main(String[] args) {
        nativeContract();presentation();
        System.out.println("GitNativeProbeTest: "+assertions+" assertions passed");
    }
}
