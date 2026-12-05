package com.oceanscenery.zenith.mod_class.item;

import com.oceanscenery.zenith.mod_class.attachment.ZenithSlot;
import com.oceanscenery.zenith.registry.ZenithAttachments;
import com.oceanscenery.zenith.util.AttachmentUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

public final class ZenithUpgradeItem extends Item {
    public ZenithUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public @NonNull InteractionResult use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ZenithSlot slot = AttachmentUtil.getSlot(player);
        if (slot.valid()) {
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer) {
            player.setData(
                ZenithAttachments.ZENITH_SLOT,
                ZenithSlot.Builder.of()
                    .valid(true).build()
            );
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
