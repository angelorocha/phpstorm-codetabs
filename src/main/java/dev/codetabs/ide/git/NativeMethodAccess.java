package dev.codetabs.ide.git;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Resolves only explicit public API owners; never opens implementation internals. */
public final class NativeMethodAccess {
    private NativeMethodAccess() { }

    public static Method resolve(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
        Method method = owner.getMethod(name, parameters);
        if (!Modifier.isPublic(method.getDeclaringClass().getModifiers()))
            throw new NoSuchMethodException(owner.getName() + "." + name + " has no public declaring type");
        return method;
    }

    /** Some platform builds declare changelist readiness only on the extended API. */
    public static Method readiness(Class<?> base, Object receiver, String extensionName) throws NoSuchMethodException, ClassNotFoundException {
        Method method;
        try { method = resolve(base, "isInUpdate"); }
        catch (NoSuchMethodException missing) {
            Class<?> extension = Class.forName(extensionName, false, receiver.getClass().getClassLoader());
            if (!base.isAssignableFrom(extension) || !extension.isInstance(receiver))
                throw new NoSuchMethodException(extensionName + ".isInUpdate: incompatible receiver");
            method = resolve(extension, "isInUpdate");
        }
        if (!method.getDeclaringClass().isInstance(receiver) || method.getReturnType() != Boolean.TYPE
                || Modifier.isStatic(method.getModifiers()))
            throw new NoSuchMethodException(method.getDeclaringClass().getName() + ".isInUpdate: incompatible signature");
        return method;
    }
}
