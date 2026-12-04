package dev.codetabs.ide.git;

import dev.codetabs.core.GitChangeRange;
import dev.codetabs.core.GitChangeSnapshot;
import dev.codetabs.core.GitChangeType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/** Explicit developer probe for a fixed disposable fixture, never a production VCS provider. */
public final class GitNativeProbe {
    public static final String FILE_NAME = "codetabs-git-fixture.php";
    public static final String BASE = "<?php\n// alpha\n// old value\n// bravo\n// charlie\n// remove me\n// delta\n// echo\n";
    public static final String CHANGED = "<?php\n// alpha\n// new value\n// bravo\n// inserted\n// charlie\n// delta\n// echo\n";
    private static final String MANAGER = "com.intellij.openapi.vcs.impl.LineStatusTrackerManager";
    private static final int MAX_FIXTURE_RANGES = 32;

    private GitNativeProbe() { }

    public static boolean isFixture(String name, CharSequence text) {
        return FILE_NAME.equals(name) && (BASE.contentEquals(text) || CHANGED.contentEquals(text));
    }

    public static final class Evidence {
        public final String report;
        /** A static fixture preview only; never publish into the live VCS state machine. */
        public final GitChangeSnapshot preview;
        Evidence(String report, GitChangeSnapshot preview) { this.report = report; this.preview = preview; }
    }

    public static Evidence capture(Class<?> projectType, Object project, Class<?> documentType,
                                   Object document, String text, int lines, String build) {
        StringBuilder out = new StringBuilder("CodeTabs native fixture probe\nBuild: ").append(build).append('\n');
        if (!isFixture(FILE_NAME, text) || lines != 9) return finish(out, "NOT_A_FIXTURE", null);
        out.append("Current fixture: ").append(BASE.equals(text) ? "HEAD" : "CHANGED").append('\n');
        ClassLoader loader = GitNativeProbe.class.getClassLoader();
        inventory(out, loader, MANAGER, "getInstance", "getLineStatusTracker", "hasPendingUpdate", "invokeAfterUpdate", "addTrackerListener");
        inventory(out, loader, MANAGER + "$Listener", "onTrackerAdded", "onTrackerRemoved", "onTrackerBecomeValid");
        inventory(out, loader, "com.intellij.openapi.vcs.ex.LineStatusTrackerI", "getDocument", "getVcsDocument", "getRanges", "isValid", "isOperational");
        inventory(out, loader, "com.intellij.openapi.vcs.ex.PartialLocalLineStatusTracker", "addListener");
        inventory(out, loader, "com.intellij.openapi.vcs.ex.LineStatusTrackerListener", "onRangesChanged", "onBecomingValid");
        inventory(out, loader, "git4idea.repo.GitRepository", "getCurrentRevision", "getRoot");
        inventory(out, loader, "git4idea.repo.GitRepositoryChangeListener", "repositoryChanged");
        inventory(out, loader, "com.intellij.openapi.vcs.ProjectLevelVcsManager", "getVcsFor", "getVcsRootFor");
        inventory(out, loader, "com.intellij.openapi.vcs.changes.ChangeListListener", "changeListUpdateDone", "changesAdded", "changesRemoved");
        inventory(out, loader, "com.intellij.openapi.vcs.FileStatusListener", "fileStatusesChanged", "fileStatusChanged");
        try {
            Class<?> type = Class.forName(MANAGER, false, loader);
            Method instance = type.getMethod("getInstance", projectType);
            // Never instantiate a VCS service as part of a diagnostic.
            Method existing = projectType.getMethod("getServiceIfCreated", Class.class);
            Object manager = call(existing, project, instance.getReturnType());
            if (manager == null) return finish(out, "MANAGER_UNAVAILABLE", null);
            Method lookup = type.getMethod("getLineStatusTracker", documentType);
            Object tracker = call(lookup, manager, document);
            if (tracker == null) return finish(out, "TRACKER_MISSING", null);
            boolean pending = Boolean.TRUE.equals(optional(manager, "hasPendingUpdate", new Class<?>[]{documentType}, new Object[]{document}));
            return inspect(out, tracker, documentType, document, text, lines, pending);
        } catch (ClassNotFoundException ex) { return finish(out, "MANAGER_CLASS_MISSING", null); }
        catch (NoSuchMethodException ex) { return finish(out, "MANAGER_METHOD_MISSING", null); }
        catch (IllegalAccessException ex) { return finish(out, "MANAGER_ACCESS_DENIED", null); }
        catch (SecurityException ex) { return finish(out, "SECURITY_RESTRICTION", null); }
        catch (LinkageError ex) { return finish(out, "LINKAGE_FAILURE: " + ex.getClass().getSimpleName(), null); }
    }

