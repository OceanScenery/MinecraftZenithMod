package com.oceanscenery.zenith.util.scanner;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.util.JavaUtil;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.NotNull;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * 用于寻找实体所属容器并执行解绑操作
 */
final class EntityContainerCleanup {
    //一条记录,用于记录匹配实体的条目和移除的条目
    record RemovalResult(int matched, int removed) {
        private int remaining() {
            return Math.max(0, matched - removed);
        }
    }

    //字段和原容器对象
    private record StaticSlot(Field field, Object expected) {
        private boolean replace(Object replacement) {
            return EntityReflectionAccess.replaceStaticContainer(field, expected, replacement);
        }
    }

    //以下为移除和添加方法的信息(每个类都有对应的方法)
    private static final ClassValue<Optional<MethodHandle>> SUPER_LIST_REMOVE =
        superHandle("remove", Object.class, int.class);
    private static final ClassValue<Optional<MethodHandle>> SUPER_COLLECTION_REMOVE =
        superHandle("remove", boolean.class, Object.class);
    private static final ClassValue<Optional<MethodHandle>> SUPER_MAP_REMOVE =
        superHandle("remove", Object.class, Object.class);
    private static final ClassValue<Optional<MethodHandle>> SUPER_COLLECTION_ADD_ALL =
        superHandle("addAll", boolean.class, Collection.class);
    private static final ClassValue<Optional<MethodHandle>> SUPER_MAP_PUT_ALL =
        superHandle("putAll", void.class, Map.class);

    private EntityContainerCleanup() {
    }

    //清理静态字段
    static RemovalResult cleanStatic(Field field, Object value, Entity target, UUID id) {
        return cleanContainer(value, target, id, 0, new StaticSlot(field, value));
    }

    static void removeFromCollection(Collection<?> collection, Entity target, UUID id) {
        removeRelatedCollection(collection, target, id, null);
    }

    private static RemovalResult cleanContainer(Object container, Object target, UUID id, int depth, StaticSlot slot) {
        return cleanContainer(container, target, id, depth, slot, EntityReflectionAccess.identityHashSet());
    }

    private static RemovalResult cleanContainer(Object container, Object target, UUID id, int depth, StaticSlot slot, Set<Object> visited) {
        if (container == null || depth > EntityReflectionAccess.MAX_SCAN_DEPTH) {
            return new RemovalResult(0, 0);
        }
        if (container instanceof Map<?, ?> map) {
            if (!visited.add(container)) {
                return new RemovalResult(0, 0);
            }
            return removeRelatedMapEntries(map, target, id, slot);
        }
        if (container instanceof Collection<?> collection) {
            if (!visited.add(container)) {
                return new RemovalResult(0, 0);
            }
            return removeRelatedCollection(collection, target, id, slot);
        }
        if (container.getClass().isArray() && !container.getClass().getComponentType().isPrimitive()) {
            if (!visited.add(container)) {
                return new RemovalResult(0, 0);
            }
            return removeRelatedArray(container, target, id, depth, slot);
        }
        if (container instanceof Entity || EntityReflectionAccess.stopScanAt(container.getClass()) || !visited.add(container)) {
            return new RemovalResult(0, 0);
        }

        int matched = 0;
        int removed = 0;
        for (Field field : EntityReflectionAccess.relatedFields(container.getClass())) {
            try {
                RemovalResult result = cleanContainer(
                    EntityReflectionAccess.readField(container, field),
                    target,
                    id,
                    depth + 1,
                    null,
                    visited
                );
                matched += result.matched();
                removed += result.removed();
            } catch (Throwable ignored) {
            }
        }
        return new RemovalResult(matched, removed);
    }

    /**
     * 移除数组中的相关元素
     */
    private static RemovalResult removeRelatedArray(Object array, Object target, UUID id, int depth, StaticSlot slot) {
        int matched = 0;
        int removed = 0;
        int nestedRemoved = 0;
        List<Object> keep = new ArrayList<>(Array.getLength(array));
        for (int index = 0; index < Array.getLength(array); index++) {
            try {
                Object element = Array.get(array, index);
                if (refersTo(element, target, id, depth + 1, EntityReflectionAccess.identityHashSet())) {
                    matched++;
                    Array.set(array, index, null);
                    if (Array.get(array, index) == null) {
                        removed++;
                    }
                } else {
                    keep.add(element);
                    if (element != null && element != array
                        && EntityReflectionAccess.isContainerType(element.getClass())) {
                        nestedRemoved += cleanContainer(element, target, id, depth + 1, null).removed();
                    }
                }
            } catch (Throwable ex) {
                TheZenithMod.LOGGER.debug("Cannot clear array element in {}",
                    array.getClass().getName(), ex);
            }
        }

        if (matched > removed && replaceWithArrayCopy(slot, array, keep)) {
            removed = matched;
        }
        reportRemovalFailure("array", array, new RemovalResult(matched, removed));
        return new RemovalResult(matched, removed + nestedRemoved);
    }

