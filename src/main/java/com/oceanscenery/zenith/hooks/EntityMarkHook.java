package com.oceanscenery.zenith.hooks;

import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.util.ConfigUtil;
import com.oceanscenery.zenith.util.entity.EntityKlassSwapper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class EntityMarkHook {
    private EntityMarkHook() {
    }

    public static boolean marked(Object value) {
        return checkMarked(value, true);
    }

    public static boolean markedSelf(Object value) {
        return checkMarked(value, false);
    }

    private static boolean checkMarked(Object value, boolean allowHiddenSibling) {
        if (value instanceof Entity entity) {
            if (!ZenithConfigs.CONFIG.isLoaded() || ZenithConfigs.ZENITH_CONFIG == null || !ConfigUtil.forceRemoval()) {
                return false;
            }
            if (!(value instanceof Player) && entity.getClass().isHidden()) {
                trySwapKlass(entity, allowHiddenSibling);
                return true;
            }
            boolean isMarked = IZenithEntityExtension.marked(value);
            if (isMarked) {
                trySwapKlass(entity, allowHiddenSibling);
            }
            return isMarked;
        }
        return false;
    }

    public static boolean markedNonEntityArg(Object value) {
        if (!marked(value)) {
            return false;
        }
        return ConfigUtil.interceptNonEntityMethods();
    }

    //对于返回引用类型的方法,不强制return,只进行指针改写（参数入口，允许隐藏类兄弟替换）
    public static void ensureSwapped(Object value) {
        ensureSwappedInternal(value, true);
    }

    public static void ensureSwappedSelf(Object value) {
        ensureSwappedInternal(value, false);
    }

    private static void ensureSwappedInternal(Object value, boolean allowHiddenSibling) {
        if (!(value instanceof Entity entity) || value instanceof Player || EntityKlassSwapper.isShadowed(entity)) {
            return;
        }
        if (!ZenithConfigs.CONFIG.isLoaded() || ZenithConfigs.ZENITH_CONFIG == null
            || !ConfigUtil.forceRemoval() || !ConfigUtil.swapKlass()) {
            return;
        }
        if (entity.getClass().isHidden() || IZenithEntityExtension.marked(entity)) {
            EntityKlassSwapper.swap(entity, allowHiddenSibling);
        }
    }

    private static void trySwapKlass(Entity entity, boolean allowHiddenSibling) {
        if (entity instanceof Player || EntityKlassSwapper.isShadowed(entity)) {
            return;
        }
        if (ConfigUtil.swapKlass()) {
            EntityKlassSwapper.swap(entity, allowHiddenSibling);
        }
    }
}
