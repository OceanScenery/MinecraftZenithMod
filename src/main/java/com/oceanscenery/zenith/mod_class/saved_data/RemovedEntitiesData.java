package com.oceanscenery.zenith.mod_class.saved_data;

import com.mojang.serialization.Codec;
import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.*;

@EventBusSubscriber(modid = TheZenithMod.MOD_ID)
public final class RemovedEntitiesData extends SavedData {
    private static final Codec<RemovedEntitiesData> CODEC = UUIDUtil.CODEC_SET.xmap(
        RemovedEntitiesData::new,
        data -> data.removed
    );

    private static final SavedDataType<RemovedEntitiesData> TYPE = new SavedDataType<>(
        TheZenithMod.loc("removed_entities"),
        RemovedEntitiesData::new,
        CODEC
    );

    private final Set<UUID> removed = new HashSet<>();
    private final Map<UUID, Long> blockedJoins = new HashMap<>();

    public RemovedEntitiesData() {
    }

    private RemovedEntitiesData(Set<UUID> uuids) {
        this.removed.addAll(uuids);
    }

    private static RemovedEntitiesData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static boolean record(ServerLevel level, UUID id) {
        RemovedEntitiesData data = get(level);
        if (!data.removed.add(id)) {
            return false;
        }
        data.setDirty();
        return true;
    }

    public static boolean contains(ServerLevel level, UUID id) {
        RemovedEntitiesData data = get(level);
        return data.removed.contains(id);
    }

    public static boolean contains(Level level, UUID id) {
        if (level instanceof ServerLevel serverLevel) {
            return contains(serverLevel, id);
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof LivingEntity living)
            || living instanceof Player) {
            return;
        }
        if (!IZenithEntityExtension.of(living).zenith$isAllReturn()) {
            return;
        }
        event.setCanceled(true);
    }
}
