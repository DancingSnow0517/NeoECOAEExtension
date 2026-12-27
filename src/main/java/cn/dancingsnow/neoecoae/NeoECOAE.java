package cn.dancingsnow.neoecoae;


import appeng.api.AECapabilities;
import appeng.api.upgrades.Upgrades;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.all.NEBlockEntities;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.all.NECellTypes;
import cn.dancingsnow.neoecoae.all.NECreativeTabs;
import cn.dancingsnow.neoecoae.all.NEDataComponents;
import cn.dancingsnow.neoecoae.all.NEEcoTiers;
import cn.dancingsnow.neoecoae.all.NEFluids;
import cn.dancingsnow.neoecoae.all.NEGridServices;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.all.NEMenus;
import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.all.NERegistries;
import cn.dancingsnow.neoecoae.all.NETooltips;
import cn.dancingsnow.neoecoae.api.integration.IntegrationManager;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.integration.ECOPatternIntegrations;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import cn.dancingsnow.neoecoae.command.NECommands;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.data.NEDataGen;
import cn.dancingsnow.neoecoae.event.ECOStorageLifecycleEvents;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.util.DrainOnlyFluidHandler;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOCreativeCell;
import cn.dancingsnow.neoecoae.network.ECONetwork;
import cn.dancingsnow.neoecoae.network.ECOWorkstationSettingsS2CPacket;
import cn.dancingsnow.neoecoae.menu.LargeIntegratedWorkingStationPatternProviderMenu;
import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tterrag.registrate.util.entry.ItemEntry;
import lombok.Getter;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

@Mod(NeoECOAE.MOD_ID)
public class NeoECOAE {
    private final Logger logger = LoggerFactory.getLogger(MOD_ID);
    @Getter
    private static final IntegrationManager integrationManager = new IntegrationManager();
    public static final String MOD_ID = "neoecoae";
    public static IEventBus MOD_BUS = null;

    public static final NERegistrate REGISTRATE = NERegistrate.create(MOD_ID);

