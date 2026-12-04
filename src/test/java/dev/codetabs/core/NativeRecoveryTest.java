package dev.codetabs.core;

import dev.codetabs.ide.git.GitBaseContent;
import dev.codetabs.ide.git.NativeMethodAccess;
import java.lang.reflect.Method;

/** Independent regression tests for reflection dispatch and cached-base equality. */
public final class NativeRecoveryTest {
    private static int assertions;
    public static class Base { }
    public static class Extended extends Base { public boolean isInUpdate() { return false; } }
    private static final class Receiver extends Extended { }
    public static class Direct { public boolean isInUpdate() { return true; } }
    public static class Wrong { public String isInUpdate() { return "false"; } }
    public static class Static { public static boolean isInUpdate() { return false; } }
    public interface Range { int getLine1(); }
    private static final class PrivateRange implements Range { public int getLine1() { return 7; } }
    public static void main(String[] args) throws Exception {
        Receiver receiver = new Receiver();
        Method method = NativeMethodAccess.readiness(Base.class, receiver, Extended.class.getName());
        check(method.getDeclaringClass() == Extended.class);
        check(Boolean.FALSE.equals(method.invoke(receiver)));
        check(Boolean.TRUE.equals(NativeMethodAccess.readiness(Direct.class, new Direct(), "missing").invoke(new Direct())));
        missing(Base.class, new Base(), Extended.class.getName());
        missing(Wrong.class, new Wrong(), "missing");
        missing(Static.class, new Static(), "missing");
        check(Integer.valueOf(7).equals(NativeMethodAccess.resolve(Range.class, "getLine1").invoke(new PrivateRange())));
        try { NativeMethodAccess.resolve(PrivateRange.class, "getLine1"); throw new AssertionError("Private declaring class accepted"); }
        catch (NoSuchMethodException expected) { assertions++; }
        check(GitBaseContent.matches("", ""));
        check(GitBaseContent.matches("a\r\nb\rc\n", "a\nb\nc\n"));
        check(GitBaseContent.matches("é\n", "é\n"));
        check(!GitBaseContent.matches("a\n", "a"));
        check(!GitBaseContent.matches("a ", "a"));
        check(!GitBaseContent.matches("head", "index"));
        check(!GitBaseContent.matches("a", "ab"));
        check(!GitBaseContent.matches(null, ""));
        check(!GitBaseContent.matches("", null));
        check(!GitBaseContent.matches("\u0000", "\u0000"));
        check(!GitBaseContent.matches("\ufffd", "\ufffd"));
        StringBuilder large = new StringBuilder();
        for (int i = 0; i <= GitChangeSnapshot.MAX_TEXT_LENGTH; i++) large.append('a');
        check(!GitBaseContent.matches(large, large));
        System.out.println("NativeRecoveryTest: " + assertions + " assertions passed");
    }
    private static void missing(Class<?> base, Object target, String extension) throws Exception {
        try { NativeMethodAccess.readiness(base, target, extension); throw new AssertionError("Invalid readiness accepted"); }
        catch (NoSuchMethodException expected) { assertions++; }
    }
    private static void check(boolean value) { if (!value) throw new AssertionError("Assertion " + (assertions + 1)); assertions++; }
}
