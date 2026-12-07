package com.oceanscenery.zenith.client;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.client.packet.SyncZenithMarkPacket;
import com.oceanscenery.zenith.client.packet.SyncZenithSlotPacket;
import com.oceanscenery.zenith.event.CapabilitiesHandler;
import com.oceanscenery.zenith.mixin.accessor.ClientLevelAccessor;
import com.oceanscenery.zenith.mixin.accessor.EntityAccessor;
import com.oceanscenery.zenith.mixin.accessor.EntityLookupAccessor;
import com.oceanscenery.zenith.mixin.accessor.EntityTickListAccessor;
import com.oceanscenery.zenith.mixin.accessor.TransientEntitySectionManagerAccessor;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.util.ConfigUtil;
import com.oceanscenery.zenith.util.scanner.EntityRegistrations;
import com.oceanscenery.zenith.mod_class.capabilities.cap_interface.IZenithHealthMark;
import com.oceanscenery.zenith.mod_class.capabilities.cap_interface.IZenithHitMark;
import com.oceanscenery.zenith.mod_class.capabilities.cap_interface.IZenithSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = TheZenithMod.MOD_ID, value = Dist.CLIENT)
public final class ZenithClientPacketHandler {

    private static final String KEY_SLOT = "slot:";
    private static final String KEY_MARK_HIT = "mark:hit:";
    private static final String KEY_MARK_HEALTH = "mark:health:";
    private static final String KEY_PICKED = "picked:";
    private static final EntityRegistrations.Cleanup registrations = new EntityRegistrations.Cleanup();

    private ZenithClientPacketHandler() {
    }

    public static void updateZenithSlot(SyncZenithSlotPacket packet) {
        if (tryApplySlot(packet)) {
            return;
        }
        PendingSync.enqueue(
            KEY_SLOT + packet.playerId(),
            PendingSync.DEFAULT_DROP_TIME,
            level -> tryApplySlot(packet)
        );
    }

    public static void handleZenithMarkPacket(SyncZenithMarkPacket packet) {
        if (packet.type() != 0 && packet.type() != 1 && packet.type() != SyncZenithMarkPacket.FORCED_REMOVAL) {
            return;
        }

        String key = (packet.type() == SyncZenithMarkPacket.FORCED_REMOVAL ? "forcedRemoval:"
            : packet.type() == 0 ? KEY_MARK_HIT : KEY_MARK_HEALTH) + packet.entityUuid();
        if (tryApplyMark(packet, true)) {
            return;
        }
        long lifetime = packet.type() == SyncZenithMarkPacket.FORCED_REMOVAL
            ? PendingSync.SHORT_DROP_TIME : PendingSync.DEFAULT_DROP_TIME;
        PendingSync.enqueue(key, lifetime, level -> tryApplyMark(packet, false));
    }

    public static void handleEntityInfPacket(int entityId, boolean inList) {
        if (tryApplyPicked(entityId, inList)) {
            return;
        }
        PendingSync.enqueue(
            KEY_PICKED + entityId,
            PendingSync.SHORT_DROP_TIME,
            level -> tryApplyPicked(entityId, inList)
        );
    }

    private static boolean tryApplySlot(SyncZenithSlotPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }

        Player player = level.getPlayerByUUID(packet.playerId());
        if (player == null) {
            return false;
        }

        IZenithSlot slot = CapabilitiesHandler.getSlot(player);
        if (slot == null) {
            return false;
        }

