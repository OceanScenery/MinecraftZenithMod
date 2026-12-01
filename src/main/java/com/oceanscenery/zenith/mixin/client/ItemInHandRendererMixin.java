package com.oceanscenery.zenith.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.oceanscenery.zenith.event.CapabilitiesHandler;
import com.oceanscenery.zenith.registry.ZenithItems;
import com.oceanscenery.zenith.util.ObjectUtil;
import com.oceanscenery.zenith.util.client.ClientConfigUtil;
import com.oceanscenery.zenith.zenith_class.capabilities.cap_interface.IZenithSlot;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @ModifyVariable(
        method = "renderArmWithItem",
        at = @At("HEAD"),
        argsOnly = true,
        index = 6,
        require = 0
    )
    private ItemStack zenith$renderArmWithItem(
        ItemStack origin, @Local(argsOnly = true, ordinal = 0) AbstractClientPlayer player,
        @Local(argsOnly = true, ordinal = 0) InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return origin;
        }
        IZenithSlot slot = CapabilitiesHandler.getSlot(player);
        if (slot != null && slot.open()) {
            return slot.get();
        }
        return origin;
    }

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void zenith$renderItem$head(
        LivingEntity living, ItemStack stack, ItemDisplayContext context, boolean b,
        PoseStack poseStack, MultiBufferSource bufferSource, int i, CallbackInfo ci) {

        if (!ObjectUtil.checkNonNull(poseStack, stack)) {
            return;
        }
        if (!ObjectUtil.referMatchAny(
            context, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
        )) {
            return;
        }

        if (stack.is(ZenithItems.ZENITH.get())) {
            float size = ClientConfigUtil.zenithSize();
            if (size != 1f) {
                poseStack.scale(size, size, size);
            }
        }
    }
}