    public NeoECOAE(IEventBus modBus, ModContainer modContainer) {
        MOD_BUS = modBus;
        // Force the copied AE2/ExtendedAE-style menu type to enter AE2's menu
        // registration queue during mod construction.
        LargeIntegratedWorkingStationPatternProviderMenu.TYPE.toString();

        NECreativeTabs.register();
        NEMenus.register(modBus);
        cn.dancingsnow.neoecoae.menu.StorageCellWorkbenchLocator.register();
        cn.dancingsnow.neoecoae.gui.computation.ECOCraftingStatusUI.register();
        NEItems.register();
        NEBlocks.register();
        NEFluids.register();
        NEBlockEntities.register();
        cn.dancingsnow.neoecoae.dev.DevResourceGenerator.register(modBus);
        NEDataGen.configureDataGen();
        NEGridServices.register();
        NEEcoTiers.register();
        NECellTypes.register();
        NERecipeTypes.register(modBus);
        NEDataComponents.register(modBus);
        cn.dancingsnow.neoecoae.grid.storage.bulk.ECOCompressionService.init();
        cn.dancingsnow.neoecoae.integration.StorageBulkMarkingIntegration.register(
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::autoMark,
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::hasBulkCell,
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::normalizeMarker,
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::isSameMarkerChain,
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::migrateMarkedCell,
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::previewMarkedCell);
        cn.dancingsnow.neoecoae.integration.StorageBulkMarkingIntegration.registerCellMarking(
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::markAndMigrateCell,
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkMarkingService::previewMarkAndMigrateCell);

        StartupNotificationManager.addModMessage("[Neo ECO AE Extension] Loading Integrations");
        integrationManager.compileContent();
        integrationManager.loadAllIntegrations();
        cn.dancingsnow.neoecoae.integration.ae2.AE2PatternOptimizationIntegration.init();
        ECOPatternIntegrations.initialize();
        StartupNotificationManager.addModMessage("[Neo ECO AE Extension] Integrations Load Complete");
        // These values govern server-authoritative gameplay and are also read by client-side
        // previews/tooltips. SERVER configs are synchronized to joining clients by NeoForge.
        modContainer.registerConfig(ModConfig.Type.SERVER, NEConfig.SPEC, "neoeco/server.toml");
        modContainer.registerConfig(ModConfig.Type.COMMON,
            cn.dancingsnow.neoecoae.config.KeyReuseConfig.SPEC, "neoeco/key-reuse.toml");
        modContainer.registerConfig(ModConfig.Type.COMMON,
            cn.dancingsnow.neoecoae.config.DevToolsConfig.SPEC, "neoeco/dev-tools.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT,
            cn.dancingsnow.neoecoae.config.NEClientConfig.SPEC, "neoeco/client.toml");

        modBus.addListener(NeoECOAE::registerCapabilities);
        modBus.addListener(NeoECOAE::initUpgrades);
        modBus.addListener(NeoECOAE::initStorageCells);
        modBus.addListener(NeoECOAE::newRegistry);
        modBus.addListener(NeoECOAE::addClassicPack);
        modBus.addListener(ECONetwork::registerPayloadHandlers);
        NeoForge.EVENT_BUS.addListener(cn.dancingsnow.neoecoae.network.MenuDataTransport::tick);
        NeoForge.EVENT_BUS.addListener(cn.dancingsnow.neoecoae.network.MenuDataTransport::stopped);
        NeoForge.EVENT_BUS.addListener(NETooltips::register);
        NeoForge.EVENT_BUS.addListener(NECommands::register);
        NeoForge.EVENT_BUS.addListener(ECOWorkstationSettingsS2CPacket::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, NECommands::onStorageRecoverClick);
        NeoForge.EVENT_BUS.addListener(NECommands::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(NECommands::onServerStopped);
        NeoForge.EVENT_BUS.addListener(NeoECOAE::onTagsUpdated);
        NeoForge.EVENT_BUS.addListener(ECOStorageLifecycleEvents::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(ECOStorageLifecycleEvents::onServerStopped);
        NeoForge.EVENT_BUS.addListener(ECOStorageLifecycleEvents::onServerStopping);
        NeoForge.EVENT_BUS.addListener(ECOStorageLifecycleEvents::onServerTick);
        NeoForge.EVENT_BUS.addListener(ECOCraftingJobLifecycle::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(ECOCraftingJobLifecycle::onLevelSave);
        NeoForge.EVENT_BUS.addListener(ECOCraftingJobLifecycle::onServerTick);
        NeoForge.EVENT_BUS.addListener(ECOCraftingJobLifecycle::onServerStopped);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
            Capabilities.ItemHandler.BLOCK,
            NEBlockEntities.ECO_DRIVE.get(),
            (be, side) -> be.HANDLER
        );
        event.registerBlockEntity(
            Capabilities.FluidHandler.BLOCK,
            NEBlockEntities.INPUT_HATCH.get(),
            (be, side) -> be.getFluidTankHandler()
        );
        event.registerBlockEntity(
            Capabilities.FluidHandler.BLOCK,
            NEBlockEntities.OUTPUT_HATCH.get(),
            (be, side) -> new DrainOnlyFluidHandler(be.getFluidTankHandler())
        );
        event.registerBlockEntity(
            Capabilities.FluidHandler.BLOCK,
            NEBlockEntities.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH.get(),
            (be, side) -> be.tank
        );
        event.registerBlockEntity(
            Capabilities.FluidHandler.BLOCK,
            NEBlockEntities.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH.get(),
            (be, side) -> new DrainOnlyFluidHandler(be.tank)
        );
        event.registerBlockEntity(
            Capabilities.ItemHandler.BLOCK,
            NEBlockEntities.CRAFTING_PATTERN_BUS.get(),
            (be, side) -> be.itemHandler
        );
        event.registerBlockEntity(
            Capabilities.ItemHandler.BLOCK,
            NEBlockEntities.COMPUTATION_DRIVE.get(),
            (be, unused) -> be.getItemHandler()
        );
        event.registerBlockEntity(
            AECapabilities.IN_WORLD_GRID_NODE_HOST,
            NEBlockEntities.INTEGRATED_WORKING_STATION_BLOCK.get(),
            (be, unused) -> be
        );
        event.registerBlockEntity(
            Capabilities.ItemHandler.BLOCK,
            NEBlockEntities.INTEGRATED_WORKING_STATION_BLOCK.get(),
            AEBaseInvBlockEntity::getExposedItemHandler
        );
        event.registerBlockEntity(
            Capabilities.FluidHandler.BLOCK,
            NEBlockEntities.INTEGRATED_WORKING_STATION_BLOCK.get(),
            (be, side) -> be.getFluidCombined()
        );
        event.registerBlockEntity(
            Capabilities.EnergyStorage.BLOCK,
            NEBlockEntities.INTEGRATED_WORKING_STATION_BLOCK.get(),
            ECOLargeIntegratedWorkingStationBlockEntity::getEnergyStorage
        );
        event.registerBlockEntity(
            Capabilities.EnergyStorage.BLOCK,
            NEBlockEntities.LARGE_INTEGRATED_WORKING_STATION_CASING.get(),
            (be, side) -> be instanceof cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationCasingBlockEntity port
                ? port.getEnergyStorage(side) : null
        );
    }

    private static void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();

            Upgrades.add(AEItems.SPEED_CARD, NEBlocks.INTEGRATED_WORKING_STATION.get(), 4);
            Upgrades.add(NEItems.NETWORK_PULL_CARD, NEBlocks.INPUT_HATCH.get(), 1);
            Upgrades.add(AEItems.CAPACITY_CARD, NEBlocks.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get(), 4);

            List<ItemEntry<ECOStorageCellItem>> cells = List.of(
                NEItems.ECO_ITEM_CELL_16M, NEItems.ECO_ITEM_CELL_64M, NEItems.ECO_ITEM_CELL_256M,
                NEItems.ECO_FLUID_CELL_16M, NEItems.ECO_FLUID_CELL_64M, NEItems.ECO_FLUID_CELL_256M
            );
            for (ItemEntry<ECOStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
            appeng.api.crafting.PatternDetailsHelper.registerDecoder(
                cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkConversionPattern.DECODER);
        });
    }

    private static void initStorageCells(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ECOStorageCells.register(ECOStorageCellItem.Handler.INSTANCE);
            ECOStorageCells.register(ECOCreativeCell.Handler.INSTANCE);
            cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi.registerFastPathProviders();
            cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi.registerPlanningEngine();
        });
    }

    private static void newRegistry(NewRegistryEvent event) {
        event.register(NERegistries.CELL_TYPE);
        event.register(NERegistries.ECO_TIER);
    }

    private static void addClassicPack(AddPackFindersEvent event) {
        event.addPackFinders(
            NeoECOAE.id("classic_pack"),
            PackType.CLIENT_RESOURCES,
            Component.translatable("neoecoae.classic_pack"),
            PackSource.BUILT_IN,
            false,
            Pack.Position.TOP
        );
    }

    private static void onTagsUpdated(TagsUpdatedEvent event) {
        cn.dancingsnow.neoecoae.integration.ae2.keyreuse.KeyReuse.invalidate();
        cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipes.invalidate();
        AE2PatternIntrospection.onRecipeReloadOrServerReload();
    }
}
