package com.oceanscenery.zenith.hooks;

import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.util.ConfigUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class EntityMarkHook {
    private EntityMarkHook() {
    }

    public static boolean marked(Object value) {
        if (value instanceof Entity entity) {
            if (!ZenithConfigs.CONFIG.isLoaded() || ZenithConfigs.ZENITH_CONFIG == null || !ConfigUtil.forceRemoval()) {
                return false;
            }
            if (!(value instanceof Player) && entity.getClass().isHidden()) {
                return true;
            }
            return IZenithEntityExtension.marked(value);
        }
        return false;
    }
}
