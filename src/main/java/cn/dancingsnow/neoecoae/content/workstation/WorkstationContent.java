package cn.dancingsnow.neoecoae.content.workstation;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.api.AECapabilities;
import appeng.api.upgrades.Upgrades;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.block.workstation.LargeWorkstationCasingBlock;
import cn.dancingsnow.neoecoae.block.workstation.LargeWorkstationHatchBlock;
import cn.dancingsnow.neoecoae.block.workstation.LargeWorkstationInterfaceBlock;
import cn.dancingsnow.neoecoae.block.workstation.LargeWorkstationSmartCoolingBlock;
import cn.dancingsnow.neoecoae.api.crafting.EcoCraftingCapabilities;
import cn.dancingsnow.neoecoae.block.entity.workstation.IntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationCasingBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationSmartCoolingBlockEntity;
import cn.dancingsnow.neoecoae.client.model.MultiblockPartModel;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntityEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Integrated Working Station (standalone + 3x2x2 Large Multiblock) blocks, independent BEs, items,
 * capabilities, upgrades, and UI lang keys.
 */
public final class WorkstationContent {
    public static final BlockEntry<IntegratedWorkingStationBlock> INTEGRATED_WORKING_STATION = REGISTRUM
        .block("integrated_working_station", IntegratedWorkingStationBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(3.5F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Integrated Working Station")
        .blockstate(() -> (ctx, prov) -> {
            var breakingId = NeoECOAE.id("block/large_integrated_working_station_casing");
            MultiVariant standaloneOff = BlockModelGenerators.plainVariant(NeoECOAE.id("block/integrated_working_station"));
            MultiVariant standaloneOn = BlockModelGenerators.plainVariant(NeoECOAE.id("block/integrated_working_station_on"));
            MultiVariant largeOff = MultiblockPartModel.formedVariant(
                NeoECOAE.id("block/large_integrated_working_station_off"), breakingId
            );
            MultiVariant largeOn = MultiblockPartModel.formedVariant(
                NeoECOAE.id("block/large_integrated_working_station_on"), breakingId
            );
            MultiVariant largeOffSmart = MultiblockPartModel.formedVariant(
                NeoECOAE.id("block/large_integrated_working_station_off_smart"), breakingId
            );
            MultiVariant largeOnSmart = MultiblockPartModel.formedVariant(
                NeoECOAE.id("block/large_integrated_working_station_on_smart"), breakingId
            );

            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(
                        IntegratedWorkingStationBlock.FORMED,
                        IntegratedWorkingStationBlock.SMART_COOLING,
                        IntegratedWorkingStationBlock.WORKING
                    ).generate((formed, smart, working) -> {
                        if (!formed) {
                            return working ? standaloneOn : standaloneOff;
                        }
                        if (smart) {
                            return working ? largeOnSmart : largeOffSmart;
                        }
                        return working ? largeOn : largeOff;
                    }))
                    .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(IntegratedWorkingStationBlock.FACING))
            );
            prov.registerSimpleItemModel(ctx.get(), NeoECOAE.id("block/integrated_working_station"));
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<LargeWorkstationCasingBlock> LARGE_INTEGRATED_WORKING_STATION_CASING = REGISTRUM
        .block("large_integrated_working_station_casing", LargeWorkstationCasingBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Large Integrated Working Station Casing")
        .blockstate(() -> (ctx, prov) -> {
            var modelId = NeoECOAE.id("block/large_integrated_working_station_casing");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(LargeWorkstationCasingBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<LargeWorkstationHatchBlock> LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH = REGISTRUM
        .block("large_integrated_working_station_input_hatch", p -> new LargeWorkstationHatchBlock(p, LargeWorkstationHatchBlock.Kind.INPUT))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Large Integrated Working Station Coolant Input Hatch")
        .blockstate(() -> (ctx, prov) -> {
            var modelId = NeoECOAE.id("block/large_integrated_working_station_input_hatch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(LargeWorkstationHatchBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<LargeWorkstationHatchBlock> LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH = REGISTRUM
        .block("large_integrated_working_station_output_hatch", p -> new LargeWorkstationHatchBlock(p, LargeWorkstationHatchBlock.Kind.OUTPUT))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Large Integrated Working Station Coolant Output Hatch")
        .blockstate(() -> (ctx, prov) -> {
            var modelId = NeoECOAE.id("block/large_integrated_working_station_output_hatch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(LargeWorkstationHatchBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<LargeWorkstationInterfaceBlock> LARGE_INTEGRATED_WORKING_STATION_INTERFACE = REGISTRUM
        .block("large_integrated_working_station_interface", LargeWorkstationInterfaceBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Large Integrated Working Station Smart Pattern Bus")
        .blockstate(() -> (ctx, prov) -> {
            var modelId = NeoECOAE.id("block/large_integrated_working_station_interface");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(LargeWorkstationInterfaceBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
                    .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(LargeWorkstationInterfaceBlock.FACING))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<LargeWorkstationSmartCoolingBlock> LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE = REGISTRUM
        .block("large_integrated_working_station_smart_cooling_module", LargeWorkstationSmartCoolingBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Large Integrated Working Station Smart Cooling Controller")
        .blockstate(() -> (ctx, prov) -> {
            var modelId = NeoECOAE.id("block/large_integrated_working_station_cooling_controller");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(LargeWorkstationSmartCoolingBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
                    .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(LargeWorkstationSmartCoolingBlock.FACING))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final ItemEntry<Item> BLANK_UPGRADE_MODULE = REGISTRUM
        .item("blank_upgrade_module", Item::new)
        .lang("Blank Workstation Upgrade Module")
        .register();

    // Two strictly independent BE types sharing the IntegratedWorkingStationBlock (switched by FORMED).
    public static final BlockEntityEntry<IntegratedWorkingStationBlockEntity> INTEGRATED_WORKING_STATION_BE = REGISTRUM
        .blockEntity("integrated_working_station", IntegratedWorkingStationBlockEntity::new)
        .validBlock(INTEGRATED_WORKING_STATION)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, INTEGRATED_WORKING_STATION.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.INTEGRATED_WORKING_STATION_BE.get();
            event.registerBlockEntity(Capabilities.Item.BLOCK, type, IntegratedWorkingStationBlockEntity::getExposedItemHandler);
            event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, IntegratedWorkingStationBlockEntity::getExposedFluidHandler);
            event.registerBlockEntity(Capabilities.Energy.BLOCK, type, IntegratedWorkingStationBlockEntity::getEnergyStorage);
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (be, unused) -> be);
            event.registerBlockEntity(EcoCraftingCapabilities.CRAFTING_PROGRESS, type, (be, side) -> be);
        })
        .register();

    public static final BlockEntityEntry<LargeIntegratedWorkingStationBlockEntity> LARGE_INTEGRATED_WORKING_STATION_BE = REGISTRUM
        .blockEntity("large_integrated_working_station", LargeIntegratedWorkingStationBlockEntity::new)
        .validBlock(INTEGRATED_WORKING_STATION)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, INTEGRATED_WORKING_STATION.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_BE.get();
            event.registerBlockEntity(Capabilities.Energy.BLOCK, type, LargeIntegratedWorkingStationBlockEntity::getFeEnergyHandler);
            event.registerBlockEntity(EcoCraftingCapabilities.CRAFTING_PROGRESS, type, (be, side) -> be);
        })
        .register();

    public static final BlockEntityEntry<LargeWorkstationCasingBlockEntity> LARGE_INTEGRATED_WORKING_STATION_CASING_BE = REGISTRUM
        .blockEntity("large_integrated_working_station_casing", LargeWorkstationCasingBlockEntity::new)
        .validBlock(LARGE_INTEGRATED_WORKING_STATION_CASING)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, LARGE_INTEGRATED_WORKING_STATION_CASING.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING_BE.get();
            event.registerBlockEntity(Capabilities.Energy.BLOCK, type, LargeWorkstationCasingBlockEntity::getDelegatedEnergyHandler);
        })
        .register();

    public static final BlockEntityEntry<LargeWorkstationInputHatchBlockEntity> LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH_BE = REGISTRUM
        .blockEntity("large_integrated_working_station_input_hatch", LargeWorkstationInputHatchBlockEntity::new)
        .validBlock(LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH_BE.get();
            event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, LargeWorkstationInputHatchBlockEntity::getExposedFluidHandler);
        })
        .register();

    public static final BlockEntityEntry<LargeWorkstationOutputHatchBlockEntity> LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH_BE = REGISTRUM
        .blockEntity("large_integrated_working_station_output_hatch", LargeWorkstationOutputHatchBlockEntity::new)
        .validBlock(LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH_BE.get();
            event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, LargeWorkstationOutputHatchBlockEntity::getExposedFluidHandler);
        })
        .register();

    public static final BlockEntityEntry<LargeWorkstationInterfaceBlockEntity> LARGE_INTEGRATED_WORKING_STATION_INTERFACE_BE = REGISTRUM
        .blockEntity("large_integrated_working_station_interface", LargeWorkstationInterfaceBlockEntity::new)
        .validBlock(LARGE_INTEGRATED_WORKING_STATION_INTERFACE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE_BE.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (be, unused) -> be);
            event.registerBlockEntity(Capabilities.Item.BLOCK, type, (be, side) -> be.getTerminalPatternInventory().toResourceHandler());
            event.registerBlockEntity(EcoCraftingCapabilities.CRAFTING_PROGRESS, type, (be, side) -> be);
        })
        .register();

    public static final BlockEntityEntry<LargeWorkstationSmartCoolingBlockEntity> LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_BE = REGISTRUM
        .blockEntity("large_integrated_working_station_smart_cooling_module", LargeWorkstationSmartCoolingBlockEntity::new)
        .validBlock(LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.get().asItem()))
        .register();

    private WorkstationContent() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Upgrades.add(
                AEItems.SPEED_CARD,
                INTEGRATED_WORKING_STATION.get(),
                IntegratedWorkingStationBlockEntity.UPGRADE_SLOTS
            );
            Upgrades.add(
                AEItems.CAPACITY_CARD,
                LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get(),
                LargeWorkstationInterfaceBlockEntity.MAX_CAPACITY_CARDS
            );
        });
    }
}
