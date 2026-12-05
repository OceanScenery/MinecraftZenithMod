package com.oceanscenery.zenith.util.scanner;

import com.google.common.collect.MapMaker;
import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.mixin.accessor.*;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.util.ConfigUtil;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiFunction;

//main
public final class EntityRegistrations {
    /**
     * 是否使用computeIfPresent来删除
     */
    private static final ClassValue<Boolean> USE_CONDITIONAL_UPDATE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(@NotNull Class<?> type) {
            if (ConcurrentMap.class.isAssignableFrom(type) || type == HashMap.class || type == LinkedHashMap.class
                || type == TreeMap.class || type == IdentityHashMap.class) {
                return true;
            }
            if (type.getModule() == Map.class.getModule()) {
                return false;
            }
            try {
                Class<?> owner = type.getMethod("computeIfPresent", Object.class, BiFunction.class).getDeclaringClass();
                return owner.getModule() != Map.class.getModule();
            } catch (NoSuchMethodException | SecurityException e) {
                return false;
            }
        }
    };

    /**
     * 存储实体加入世界时的可能注册项
     */
    private static final ClassValue<List<RegisterTable>> TABLES = new ClassValue<>() {
        @Override
        protected List<RegisterTable> computeValue(@NotNull Class<?> entityType) {
            return EntityAddedToWorldScanner.discoverAdder(entityType);
        }
    };

    //一些不可变的容器,只用于注册项的摘除
    private static final Set<Class<?>> IMMUTABLE_MAPS = Set.of(
        Map.of().getClass(), Map.of(1, 1).getClass());
    private static final Set<Class<?>> IMMUTABLE_LISTS = Set.copyOf(List.of(
        List.of().getClass(), List.of(1).getClass(), Collections.emptyList().stream().toList().getClass()
    ));
    private static final Set<Class<?>> IMMUTABLE_SETS = Set.of(Set.of().getClass(), Set.of(1).getClass());

    private EntityRegistrations() {
    }

    /**
     * 用于扫描一些原本扫描不到的实体
     */
    public static void appendStaticEntities(Level level, AABB bounds, List<Entity> output) {
        if (level == null || bounds == null || output == null || !ConfigUtil.forceRemoval() || !ConfigUtil.scan()) {
            return;
        }
        StaticEntityScan.collectInBounds(level, bounds, output);
    }

    public static final class Cleanup {
        //保存实体相关容器
        private record Watch(
            UUID uuid, int networkId, WeakReference<EntityTickList> ticks,
            WeakReference<EntityLookup<?>> lookup,
            WeakReference<EntitySectionStorage<?>> sections) {
        }

        //保存的实体,用于没隔一段时间进行扫描
        private final Map<Entity, Watch> pending = new MapMaker().weakKeys().makeMap();
        private int collectionRetryTick;

        /**
         * 对实体进行初次清理
         */
        public void begin(Entity entity, UUID id, EntityTickList ticks, EntityLookup<?> lookup, EntitySectionStorage<?> sections) {
            if (!ConfigUtil.scan()) {
                return;
            }
            if (entity == null || entity instanceof Player || id == null) {
                return;
            }
            StaticEntityScan.cleanRelatedObjects(entity, id);
            if (!ConfigUtil.forceRemoval()) {
                return;
            }
            pending.put(entity, new Watch(id, ((EntityAccessor) entity).zenith$rawNetworkId(), new WeakReference<>(ticks),
                new WeakReference<>(lookup), new WeakReference<>(sections))
            );
            detach(entity, id, true);
        }

        /**
         * 定期清理实体
         */
        public void tick() {
            if (pending.isEmpty()) {
                return;
            }
            if (!ConfigUtil.forceRemoval() || !ConfigUtil.scan()) {
                clear();
                return;
            }
            boolean scanCollections = ++collectionRetryTick == 5;
            if (scanCollections) {
                collectionRetryTick = 0;
            }
            boolean rescanStaticContainers = scanCollections && ConfigUtil.rescanStaticEntityContainers();
            pending.forEach((entity, watch) -> {
                EntityTickList ticks = watch.ticks.get();
                if (ticks == null || !watch.uuid.equals(IZenithEntityExtension.of(entity).zenith$rawId())) {
                    pending.remove(entity, watch);
                    return;
                }
                if (rescanStaticContainers) {
                    StaticEntityScan.cleanRelatedObjects(entity, watch.uuid);
                }
                detach(entity, watch.uuid, scanCollections);
                var list = (EntityTickListAccessor) ticks;
                if (list.zenith$getActive().get(watch.networkId) == entity) {
                    list.zenith$ensureActiveIsNotIterated();
                    var active = list.zenith$getActive();
                    if (active.get(watch.networkId) == entity) {
                        active.remove(watch.networkId);
                    }
                }
                removeRestoredTracking(entity, watch);
            });
        }

        /**
         * 列表清除
         */
        private static void removeRestoredTracking(Entity entity, Watch watch) {
            EntityLookupAccessor lookup = (EntityLookupAccessor) watch.lookup.get();
            if (lookup == null) {
                return;
            }
            var byId = lookup.zenith$getById();
            var byUuid = lookup.zenith$byUuid();
            boolean restoredById = byId.get(watch.networkId) == entity;
            boolean restoredByUuid = byUuid.get(watch.uuid) == entity;
            if (restoredById) {
                byId.remove(watch.networkId);
            }
            if (restoredByUuid) {
                byUuid.remove(watch.uuid);
            }

            var sections = watch.sections.get();
            if ((restoredById || restoredByUuid) && sections != null && byId.get(watch.networkId) == null) {
                long key = SectionPos.asLong(((EntityAccessor) entity).zenith$rawBlockPosition());
                var section = sections.getSection(key);
                if (section != null && section.getEntities().anyMatch(member -> member == entity)
                    && ((EntitySectionAccessor) section).zenith$getStorage().remove(entity) && section.isEmpty()) {
                    sections.remove(key);
                }
            }

            if (entity.level() instanceof ServerLevel level) {
                var chunks = ((ServerChunkCacheAccessor) level.getChunkSource()).zenith$getChunkMap();
                var trackers = ((ChunkMapAccessor) chunks).zenith$getEntityMap();
                if (trackers.get(watch.networkId) instanceof TrackedEntityAccessor tracker && tracker.zenith$trackedEntity() == entity) {
                    trackers.remove(watch.networkId);
                    if (byId.get(watch.networkId) == null) {
                        tracker.zenith$broadcastRemoved();
                    }
                }
            }
        }

        public void clear() {
            pending.clear();
            collectionRetryTick = 0;
        }
    }

    //通过注册项进行移除
    private static void detach(Entity entity, UUID id, boolean scanCollections) {
        for (RegisterTable table : TABLES.get(entity.getClass())) {
            try {
                Object value = table.getter().invokeExact();
                if (table.index() >= 0) {
                    if (!(value instanceof Object[] array) || table.index() >= array.length) {
                        continue;
                    }
                    value = array[table.index()];
                }
                if (value instanceof Map<?, ?> map) {
                    detachMap(table, map, entity, id);
                } else if (scanCollections && value instanceof Collection<?> collection) {
                    detachCollection(table, collection, entity);
                }
            } catch (Throwable ex) {
                if (ex instanceof Error fatal && !(ex instanceof LinkageError)) {
                    throw fatal;
                }
                TheZenithMod.LOGGER.debug("Cannot detach entity registration for {}", id, ex);
            }
        }
    }

    private static void detachMap(RegisterTable table, Map<?, ?> map, Entity entity, UUID id) {
        if (!map.containsKey(id)) {
            return;
        }
        Object entry = map.get(id);
        if (entry == null || !EntityContainerCleanup.refersTo(entry, entity, id)) {
            return;
        }
        if (USE_CONDITIONAL_UPDATE.get(map.getClass())) {
            @SuppressWarnings("unchecked")
            Map<Object, ?> keyed = (Map<Object, ?>) map;
            keyed.computeIfPresent(id, (key, current) -> current == entry ? null : current);
        } else if (canReplace(table, map, IMMUTABLE_MAPS)) {
            Map<Object, Object> keep = new HashMap<>();
            map.forEach((key, value) -> {
                if (!id.equals(key) || value != entry) {
                    keep.put(key, value);
                }
            });
            replace(table, map, Map.copyOf(keep));
        }
    }

    private static void detachCollection(RegisterTable table, Collection<?> collection, Entity entity) {
        boolean immutableList = IMMUTABLE_LISTS.contains(collection.getClass());
        boolean immutableSet = IMMUTABLE_SETS.contains(collection.getClass());
        if (!immutableList && !immutableSet) {
            EntityContainerCleanup.removeFromCollection(collection, entity, entity.getUUID());
            return;
        }
        Set<Class<?>> supported = immutableList ? IMMUTABLE_LISTS : IMMUTABLE_SETS;
        if (!canReplace(table, collection, supported) || collection.stream().noneMatch(member -> member == entity)) {
            return;
        }
        if (immutableList) {
            List<?> keep = collection.stream().filter(member -> member != entity).toList();
            try {
                collection.contains(null);
                replace(table, collection, keep);
            } catch (NullPointerException ex) {
                replace(table, collection, List.copyOf(keep));
            }
        } else {
            Set<Object> keep = new HashSet<>();
            collection.forEach(member -> {
                if (member != entity) {
                    keep.add(member);
                }
            });
            replace(table, collection, Set.copyOf(keep));
        }
    }

    private static boolean canReplace(RegisterTable table, Object value, Set<Class<?>> supportedTypes) {
        return table.replacement() != null && supportedTypes.contains(value.getClass());
    }

    private static void replace(RegisterTable table, Object oldValue, Object newValue) {
        if (table.valueType().isInstance(newValue)) {
            table.replacement().compareAndSet(oldValue, newValue);
        }
    }
}
