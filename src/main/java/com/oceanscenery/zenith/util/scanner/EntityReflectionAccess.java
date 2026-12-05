package com.oceanscenery.zenith.util.scanner;

import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.util.JavaUtil;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

@SuppressWarnings("removal")
final class EntityReflectionAccess {
    static final int MAX_SCAN_DEPTH = 4;
    private static final int MAX_SCAN_FIELDS = 64;
    private static final ClassValue<List<Field>> POSSIBLE_FIELDS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(@NotNull Class<?> holder) {
            List<Field> fields = new ArrayList<>();
            for (Class<?> type = holder; type != Object.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic() || field.getType().isPrimitive()) {
                        continue;
                    }
                    field.trySetAccessible();
                    fields.add(field);
                    if (fields.size() >= MAX_SCAN_FIELDS) {
                        return List.copyOf(fields);
                    }
                }
            }
            return List.copyOf(fields);
        }
    };

    private EntityReflectionAccess() {
    }

    static List<Field> relatedFields(Class<?> type) {
        return POSSIBLE_FIELDS.get(type);
    }

    static boolean isContainerType(Class<?> type) {
        if (Map.class.isAssignableFrom(type) || Collection.class.isAssignableFrom(type)) {
            return true;
        }
        if (type.isArray() && !type.getComponentType().isPrimitive()) {
            return true;
        }
        return false;
    }

    static boolean stopScanAt(Class<?> type) {
        if (type.isPrimitive() || type.isEnum()) {
            return true;
        }
        String name = type.getName();
        return name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk.")
            || name.startsWith("sun.") || name.startsWith("com.sun.") || name.startsWith("net.minecraft.")
            || name.startsWith("net.neoforged.") || name.startsWith("com.mojang.")
            || name.startsWith("org.slf4j.") || name.startsWith("org.apache.") || name.startsWith("com.google.")
            || name.startsWith("com.oceanscenery");
    }

    static Object readStaticField(Field field) {
        try {
            if (field.trySetAccessible()) {
                return field.get(null);
            }
        } catch (Throwable ignored) {
        }
        try {
            var unsafe = JavaUtil.UNSAFE.get().get();
            Object base = unsafe.staticFieldBase(field);
            long offset = unsafe.staticFieldOffset(field);
            return unsafe.getObject(base, offset);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Object readField(Object owner, Field field) {
        try {
            if (field.trySetAccessible()) {
                return field.get(owner);
            }
        } catch (Throwable ignored) {
        }
        try {
            var unsafe = JavaUtil.UNSAFE.get().get();
            return unsafe.getObject(owner, unsafe.objectFieldOffset(field));
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean replaceStaticContainer(Field field, Object expected, Object replacement) {
        if (!Modifier.isStatic(field.getModifiers()) || !field.getType().isInstance(replacement)) {
            return false;
        }
        try {
            if (!ZenithConfigs.ZENITH_CONFIG.scanContainer.get()
                || readStaticField(field) != expected) {
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }

        if (!Modifier.isFinal(field.getModifiers())) {
            try {
                if (field.trySetAccessible()) {
                    field.set(null, replacement);
                    if (readStaticField(field) == replacement) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            var unsafe = JavaUtil.UNSAFE.get().get();
            Object base = unsafe.staticFieldBase(field);
            long offset = unsafe.staticFieldOffset(field);
            unsafe.putObjectVolatile(base, offset, replacement);
            return readStaticField(field) == replacement;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static Set<Object> identityHashSet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }
}
