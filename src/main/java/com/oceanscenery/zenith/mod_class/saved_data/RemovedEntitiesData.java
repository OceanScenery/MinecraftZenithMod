package com.oceanscenery.zenith.mod_class.saved_data;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.mod_class.entity.ZenithProjectile;
import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.util.ConfigUtil;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.NotNull;

import java.util.*;

@EventBusSubscriber(modid = TheZenithMod.MOD_ID)
public final class RemovedEntitiesData extends SavedData {
    private final Set<UUID> removed = new HashSet<>();
    private final Map<UUID, Long> blockedJoins = new HashMap<>();

    private static RemovedEntitiesData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(RemovedEntitiesData::new, RemovedEntitiesData::load, DataFixTypes.LEVEL),
            "the_zenith_sword_removed_entities"
        );
    }

    public static RemovedEntitiesData load(CompoundTag tag, HolderLookup.Provider provider) {
        RemovedEntitiesData data = new RemovedEntitiesData();
        long[] ids = tag.getLongArray("UUIDs");
        for (int i = 0; i + 1 < ids.length; i += 2) {
            data.removed.add(new UUID(ids[i], ids[i + 1]));
        }
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag compoundTag, HolderLookup.@NotNull Provider provider) {
        long[] ids = new long[removed.size() * 2];
        int i = 0;
        for (UUID id : removed) {
            ids[i++] = id.getMostSignificantBits();
            ids[i++] = id.getLeastSignificantBits();
        }
        compoundTag.putLongArray("UUIDs", ids);
        return compoundTag;
    }

    public static boolean record(ServerLevel level, UUID id) {
        if (id == null) {
            return false;
        }
        RemovedEntitiesData data = get(level);
        if (!data.removed.add(id)) {
            return false;
        }
        data.setDirty();
        return true;
    }

    public static boolean contains(ServerLevel level, UUID id) {
        RemovedEntitiesData data = get(level);
        if (ZenithConfigs.CONFIG.isLoaded() && !ConfigUtil.forceRemoval()) {
            if (!data.removed.isEmpty()) {
                data.removed.clear();
                data.setDirty();
            }
            return false;
        }
        return id != null && data.removed.contains(id);
    }

    public static boolean contains(Level level, UUID id) {
        if (level instanceof ServerLevel serverLevel) {
            return contains(serverLevel, id);
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level)
            || entity instanceof Player
            || entity instanceof ZenithProjectile) {
            return;
        }
        if (ZenithConfigs.CONFIG.isLoaded() && !ConfigUtil.forceRemoval()) {
            RemovedEntitiesData.contains(level, IZenithEntityExtension.of(entity).zenith$rawId());
            return;
        }
        if (!IZenithEntityExtension.of(entity).zenith$isAllReturn()) {
            return;
        }
        event.setCanceled(true);
    }
}
