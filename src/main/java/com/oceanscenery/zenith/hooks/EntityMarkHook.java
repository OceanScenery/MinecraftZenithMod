package com.oceanscenery.zenith.hooks;

import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.util.ConfigUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class EntityMarkHook {
    private EntityMarkHook() {
    }

    public static boolean marked(Object value) {
        if (!ConfigUtil.forceRemoval()) {
            return false;
        }
        if (value instanceof Entity entity && !(value instanceof Player) && entity.getClass().isHidden()) {
            return true;
        }
        return IZenithEntityExtension.marked(value);
    }
}
