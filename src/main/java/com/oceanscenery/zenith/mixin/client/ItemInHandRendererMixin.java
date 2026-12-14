package com.oceanscenery.zenith.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.oceanscenery.zenith.registry.ZenithItems;
import com.oceanscenery.zenith.util.AttachmentUtil;
import com.oceanscenery.zenith.util.ObjectUtil;
import com.oceanscenery.zenith.util.client.ClientConfigUtil;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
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
        name = "itemStack")
    private ItemStack zenith$renderArmWithItem(ItemStack origin, @Local(argsOnly = true, name = "player") AbstractClientPlayer player
        , @Local(argsOnly = true, name = "hand") InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return origin;
        }
        if(AttachmentUtil.getSlot(player).open()){
            return AttachmentUtil.getSlot(player).shadow();
        }
        return origin;
    }

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void zenith$renderItem$head(
        LivingEntity mob, ItemStack itemStack, ItemDisplayContext type,
        PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {

        if (!ObjectUtil.checkNonNull(poseStack, itemStack)) {
            return;
        }
        if (!ObjectUtil.referMatchAny(
            type, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
        )) {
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
