package com.oceanscenery.zenith.mixin;

import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.util.ConfigUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelTickMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void zenith$skipRemovedEntity(Entity entity, CallbackInfo ci) {
        if (IZenithEntityExtension.of(entity).zenith$hasRemovalMark() && ConfigUtil.forceRemoval()) {
            ci.cancel();
        }
    }

    @Inject(method = "tickPassenger", at = @At("HEAD"), cancellable = true)
    private void zenith$skipRemovedPassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
        if (IZenithEntityExtension.of(passenger).zenith$hasRemovalMark() && ConfigUtil.forceRemoval()) {
            ci.cancel();
        }
    }
}
