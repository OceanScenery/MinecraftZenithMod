package com.oceanscenery.zenith.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.oceanscenery.zenith.registry.ZenithItems;
import com.oceanscenery.zenith.util.ObjectUtil;
import com.oceanscenery.zenith.util.client.ClientConfigUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public class ItemInHandLayerMixin {
    @Inject(
        method = "submitArmWithItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
        )
    )
    private void zenith$scaleThirdPersonZenith(
        ArmedEntityRenderState state,
        ItemStackRenderState itemState,
        ItemStack itemStack,
        HumanoidArm arm,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        int lightCoords,
        CallbackInfo ci
    ) {
        if (!ObjectUtil.checkNonNull(poseStack, itemStack)) {
            return;
        }
        if (itemStack.is(ZenithItems.ZENITH.get())) {
            float size = ClientConfigUtil.zenithSize();
            if (size != 1f) {
                poseStack.scale(size, size, size);
            }
        }
    }
}
