package com.oceanscenery.zenith.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.oceanscenery.zenith.registry.ZenithItems;
import com.oceanscenery.zenith.util.ObjectUtil;
import com.oceanscenery.zenith.util.client.ClientConfigUtil;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class ItemInHandRendererMixin {
    @Inject(
        method = "submitArmWithItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
        )
    )
    private void zenith$scaleFirstPersonZenith(
        PlayerRenderState playerState,
        FirstPersonHandsAndItemsRenderState handsState,
        float partialTicks,
        float pitch,
        InteractionHand hand,
        float swingProgress,
        ItemStack itemStack,
        float equippedProgress,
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
