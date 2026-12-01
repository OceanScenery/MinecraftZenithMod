package com.oceanscenery.zenith.zenith_class.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class ZenithClientConfig {
    public static final String SIZE_OF_HANDHELD_ZENITH_EN =
        "Scales the held Zenith Sword model in first and third person. A value of 1 keeps the default size.";
    public static final String SIZE_OF_HANDHELD_ZENITH_ZH =
        "调整第一人称和第三人称下手持天顶剑的模型大小。设为 1 时使用默认大小。";
    public final ForgeConfigSpec.BooleanValue RENDER_OFFSET;
    public final ForgeConfigSpec.DoubleValue TRAIL_ANGLE;
    public final ForgeConfigSpec.BooleanValue BLOCK_INTERACTION;
    public final ForgeConfigSpec.DoubleValue handheldZenithSize;

    public ZenithClientConfig(ForgeConfigSpec.Builder builder) {
        builder.comment("渲染设置").push("render");
        RENDER_OFFSET = builder.comment("lower the sword's trail by one block").define("render_offset", true);
        TRAIL_ANGLE = builder.comment("define the trail's length(360 means full round)").defineInRange("trail_angle", 120.0, 80.0, 200.0);
        handheldZenithSize = builder.comment(SIZE_OF_HANDHELD_ZENITH_EN).defineInRange("handheld_zenith_size", 1, 0.5, 10);
        builder.pop();
        builder.comment("交互设置").push("interaction");
        BLOCK_INTERACTION = builder.comment("enable block interaction").define("block_interaction", true);
    }
}
