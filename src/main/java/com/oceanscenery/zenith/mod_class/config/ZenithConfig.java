package com.oceanscenery.zenith.mod_class.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class ZenithConfig {
    public static final String FORCE_REMOVAL_DESCRIPTION_CH = "若为true，则天顶剑攻击在敌方血量降至0时(或者伤害无效时)会以较为激进的手段移除敌人并生成掉落物,此过程可能不稳定或者产生多倍掉落物,如果你遇到了问题,请关闭此选项";
    public static final String FORCE_REMOVAL_DESCRIPTION_EN = "If true, the Zenith Sword aggressively removes enemies and generates loot when their health reaches 0 or an attack deals no effective damage. This may be unstable or cause loot to drop multiple times. Turn this option off if you encounter problems.";
    public static final String CONTAINER_SCAN_EN = "Scan other mods' static containers to find attack targets in force-removal mode and clean up references to removed entities. This may cause noticeable stuttering in large modpacks.";
    public static final String CONTAINER_SCAN_CH = "扫描其他模组的静态容器，为强制移除模式补充索敌目标，并清理被移除实体的登记引用。大型整合包中开启此项可能造成明显卡顿。";
    public static final String RESCAN_STATIC_ENTITY_CONTAINERS_DESCRIPTION_EN = "When container scanning is enabled, periodically rescan other mods' static containers after forced removal to clean up references to entities that were registered again. This may cause stuttering.";
    public static final String RESCAN_STATIC_ENTITY_CONTAINERS_DESCRIPTION_CH = "开启容器扫描后，强制移除时会定期复扫其他模组的静态容器，清理重新登记的实体引用。开启此项可能造成卡顿。";
    public static final String REPLACE_ENTITY_CLASS_POINTER_EN = "Controls whether forced removal replaces the target entity's class pointer.";
    public static final String REPLACE_ENTITY_CLASS_POINTER_CH = "控制强制移除时是否替换目标实体的类指针。";
    public static final String INTERCEPT_NON_ENTITY_METHODS_EN = "Controls whether forced removal intercepts non-entity methods that accept a marked entity as an argument. Turn this off if you encounter crashes with other mods.";
    public static final String INTERCEPT_NON_ENTITY_METHODS_CH = "控制强制移除时是否拦截接收被标记实体作为参数的非实体类方法。若与其他模组冲突或崩溃，请关闭此选项。";
    public final ForgeConfigSpec.DoubleValue ensured_damage_for_non_player;
    public final ForgeConfigSpec.DoubleValue ensured_damage_for_player;
    public final ForgeConfigSpec.DoubleValue default_damage;
    public final ForgeConfigSpec.DoubleValue ranged_damage_factor;
    public final ForgeConfigSpec.BooleanValue sort_farest;
    public final ForgeConfigSpec.BooleanValue disable_knockback;
    public final ForgeConfigSpec.BooleanValue enable_bypass_invulnerable;
    public final ForgeConfigSpec.BooleanValue enable_attack_item;
    public final ForgeConfigSpec.BooleanValue enable_terra_damage_modifier;
    public final ForgeConfigSpec.DoubleValue percentage_damage_factor;
    public final ForgeConfigSpec.BooleanValue forceRemoval;
    public final ForgeConfigSpec.BooleanValue scanContainer;
    public final ForgeConfigSpec.BooleanValue rescanStaticEntityContainers;
    public final ForgeConfigSpec.BooleanValue replaceEntityClassPointer;
    public final ForgeConfigSpec.BooleanValue interceptNonEntityMethods;

    public ZenithConfig(ForgeConfigSpec.Builder builder) {
        builder.comment("combat").push("attack_damage");
        ensured_damage_for_non_player = builder.comment("minimum damage ratio for non-player (0.0-1.0), damage will be raised to this ratio of original damage if lower").defineInRange("ensured_damage_for_non_player", 0.2f, 0f, 1f);
        ensured_damage_for_player = builder.comment("minimum damage ratio for player (0.0-1.0), damage will be raised to this ratio of original damage if lower").defineInRange("ensured_damage_for_player", 0.1f, 0f, 1f);
        default_damage = builder.comment("the default attribute-attack_damage of the item").defineInRange("default_damage", 8, 0, Float.MAX_VALUE);
        ranged_damage_factor = builder.comment("final ranged damage would be initial damage*this factor").defineInRange("ranged_damage_factor", 0.1, 0.0, 1.0);
        sort_farest = builder.comment("whether to sort farest enemy or nearest").define("sort_farest", true);
        disable_knockback = builder.comment("whether to disable knockback").define("disable_knockback", true);
        enable_bypass_invulnerable = builder.comment("Set guaranteed damage to 100%.").define("enable_bypass_invulnerable", false);
        enable_attack_item = builder.comment("whether to attack item or xp orb in \"all\" mode").define("enable_attack_item", false);
        enable_terra_damage_modifier = builder.comment("whether to enable the attack boost when mod \"confluence\" is loaded").define("enable_terra_damage_modifier", true);
        percentage_damage_factor = builder.comment("determines the percentage of the enemy’s max health dealt as bonus damage on attack").defineInRange("percentage_damage_factor", 0.01f, 0f, 1f);
        builder.pop();

        builder.comment("Removal options").translation("the_zenith_sword.configuration.entity_removal").push("entity_removal");
        forceRemoval = builder.comment(FORCE_REMOVAL_DESCRIPTION_EN).define("invalid_damage_action", false);
        scanContainer = builder.comment(CONTAINER_SCAN_EN).define("scan_container", false);
        rescanStaticEntityContainers = builder.comment(RESCAN_STATIC_ENTITY_CONTAINERS_DESCRIPTION_EN).define("rescan_static_entity_containers", false);
        replaceEntityClassPointer = builder.comment(REPLACE_ENTITY_CLASS_POINTER_EN).define("replace_entity_class_pointer", true);
        interceptNonEntityMethods = builder.comment(INTERCEPT_NON_ENTITY_METHODS_EN).define("intercept_non_entity_methods", true);
        builder.pop();
    }
}
