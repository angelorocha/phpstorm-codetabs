package dev.codetabs.core;

import dev.codetabs.ide.git.GitChangeContext;
import dev.codetabs.ide.git.GitChangeRequests;
import dev.codetabs.ide.git.GitChangeRequests.Request;
import dev.codetabs.ide.git.GitChangeRequests.Result;
import dev.codetabs.ide.git.GitChangeRequests.Subscription;
import java.util.Arrays;
import java.util.Collections;

import static dev.codetabs.ide.git.GitChangeRequests.Outcome.*;
import static dev.codetabs.ide.git.GitChangeRequests.Source.*;

/** Fake-clock tests of the acquisition gate. They do not certify native event coverage. */
public final class GitChangeRequestsTest {
    private static int assertions;
    private static final GitChangeSnapshot CLEAN = new GitChangeSnapshot(12, 3, 3, Collections.<GitChangeRange>emptyList());
    private static final GitChangeSnapshot CHANGED = new GitChangeSnapshot(12, 3, 3,
            Arrays.asList(GitChangeRange.interval(GitChangeType.MODIFIED, 1, 2)));
    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
    private static GitChangeContext context(Object project, Object document, Object file, Object root, String head) {
        return new GitChangeContext(project, document, file, root, "sample.txt", GitChangeContext.Base.HEAD, "sample.txt", head);
    }
    private static GitChangeContext context(Object project) {
        return context(project, new Object(), new Object(), new Object(), "head");
    }
    private static Result ready(Request request, GitChangeSnapshot snapshot) {
        return Result.ready(request.context, request.stamp, NATIVE_HEAD_RANGES, snapshot);
    }
    private static Subscription subscribe(GitChangeRequests service, GitChangeContext context, long now) {
        return service.subscribe(context, 1, 12, 3, now);
    }
    private static void state(Subscription s, GitChangeRequests.State expected, String message) {
        check(s.state() == expected, message);
    }
    private static void sharedAndStale() {
        GitChangeRequests service = new GitChangeRequests();
        GitChangeContext c = context(new Object());
        Subscription first = subscribe(service, c, 0), second = subscribe(service, c, 0);
        check(service.trackerCount() == 1, "split views share tracker");
        Request r = service.claim(0);
        check(r != null && service.claim(0) == null && service.runningCount() == 1, "one in-flight per document");
        check(service.finish(r, ready(r, CHANGED), 1), "verified current result accepted");
        check(first.snapshot(c, 1) == CHANGED && second.snapshot(c, 1) == CHANGED, "split views share immutable snapshot");
        check(first.snapshot(c, 2) == null, "stamp mismatch hidden before event");
        service.invalidate(first);
        check(first.snapshot(c, 1) == null && second.snapshot(c, 1) == null, "shared immediate invalidation");
        service.refresh(first, c, 2, 12, 3, 5, true);
        check(service.nextWakeup() == 255 && service.claim(254) == null, "edit debounce");
        service.refresh(second, c, 3, 12, 3, 100, true);
        check(service.nextWakeup() == 350 && service.claim(349) == null, "latest edit replaces demand");
        Request old = service.claim(350);
        service.refresh(first, c, 4, 12, 3, 351, true);
        check(old.isCanceled(351) && service.claim(601) == null, "canceled running job retains slot");
        check(!service.finish(old, ready(old, CHANGED), 602), "late edited result rejected");
        Request latest = service.claim(602);
        check(latest != null && latest.stamp == 4, "only latest demand runs");
        check(service.finish(latest, ready(latest, CLEAN), 603), "verified clean accepted");
        check(first.snapshot(c, 4) == CLEAN, "clean distinct from unavailable");
        first.close(); first.close();
        check(first.snapshot(c, 4) == null && second.snapshot(c, 4) == CLEAN, "idempotent split release");
        service.refresh(second, c, 4, 12, 3, 604, false);
        Request closing = service.claim(704);
        second.close();
        check(closing.isCanceled(704) && service.runningCount() == 1, "final release cancels without freeing active slot");
        Subscription reopened = subscribe(service, c, 705);
        check(reopened.snapshot(c, 1) == null && service.claim(705) == null, "reopen cannot revive result or compete");
        check(!service.finish(closing, ready(closing, CLEAN), 706), "previous lifetime rejected");
        Request fresh = service.claim(706);
        check(fresh != null && service.finish(fresh, ready(fresh, CHANGED), 707), "fresh lifetime accepted");
        reopened.close();
        check(service.trackerCount() == 0 && service.runningCount() == 0 && service.nextWakeup() == Long.MAX_VALUE, "final release prunes resources");
    }
    private static void contextAndOutcomes() {
        GitChangeRequests service = new GitChangeRequests();
        GitChangeContext c = context(new Object());
        GitChangeContext anotherProject = context(new Object(), c.document, c.file, c.root, c.head);
        Subscription one = subscribe(service, c, 0), two = subscribe(service, anotherProject, 0);
        check(service.trackerCount() == 2, "same document in different project isolated");
        Request a = service.claim(0), b = service.claim(0);
        check(a.context.project != b.context.project, "project-specific claims");
        check(service.finish(a, ready(a, CHANGED), 1) && service.finish(b, ready(b, CLEAN), 1), "independent results");
        GitChangeContext newHead = context(c.project, c.document, c.file, c.root, "new-head");
        service.refresh(one, newHead, 1, 12, 3, 2, false);
        check(one.snapshot(c, 1) == null && two.snapshot(anotherProject, 1) != null, "HEAD invalidation confined to project");
        Request commit = service.claim(102);
        check(!service.finish(commit, Result.ready(c, 1, NATIVE_HEAD_RANGES, CHANGED), 103), "wrong HEAD provenance rejected");
        state(one, GitChangeRequests.State.FAILED, "wrong HEAD is failed not clean");
        GitChangeContext newRoot = context(c.project, c.document, c.file, new Object(), "new-head");
        service.refresh(one, newRoot, 1, 12, 3, 104, false);
        Request moved = service.claim(204);
        check(!service.finish(moved, Result.ready(newHead, 1, NATIVE_HEAD_RANGES, CHANGED), 205), "different root rejected");
        service.refresh(one, newRoot, 1, 12, 3, 206, false);
        Request next = service.claim(306);
        check(!service.finish(next, Result.ready(newRoot, 2, NATIVE_HEAD_RANGES, CHANGED), 307), "wrong observed stamp rejected");
        service.refresh(one, newRoot, 1, 12, 3, 308, false);
        Request noApi = service.claim(408);
        check(!service.finish(noApi, Result.status(UNSUPPORTED), 409), "missing API not READY");
        state(one, GitChangeRequests.State.UNSUPPORTED, "unsupported state");
        check(one.snapshot(newRoot, 1) == null && service.nextWakeup() == Long.MAX_VALUE, "no polling unsupported");
        service.refresh(one, newRoot, 1, 1000001, 3, 410, true);
        check(service.claim(1000) == null, "oversized input never acquired");
        service.closeProject(c.project);
        state(one, GitChangeRequests.State.DISABLED, "project closed");
        check(two.snapshot(anotherProject, 1) != null, "other project still ready");
        service.close(); service.close(); two.close(); one.close();
        check(service.trackerCount() == 0 && service.runningCount() == 0 && subscribe(service, c, 1001) == null, "service disposal terminal");
    }
    private static void readinessAndDeadline() {
        GitChangeRequests service = new GitChangeRequests();
        GitChangeContext c = context(new Object());
        Subscription s = subscribe(service, c, 0);
        Request first = service.claim(0);
        check(!service.finish(first, Result.status(PENDING), 10) && service.nextWakeup() == 260, "first retry 250ms");
        state(s, GitChangeRequests.State.LOADING, "pending not clean");
        Request second = service.claim(260);
        check(!service.finish(second, Result.status(PENDING), 270) && service.nextWakeup() == 1020, "second retry 750ms");
        Request third = service.claim(1020);
        check(!service.finish(third, Result.status(PENDING), 1030), "third pending fails");
        state(s, GitChangeRequests.State.FAILED, "bounded pending exhaustion");
        check(service.nextWakeup() == Long.MAX_VALUE && service.claim(100000) == null, "no perpetual readiness retry");
        service.refresh(s, c, 2, 12, 3, 2000, false);
        Request slow = service.claim(2100);
        check(slow.deadline == 4100 && !slow.isCanceled(4099) && slow.isCanceled(4100), "cooperative deadline");
        service.expire(4100);
        state(s, GitChangeRequests.State.FAILED, "expired request hidden");
        check(service.runningCount() == 1 && service.nextWakeup() == Long.MAX_VALUE, "expired job still owns slot");
        service.refresh(s, c, 3, 12, 3, 4101, false);
        check(service.claim(4201) == null, "no competing request after deadline");
        check(!service.finish(slow, ready(slow, CHANGED), 4202), "expired late result rejected");
        Request current = service.claim(4202);
        check(service.finish(current, ready(current, CLEAN), 4203), "recovery after meaningful event");
        check(!service.finish(current, ready(current, CHANGED), 4204), "duplicate finish ignored");
        service.close();
        check(service.runningCount() == 0 && service.trackerCount() == 0, "deadline cleanup");
    }
    private static void boundsAndFairness() {
        GitChangeRequests service = new GitChangeRequests();
        Object[] projects = {new Object(), new Object(), new Object(), new Object()};
        Subscription[][] subs = new Subscription[4][64];
        for (int p = 0; p < 4; p++) {
            for (int i = 0; i < 64; i++) {
                subs[p][i] = subscribe(service, context(projects[p]), 0);
                check(subs[p][i] != null, "admission at cap");
            }
            check(subscribe(service, context(projects[p]), 0) == null, "project cap+1 rejected");
        }
        check(service.trackerCount() == 256 && subscribe(service, context(new Object()), 0) == null, "global cap+1 rejected");
        Request[] running = new Request[4];
        for (int i = 0; i < running.length; i++) {
            running[i] = service.claim(0);
            check(running[i] != null && running[i].context.project == projects[i], "round-robin fair claim");
        }
        check(service.claim(0) == null && service.runningCount() == 4, "global in-flight cap");
        service.closeProject(projects[0]);
        check(service.runningCount() == 4 && running[0].isCanceled(0), "project close retains canceled slot");
        check(service.claim(0) == null, "cannot bypass cap with canceled work");
        check(!service.finish(running[0], ready(running[0], CHANGED), 1), "closed project completion rejected");
        check(service.trackerCount() == 192, "closed project trackers released");
        Request replacement = service.claim(1);
        check(replacement != null && replacement.context.project == projects[1], "next fair project");
        service.close();
        check(service.runningCount() == 4 && service.claim(1) == null, "application close retains in-flight slots only");
        for (int i = 1; i < running.length; i++) service.finish(running[i], Result.status(CANCELED), 2);
        service.finish(replacement, Result.status(CANCELED), 2);
        check(service.runningCount() == 0 && service.trackerCount() == 0, "all in-flight resources released");
        service = new GitChangeRequests();
        Object oneProject = new Object();
        for (int i = 0; i < 3; i++) subscribe(service, context(oneProject), 0);
        Request a = service.claim(0), b = service.claim(0);
        check(a != null && b != null && service.claim(0) == null, "project in-flight cap");
        service.close(); service.finish(a, Result.status(CANCELED), 1); service.finish(b, Result.status(CANCELED), 1);
        check(service.trackerCount() == 0, "project cap cleanup");
    }
    private static void newFileProof() {
        GitChangeContext c = new GitChangeContext(new Object(), new Object(), new Object(), new Object(), "new.txt",
                GitChangeContext.Base.NEW_FILE, null, null);
        GitChangeRequests service = new GitChangeRequests();
        Subscription s = subscribe(service, c, 0);
        Request r = service.claim(0);
        GitChangeSnapshot added = new GitChangeSnapshot(12, 3, 3, Arrays.asList(GitChangeRange.interval(GitChangeType.ADDED, 0, 3)));
        try { Result.ready(c, 1, NATIVE_HEAD_RANGES, added); check(false, "wrong base kind"); }
        catch (IllegalArgumentException expected) { check(true, "new file requires explicit provenance"); }
        try { Result.ready(c, 1, VERIFIED_NEW_FILE, CHANGED); check(false, "modified empty base"); }
        catch (IllegalArgumentException expected) { check(true, "new file cannot have modified range"); }
        try { Result.ready(c, 1, VERIFIED_NEW_FILE, CLEAN); check(false, "nonempty new file cannot be clean"); }
        catch (IllegalArgumentException expected) { check(true, "all content must be represented"); }
        check(service.finish(r, Result.ready(c, 1, VERIFIED_NEW_FILE, added), 1) && s.snapshot(c, 1) == added, "verified empty-base data contract");
        service.refresh(s, c, 2, 0, 1, 2, true);
        Request empty = service.claim(252);
        GitChangeSnapshot noContent = new GitChangeSnapshot(0, 1, 0, Collections.<GitChangeRange>emptyList());
        check(service.finish(empty, Result.ready(c, 2, VERIFIED_NEW_FILE, noContent), 253), "empty new file has no phantom lines");
        service.close();
    }
    public static void main(String[] args) {
        sharedAndStale(); contextAndOutcomes(); readinessAndDeadline(); boundsAndFairness(); newFileProof();
        System.out.println("Git change request tests passed (" + assertions + " assertions).");
    }
}
