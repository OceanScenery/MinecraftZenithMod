package com.oceanscenery.zenith.util.scanner;

import com.oceanscenery.zenith.TheZenithMod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.ModFileScanData;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class StaticEntityContainerUtil {
    record Entry(Class<?> owner, Field field) {
    }

    /**
     * 保存类加载器对应的所有的容器
     */
    private static final Map<ClassLoader, List<Entry>> STATIC_CONTAINERS = Collections.synchronizedMap(new WeakHashMap<>());

    private StaticEntityContainerUtil() {
    }

    static List<Entry> containers(ClassLoader loader) {
        if (loader == null) {
            return List.of();
        }
        synchronized (STATIC_CONTAINERS) {
            List<Entry> cached = STATIC_CONTAINERS.get(loader);
            if (cached != null) {
                return cached;
            }

            List<Entry> result = new ArrayList<>();
            try {
                for (IModFileInfo modFile : ModList.get().getModFiles()) {
                    for (ModFileScanData.ClassData scanEntry : modFile.getFile().getScanResult().getClasses()) {
                        String internalName = scanEntry.clazz().getInternalName();
                        if (excludedFromContainerScan(internalName)) {
                            continue;
                        }
                        try {
                            Class<?> owner = loadClass(internalName, loader);
                            if (owner == null) {
                                continue;
                            }
                            for (Field field : owner.getDeclaredFields()) {
                                if (!Modifier.isStatic(field.getModifiers()) || field.isSynthetic()
                                    || !isStaticRootType(field.getType())) {
                                    continue;
                                }
                                field.trySetAccessible();
                                result.add(new Entry(owner, field));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable ex) {
                TheZenithMod.LOGGER.debug("Cannot enumerate static mod containers", ex);
            }
            List<Entry> immutable = List.copyOf(result);
            STATIC_CONTAINERS.put(loader, immutable);
            return immutable;
        }
    }

    private static Class<?> loadClass(String internalName, ClassLoader preferred) {
        String binaryName = internalName.replace('/', '.');
        List<ClassLoader> candidates = new ArrayList<>();
        if (preferred != null) {
            candidates.add(preferred);
        }
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        if (context != null) {
            candidates.add(context);
        }
        ClassLoader own = EntityRegistrations.class.getClassLoader();
        if (own != null) {
            candidates.add(own);
        }
        for (ClassLoader candidate : candidates) {
            try {
                Class<?> type = Class.forName(binaryName, false, candidate);
                if (binaryName.equals(type.getName())) {
                    return type;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static boolean excludedFromContainerScan(String name) {
        return name.startsWith("java/") || name.startsWith("javax/") || name.startsWith("jdk/")
            || name.startsWith("sun/") || name.startsWith("com/sun/") || name.startsWith("net/minecraft/")
            || name.startsWith("net/minecraftforge/") || name.startsWith("cpw/mods/")
            || name.startsWith("org/spongepowered/") || name.startsWith("com/oceanscenery/")
            || name.startsWith("com/llamalad7/") || name.startsWith("org/objectweb/asm/")
            || name.startsWith("it/unimi/") || name.startsWith("com/google/") || name.startsWith("org/apache/")
            || name.startsWith("io/netty/") || name.startsWith("org/slf4j/") || name.startsWith("org/lwjgl/")
            || name.startsWith("com/mojang/");
    }

    private static boolean isStaticRootType(Class<?> type) {
        return EntityReflectionAccess.isContainerType(type)
            || (!type.isPrimitive() && !EntityReflectionAccess.stopScanAt(type));
    }
}