    private static RemovalResult removeRelatedCollection(Collection<?> collection, Object target, UUID id, StaticSlot slot) {
        if (collection instanceof List<?> list) {
            return removeRelatedList(list, target, id, slot);
        }

        int matched = 0;
        int removed = 0;
        List<Object> keep = new ArrayList<>(collection.size());
        List<Object> matches = new ArrayList<>();
        try {
            for (Object member : collection) {
                if (refersTo(member, target, id, 0, EntityReflectionAccess.identityHashSet())) {
                    matched++;
                    matches.add(member);
                } else {
                    keep.add(member);
                }
            }
            for (Object member : matches) {
                removed += removeCollectionValue(collection, member);
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot remove related values from {}", collection.getClass().getName(), ex);
        }

        if (matched > removed && replaceWithCollectionCopy(slot, collection, keep)) {
            removed = matched;
        }
        RemovalResult result = new RemovalResult(matched, removed);
        reportRemovalFailure("collection", collection, result);
        return result;
    }

    /**
     * 移除列表里的元素
     */
    private static RemovalResult removeRelatedList(List<?> list, Object target, UUID id, StaticSlot slot) {
        int matched = 0;
        int removed = 0;
        List<Object> keep = new ArrayList<>(list.size());
        List<Integer> matchingIndexes = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            try {
                Object member = list.get(index);
                if (refersTo(member, target, id, 0, EntityReflectionAccess.identityHashSet())) {
                    matched++;
                    matchingIndexes.add(index);
                } else {
                    keep.add(member);
                }
            } catch (Throwable ex) {
                TheZenithMod.LOGGER.debug("Cannot read related value in list {}", list.getClass().getName(), ex);
            }
        }

        for (int match = matchingIndexes.size() - 1; match >= 0; match--) {
            int index = matchingIndexes.get(match);
            try {
                int before = list.size();
                list.remove(index);
                if (list.size() < before) {
                    removed += before - list.size();
                    continue;
                }

                MethodHandle inherited = SUPER_LIST_REMOVE.get(list.getClass()).orElse(null);
                if (inherited != null) {
                    inherited.invoke(list, index);
                    removed += Math.max(0, before - list.size());
                }
            } catch (Throwable ex) {
                TheZenithMod.LOGGER.debug("Cannot remove related value from list {}", list.getClass().getName(), ex);
            }
        }

        if (matched > removed && replaceWithCollectionCopy(slot, list, keep)) {
            removed = matched;
        }
        RemovalResult result = new RemovalResult(matched, removed);
        reportRemovalFailure("list", list, result);
        return result;
    }

    private static RemovalResult removeRelatedMapEntries(Map<?, ?> map, Object target, UUID id, StaticSlot slot) {
        int matched = 0;
        int removed = 0;
        Map<Object, Object> keep = new LinkedHashMap<>(Math.max(16, map.size()));
        List<Object> matchingKeys = new ArrayList<>();
        try {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (refersTo(entry.getKey(), target, id, 0, EntityReflectionAccess.identityHashSet())
                    || refersTo(entry.getValue(), target, id, 0, EntityReflectionAccess.identityHashSet())) {
                    matched++;
                    matchingKeys.add(entry.getKey());
                } else {
                    keep.put(entry.getKey(), entry.getValue());
                }
            }
            for (Object key : matchingKeys) {
                removed += removeMapValue(map, key);
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot remove related values from {}", map.getClass().getName(), ex);
        }

        if (matched > removed && replaceWithMapCopy(slot, map, keep)) {
            removed = matched;
        }
        RemovalResult result = new RemovalResult(matched, removed);
        reportRemovalFailure("map", map, result);
        return result;
    }

