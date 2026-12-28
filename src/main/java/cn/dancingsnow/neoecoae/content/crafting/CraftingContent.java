package cn.dancingsnow.neoecoae.content.crafting;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.api.AECapabilities;
import appeng.api.networking.GridServices;
import appeng.api.upgrades.Upgrades;
import appeng.blockentity.AEBaseBlockEntity;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.crafting.IEcoPatternStorageService;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingCasingBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingInterfaceBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingNetworkSwitchBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingPatternBusBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingSystemBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingVentBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoFluidHatchBlock;
import cn.dancingsnow.neoecoae.block.entity.crafting.CraftingMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingParallelCoreBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingWorkerBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoFluidInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoFluidOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.client.model.MultiblockPartModel;
import cn.dancingsnow.neoecoae.client.renderer.EcoCraftingMonitorRenderer;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.crafting.EcoPatternStorageService;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntityEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import java.util.function.Supplier;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Phase 4 ECO Crafting Subsystem registrations: Network Pull Card, 14 multiblock blocks (L4/L6/L9
 * controllers, L4/L6/L9 parallel cores, FX worker &amp; monitor core, Smart Pattern Bus, Interface,
 * Casing, Vent, Fluid Input/Output Hatches, Normal &amp; High-Energy Network Switches), and all
 * AE2-networked block entities.
 */
