package com.oceanscenery.zenith.util.scanner;

import com.oceanscenery.zenith.TheZenithMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.*;

final class StaticEntityScan {
    //输出信息的去重
    private static final Set<UUID> REPORTED = Collections.synchronizedSet(new HashSet<>());

    private StaticEntityScan() {
    }

    static void collectInBounds(Level level, AABB bounds, List<Entity> output) {
        int before = output.size();
        Set<Entity> found = Collections.newSetFromMap(new IdentityHashMap<>());
        found.addAll(output);
        for (StaticEntityContainerUtil.Entry container
            : StaticEntityContainerUtil.containers(EntityRegistrations.class.getClassLoader())) {
            try {
                collectStaticEntities(
                    EntityReflectionAccess.readStaticField(container.field()),
                    level,
                    bounds,
                    found,
                    0,
                    EntityReflectionAccess.identityHashSet()
                );
            } catch (Throwable ex) {
                TheZenithMod.LOGGER.debug("Cannot inspect static entity container {}.{}",
                    container.owner().getName(), container.field().getName(), ex);
            }
        }
        output.clear();
        output.addAll(found);
        if (output.size() > before) {
            TheZenithMod.LOGGER.debug("[Zenith] static entity scan added {} targets", output.size() - before);
        }
    }

    static int cleanRelatedObjects(Entity entity, UUID id) {
        int removed = 0;
        boolean diagnose = REPORTED.add(id);
        int tested = 0;
        int matched = 0;
        ClassLoader loader = entity.getClass().getClassLoader();
        List<StaticEntityContainerUtil.Entry> containers;
        try {
            containers = StaticEntityContainerUtil.containers(loader);
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.warn("[Zenith] cannot get static containers for {}", id, ex);
            return 0;
        }
        for (StaticEntityContainerUtil.Entry container : containers) {
            try {
                Object value = EntityReflectionAccess.readStaticField(container.field());
                if (value != null) {
                    tested++;
                }
                var result = EntityContainerCleanup.cleanStatic(container.field(), value, entity, id);
                matched += result.matched();
                removed += result.removed();
            } catch (Throwable ex) {
                TheZenithMod.LOGGER.debug("Cannot scan static container {}.{}",
                    container.owner().getName(), container.field().getName(), ex);
            }
        }
        if (diagnose) {
            TheZenithMod.LOGGER.info(
                "[Zenith] static clean {}, class={}, loader={}, containers={}, values={}, matched={}, removed={}",
                id, entity.getClass().getName(), loader == null ? "bootstrap" : loader.getName(),
                containers.size(), tested, matched, removed);
        }
        if (removed > 0) {
            TheZenithMod.LOGGER.info("[Zenith] removed {} objects related to {} from static containers", removed, id);
        }
        return removed;
    }

    private static void collectStaticEntities(
        Object start, Level level, AABB bounds, Set<Entity> output, int depth, Set<Object> visited) {
        if (start == null || depth > EntityReflectionAccess.MAX_SCAN_DEPTH || !visited.add(start)) {
            return;
        }
        if (start instanceof Entity entity) {
            try {
                if (entity.level() == level && bounds.intersects(entity.getBoundingBox())) {
                    output.add(entity);
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        if (start instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                collectStaticEntities(entry.getKey(), level, bounds, output, depth + 1, visited);
                collectStaticEntities(entry.getValue(), level, bounds, output, depth + 1, visited);
            }
            return;
        }
        if (start instanceof Collection<?> collection) {
            for (Object member : collection) {
                collectStaticEntities(member, level, bounds, output, depth + 1, visited);
            }
            return;
        }
        if (start.getClass().isArray() && !start.getClass().getComponentType().isPrimitive()) {
            int length = Array.getLength(start);
            for (int i = 0; i < length; i++) {
                try {
                    collectStaticEntities(Array.get(start, i), level, bounds, output, depth + 1, visited);
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (EntityReflectionAccess.stopScanAt(start.getClass())) {
            return;
        }
        for (Field field : EntityReflectionAccess.relatedFields(start.getClass())) {
            try {
                collectStaticEntities(
                    EntityReflectionAccess.readField(start, field),
                    level,
                    bounds,
                    output,
                    depth + 1,
                    visited
                );
            } catch (Throwable ignored) {
            }
        }
    }
}
