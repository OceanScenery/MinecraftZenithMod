package com.oceanscenery.zenith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.oceanscenery.zenith.registry.ZenithDamageTypes;
import com.oceanscenery.zenith.util.ConfigUtil;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LootPool.class)
public class LootPoolMixin {
    @ModifyExpressionValue(
        method = "addRandomItems",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition;test(Ljava/lang/Object;)Z"
        ),
        require = 0
    )
    private boolean zenith$bypassConditionOnZenith(boolean original, @Local(argsOnly = true) LootContext context) {
        if (!original && context.hasParameter(LootContextParams.DAMAGE_SOURCE)) {
            var source = context.getOptional(LootContextParams.DAMAGE_SOURCE);
            if (source != null && ConfigUtil.forceRemoval()
                && (source.is(ZenithDamageTypes.ZENITH) || source.is(ZenithDamageTypes.ZENITH_KNOCKBACK))) {
                return true;
            }
        }
        return original;
    }
}