    /** Separately testable translation of native range coordinates against an independent fixture oracle. */
    public static Evidence inspect(StringBuilder out, Object tracker, Class<?> documentType, Object document,
                                   String text, int lines, boolean pending) {
        if (!isFixture(FILE_NAME, text) || lines != 9) return finish(out, "NOT_A_FIXTURE", null);
        out.append("Tracker: ").append(tracker.getClass().getName()).append('\n');
        try {
            signatures(out, tracker.getClass(), "getDocument", "getVcsDocument", "getBaseDocument", "getRanges", "isValid", "isOperational", "addListener", "getStagedRanges", "getUnstagedRanges");
            Object owner = optional(tracker, "getDocument", new Class<?>[0], new Object[0]);
            Object valid = optional(tracker, "isValid", new Class<?>[0], new Object[0]);
            Object operational = optional(tracker, "isOperational", new Class<?>[0], new Object[0]);
            out.append("Same document: ").append(owner == document).append("\nValid: ").append(valid)
               .append("\nOperational: ").append(operational).append("\nManager pending: ").append(pending).append('\n');
            if (owner != document || !Boolean.TRUE.equals(valid) || Boolean.FALSE.equals(operational) || pending)
                return finish(out, "TRACKER_NOT_READY", null);
            Object base = optional(tracker, "getVcsDocument", new Class<?>[0], new Object[0]);
            if (!documentType.isInstance(base)) return finish(out, "BASE_DOCUMENT_UNAVAILABLE", null);
            Method getLength = documentType.getMethod("getTextLength");
            if (!Integer.valueOf(BASE.length()).equals(call(getLength, base))) return finish(out, "BASE_NOT_FIXTURE_HEAD", null);
            Object chars = call(documentType.getMethod("getCharsSequence"), base);
            if (!(chars instanceof CharSequence) || !BASE.contentEquals((CharSequence) chars))
                return finish(out, "BASE_NOT_FIXTURE_HEAD", null);
            out.append("Cached base matches expected fixture HEAD: true\n");
            Object value = optional(tracker, "getRanges", new Class<?>[0], new Object[0]);
            if (!(value instanceof List)) return finish(out, "RANGES_UNAVAILABLE", null);
            List<?> nativeRanges = (List<?>) value;
            out.append("Native range count: ").append(nativeRanges.size()).append('\n');
            if (nativeRanges.size() > MAX_FIXTURE_RANGES) return finish(out, "RANGE_BUDGET_EXCEEDED", null);
            List<GitChangeRange> ranges = new ArrayList<GitChangeRange>();
            int lastCurrent = 0, lastBase = 0;
            int[][] oracle = {{2,3,2,3},{4,5,4,4},{6,6,5,6}};
            boolean exact = nativeRanges.size() == (BASE.equals(text) ? 0 : oracle.length);
            int index = 0;
            for (Object range : nativeRanges) {
                if (range == null) return finish(out, "INVALID_RANGE", null);
                if (index == 0) signatures(out, range.getClass(), "getLine1", "getLine2", "getVcsLine1", "getVcsLine2", "getType");
                int s = number(range, "getLine1"), e = number(range, "getLine2");
                int bs = number(range, "getVcsLine1"), be = number(range, "getVcsLine2");
                out.append("Range: current [").append(s).append(',').append(e).append(") base [").append(bs).append(',').append(be).append(")\n");
                if (s < lastCurrent || e < s || e > 8 || bs < lastBase || be < bs || be > 8 || (s == e && bs == be))
                    return finish(out, "INVALID_RANGE_COORDINATES", null);
                if (index >= oracle.length || !Arrays.equals(oracle[index], new int[]{s,e,bs,be})) exact = false;
                index++;
                lastCurrent = e; lastBase = be;
                if (s == e) ranges.add(GitChangeRange.deletion(s, s == 0 ? GitChangeRange.Boundary.BEFORE_FIRST : s == 8 ? GitChangeRange.Boundary.AFTER_LAST : GitChangeRange.Boundary.BETWEEN, be - bs));
                else ranges.add(GitChangeRange.interval(bs == be ? GitChangeType.ADDED : GitChangeType.MODIFIED, s, e));
            }
            List<GitChangeRange> expected = BASE.equals(text) ? Collections.<GitChangeRange>emptyList() : Arrays.asList(
                GitChangeRange.interval(GitChangeType.MODIFIED, 2, 3),
                GitChangeRange.interval(GitChangeType.ADDED, 4, 5),
                GitChangeRange.deletion(6, GitChangeRange.Boundary.BETWEEN, 1));
            if (!exact || !expected.equals(ranges)) return finish(out, "FIXTURE_ORACLE_MISMATCH", null);
            if (!Boolean.TRUE.equals(optional(tracker, "isValid", new Class<?>[0], new Object[0])))
                return finish(out, "TRACKER_INVALIDATED", null);
            return finish(out, "FIXTURE_RANGES_MATCH", new GitChangeSnapshot(text.length(), lines, 8, ranges));
        } catch (NoSuchMethodException ex) { return finish(out, "RANGE_METHOD_MISSING", null); }
        catch (IllegalAccessException ex) { return finish(out, "TRACKER_ACCESS_DENIED", null); }
        catch (IllegalArgumentException ex) { return finish(out, "INVALID_TRACKER_DATA", null); }
        catch (SecurityException ex) { return finish(out, "SECURITY_RESTRICTION", null); }
        catch (LinkageError ex) { return finish(out, "LINKAGE_FAILURE: " + ex.getClass().getSimpleName(), null); }
    }