public final class CraftingContent {
    // -------------------------------------------------------------------------
    // 1. Crafting Multiblock Blocks
    // -------------------------------------------------------------------------
    public static final BlockEntry<EcoCraftingCasingBlock> CRAFTING_CASING = REGISTRUM
        .block("crafting_casing", EcoCraftingCasingBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Crafting Casing")
        .blockstate(() -> (ctx, prov) -> {
            Identifier normalId = NeoECOAE.id("block/crafting_casing");
            Identifier formedId = NeoECOAE.id("block/crafting_casing_formed");
            MultiVariant normal = BlockModelGenerators.plainVariant(normalId);
            MultiVariant formedVisible = BlockModelGenerators.plainVariant(formedId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(normalId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingCasingBlock.FORMED, EcoCraftingCasingBlock.INVISIBLE)
                        .generate((formed, invisible) -> {
                            if (!formed) {
                                return normal;
                            }
                            return invisible ? hidden : formedVisible;
                        }))
            );
            prov.registerSimpleItemModel(ctx.get(), normalId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingVentBlock> CRAFTING_VENT = REGISTRUM
        .block("crafting_vent", EcoCraftingVentBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Crafting Heat Sink")
        .blockstate(() -> (ctx, prov) -> {
            Identifier offId = NeoECOAE.id("block/crafting_vent");
            Identifier formedId = NeoECOAE.id("block/crafting_vent_formed");
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingVentBlock.FORMED)
                        .select(false, BlockModelGenerators.plainVariant(offId))
                        .select(true, BlockModelGenerators.plainVariant(formedId)))
                    .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
            );
            prov.registerSimpleItemModel(ctx.get(), offId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingInterfaceBlock> CRAFTING_INTERFACE = REGISTRUM
        .block("crafting_interface", EcoCraftingInterfaceBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Crafting Subsystem Interface")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/crafting_interface");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingInterfaceBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoFluidHatchBlock> INPUT_HATCH = REGISTRUM
        .block("input_hatch", p -> new EcoFluidHatchBlock(p, EcoFluidHatchBlock.Kind.INPUT))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Fluid Input Hatch")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/input_hatch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoFluidHatchBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoFluidHatchBlock> OUTPUT_HATCH = REGISTRUM
        .block("output_hatch", p -> new EcoFluidHatchBlock(p, EcoFluidHatchBlock.Kind.OUTPUT))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Fluid Output Hatch")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/output_hatch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoFluidHatchBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingNetworkSwitchBlock> CRAFTING_NETWORK_SWITCH = REGISTRUM
        .block("crafting_network_switch", p -> new EcoCraftingNetworkSwitchBlock(p, false))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Crafting Subsystem Network Switch Module")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/crafting_network_switch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingNetworkSwitchBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .properties(p -> p.rarity(Rarity.RARE))
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingNetworkSwitchBlock> CRAFTING_HIGH_ENERGY_NETWORK_SWITCH = REGISTRUM
        .block("crafting_high_energy_network_switch", p -> new EcoCraftingNetworkSwitchBlock(p, true))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Crafting Subsystem High-Energy Network Switch Module")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/crafting_high_energy_network_switch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingNetworkSwitchBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .properties(p -> p.rarity(Rarity.EPIC))
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingWorkerBlock> CRAFTING_WORKER = REGISTRUM
        .block("crafting_worker", p -> new EcoCraftingWorkerBlock(p, false))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO - FX Worker")
        .blockstate(() -> (ctx, prov) -> {
            Identifier offId = NeoECOAE.id("block/crafting_worker");
            MultiVariant off = BlockModelGenerators.plainVariant(offId);
            MultiVariant formed = BlockModelGenerators.plainVariant(NeoECOAE.id("block/crafting_worker_formed"));
            MultiVariant working = BlockModelGenerators.plainVariant(NeoECOAE.id("block/crafting_worker_working"));
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingWorkerBlock.FORMED, EcoCraftingWorkerBlock.WORKING)
                        .generate((isFormed, isWorking) -> isWorking ? working : (isFormed ? formed : off)))
                    .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
            );
            prov.registerSimpleItemModel(ctx.get(), offId);
        })
        .item()
        .properties(p -> p.rarity(Rarity.RARE))
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingWorkerBlock> FX_MONITOR_CORE = REGISTRUM
        .block("fx_monitor_core", p -> new EcoCraftingWorkerBlock(p, true))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO - FX Monitor Core")
        .blockstate(() -> (ctx, prov) -> {
            Identifier offId = NeoECOAE.id("block/crafting_monitor");
            MultiVariant off = BlockModelGenerators.plainVariant(offId);
            MultiVariant formed = BlockModelGenerators.plainVariant(NeoECOAE.id("block/crafting_monitor_formed"));
            MultiVariant working = BlockModelGenerators.plainVariant(NeoECOAE.id("block/crafting_monitor_working"));
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingWorkerBlock.FORMED, EcoCraftingWorkerBlock.WORKING)
                        .generate((isFormed, isWorking) -> isWorking ? working : (isFormed ? formed : off)))
                    .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
            );
            prov.registerSimpleItemModel(ctx.get(), offId);
        })
        .item()
        .properties(p -> p.rarity(Rarity.EPIC))
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingPatternBusBlock> CRAFTING_PATTERN_BUS = REGISTRUM
        .block("crafting_pattern_bus", EcoCraftingPatternBusBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO - FD Smart Pattern Bus")
        .blockstate(() -> (ctx, prov) -> {
            Identifier offId = NeoECOAE.id("block/crafting_pattern_bus");
            Identifier formedId = NeoECOAE.id("block/crafting_pattern_bus_formed");
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoCraftingPatternBusBlock.FORMED)
                        .select(false, BlockModelGenerators.plainVariant(offId))
                        .select(true, BlockModelGenerators.plainVariant(formedId)))
                    .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
            );
            prov.registerSimpleItemModel(ctx.get(), offId);
        })
        .item()
        .properties(p -> p.rarity(Rarity.RARE))
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoCraftingParallelCoreBlock> CRAFTING_PARALLEL_CORE_L4 = parallelCoreBlock(
        "crafting_parallel_core_l4", "ECO - FT4 Parallel Core", "l4", Rarity.UNCOMMON, NETiers.L4,
        () -> CraftingContent.CRAFTING_PARALLEL_CORE_L4_BE.get()
    );

    public static final BlockEntry<EcoCraftingParallelCoreBlock> CRAFTING_PARALLEL_CORE_L6 = parallelCoreBlock(
        "crafting_parallel_core_l6", "ECO - FT6 Parallel Core", "l6", Rarity.RARE, NETiers.L6,
        () -> CraftingContent.CRAFTING_PARALLEL_CORE_L6_BE.get()
    );

    public static final BlockEntry<EcoCraftingParallelCoreBlock> CRAFTING_PARALLEL_CORE_L9 = parallelCoreBlock(
        "crafting_parallel_core_l9", "ECO - FT9 Parallel Core", "l9", Rarity.EPIC, NETiers.L9,
        () -> CraftingContent.CRAFTING_PARALLEL_CORE_L9_BE.get()
    );

    public static final BlockEntry<EcoCraftingSystemBlock> CRAFTING_SYSTEM_L4 = craftingHostBlock(
        "crafting_system_l4", "ECO - F4 Crafting Subsystem Host", "l4", Rarity.UNCOMMON, false, NETiers.L4,
        () -> CraftingContent.CRAFTING_SYSTEM_L4_BE.get()
    );

    public static final BlockEntry<EcoCraftingSystemBlock> CRAFTING_SYSTEM_L6 = craftingHostBlock(
        "crafting_system_l6", "ECO - F6 Crafting Subsystem Host", "l6", Rarity.RARE, false, NETiers.L6,
        () -> CraftingContent.CRAFTING_SYSTEM_L6_BE.get()
    );

    public static final BlockEntry<EcoCraftingSystemBlock> CRAFTING_SYSTEM_L9 = craftingHostBlock(
        "crafting_system_l9", "ECO - F9 Crafting Subsystem Host", "l9", Rarity.EPIC, true, NETiers.L9,
        () -> CraftingContent.CRAFTING_SYSTEM_L9_BE.get()
    );

    // -------------------------------------------------------------------------
    // 3. Block Entities
    // -------------------------------------------------------------------------
    public static final BlockEntityEntry<CraftingMemberBlockEntity> CRAFTING_CASING_BE = REGISTRUM
        .blockEntity("crafting_casing", CraftingMemberBlockEntity::new)
        .validBlock(CRAFTING_CASING)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_CASING.get().asItem()))
        .register();

    public static final BlockEntityEntry<CraftingMemberBlockEntity> CRAFTING_VENT_BE = REGISTRUM
        .blockEntity("crafting_vent", CraftingMemberBlockEntity::new)
        .validBlock(CRAFTING_VENT)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_VENT.get().asItem()))
        .register();

    public static final BlockEntityEntry<CraftingMemberBlockEntity> CRAFTING_NETWORK_SWITCH_BE = REGISTRUM
        .blockEntity("crafting_network_switch", CraftingMemberBlockEntity::new)
        .validBlock(CRAFTING_NETWORK_SWITCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_NETWORK_SWITCH.get().asItem()))
        .register();

    public static final BlockEntityEntry<CraftingMemberBlockEntity> CRAFTING_HIGH_ENERGY_NETWORK_SWITCH_BE = REGISTRUM
        .blockEntity("crafting_high_energy_network_switch", CraftingMemberBlockEntity::new)
        .validBlock(CRAFTING_HIGH_ENERGY_NETWORK_SWITCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(
            type, CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingInterfaceBlockEntity> CRAFTING_INTERFACE_BE = REGISTRUM
        .blockEntity("crafting_interface", EcoCraftingInterfaceBlockEntity::new)
        .validBlock(CRAFTING_INTERFACE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_INTERFACE.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            AECapabilities.IN_WORLD_GRID_NODE_HOST,
            CraftingContent.CRAFTING_INTERFACE_BE.get(),
            (be, unused) -> be
        ))
        .register();

    public static final BlockEntityEntry<EcoFluidInputHatchBlockEntity> INPUT_HATCH_BE = REGISTRUM
        .blockEntity("input_hatch", EcoFluidInputHatchBlockEntity::new)
        .validBlock(INPUT_HATCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, INPUT_HATCH.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            Capabilities.Fluid.BLOCK,
            CraftingContent.INPUT_HATCH_BE.get(),
            EcoFluidInputHatchBlockEntity::getExposedFluidHandler
        ))
        .register();

    public static final BlockEntityEntry<EcoFluidOutputHatchBlockEntity> OUTPUT_HATCH_BE = REGISTRUM
        .blockEntity("output_hatch", EcoFluidOutputHatchBlockEntity::new)
        .validBlock(OUTPUT_HATCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, OUTPUT_HATCH.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            Capabilities.Fluid.BLOCK,
            CraftingContent.OUTPUT_HATCH_BE.get(),
            EcoFluidOutputHatchBlockEntity::getExposedFluidHandler
        ))
        .register();

    public static final BlockEntityEntry<EcoCraftingWorkerBlockEntity> CRAFTING_WORKER_BE = REGISTRUM
        .blockEntity("crafting_worker", EcoCraftingWorkerBlockEntity::new)
        .validBlock(CRAFTING_WORKER)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_WORKER.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingWorkerBlockEntity> FX_MONITOR_CORE_BE = REGISTRUM
        .blockEntity("fx_monitor_core", EcoCraftingWorkerBlockEntity::new)
        .validBlock(FX_MONITOR_CORE)
        .renderer(() -> EcoCraftingMonitorRenderer::new)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, FX_MONITOR_CORE.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingPatternBusBlockEntity> CRAFTING_PATTERN_BUS_BE = REGISTRUM
        .blockEntity("crafting_pattern_bus", EcoCraftingPatternBusBlockEntity::new)
        .validBlock(CRAFTING_PATTERN_BUS)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_PATTERN_BUS.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            Capabilities.Item.BLOCK,
            CraftingContent.CRAFTING_PATTERN_BUS_BE.get(),
            (be, side) -> be.patternInventory().toResourceHandler()
        ))
        .register();

    public static final BlockEntityEntry<EcoCraftingParallelCoreBlockEntity> CRAFTING_PARALLEL_CORE_L4_BE = REGISTRUM
        .<EcoCraftingParallelCoreBlockEntity>blockEntity(
            "crafting_parallel_core_l4",
            (type, pos, state) -> new EcoCraftingParallelCoreBlockEntity(type, pos, state, NETiers.L4)
        )
        .validBlock(CRAFTING_PARALLEL_CORE_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_PARALLEL_CORE_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingParallelCoreBlockEntity> CRAFTING_PARALLEL_CORE_L6_BE = REGISTRUM
        .<EcoCraftingParallelCoreBlockEntity>blockEntity(
            "crafting_parallel_core_l6",
            (type, pos, state) -> new EcoCraftingParallelCoreBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(CRAFTING_PARALLEL_CORE_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_PARALLEL_CORE_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingParallelCoreBlockEntity> CRAFTING_PARALLEL_CORE_L9_BE = REGISTRUM
        .<EcoCraftingParallelCoreBlockEntity>blockEntity(
            "crafting_parallel_core_l9",
            (type, pos, state) -> new EcoCraftingParallelCoreBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(CRAFTING_PARALLEL_CORE_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_PARALLEL_CORE_L9.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingSystemBlockEntity> CRAFTING_SYSTEM_L4_BE = REGISTRUM
        .<EcoCraftingSystemBlockEntity>blockEntity(
            "crafting_system_l4",
            (type, pos, state) -> new EcoCraftingSystemBlockEntity(type, pos, state, NETiers.L4)
        )
        .validBlock(CRAFTING_SYSTEM_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_SYSTEM_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingSystemBlockEntity> CRAFTING_SYSTEM_L6_BE = REGISTRUM
        .<EcoCraftingSystemBlockEntity>blockEntity(
            "crafting_system_l6",
            (type, pos, state) -> new EcoCraftingSystemBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(CRAFTING_SYSTEM_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_SYSTEM_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoCraftingSystemBlockEntity> CRAFTING_SYSTEM_L9_BE = REGISTRUM
        .<EcoCraftingSystemBlockEntity>blockEntity(
            "crafting_system_l9",
            (type, pos, state) -> new EcoCraftingSystemBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(CRAFTING_SYSTEM_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_SYSTEM_L9.get().asItem()))
        .register();

    static {
        REGISTRUM.addRawLang("gui.neoecoae.crafting.title", "Crafting Controller");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.overclock", "Overclock");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.active_cooling", "Active Cooling");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.mode_switch_blocked", "Stop running crafts before switching modes");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.frequency", "Network Frequency: CH #%s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.frequency_hint", "Left-click: Next channel | Right-click: Previous channel");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder_hint", "Preview, mirror and build the Crafting Subsystem");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.host.status_formed", "Formed: %s FX Workers");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.host.status_unformed", "Unformed (use Auto-Builder to assemble)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.unformed_short", "Unformed");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.controls", "Controls");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.cool_short", "Cool");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.oc_short", "OC");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.queue", "Queue");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.parallel", "Parallel");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.energy_short", "AE");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.coolant_short", "Cool");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.output_short", "Out");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.queue_count_short", "Qty %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.queue_capacity_short", "Cap %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.queue_used_short", "Use %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.parallel_count_short", "FT %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.parallel_limit_short", "Max %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.parallel_overflow_short", "Ovr %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.parallel_overflow_percent_short", "Pct %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.virtual_short", "Virtual");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.switch_none", "No Switch");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.network_channel_short", "Net #%s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.switch_normal_short", "Std x%s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.switch_he_short", "HE x%s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.coolant_oc_short", "OC ≤ %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.fx_slot_title", "FX #%s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.fx_slot_idle", "Idle");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.fx_slot_amount", "Amount: %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.ui.fx_slot_cores", "Parallel Cores: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.network_multiplier", "Exchange Multiplier: x%s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.network_standalone", "Standalone (No Switch)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.queue_detail", "Queued Crafts: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.fx_active", "Active FX Workers: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.parallel_detail", "FT Parallel: %s (Limit: %s)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.overclock_detail", "Overclock: %s/%s (%s ticks/batch)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.tooltip.energy_usage", "Power Draw: %s AE/t");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.status.virtual_active", "Virtual Crafting Mode Active");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.status.normal_active", "Crafting Subsystem Online (%s FX)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.status.virtual_hint", "Pool %s max-length F9 hosts with High-Energy Switches, OC & Cooling ON for Virtual Mode");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder.variant_standard", "Standard Casing");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder.variant_standard_desc", "Standalone F9 Crafting Subsystem without logical networking");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder.variant_switch", "Network Switch (x2)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder.variant_switch_desc", "Installs a Network Switch Module for x2 pooled exchange scaling");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder.variant_he_switch", "High-Energy Switch (x8)");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.builder.variant_he_switch_desc", "Installs a High-Energy Switch Module for x8 scaling and Virtual Mode");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.pattern_manager.title", "Smart Pattern Manager");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.pattern_manager.search", "Search patterns...");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.pattern_bus.title", "Smart Pattern Bus");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.title", "ECO Fluid Input Hatch");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.mode_adjacent", "Mode: Adjacent Auto-Pull");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.mode_network", "Mode: ME Network Stocking");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.adjacent_hint", "Install a Network Pull Card to stock coolant directly from the ME network.");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.filter", "Fluid:");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.filter_hint", "Click with fluid container to mark; right-click to clear");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.target", "Stock:");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.input_hatch.set", "Set");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.output_hatch.title", "ECO Fluid Output Hatch");
        REGISTRUM.addRawLang("gui.neoecoae.crafting.output_hatch.hint", "Auto-ejects heated coolant to adjacent fluid handlers.");
        REGISTRUM.addRawLang("tooltip.neoecoae.upload_pattern", "Upload Pattern into available ECO Crafting System");
    }

    private CraftingContent() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Upgrades.add(CoreItems.NETWORK_PULL_CARD.get(), INPUT_HATCH.get(), 1);
            GridServices.register(IEcoPatternStorageService.class, EcoPatternStorageService.class);
        });
    }

    private static BlockEntry<EcoCraftingParallelCoreBlock> parallelCoreBlock(
        String name,
        String lang,
        String level,
        Rarity rarity,
        Supplier<EcoTierSpec> tier,
        Supplier<BlockEntityType<EcoCraftingParallelCoreBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoCraftingParallelCoreBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/crafting_core/parallel_core_" + level);
                Identifier formedId = NeoECOAE.id("block/crafting_core/parallel_core_" + level + "_formed");
                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(EcoCraftingParallelCoreBlock.FORMED)
                            .select(false, BlockModelGenerators.plainVariant(offId))
                            .select(true, BlockModelGenerators.plainVariant(formedId)))
                        .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
                );
                prov.registerSimpleItemModel(ctx.get(), offId);
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model(() -> NonNullBiConsumer.noop())
            .build()
            .register();
    }

    private static BlockEntry<EcoCraftingSystemBlock> craftingHostBlock(
        String name,
        String lang,
        String level,
        Rarity rarity,
        boolean hasSwitchModels,
        Supplier<EcoTierSpec> tier,
        Supplier<BlockEntityType<EcoCraftingSystemBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoCraftingSystemBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/crafting_controller/controller_" + level + "_off");
                MultiVariant off = BlockModelGenerators.plainVariant(offId);
                MultiVariant formed = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/crafting_controller/controller_" + level + "_formed"), offId
                );
                MultiVariant formedM = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/crafting_controller/controller_" + level + "_formed_mirrored"), offId
                );
                MultiVariant swFormed = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/crafting_controller/controller_" + level + "_network_switch_formed"), offId)
                    : formed;
                MultiVariant swFormedM = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/crafting_controller/controller_" + level + "_network_switch_formed_mirrored"), offId)
                    : formedM;
                MultiVariant heFormed = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/crafting_controller/controller_" + level + "_power_network_switch_formed"), offId)
                    : formed;
                MultiVariant heFormedM = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/crafting_controller/controller_" + level + "_power_network_switch_formed_mirrored"), offId)
                    : formedM;

                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(
                            EcoCraftingSystemBlock.FORMED,
                            EcoCraftingSystemBlock.MIRRORED,
                            EcoCraftingSystemBlock.NETWORK_SWITCH,
                            EcoCraftingSystemBlock.HIGH_ENERGY_NETWORK_SWITCH
                        ).generate((isFormed, mirrored, normalSw, highEnergySw) -> {
                            if (!isFormed) {
                                return off;
                            }
                            if (highEnergySw) {
                                return mirrored ? heFormedM : heFormed;
                            }
                            if (normalSw) {
                                return mirrored ? swFormedM : swFormed;
                            }
                            return mirrored ? formedM : formed;
                        }))
                        .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(EcoCraftingSystemBlock.FACING))
                );
                prov.registerSimpleItemModel(ctx.get(), offId);
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model(() -> NonNullBiConsumer.noop())
            .build()
            .register();
    }
}