    /**
     * 尝试移除collection里的元素
     */
    private static int removeCollectionValue(Collection<?> collection, Object member) {
        int before = collection.size();
        try {
            collection.remove(member);
            if (collection.size() < before) {
                return before - collection.size();
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot remove related value from {}", collection.getClass().getName(), ex);
        }
        try {
            MethodHandle inherited = SUPER_COLLECTION_REMOVE.get(collection.getClass()).orElse(null);
            if (inherited != null) {
                inherited.invoke(collection, member);
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot use remove on {}", collection.getClass().getName(), ex);
        }
        return Math.max(0, before - collection.size());
    }

    private static int removeMapValue(Map<?, ?> map, Object key) {
        int before = map.size();
        try {
            map.remove(key);
            if (map.size() < before) {
                return before - map.size();
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot remove related value from {}", map.getClass().getName(), ex);
        }
        try {
            MethodHandle inherited = SUPER_MAP_REMOVE.get(map.getClass()).orElse(null);
            if (inherited != null) {
                inherited.invoke(map, key);
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot use remove on {}", map.getClass().getName(), ex);
        }
        return Math.max(0, before - map.size());
    }

    private static boolean replaceWithCollectionCopy(StaticSlot slot, Collection<?> source, List<?> keep) {
        if (slot == null) {
            return false;
        }
        Object replacement = rebuildCollection(source, keep);
        if (replacement == null || !slot.replace(replacement)) {
            return false;
        }
        TheZenithMod.LOGGER.debug("[Zenith] replaced {} collection after in-place removal failed",
            source.getClass().getName());
        return true;
    }

    private static boolean replaceWithMapCopy(StaticSlot slot, Map<?, ?> source, Map<?, ?> keep) {
        if (slot == null) {
            return false;
        }
        Object replacement = rebuildMap(source, keep);
        if (replacement == null || !slot.replace(replacement)) {
            return false;
        }
        TheZenithMod.LOGGER.debug("[Zenith] replaced {} map after in-place removal failed",
            source.getClass().getName());
        return true;
    }

    private static boolean replaceWithArrayCopy(StaticSlot slot, Object source, List<?> keep) {
        if (slot == null) {
            return false;
        }
        try {
            Class<?> component = source.getClass().getComponentType();
            Object replacement = Array.newInstance(component, keep.size());
            for (int index = 0; index < keep.size(); index++) {
                Array.set(replacement, index, keep.get(index));
            }
            if (!slot.replace(replacement)) {
                return false;
            }
            TheZenithMod.LOGGER.debug("[Zenith] structurally replaced {} array after in-place removal failed",
                source.getClass().getName());
            return true;
        } catch (Throwable ex) {
            return false;
        }
    }

    private static Object rebuildCollection(Collection<?> source, List<?> keep) {
        Class<?> type = source.getClass();
        for (Class<?> parameter : List.of(Collection.class, Iterable.class, List.class)) {
            Object copy = construct(type, new Class<?>[]{parameter}, keep);
            if (copy instanceof Collection<?> collection && collection.size() == keep.size()) {
                return copy;
            }
        }

        Object normalCopy = construct(type, new Class<?>[0]);
        if (fillCollection(normalCopy, keep, false)) {
            return normalCopy;
        }
        Object inheritedCopy = construct(type, new Class<?>[0]);
        if (fillCollection(inheritedCopy, keep, true)) {
            return inheritedCopy;
        }
        return null;
    }

    private static Object rebuildMap(Map<?, ?> source, Map<?, ?> keep) {
        Class<?> type = source.getClass();
        Object copy = construct(type, new Class<?>[]{Map.class}, keep);
        if (copy instanceof Map<?, ?> map && map.size() == keep.size()) {
            return copy;
        }

        Object normalCopy = construct(type, new Class<?>[0]);
        if (fillMap(normalCopy, keep, false)) {
            return normalCopy;
        }
        Object inheritedCopy = construct(type, new Class<?>[0]);
        if (fillMap(inheritedCopy, keep, true)) {
            return inheritedCopy;
        }
        return null;
    }

    /**
     * 尝试使用固定声明的构造函数来构造某个对象(主要用于容器构造)
     *
     * @param type           构造对象的类型
     * @param parameterTypes 参数类型
     * @param arguments      参数
     * @return 构造的对象(构造失败返回null)
     */
    private static Object construct(Class<?> type, Class<?>[] parameterTypes, Object... arguments) {
        try {
            var constructor = type.getDeclaredConstructor(parameterTypes);
            return constructor.trySetAccessible() ? constructor.newInstance(arguments) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean fillCollection(Object target, List<?> keep, boolean useSuper) {
        if (!(target instanceof Collection<?> collection)) {
            return false;
        }
        try {
            if (!useSuper) {
                convert(collection).addAll(keep);
            } else {
                MethodHandle handle = SUPER_COLLECTION_ADD_ALL.get(collection.getClass()).orElse(null);
                if (handle != null) {
                    handle.invoke(collection, keep);
                }
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot populate collection copy {}", target.getClass().getName(), ex);
        }
        return collection.size() == keep.size();
    }

    private static boolean fillMap(Object target, Map<?, ?> keep, boolean useSuper) {
        if (!(target instanceof Map<?, ?> map)) {
            return false;
        }
        try {
            if (!useSuper) {
                convert(map).putAll(keep);
            } else {
                MethodHandle handle = SUPER_MAP_PUT_ALL.get(map.getClass()).orElse(null);
                if (handle != null) {
                    handle.invoke(map, keep);
                }
            }
        } catch (Throwable ex) {
            TheZenithMod.LOGGER.debug("Cannot populate map copy {}", target.getClass().getName(), ex);
        }
        return map.size() == keep.size();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Collection<Object> convert(Collection<?> collection) {
        return (Collection) collection;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Map<Object, Object> convert(Map<?, ?> map) {
        return (Map) map;
    }

    private static void reportRemovalFailure(String kind, Object container, RemovalResult result) {
        if (result.remaining() > 0) {
            TheZenithMod.LOGGER.warn(
                "[Zenith] {} {} retained {}/{} related objects after scan",
                kind, container.getClass().getName(), result.remaining(), result.matched());
        }
    }

    static boolean refersTo(Object value, Entity target, UUID id) {
        return refersTo(value, target, id, 0, EntityReflectionAccess.identityHashSet());
    }

    /**
     * 判断当前值本身或其可遍历内容是否引用目标实体。
     *
     * @param value   当前待检查的值，可以为 null
     * @param target  要匹配的目标实体对象
     * @param id      目标实体的 UUID，可以为 null。为 null 时跳过 UUID 匹配
     * @param depth   当前递归深度，根值通常从 0 开始
     * @param visited 本次查找中已访问的对象集合，按对象身份去重
     * @return 找到匹配的目标实体时返回 true，否则返回 false
     */
    private static boolean refersTo(Object value, Object target, UUID id, int depth, Set<Object> visited) {
        if (value == null) {
            return false;
        }
        if (value == target) {
            return true;
        }
        if (value instanceof Entity other) {
            try {
                return id != null && id.equals(IZenithEntityExtension.of(other).zenith$rawId());
            } catch (Throwable ignored) {
                return false;
            }
        }
        if (depth > EntityReflectionAccess.MAX_SCAN_DEPTH || !visited.add(value) || EntityReflectionAccess.stopScanAt(value.getClass())) {
            return false;
        }
        //展开Map对象
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (refersTo(entry.getKey(), target, id, depth + 1, visited)
                    || refersTo(entry.getValue(), target, id, depth + 1, visited)) {
                    return true;
                }
            }
            return false;
        }
        //展开容器
        if (value instanceof Collection<?> collection) {
            for (Object member : collection) {
                if (refersTo(member, target, id, depth + 1, visited)) {
                    return true;
                }
            }
            return false;
        }
        //展开数组
        if (value.getClass().isArray() && !value.getClass().getComponentType().isPrimitive()) {
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                try {
                    if (refersTo(Array.get(value, i), target, id, depth + 1, visited)) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            return false;
        }
        //展开所有field(另类容器)
        for (Field field : EntityReflectionAccess.relatedFields(value.getClass())) {
            try {
                if (refersTo(EntityReflectionAccess.readField(value, field), target, id, depth + 1, visited)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /**
     * 获取容器的父类方法的类值对象
     *
     * @param name           方法名
     * @param returnType     返回值类型
     * @param parameterTypes 参数类型
     */
    private static ClassValue<Optional<MethodHandle>> superHandle(String name, Class<?> returnType, Class<?>... parameterTypes) {
        return new ClassValue<>() {
            @Override
            protected Optional<MethodHandle> computeValue(@NotNull Class<?> type) {
                MethodType methodType = MethodType.methodType(returnType, parameterTypes);
                for (Class<?> owner = type.getSuperclass();
                     owner != null && owner != Object.class;
                     owner = owner.getSuperclass()) {
                    try {
                        int modifiers = owner.getDeclaredMethod(name, parameterTypes).getModifiers();
                        if (Modifier.isStatic(modifiers) || Modifier.isAbstract(modifiers)) {
                            continue;
                        }
                        MethodHandle handle = JavaUtil.IMPL.get().get().findSpecial(owner, name, methodType, owner);
                        return Optional.of(handle.asType(methodType.insertParameterTypes(0, type)));
                    } catch (Throwable ignored) {
                    }
                }
                return Optional.empty();
            }
        };
    }
}