    private static int number(Object object, String name) throws NoSuchMethodException, IllegalAccessException {
        Object value = call(object.getClass().getMethod(name), object);
        if (!(value instanceof Integer)) throw new IllegalArgumentException("Unexpected coordinate type");
        return ((Integer) value).intValue();
    }
    private static Object optional(Object object, String name, Class<?>[] types, Object[] args) throws IllegalAccessException {
        try { return call(object.getClass().getMethod(name, types), object, args); }
        catch (NoSuchMethodException ex) { return null; }
    }
    private static Object call(Method method, Object target, Object... args) throws IllegalAccessException {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalArgumentException("Native invocation failed");
        }
    }
    private static void inventory(StringBuilder out, ClassLoader loader, String name, String... names) {
        try { signatures(out, Class.forName(name, false, loader), names); }
        catch (ClassNotFoundException ex) { out.append(name).append(": not visible\n"); }
        catch (LinkageError ex) { out.append(name).append(": linkage failure\n"); }
        catch (SecurityException ex) { out.append(name).append(": access denied\n"); }
    }
    private static void signatures(StringBuilder out, Class<?> type, String... names) {
        out.append(type.getName()).append(":\n");
        ClassLoader loader = type.getClassLoader();
        out.append("  Loader: ").append(loader == null ? "bootstrap" : loader.getClass().getName()).append('\n');
        try {
            java.security.CodeSource source = type.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) {
                String path = source.getLocation().getPath();
                String name = path.substring(path.lastIndexOf('/') + 1);
                if (name.matches("[A-Za-z0-9_.-]+\\.jar")) out.append("  Archive: ").append(name).append('\n');
            }
        } catch (SecurityException ignored) { out.append("  Archive: access denied\n"); }
        TreeSet<String> matches = new TreeSet<String>();
        for (Method method : type.getMethods()) for (String name : names) if (name.equals(method.getName())) {
            StringBuilder line = new StringBuilder("  ");
            if (Modifier.isStatic(method.getModifiers())) line.append("static ");
            line.append(method.getReturnType().getName()).append(' ').append(name).append('(');
            Class<?>[] types = method.getParameterTypes();
            for (int i = 0; i < types.length; i++) { if (i > 0) line.append(", "); line.append(types[i].getName()); }
            matches.add(line.append(')').toString());
        }
        for (String line : matches) out.append(line).append('\n');
    }
    private static Evidence finish(StringBuilder out, String status, GitChangeSnapshot snapshot) {
        out.append("Result: ").append(status).append("\nScope: one disposable fixture; no runtime certification.\n");
        return new Evidence(out.toString(), snapshot);
    }
}
