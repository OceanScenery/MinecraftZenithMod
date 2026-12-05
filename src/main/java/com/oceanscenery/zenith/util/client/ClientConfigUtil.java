package com.oceanscenery.zenith.util.client;

import com.oceanscenery.zenith.registry.ZenithConfigs;

public final class ClientConfigUtil {
    private ClientConfigUtil() {
    }

    public static boolean renderOffset() {
        return ZenithConfigs.ZENITH_CLIENT_CONFIG.RENDER_OFFSET.get();
    }

    public static double trailAngle() {
        return ZenithConfigs.ZENITH_CLIENT_CONFIG.TRAIL_ANGLE.get();
    }

    public static boolean interaction() {
        return ZenithConfigs.ZENITH_CLIENT_CONFIG.BLOCK_INTERACTION.get();
    }

    public static float zenithSize() {
        return ZenithConfigs.ZENITH_CLIENT_CONFIG.handheldZenithSize.get().floatValue();
    }
}
