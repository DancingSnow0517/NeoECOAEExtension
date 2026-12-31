package cn.dancingsnow.neoecoae.content.crafting;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.api.AECapabilities;
import appeng.api.config.CondenserOutput;
import appeng.api.config.Settings;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.items.IAEItemPowerStorage;
import appeng.api.networking.GridServices;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.upgrades.Upgrades;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.blockentity.misc.ChargerRecipes;
import appeng.core.AEConfig;
import appeng.core.definitions.AEBlockEntities;
import appeng.core.definitions.AEItems;
import appeng.recipes.handlers.ChargerRecipe;
import appeng.recipes.handlers.InscriberRecipe;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.crafting.EcoCraftingCapabilities;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * Phase 4 ECO Crafting Subsystem registrations: Network Pull Card, 14 multiblock blocks (L4/L6/L9
 * controllers, L4/L6/L9 parallel cores, FX worker &amp; monitor core, Smart Pattern Bus, Interface,
 * Casing, Vent, Fluid Input/Output Hatches, Normal &amp; High-Energy Network Switches), and all
 * AE2-networked block entities.
 */
public final class CraftingContent {
    // -------------------------------------------------------------------------
    // 1. Crafting Multiblock Blocks (Hosts first, then multiblock members)
    // -------------------------------------------------------------------------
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
        .registerCapability(event -> {
            var type = CraftingContent.CRAFTING_PATTERN_BUS_BE.get();
            event.registerBlockEntity(Capabilities.Item.BLOCK, type, (be, side) -> be.patternInventory().toResourceHandler());
            event.registerBlockEntity(EcoCraftingCapabilities.CRAFTING_PROGRESS, type, (be, side) -> be);
        })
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
        .registerCapability(event -> event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            CraftingContent.CRAFTING_SYSTEM_L4_BE.get(),
            (be, side) -> be
        ))
        .register();

    public static final BlockEntityEntry<EcoCraftingSystemBlockEntity> CRAFTING_SYSTEM_L6_BE = REGISTRUM
        .<EcoCraftingSystemBlockEntity>blockEntity(
            "crafting_system_l6",
            (type, pos, state) -> new EcoCraftingSystemBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(CRAFTING_SYSTEM_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_SYSTEM_L6.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            CraftingContent.CRAFTING_SYSTEM_L6_BE.get(),
            (be, side) -> be
        ))
        .register();

    public static final BlockEntityEntry<EcoCraftingSystemBlockEntity> CRAFTING_SYSTEM_L9_BE = REGISTRUM
        .<EcoCraftingSystemBlockEntity>blockEntity(
            "crafting_system_l9",
            (type, pos, state) -> new EcoCraftingSystemBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(CRAFTING_SYSTEM_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, CRAFTING_SYSTEM_L9.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            CraftingContent.CRAFTING_SYSTEM_L9_BE.get(),
            (be, side) -> be
        ))
        .register();

    private CraftingContent() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            AEBlockEntities.MOLECULAR_ASSEMBLER.get(),
            (be, side) -> pattern -> {
                var current = be.getCurrentPattern();
                if (current == null || !current.getDefinition().equals(pattern.getDefinition())) {
                    return null;
                }
                if (!be.isPowered()) {
                    return EcoMachineProgress.single(EcoProgressLane.stalled(
                        null,
                        -1.0F,
                        1L,
                        -1L,
                        Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_power")
                    ));
                }
                int pct = Math.clamp(be.getCraftingProgress(), 0, 100);
                return EcoMachineProgress.single(EcoProgressLane.runningSingle(pct / 100.0F, -1L, -1, -1.0F, null));
            }
        );

        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            AEBlockEntities.INSCRIBER.get(),
            (be, side) -> pattern -> {
                GenericStack primary = pattern.getPrimaryOutput();
                if (primary == null || !(primary.what() instanceof AEItemKey outKey)) {
                    return null;
                }
                var inv = be.getInternalInventory();
                long availCrafts = estimateInscriberCrafts(pattern, inv);
                long queuedBehind = availCrafts > 0L ? Math.max(0L, availCrafts - 1L) : -1L;

                InscriberRecipe task = be.getTask();
                if (task != null) {
                    ItemStack resultStack = task.result().create();
                    if (!outKey.matches(resultStack)) {
                        return null;
                    }
                    int max = Math.max(1, be.getMaxProcessingTime());
                    int cur = Math.clamp(be.getProcessingTime(), 0, max);
                    int speedFactor = switch (be.getUpgrades().getInstalledUpgrades(AEItems.SPEED_CARD)) {
                        case 1 -> 3;
                        case 2 -> 5;
                        case 3 -> 10;
                        case 4 -> 50;
                        default -> 2;
                    };
                    float cycleTicks = (float) Math.ceil(max / (double) speedFactor);
                    if (be.isSmash()) {
                        return EcoMachineProgress.single(EcoProgressLane.runningSingle(1.0F, queuedBehind, 0, cycleTicks, null));
                    }
                    if (!inv.insertItem(3, resultStack, true).isEmpty()) {
                        return EcoMachineProgress.single(EcoProgressLane.waitingOutput(null, 1L, queuedBehind, null));
                    }
                    if (!be.getMainNode().isPowered() && be.getInternalCurrentPower() < 20.0D) {
                        return EcoMachineProgress.single(EcoProgressLane.stalled(
                            null,
                            cur / (float) max,
                            1L,
                            queuedBehind,
                            Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_power")
                        ));
                    }
                    float progress = cur / (float) max;
                    int remTicks = max > cur
                        ? (int) Math.ceil((max - cur) / (double) speedFactor)
                        : 0;
                    return EcoMachineProgress.single(EcoProgressLane.runningSingle(progress, queuedBehind, remTicks, cycleTicks, null));
                }
                if (outKey.matches(inv.getStackInSlot(3))) {
                    return EcoMachineProgress.single(EcoProgressLane.waitingOutput(null, 1L, queuedBehind, null));
                }
                for (int slot = 0; slot < 3; slot++) {
                    if (matchesAnyPatternInput(pattern, inv.getStackInSlot(slot))) {
                        return EcoMachineProgress.single(EcoProgressLane.stalled(
                            null,
                            -1.0F,
                            1L,
                            queuedBehind,
                            Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_recipe")
                        ));
                    }
                }
                return null;
            }
        );

        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            AEBlockEntities.CHARGER.get(),
            (be, side) -> pattern -> {
                GenericStack primary = pattern.getPrimaryOutput();
                if (primary == null || !(primary.what() instanceof AEItemKey outKey)) {
                    return null;
                }
                ItemStack stack = be.getInternalInventory().getStackInSlot(0);
                if (stack.isEmpty()) {
                    return null;
                }
                if (stack.getItem() instanceof IAEItemPowerStorage ps) {
                    if (outKey.getItem() != stack.getItem()) {
                        return null;
                    }
                    double max = ps.getAEMaxPower(stack);
                    double cur = ps.getAECurrentPower(stack);
                    if (max <= 0.0D) {
                        return null;
                    }
                    if (cur >= max) {
                        return EcoMachineProgress.single(EcoProgressLane.waitingOutput(null, 1L, 0L, null));
                    }
                    if (!be.isWorking() && !be.getMainNode().isPowered() && be.getInternalCurrentPower() < 1.0D) {
                        return EcoMachineProgress.single(EcoProgressLane.stalled(
                            null,
                            (float) Math.clamp(cur / max, 0.0D, 1.0D),
                            1L,
                            0L,
                            Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_power")
                        ));
                    }
                    float progress = (float) Math.clamp(cur / max, 0.0D, 1.0D);
                    double ratePerTick = ps.getChargeRate(stack) * AEConfig.instance().getChargerChargeRate();
                    int remTicks = ratePerTick > 0.0D ? (int) Math.ceil((max - cur) / ratePerTick) : -1;
                    float cycleTicks = ratePerTick > 0.0D ? (float) Math.ceil(max / ratePerTick) : -1.0F;
                    return EcoMachineProgress.single(EcoProgressLane.runningSingle(progress, 0L, remTicks, cycleTicks, null));
                }
                if (be.getLevel() instanceof ServerLevel serverLevel) {
                    ChargerRecipe recipe = ChargerRecipes.findRecipe(serverLevel, stack);
                    if (recipe != null) {
                        if (!outKey.matches(recipe.result().create())) {
                            return null;
                        }
                        if (!be.isWorking() && !be.getMainNode().isPowered() && be.getInternalCurrentPower() < 1599.0D) {
                            return EcoMachineProgress.single(EcoProgressLane.stalled(
                                null,
                                -1.0F,
                                1L,
                                0L,
                                Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_power")
                            ));
                        }
                        double max = Math.max(1.0D, be.getInternalMaxPower());
                        double cur = be.getInternalCurrentPower();
                        float progress = (float) Math.clamp(cur / max, 0.0D, 1.0D);
                        return EcoMachineProgress.single(EcoProgressLane.runningSingle(progress, 0L, -1, -1.0F, null));
                    }
                }
                if (outKey.matches(stack)) {
                    return EcoMachineProgress.single(EcoProgressLane.waitingOutput(null, 1L, 0L, null));
                }
                if (matchesAnyPatternInput(pattern, stack)) {
                    return EcoMachineProgress.single(EcoProgressLane.stalled(
                        null,
                        -1.0F,
                        1L,
                        0L,
                        Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_recipe")
                    ));
                }
                return null;
            }
        );

        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            AEBlockEntities.CONDENSER.get(),
            (be, side) -> pattern -> {
                GenericStack primary = pattern.getPrimaryOutput();
                if (primary == null || !(primary.what() instanceof AEItemKey outKey)) {
                    return null;
                }
                CondenserOutput mode = be.getConfigManager().getSetting(Settings.CONDENSER_OUTPUT);
                Item expected = switch (mode) {
                    case MATTER_BALLS -> AEItems.MATTER_BALL.asItem();
                    case SINGULARITY -> AEItems.SINGULARITY.asItem();
                    default -> null;
                };
                if (expected == null || outKey.getItem() != expected) {
                    return null;
                }
                double req = be.getRequiredPower();
                double stored = be.getStoredPower();
                if (req <= 0.0D) {
                    return null;
                }
                if (stored >= req) {
                    return EcoMachineProgress.single(EcoProgressLane.waitingOutput(null, 1L, -1L, null));
                }
                float progress = (float) Math.clamp(stored / req, 0.0D, 1.0D);
                return EcoMachineProgress.single(EcoProgressLane.runningSingle(progress, -1L, -1, -1.0F, null));
            }
        );
    }

    private static long estimateInscriberCrafts(IPatternDetails pattern, appeng.api.inventories.InternalInventory inv) {
        long minCrafts = Long.MAX_VALUE;
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            long req = Math.max(1L, input.getMultiplier());
            long avail = 0L;
            for (GenericStack possible : input.getPossibleInputs()) {
                if (!(possible.what() instanceof AEItemKey itemKey)) {
                    continue;
                }
                long needed = req * Math.max(1L, possible.amount());
                long found = 0L;
                for (int slot = 0; slot < 3; slot++) {
                    ItemStack stack = inv.getStackInSlot(slot);
                    if (!stack.isEmpty() && itemKey.matches(stack)) {
                        found += stack.getCount();
                    }
                }
                avail += found / needed;
            }
            if (avail < minCrafts) {
                minCrafts = avail;
            }
        }
        return minCrafts == Long.MAX_VALUE ? 0L : minCrafts;
    }

    private static boolean matchesAnyPatternInput(IPatternDetails pattern, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            for (GenericStack possible : input.getPossibleInputs()) {
                if (possible.what() instanceof AEItemKey itemKey && itemKey.matches(stack)) {
                    return true;
                }
            }
        }
        return false;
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
