package com.oceanscenery.zenith.data_gen;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.registry.ZenithDamageTypes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.world.damagesource.DamageEffects;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DeathMessageType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.data.event.GatherDataEvent;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

@EventBusSubscriber
public class MainProvider {
    @SubscribeEvent
    public static void generate(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput packOutput = generator.getPackOutput();
        CompletableFuture<HolderLookup.Provider> lookupProvider = event.getLookupProvider();
        ExistingFileHelper fileHelper = event.getExistingFileHelper();

        DatapackBuiltinEntriesProvider datapackProvider = new DatapackBuiltinEntriesProvider(
            packOutput,
            lookupProvider,
            new RegistrySetBuilder()
                .add(Registries.DAMAGE_TYPE, bootstrap -> {
                    bootstrap.register(
                        ZenithDamageTypes.ZENITH,
                        new DamageType(
                            "player",
                            DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                            0.1f,
                            DamageEffects.HURT,
                            DeathMessageType.DEFAULT
                        )
                    );
                    bootstrap.register(
                        ZenithDamageTypes.ZENITH_KNOCKBACK,
                        new DamageType(
                            "player",
                            DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                            0.1f,
                            DamageEffects.HURT,
                            DeathMessageType.DEFAULT
                        )
                    );
                }),
            Set.of(TheZenithMod.MOD_ID)
        );
        generator.addProvider(true, datapackProvider);
        CompletableFuture<HolderLookup.Provider> datapackLookup = datapackProvider.getRegistryProvider();

        generator.addProvider(
            true,
            new ModItemModelProvider(
                packOutput,
                fileHelper
            )
        );

        generator.addProvider(
            true,
            new ModLanguageProvider(
                packOutput, "zh_cn"
            )
        );

        generator.addProvider(
            true,
            new ModLanguageProvider(
                packOutput, "en_us"
            )
        );

        ModBlockTagProvider modBlockTagProvider = new ModBlockTagProvider(
            packOutput, lookupProvider, fileHelper
        );

        generator.addProvider(
            true,
            modBlockTagProvider
        );

        generator.addProvider(
            true,
            new ModItemTagProvider(
                packOutput, lookupProvider, modBlockTagProvider.contentsGetter(), fileHelper
            )
        );

        generator.addProvider(true
            , new ModRecipeProvider(packOutput, lookupProvider));

        generator.addProvider(
            true,
            new ModDamageTypeTagProvider(packOutput, datapackLookup, fileHelper)
        );
    }
}
