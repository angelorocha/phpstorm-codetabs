package dev.codetabs.core;

import dev.codetabs.ide.git.NativeTopicAccess;

public final class NativeTopicAccessTest {
    private static final Object VALUE = new Object();
    private static int assertions;
    public static final class JavaTopic { public static final Object TOPIC = VALUE; }
    public static final class StaticGetter { public static Object getTOPIC() { return VALUE; } }
    public static final class KotlinTopic {
        private static final Object TOPIC = VALUE;
        public static final KotlinCompanion Companion = new KotlinCompanion();
        public static final class KotlinCompanion { public Object getTOPIC() { return TOPIC; } }
    }
    public static final class MissingTopic { private static final Object TOPIC = VALUE; }
    public static final class BadField { public final Object TOPIC = VALUE; }
    public static final class ThrowingGetter { public static Object getTOPIC() { throw new IllegalStateException("test"); } }
    private static void check(boolean value) { assertions++; if (!value) throw new AssertionError("Assertion " + assertions); }
    public static void main(String[] args) throws Exception {
        check(NativeTopicAccess.read(JavaTopic.class, "TOPIC") == VALUE);
        check(NativeTopicAccess.read(StaticGetter.class, "TOPIC") == VALUE);
        check(NativeTopicAccess.read(KotlinTopic.class, "TOPIC") == VALUE);
        try { NativeTopicAccess.read(MissingTopic.class, "TOPIC"); throw new AssertionError("Private topic exposed"); }
        catch (NoSuchFieldException expected) { check(true); }
        try { NativeTopicAccess.read(BadField.class, "TOPIC"); throw new AssertionError("Instance field accepted"); }
        catch (IllegalArgumentException expected) { check(true); }
        try { NativeTopicAccess.read(ThrowingGetter.class, "TOPIC"); throw new AssertionError("Failure swallowed"); }
        catch (IllegalStateException expected) { check(true); }
        System.out.println("NativeTopicAccessTest: " + assertions + " assertions passed");
    }
}
