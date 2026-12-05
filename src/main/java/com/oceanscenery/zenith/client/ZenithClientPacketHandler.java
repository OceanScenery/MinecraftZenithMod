package com.oceanscenery.zenith.client;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.mixin.accessor.ClientLevelAccessor;
import com.oceanscenery.zenith.mixin.accessor.EntityAccessor;
import com.oceanscenery.zenith.mixin.accessor.EntityLookupAccessor;
import com.oceanscenery.zenith.mixin.accessor.EntityTickListAccessor;
import com.oceanscenery.zenith.mixin.accessor.TransientEntitySectionManagerAccessor;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.server.packet.ZenithRemovalPacket;
import com.oceanscenery.zenith.util.ConfigUtil;
import com.oceanscenery.zenith.util.scanner.EntityRegistrations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Objects;

@EventBusSubscriber(modid = TheZenithMod.MOD_ID,value = Dist.CLIENT)
public final class ZenithClientPacketHandler {
    private static final EntityRegistrations.Cleanup registrations = new EntityRegistrations.Cleanup();

    private ZenithClientPacketHandler() {
    }

    public static boolean performRemoval(ZenithRemovalPacket packet, IPayloadContext context) {
        try {
            if (packet == null) {
                return false;
            }
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return false;
            }
            Entity entity = level.getEntity(packet.id());
            if (entity == null
                || ((EntityAccessor) entity).zenith$rawNetworkId() != packet.id()
                || !Objects.equals(IZenithEntityExtension.of(entity).zenith$rawId(), packet.uuid())) {
                entity = null;
                if (ConfigUtil.forceRemoval()) {
                    for (Entity visible : level.entitiesForRendering()) {
                        if (((EntityAccessor) visible).zenith$rawNetworkId() == packet.id()
                            && Objects.equals(IZenithEntityExtension.of(visible).zenith$rawId(), packet.uuid())) {
                            entity = visible;
                            break;
                        }
                    }
                }
                if (entity == null) {
                    return false;
                }
            }

            var state = IZenithEntityExtension.of(entity);
            boolean shouldRemove = !(entity instanceof Player) && ConfigUtil.forceRemoval();
            boolean marked = state.zenith$isAllReturn();
            if (marked && !shouldRemove) {
                return true;
            }
            boolean wasRemoving = state.zenith$inRemoval();
            if (shouldRemove) {
                state.zenith$setInRemoval(true);
            }
            try {
                if (shouldRemove) {
                    var client = (ClientLevelAccessor) level;
                    var manager = (TransientEntitySectionManagerAccessor) client.getEntityStorage();
                    registrations.begin(entity, packet.uuid(), client.zenith$tickingEntities(), manager.zenith$lookup(), manager.zenith$sections());
                }
                if ((!marked || shouldRemove) && level.getEntity(packet.id()) == entity) {
                    level.removeEntity(packet.id(), Entity.RemovalReason.DISCARDED);
                }
            } finally {
                try {
                    if (shouldRemove) {
                        finishClientRemoval(level, entity, packet);
                    }
                } finally {
                    state.zenith$setAllReturn(true);
                    if (shouldRemove) {
                        state.zenith$setInRemoval(wasRemoving);
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            TheZenithMod.LOGGER.error("Throwable happens when handling removal packet.", t);
            return false;
        }
    }

    //在客户端移除实体
    private static void finishClientRemoval(ClientLevel level, Entity entity, ZenithRemovalPacket packet) {
        var client = (ClientLevelAccessor) level;
        var manager = (TransientEntitySectionManagerAccessor) client.getEntityStorage();
        var lookup = manager.zenith$lookup();
        var sections = manager.zenith$sections();
        var accessor = (EntityAccessor) entity;
        BlockPos rawPos = accessor.zenith$rawBlockPosition();
        long key = SectionPos.asLong(rawPos != null ? rawPos : entity.blockPosition());
        var section = sections.getSection(key);

        boolean inById = lookup.getEntity(packet.id()) == entity;
        boolean inByUuid = lookup.getEntity(packet.uuid()) == entity;
        boolean inSection = section != null && section.getEntities().anyMatch(e -> e == entity);
        var tickList = (EntityTickListAccessor) client.zenith$tickingEntities();
        boolean inTicking = tickList.zenith$getActive().get(packet.id()) == entity
            || tickList.zenith$getPassive().get(packet.id()) == entity;
        if (!inById && !inByUuid && !inSection && !inTicking) {
            return;
        }

        if (section != null && section.remove(entity) && section.isEmpty()) {
            sections.remove(key);
        }
        accessor.zenith$setRemovalReason(Entity.RemovalReason.DISCARDED);
        accessor.zenith$setLevelCallback(EntityInLevelCallback.NULL);
        var callbacks = manager.zenith$callbacks();
        callbacks.onTickingEnd(entity);
        callbacks.onTrackingEnd(entity);
        callbacks.onDestroyed(entity);
        if (lookup.getEntity(packet.id()) == entity && lookup.getEntity(packet.uuid()) == entity) {
            lookup.remove(entity);
        } else {
            var lookupAccessor = (EntityLookupAccessor) lookup;
            if (lookup.getEntity(packet.id()) == entity) {
                lookupAccessor.zenith$getById().remove(packet.id());
            }
            if (lookup.getEntity(packet.uuid()) == entity) {
                lookupAccessor.zenith$byUuid().remove(packet.uuid());
            }
        }
    }

    /**
     * 每刻末尾尝试处理未成功受理的网络包
     */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        registrations.tick();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        registrations.clear();
    }
}
