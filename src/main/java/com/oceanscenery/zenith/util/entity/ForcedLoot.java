package com.oceanscenery.zenith.util.entity;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.mixin.accessor.EntityEquipmentAccessor;
import com.oceanscenery.zenith.mixin.accessor.LivingEntityAccessor;
import com.oceanscenery.zenith.util.AttachmentUtil;
import com.oceanscenery.zenith.util.JavaUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class ForcedLoot {
    private static final ThreadLocal<ForcedLoot> CURRENT = new ThreadLocal<>();
    private final LivingEntity victim;
    private boolean enteredBase;

    private ForcedLoot(LivingEntity victim) {
        this.victim = victim;
    }

    public static boolean active(Object entity) {
        ForcedLoot current = CURRENT.get();
        return current != null && current.victim == entity;
    }

    public static int operand(int original, Object entity, int forced) {
        return active(entity) ? forced : original;
    }

    public static void enteringBase(LivingEntity entity) {
        ForcedLoot current = CURRENT.get();
        if (current != null && current.victim == entity) {
            current.enteredBase = true;
        }
    }

    public static void drop(LivingEntity entity, DamageSource source) {
        ForcedLoot previous = CURRENT.get();
        ForcedLoot current = new ForcedLoot(entity);
        CURRENT.set(current);
        try {
            if (entity.level() instanceof ServerLevel serverLevel) {
                ((LivingEntityAccessor) entity).callDropAllDeathLoot(serverLevel, source);

                dropEquipments(serverLevel, entity);
                if (!current.enteredBase && BaseMethod.HANDLE != null) {
                    AttachmentUtil.setHealth(entity, -1f);
                    AttachmentUtil.setHitByZenith(entity, b -> true, Long.MAX_VALUE - 1 - entity.level().getGameTime());
                    BaseMethod.HANDLE.invokeExact(entity, serverLevel, source);
                }
            }
        } catch (Throwable failure) {
            TheZenithMod.LOGGER.error("Failed to finish forced loot for {}", entity.getUUID(), failure);
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    private static class BaseMethod {
        static final MethodHandle HANDLE = resolve();

        private static MethodHandle resolve() {
            try {
                var method = LivingEntity.class.getDeclaredMethod("dropAllDeathLoot", ServerLevel.class, DamageSource.class);
                return JavaUtil.IMPL.get().get().unreflectSpecial(method, LivingEntity.class);
            } catch (ReflectiveOperationException | RuntimeException e) {
                TheZenithMod.LOGGER.error("Cannot resolve LivingEntity.dropAllDeathLoot", e);
                return null;
            }
        }
    }

    private static void dropEquipments(ServerLevel serverLevel, Entity entity) {
        List<ItemStack> items = new ArrayList<>();

        for (Class<?> curr = entity.getClass(); curr != null && curr != Object.class; curr = curr.getSuperclass()) {
            for (Field field : curr.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (Modifier.isStatic(modifiers) || field.isSynthetic()) {
                    continue;
                }

                try {
                    field.setAccessible(true);
                    Object obj = field.get(entity);
                    if (obj instanceof EntityEquipment equipment) {
                        for (ItemStack stack : ((EntityEquipmentAccessor) equipment).zenith$items().values()) {
                            if (stack != null && !stack.isEmpty()) {
                                items.add(stack.copy());
                            }
                        }
                    }
                    if (obj instanceof Collection<?> collection
                        && field.getGenericType() instanceof ParameterizedType pt
                        && pt.getActualTypeArguments()[0] == ItemStack.class) {
                        for (Object mustItem : collection) {
                            items.add(((ItemStack) mustItem).copy());
                        }
                    }
                    if (obj instanceof Map<?, ?> map
                        && field.getGenericType() instanceof ParameterizedType pt
                        && pt.getActualTypeArguments()[1] == ItemStack.class) {
                        for (Map.Entry<?, ?> entry : map.entrySet()) {
                            items.add(((ItemStack) entry.getValue()).copy());
                        }
                    }
                } catch (Throwable ignored) {
                    continue;
                }
            }
        }

        for (ItemStack itemStack : items) {
            entity.spawnAtLocation(serverLevel, itemStack);
        }
    }
}
