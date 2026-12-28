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
        })
        .register();

    public static final BlockEntityEntry<LargeIntegratedWorkingStationBlockEntity> LARGE_INTEGRATED_WORKING_STATION_BE = REGISTRUM
        .blockEntity("large_integrated_working_station", LargeIntegratedWorkingStationBlockEntity::new)
        .validBlock(INTEGRATED_WORKING_STATION)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, INTEGRATED_WORKING_STATION.get().asItem()))
        .registerCapability(event -> {
            var type = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_BE.get();
            event.registerBlockEntity(Capabilities.Energy.BLOCK, type, LargeIntegratedWorkingStationBlockEntity::getFeEnergyHandler);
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
        })
        .register();

    public static final BlockEntityEntry<LargeWorkstationSmartCoolingBlockEntity> LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_BE = REGISTRUM
        .blockEntity("large_integrated_working_station_smart_cooling_module", LargeWorkstationSmartCoolingBlockEntity::new)
        .validBlock(LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.get().asItem()))
        .register();

    static {
        REGISTRUM.addRawLang("gui.neoecoae.integrated_working_station.allow_outputs", "Auto-Export Sides");
        REGISTRUM.addRawLang("gui.neoecoae.integrated_working_station.allow_outputs.enabled", "Output Enabled");
        REGISTRUM.addRawLang("gui.neoecoae.integrated_working_station.allow_outputs.disabled", "Output Disabled");
        REGISTRUM.addRawLang("gui.neoecoae.relative_side.top", "Top");
        REGISTRUM.addRawLang("gui.neoecoae.relative_side.bottom", "Bottom");
        REGISTRUM.addRawLang("gui.neoecoae.relative_side.front", "Front");
        REGISTRUM.addRawLang("gui.neoecoae.relative_side.back", "Back");
        REGISTRUM.addRawLang("gui.neoecoae.relative_side.left", "Left");
        REGISTRUM.addRawLang("gui.neoecoae.relative_side.right", "Right");

        REGISTRUM.addRawLang("gui.neoecoae.common.enabled", "Enabled");
        REGISTRUM.addRawLang("gui.neoecoae.common.disabled", "Disabled");

        REGISTRUM.addRawLang("gui.neoecoae.tooltip.used", "Used");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.capacity", "Capacity");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.limit", "Limit");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.free", "Free");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.usage", "Usage");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.overflow", "Overflow");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.overclock", "Overclock");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.batch_speed", "Speed");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.active_fx", "Active FX");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.stored_energy", "Stored");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.energy_drain", "Drain");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.energy_mult", "Energy Mult");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.types", "Types");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.bytes", "Bytes");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.total_bytes", "Total Bytes");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.infinite_supply", "Infinite");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.running", "Running");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.multiplier", "Multiplier");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.temperature", "Temperature");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.thermal_band", "Heat Zone");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.active_cooling", "Active Cooling");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.passive_cooling", "Passive Cooling");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.coolant", "Coolant");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.channel", "Channel");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.network", "Network");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.count", "Count");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.progress", "Progress");
        REGISTRUM.addRawLang("gui.neoecoae.tooltip.paused", "Paused");

        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.title", "Large Integrated Working Station");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.queue_heading", "Task Queue");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.empty_task", "No Tasks");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.queue_empty_hint", "Waiting for patterns");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.task_count", "Tasks: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.return_task", "Cancel Task");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.parallel_title", "Batch Parallel");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.controls_heading", "Controls");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.overclock_short", "OC");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.cooling_short", "Cool");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.coolant_mode", "Coolant");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.current_band", "Heat Zone: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.band_regular", "Regular");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.module_slot", "Upgrade Module");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.module_empty", "No Card");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.module_installed", "Installed");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.thermal_short", "Heat");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.energy_short", "AE");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.input_short", "In");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.output_short", "Out");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.temp_short", "Heat %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.no_coolant", "No Coolant");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.cooling_water", "Water");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.cooling_sodium", "Sodium");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.cooling_cryotheum", "Cryotheum");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.overclock_on", "OC: On");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.overclock_off", "OC: Off");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.parallel_cap_short", "Max %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.overclock", "Overclock");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.overclock_hint", "Left: Toggle OC | Right: Preheat");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.preheat", "Preheat");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.preheat_active", "Preheating to Tier %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.preheat_idle", "Click to preheat to next tier");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.active_cooling", "Active Cooling");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.temp_unit", "Heat Unit");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.machine_status", "Machine Status");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.status_idle", "Idle");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.status_running", "Running");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.status_overheated", "Overheated");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.temp_tooltip", "Heat: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.coolant_tooltip", "Coolant: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.cooling_rate_tooltip", "Cooling Rate: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.passive_cooling_tooltip", "Passive Cooling: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.parallel_limit_tooltip", "Parallel Limit: %s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.energy_mult_tooltip", "Energy Multiplier: x%s");
        REGISTRUM.addRawLang("gui.neoecoae.large_workstation.energy_tooltip", "Stored Energy: %s / %s %s");

        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.title", "Smart Cooling Controller");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.temperature_info", "Heat");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.coolant_info", "Coolant");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.current_label", "Current");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.target_label", "Target");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.filter_label", "Filter");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.rate", "%s mB/t");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.status_active", "Smart Cooling Active");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.status_disabled", "Smart Cooling Disabled");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.marked_coolant", "Coolant Filter: %s");
        REGISTRUM.addRawLang("gui.neoecoae.smart_cooling.marked_coolant_hint", "Click with a fluid container to mark, or right-click/empty to clear");

        REGISTRUM.addRawLang("gui.neoecoae.large_workstation_interface.title", "Workstation Pattern Bus");

        REGISTRUM.addRawLang("gui.neoecoae.builder.title", "Multiblock Builder");
        REGISTRUM.addRawLang("gui.neoecoae.builder.open_hint", "Preview and build the Large Integrated Working Station");
        REGISTRUM.addRawLang("gui.neoecoae.builder.close", "Close Builder");
        REGISTRUM.addRawLang("gui.neoecoae.builder.length", "Length: %s");
        REGISTRUM.addRawLang("gui.neoecoae.builder.fixed_size", "Size: 3x2x2");
        REGISTRUM.addRawLang("gui.neoecoae.builder.mirror", "Mirror");
        REGISTRUM.addRawLang("gui.neoecoae.builder.optional_module", "Cooler");
        REGISTRUM.addRawLang("gui.neoecoae.builder.variant.standard", "Standard Casing");
        REGISTRUM.addRawLang("gui.neoecoae.builder.variant.standard_desc", "Uses a standard workstation casing at the top-back slot");
        REGISTRUM.addRawLang("gui.neoecoae.builder.variant.smart_cooling", "Smart Cooling Controller");
        REGISTRUM.addRawLang("gui.neoecoae.builder.variant.smart_cooling_desc", "Installs the optional Smart Cooling Controller at the top-back slot");
        REGISTRUM.addRawLang("gui.neoecoae.builder.variant_hint", "Click to switch optional component");
        REGISTRUM.addRawLang("gui.neoecoae.builder.status.ready", "Ready to build");
        REGISTRUM.addRawLang("gui.neoecoae.builder.status.complete", "Structure ready");
        REGISTRUM.addRawLang("gui.neoecoae.builder.status.conflicts", "Conflicts detected");
        REGISTRUM.addRawLang("gui.neoecoae.builder.status.missing_items", "Not enough items");
        REGISTRUM.addRawLang("gui.neoecoae.builder.conflicts", "Blocked: %s conflicts, %s unloaded");
        REGISTRUM.addRawLang("gui.neoecoae.builder.click_highlight", "Click to highlight conflicting blocks in world");
        REGISTRUM.addRawLang("gui.neoecoae.builder.complete", "Structure complete!");
        REGISTRUM.addRawLang("gui.neoecoae.builder.summary", "Missing: %s | Reused: %s");
        REGISTRUM.addRawLang("gui.neoecoae.builder.materials", "Need %s blocks (%s types)");
        REGISTRUM.addRawLang("gui.neoecoae.builder.material_required", "Required: %s");
        REGISTRUM.addRawLang("gui.neoecoae.builder.material_enough", "Enough items available");
        REGISTRUM.addRawLang("gui.neoecoae.builder.material_missing", "Have %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.builder.refresh", "Refresh");
        REGISTRUM.addRawLang("gui.neoecoae.builder.build", "Build");
    }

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
