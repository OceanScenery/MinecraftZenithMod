package com.oceanscenery.zenith.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.mixin_extension.IZenithItemRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void zenith$skipShouldRender(
        Entity entity, Frustum culler, double camX, double camY, double camZ, float partialTick, CallbackInfoReturnable<Boolean> cir) {
        if (entity != null && IZenithEntityExtension.of(entity).zenith$isAllReturn()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void zenith$markRenderState(
        Entity entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderState state = cir.getReturnValue();
        if (entity != null && state != null && IZenithEntityExtension.of(entity).zenith$isAllReturn()) {
            IZenithItemRenderState.of(state).zenith$setEntityAllReturn(true);
        }
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void zenith$skipRender(
        EntityRenderState renderState, CameraRenderState camera, double x, double y, double z,
        PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CallbackInfo ci) {
        if (renderState != null && IZenithItemRenderState.of(renderState).zenith$entityAllReturn()) {
            ci.cancel();
        }
    }
}
