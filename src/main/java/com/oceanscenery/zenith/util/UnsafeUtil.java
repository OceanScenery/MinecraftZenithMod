package com.oceanscenery.zenith.util;

import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.Objects;

@SuppressWarnings("removal")
public class UnsafeUtil {
    public static Unsafe getUnsafe() {
        return JavaUtil.UNSAFE.get().get();
    }

    public static long objectFieldOffset(Field field) {
        Objects.requireNonNull(field);
        Unsafe unsafe = getUnsafe();
        if (unsafe != null && !field.getDeclaringClass().isHidden()) {
            return unsafe.objectFieldOffset(field);
        }
        return -1L;
    }

    /*
    private static final Map<String, MethodHandle> UNSAFE_METHODS = new ConcurrentHashMap<>();
    private static volatile Object tool = null;

    private static Object getInnerUnsafe() {
        Object current = tool;
        if (current != null) {
            return current;
        }
        try {
            Class<?> internalUnsafe = Class.forName("jdk.internal.misc.Unsafe");
            MethodHandles.Lookup impl = JavaUtil.IMPL.get().get();
            if (impl != null) {
                current = impl.findStatic(
                    internalUnsafe, "getUnsafe", MethodType.methodType(internalUnsafe)
                ).invoke();
            }
            if (current == null) {
                Unsafe unsafe = getUnsafe();
                if (unsafe != null) {
                    Field theUnsafeField = internalUnsafe.getDeclaredField("theUnsafe");
                    long offset = unsafe.staticFieldOffset(theUnsafeField);
                    Object base = unsafe.staticFieldBase(theUnsafeField);
                    current = unsafe.getObject(base, offset);
                }
            }
            tool = current;
            return current;
        } catch (Throwable t) {
            TheZenithMod.LOGGER.error("Failed to get jdk.internal.misc.Unsafe.", t);
            return null;
        }
    }

    private static IllegalStateException reportFailure(String message, Throwable cause) {
        return new IllegalStateException(message, cause);
    }

    private static MethodHandle findMethodOrThrow(String name, MethodType methodType) {
        String key = name + methodType.toMethodDescriptorString();
        return UNSAFE_METHODS.computeIfAbsent(key, ignored -> {
            try {
                Object innerUnsafe = getInnerUnsafe();
                MethodHandles.Lookup impl = JavaUtil.IMPL.get().get();
                if (innerUnsafe == null || impl == null) {
                    throw new IllegalStateException("jdk.internal.misc.Unsafe or IMPL_LOOKUP is unavailable");
                }
                return impl.findVirtual(innerUnsafe.getClass(), name, methodType).bindTo(innerUnsafe);
            } catch (Throwable t) {
                throw reportFailure("Failed to find jdk.internal.misc.Unsafe#" + name + methodType, t);
            }
        });
    }

    public static long objectFieldOffset(Field field) {
        Objects.requireNonNull(field);
        MethodHandle handle = findMethodOrThrow("objectFieldOffset", MethodType.methodType(long.class, Field.class));
        try {
            return (long) handle.invokeExact(field);
        } catch (Throwable t) {
            throw reportFailure("Failed to invoke jdk.internal.misc.Unsafe#objectFieldOffset", t);
        }
    }

    public static Object getReference(Object base, long offset) {
        Objects.requireNonNull(base);
        MethodHandle handle = findMethodOrThrow("getReference", MethodType.methodType(Object.class, Object.class, long.class));
        try {
            return handle.invokeExact(base, offset);
        } catch (Throwable t) {
            throw reportFailure("Failed to invoke jdk.internal.misc.Unsafe#getReference", t);
        }
    }
    */
}
