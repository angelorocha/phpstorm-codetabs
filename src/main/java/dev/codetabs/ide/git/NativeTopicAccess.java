package dev.codetabs.ide.git;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Read public Java topics and Kotlin companion properties without opening private members. */
public final class NativeTopicAccess {
    private NativeTopicAccess() { }

    public static Object read(Class<?> owner, String name) throws NoSuchFieldException, NoSuchMethodException, IllegalAccessException {
        try {
            Field field = owner.getField(name);
            if (!Modifier.isStatic(field.getModifiers())) throw new IllegalArgumentException("Topic field is not static");
            return field.get(null);
        } catch (NoSuchFieldException missing) {
            String getter = "get" + name;
            try {
                Method method = owner.getMethod(getter);
                if (Modifier.isStatic(method.getModifiers())) return call(method, null);
            } catch (NoSuchMethodException absent) { /* Try the public Kotlin companion. */ }
            Field companion = owner.getField("Companion");
            if (!Modifier.isStatic(companion.getModifiers())) throw new IllegalArgumentException("Companion is not static");
            Object instance = companion.get(null);
            if (instance == null) throw new IllegalArgumentException("Companion is unavailable");
            return call(companion.getType().getMethod(getter), instance);
        }
    }

    private static Object call(Method method, Object target) throws IllegalAccessException {
        try { return method.invoke(target); }
        catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalArgumentException("Native topic getter failed", cause);
        }
    }
}
