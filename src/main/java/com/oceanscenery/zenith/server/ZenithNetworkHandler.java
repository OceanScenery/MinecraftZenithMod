package com.oceanscenery.zenith.server;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.client.ZenithClientPacketHandler;
import com.oceanscenery.zenith.client.packet.ZenithSendPickedEntityInfPacket;
import com.oceanscenery.zenith.mixin.accessor.EntityAccessor;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.server.packet.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = TheZenithMod.MOD_ID)
public class ZenithNetworkHandler {
    public static final String resource = TheZenithMod.MOD_ID + "-network";

    @SubscribeEvent
    public static void registerPackets(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar register = event.registrar(resource);

        register.playToServer(
            CycleZenithDefaultDistancePacket.TYPE,
            CycleZenithDefaultDistancePacket.STREAM_CODEC,
            (payload, context)
                -> context.enqueueWork(() -> CycleZenithDefaultDistancePacket.handle(payload, context))
        );

        register.playToServer(
            CycleAttackModePacket.TYPE,
            CycleAttackModePacket.STREAM_CODEC,
            (payload, context)
                -> context.enqueueWork(() -> CycleAttackModePacket.handle(payload, context))
        );

        register.playToServer(
            ZenithAttackPacket.TYPE,
            ZenithAttackPacket.STREAM_CODEC,
            (payload, context)
                -> context.enqueueWork(() -> ZenithAttackPacket.handle(payload, context))
        );

        register.playToServer(
            ToggleBlacklistPacket.TYPE,
            ToggleBlacklistPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(
                () -> ToggleBlacklistPacket.handle(payload, context)
            )
        );

        register.playToServer(
            ZenithUpdatePickedEntityQuestPacket.TYPE,
            ZenithUpdatePickedEntityQuestPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(
                () -> ZenithUpdatePickedEntityQuestPacket.handle(payload, context)
            )
        );

        register.playToServer(
            ToggleZenithSlotOpenStatePacket.TYPE,
            ToggleZenithSlotOpenStatePacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ToggleZenithSlotOpenStatePacket.handle(payload, context))
        );

        register.playToServer(
            SetZenithGhostConfigPacket.TYPE,
            SetZenithGhostConfigPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> SetZenithGhostConfigPacket.handle(payload, context))
        );

        register.playToClient(
            ZenithSendPickedEntityInfPacket.TYPE,
            ZenithSendPickedEntityInfPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(
                () -> ZenithSendPickedEntityInfPacket.handle(payload, context)
            )
        );

        register.playToClient(
            ZenithRemovalPacket.TYPE,
            ZenithRemovalPacket.STREAM_CODEC,
            (zenithRemovalPacket, iPayloadContext) -> iPayloadContext.enqueueWork(
                () -> ZenithClientPacketHandler.performRemoval(zenithRemovalPacket, iPayloadContext)
            )
        );
    }

    public static void sendToServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }

    public static void syncForcedRemoval(Entity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        try {
            var rawId = IZenithEntityExtension.of(entity).zenith$rawId();
            if (rawId == null) {
                rawId = entity.getUUID();
            }
            if (rawId == null) {
                return;
            }
            PacketDistributor.sendToPlayersInDimension(
                (ServerLevel) entity.level(),
                new ZenithRemovalPacket(((EntityAccessor) entity).zenith$rawNetworkId(), rawId)
            );
        } catch (Exception e) {
            TheZenithMod.LOGGER.error("This exception is not expected to happen.", e);
        }
    }
}