        slot.setDistance(packet.distance());
        slot.setMode(packet.mode());
        slot.setValid(packet.valid());
        slot.toggle(current -> packet.open());
        return true;
    }

    @SubscribeEvent
    public static void onClientPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        Player oldPlayer = event.getOldPlayer();
        Player newPlayer = event.getNewPlayer();
        if (oldPlayer == null || newPlayer == null) {
            return;
        }

        oldPlayer.reviveCaps();
        IZenithSlot from = CapabilitiesHandler.getSlot(oldPlayer);
        IZenithSlot to = CapabilitiesHandler.getSlot(newPlayer);
        if (from == null || to == null) {
            return;
        }

        to.setDistance(from.getDistance());
        to.setMode(from.getMode());
        to.setValid(from.valid());
        to.toggle(current -> from.open());
    }

    private static boolean tryApplyMark(SyncZenithMarkPacket packet, boolean firstAttempt) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }

        Entity entity = level.getEntity(packet.entityId());
        boolean forced = packet.type() == SyncZenithMarkPacket.FORCED_REMOVAL;
        if (entity == null || !packet.entityUuid().equals(forced ? IZenithEntityExtension.of(entity).zenith$rawId() : entity.getUUID())) {
            if (firstAttempt && packet.type() == SyncZenithMarkPacket.FORCED_REMOVAL && ConfigUtil.forceRemoval()) {
                for (Entity visible : level.entitiesForRendering()) {
                    if (((EntityAccessor) visible).zenith$rawNetworkId() == packet.entityId()
                        && packet.entityUuid().equals(IZenithEntityExtension.of(visible).zenith$rawId())) {
                        return apply(visible, packet);
                    }
                }
            }
            return false;
        }

        return apply(entity, packet);
    }

    private static boolean tryApplyPicked(int entityId, boolean inList) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }

        if (entityId < 0 || level.getEntity(entityId) == null) {
            return false;
        }

        RenderEntityTip.serverBackId = entityId;
        RenderEntityTip.canAttack = !inList;
        return true;
    }

    private static boolean apply(Entity entity, SyncZenithMarkPacket packet) {
        if (packet.type() == SyncZenithMarkPacket.FORCED_REMOVAL) {
            var state = IZenithEntityExtension.of(entity);
            ClientLevel level = Minecraft.getInstance().level;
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
                    registrations.begin(entity, packet.entityUuid(), client.zenith$tickingEntities(), manager.zenith$lookup(), manager.zenith$sections());
                }
                if ((!marked || shouldRemove) && level.getEntity(packet.entityId()) == entity) {
                    level.removeEntity(packet.entityId(), Entity.RemovalReason.DISCARDED);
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
        }
        if (packet.type() == SyncZenithMarkPacket.HIT_MARK) {
            IZenithHitMark cap = CapabilitiesHandler.getHitMark(entity);
            if (cap == null) {
                return false;
            }
            if (packet.startTime() < cap.startTime()) {
                return true;
            }
            cap.set(packet.startTime(), packet.endTime(), packet.flag());
            return true;
        } else {
            IZenithHealthMark mark = CapabilitiesHandler.getHealth(entity);
            if (mark == null) {
                return false;
            }
            mark.set(packet.value(), packet.flag());
            return true;
        }
    }

    //在客户端移除实体
    private static void finishClientRemoval(ClientLevel level, Entity entity, SyncZenithMarkPacket packet) {
        var client = (ClientLevelAccessor) level;
        var manager = (TransientEntitySectionManagerAccessor) client.getEntityStorage();
        var lookup = manager.zenith$lookup();
        var sections = manager.zenith$sections();
        var accessor = (EntityAccessor) entity;
        BlockPos rawPos = accessor.zenith$rawBlockPosition();
        long key = SectionPos.asLong(rawPos != null ? rawPos : entity.blockPosition());
        var section = sections.getSection(key);

        boolean inById = lookup.getEntity(packet.entityId()) == entity;
        boolean inByUuid = lookup.getEntity(packet.entityUuid()) == entity;
        boolean inSection = section != null && section.getEntities().anyMatch(e -> e == entity);
        var tickList = (EntityTickListAccessor) client.zenith$tickingEntities();
        boolean inTicking = tickList.zenith$getActive().get(packet.entityId()) == entity
            || tickList.zenith$getPassive().get(packet.entityId()) == entity;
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
        if (lookup.getEntity(packet.entityId()) == entity && lookup.getEntity(packet.entityUuid()) == entity) {
            lookup.remove(entity);
        } else {
            var lookupAccessor = (EntityLookupAccessor) lookup;
            if (lookup.getEntity(packet.entityId()) == entity) {
                lookupAccessor.zenith$getById().remove(packet.entityId());
            }
            if (lookup.getEntity(packet.entityUuid()) == entity) {
                lookupAccessor.zenith$byUuid().remove(packet.entityUuid());
            }
        }
    }

    /**
     * 每刻末尾尝试处理未成功受理的网络包
     */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        PendingSync.tryFlush();
        registrations.tick();
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        PendingSync.tryFlush();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PendingSync.clear();
        registrations.clear();
    }
}
