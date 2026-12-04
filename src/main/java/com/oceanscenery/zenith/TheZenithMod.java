package com.oceanscenery.zenith;

import com.mojang.logging.LogUtils;
import com.oceanscenery.agent.ZenithAgentCallback;
import com.oceanscenery.agent.ZenithAgentInstaller;
import com.oceanscenery.zenith.registry.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(TheZenithMod.MOD_ID)
public class TheZenithMod {
    public static boolean TERRA_LOADED = false;
    public static final String MOD_ID = "the_zenith_sword";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static ResourceLocation loc(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public TheZenithMod(IEventBus modEventBus, ModContainer modContainer) {
        TERRA_LOADED = ModList.get().isLoaded("confluence");
        ZenithAgentCallback.preload();
        ZenithAgentInstaller.install();
        ZenithDataComponents.DATA_COMPONENTS.register(modEventBus);
        modContainer.registerConfig(ModConfig.Type.SERVER, ZenithConfigs.CONFIG);
        ZenithItems.ITEMS.register(modEventBus);
        ZenithCreativeTab.CREATIVE_TAB.register(modEventBus);
        ZenithEntities.ENTITIES.register(modEventBus);
        ZenithEntityDataSerializers.MOD_ENTITY_DATA_SERIALIZER.register(modEventBus);
        ZenithAttachments.ATTACHMENTS.register(modEventBus);
    }
}