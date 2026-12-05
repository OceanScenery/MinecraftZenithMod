package com.oceanscenery.zenith.util;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.registry.ZenithConfigs;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.fml.ModList;

import static net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID;
import static net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID;

public class ConfigUtil {
    public static float healthPercentage() {
        return ZenithConfigs.ZENITH_CONFIG.percentage_damage_factor.get().floatValue();
    }

    public static boolean shouldKnock() {
        return !ZenithConfigs.ZENITH_CONFIG.disable_knockback.get();
    }

    public static double ensuredDamage(boolean forPlayer) {
        return forPlayer ?
            ZenithConfigs.ZENITH_CONFIG.ensured_damage_for_player.get()
            : ZenithConfigs.ZENITH_CONFIG.ensured_damage_for_non_player.get();
    }

    public static double ensuredDamageFor(Entity entity) {
        if (ConfigUtil.bypass()) {
            return 1;
        }
        return ensuredDamage(entity instanceof Player);
    }

    public static double defaultDamage() {
        return ZenithConfigs.ZENITH_CONFIG.default_damage.get();
    }

    public static double attackSpeed(boolean shadow) {
        if (!shadow) {
            return ModList.get().isLoaded("bettercombat") ? -2.4 : 30;
        } else {
            return ModList.get().isLoaded("bettercombat") ? 6 : 30;
        }
    }

    public static double rangedFactor() {
        return ZenithConfigs.ZENITH_CONFIG.ranged_damage_factor.get();
    }

    public static boolean sortFarest() {
        return ZenithConfigs.ZENITH_CONFIG.sort_farest.get();
    }

    public static boolean bypass() {
        return ZenithConfigs.ZENITH_CONFIG.enable_bypass_invulnerable.get();
    }

    public static boolean attackItem() {
        return ZenithConfigs.ZENITH_CONFIG.enable_attack_item.get();
    }

    public static double percentage() {
        return ZenithConfigs.ZENITH_CONFIG.percentage_damage_factor.get();
    }

    public static boolean terraModifier() {
        return ZenithConfigs.ZENITH_CONFIG.enable_terra_damage_modifier.get();
    }

    public static boolean forceRemoval() {
        return ZenithConfigs.ZENITH_CONFIG.forceRemoval.get();
    }

    public static boolean scan() {
        return ZenithConfigs.ZENITH_CONFIG.scanContainer.get();
    }

    public static boolean swapKlass() {
        return ZenithConfigs.ZENITH_CONFIG.replaceEntityClassPointer.get();
    }

    public static boolean rescanStaticEntityContainers() {
        return ZenithConfigs.ZENITH_CONFIG.rescanStaticEntityContainers.get();
    }

    public static boolean interceptNonEntityMethods() {
        return ZenithConfigs.ZENITH_CONFIG.interceptNonEntityMethods.get();
    }

    public static ItemAttributeModifiers defaultAttributeModifiersByConfig() {
        if (!ZenithConfigs.CONFIG.isLoaded() || ZenithConfigs.ZENITH_CONFIG == null) {
            return ItemAttributeModifiers.EMPTY;
        }
        return ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_ID,
                defaultDamage() * ((TheZenithMod.TERRA_LOADED && terraModifier()) ? 24 : 1
                ), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(
                    BASE_ATTACK_SPEED_ID,
                    attackSpeed(false),
                    AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND
            )
            .build();
    }

    public static void rethrowUnlessRemove(RuntimeException failure) {
        try {
            if (ZenithConfigs.CONFIG.isLoaded() && forceRemoval()) {
                return;
            }
        } catch (IllegalStateException | NullPointerException ignored) {
        }
        throw failure;
    }

    public static boolean redirectDamageAction(
        LivingEntity livingVictim, float prevCheckedHealth, float postCheckedHealth, float damage, DamageSource source
    ) {
        if (forceRemoval()) {
            return DamageHandler.decideDeath(livingVictim, prevCheckedHealth, postCheckedHealth, damage, source);
        } else {
            AttachmentUtil.addDamageMark(livingVictim, prevCheckedHealth, postCheckedHealth, damage, source);
            return false;
        }
    }
}
