package cn.dancingsnow.neoecoae.content.computation;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.api.AECapabilities;
import appeng.blockentity.AEBaseBlockEntity;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationCasingBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationCoolingControllerBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationDriveBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationInterfaceBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationNetworkSwitchBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationSystemBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationTransmitterBlock;
import cn.dancingsnow.neoecoae.block.entity.computation.ComputationMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationCoolingControllerBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationParallelCoreBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationThreadingCoreBlockEntity;
import cn.dancingsnow.neoecoae.client.model.EcoComputationDriveModel;
import cn.dancingsnow.neoecoae.client.model.MultiblockPartModel;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.item.computation.EcoComputationCellItem;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntityEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * Registrum declarations for all ECO Computation Subsystem blocks, Flash Crystal Matrix items,
 * block entities, capabilities, and localization keys.
 */
public final class ComputationContent {

    // =========================================================================
    // Flash Crystal Matrix Items (L4 / L6 / L9)
    // =========================================================================

    public static final ItemEntry<EcoComputationCellItem> ECO_COMPUTATION_CELL_L4 = computationCell(
        "eco_computation_cell_l4", "ECO - CE4 Flash Crystal Matrix", Rarity.UNCOMMON, NETiers.L4
    );

    public static final ItemEntry<EcoComputationCellItem> ECO_COMPUTATION_CELL_L6 = computationCell(
        "eco_computation_cell_l6", "ECO - CE6 Flash Crystal Matrix", Rarity.RARE, NETiers.L6
    );

    public static final ItemEntry<EcoComputationCellItem> ECO_COMPUTATION_CELL_L9 = computationCell(
        "eco_computation_cell_l9", "ECO - CE9 Flash Crystal Matrix", Rarity.EPIC, NETiers.L9
    );

    // =========================================================================
    // Blocks
    // =========================================================================

    public static final BlockEntry<EcoComputationCasingBlock> COMPUTATION_CASING = REGISTRUM
        .block("computation_casing", EcoComputationCasingBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Computation Casing")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/computation_casing");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoComputationCasingBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoComputationInterfaceBlock> COMPUTATION_INTERFACE = REGISTRUM
        .block("computation_interface", EcoComputationInterfaceBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Computation Interface")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/computation_interface");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoComputationInterfaceBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoComputationNetworkSwitchBlock> COMPUTATION_NETWORK_SWITCH = REGISTRUM
        .block("computation_network_switch", p -> new EcoComputationNetworkSwitchBlock(p, false))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Computation Subsystem Network Switch Module")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/computation_network_switch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoComputationNetworkSwitchBlock.FORMED)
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

    public static final BlockEntry<EcoComputationNetworkSwitchBlock> COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH = REGISTRUM
        .block("computation_high_energy_network_switch", p -> new EcoComputationNetworkSwitchBlock(p, true))
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Computation Subsystem High-Energy Network Switch Module")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/computation_high_energy_network_switch");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoComputationNetworkSwitchBlock.FORMED)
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

    public static final BlockEntry<EcoComputationTransmitterBlock> COMPUTATION_TRANSMITTER = REGISTRUM
        .block("computation_transmitter", EcoComputationTransmitterBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO - CI Superconductive Transmitting Bus")
        .blockstate(() -> (ctx, prov) -> {
            Identifier offId = NeoECOAE.id("block/computation_transmitter");
            Identifier formedId = NeoECOAE.id("block/computation_transmitter_formed");
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoComputationTransmitterBlock.FORMED)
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

    public static final BlockEntry<EcoComputationDriveBlock> COMPUTATION_DRIVE = REGISTRUM
        .block("computation_drive", EcoComputationDriveBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO - CD Crystal Matrix Drive")
        .blockstate(() -> (ctx, prov) -> {
            Identifier emptyId = NeoECOAE.id("block/computation_drive_empty");
            Identifier fullId = NeoECOAE.id("block/computation_drive_full");
            MultiVariant unformed = EcoComputationDriveModel.variant(emptyId);
            MultiVariant formed = EcoComputationDriveModel.variant(fullId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoComputationDriveBlock.FORMED)
                        .select(false, unformed)
                        .select(true, formed))
                    .withUnbaked(EcoComputationDriveModel.horizontalFacingDispatch(EcoComputationDriveBlock.FACING))
            );
            prov.registerSimpleItemModel(ctx.get(), emptyId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoComputationThreadingCoreBlock> COMPUTATION_THREADING_CORE_L4 = threadingCoreBlock(
        "computation_threading_core_l4", "ECO - CT4 Threading Core", "l4", Rarity.UNCOMMON, NETiers.L4,
        () -> ComputationContent.COMPUTATION_THREADING_CORE_L4_BE.get()
    );

    public static final BlockEntry<EcoComputationThreadingCoreBlock> COMPUTATION_THREADING_CORE_L6 = threadingCoreBlock(
        "computation_threading_core_l6", "ECO - CT6 Threading Core", "l6", Rarity.RARE, NETiers.L6,
        () -> ComputationContent.COMPUTATION_THREADING_CORE_L6_BE.get()
    );

    public static final BlockEntry<EcoComputationThreadingCoreBlock> COMPUTATION_THREADING_CORE_L9 = threadingCoreBlock(
        "computation_threading_core_l9", "ECO - CT9 Threading Core", "l9", Rarity.EPIC, NETiers.L9,
        () -> ComputationContent.COMPUTATION_THREADING_CORE_L9_BE.get()
    );

    public static final BlockEntry<EcoComputationParallelCoreBlock> COMPUTATION_PARALLEL_CORE_L4 = parallelCoreBlock(
        "computation_parallel_core_l4", "ECO - CP4 Parallel Core", "l4", Rarity.UNCOMMON, NETiers.L4,
        () -> ComputationContent.COMPUTATION_PARALLEL_CORE_L4_BE.get()
    );

    public static final BlockEntry<EcoComputationParallelCoreBlock> COMPUTATION_PARALLEL_CORE_L6 = parallelCoreBlock(
        "computation_parallel_core_l6", "ECO - CP6 Parallel Core", "l6", Rarity.RARE, NETiers.L6,
        () -> ComputationContent.COMPUTATION_PARALLEL_CORE_L6_BE.get()
    );

    public static final BlockEntry<EcoComputationParallelCoreBlock> COMPUTATION_PARALLEL_CORE_L9 = parallelCoreBlock(
        "computation_parallel_core_l9", "ECO - CP9 Parallel Core", "l9", Rarity.EPIC, NETiers.L9,
        () -> ComputationContent.COMPUTATION_PARALLEL_CORE_L9_BE.get()
    );

    public static final BlockEntry<EcoComputationCoolingControllerBlock> COMPUTATION_COOLING_CONTROLLER_L4 = coolingControllerBlock(
        "computation_cooling_controller_l4", "ECO - CC4 Cooling Controller", "l4", Rarity.UNCOMMON, NETiers.L4,
        () -> ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4_BE.get()
    );

    public static final BlockEntry<EcoComputationCoolingControllerBlock> COMPUTATION_COOLING_CONTROLLER_L6 = coolingControllerBlock(
        "computation_cooling_controller_l6", "ECO - CC6 Cooling Controller", "l6", Rarity.RARE, NETiers.L6,
        () -> ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6_BE.get()
    );

    public static final BlockEntry<EcoComputationCoolingControllerBlock> COMPUTATION_COOLING_CONTROLLER_L9 = coolingControllerBlock(
        "computation_cooling_controller_l9", "ECO - CC9 Cooling Controller", "l9", Rarity.EPIC, NETiers.L9,
        () -> ComputationContent.COMPUTATION_COOLING_CONTROLLER_L9_BE.get()
    );

    public static final BlockEntry<EcoComputationSystemBlock> COMPUTATION_SYSTEM_L4 = computationHostBlock(
        "computation_system_l4", "ECO - C4 Computation Subsystem Host", "l4", Rarity.UNCOMMON, false, NETiers.L4,
        () -> ComputationContent.COMPUTATION_SYSTEM_L4_BE.get()
    );

    public static final BlockEntry<EcoComputationSystemBlock> COMPUTATION_SYSTEM_L6 = computationHostBlock(
        "computation_system_l6", "ECO - C6 Computation Subsystem Host", "l6", Rarity.RARE, false, NETiers.L6,
        () -> ComputationContent.COMPUTATION_SYSTEM_L6_BE.get()
    );

    public static final BlockEntry<EcoComputationSystemBlock> COMPUTATION_SYSTEM_L9 = computationHostBlock(
        "computation_system_l9", "ECO - C9 Computation Subsystem Host", "l9", Rarity.EPIC, true, NETiers.L9,
        () -> ComputationContent.COMPUTATION_SYSTEM_L9_BE.get()
    );

    // =========================================================================
    // Block Entities
    // =========================================================================

    public static final BlockEntityEntry<ComputationMemberBlockEntity> COMPUTATION_CASING_BE = REGISTRUM
        .blockEntity("computation_casing", ComputationMemberBlockEntity::new)
        .validBlock(COMPUTATION_CASING)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_CASING.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationInterfaceBlockEntity> COMPUTATION_INTERFACE_BE = REGISTRUM
        .blockEntity("computation_interface", EcoComputationInterfaceBlockEntity::new)
        .validBlock(COMPUTATION_INTERFACE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_INTERFACE.get().asItem()))
        .register();

    public static final BlockEntityEntry<ComputationMemberBlockEntity> COMPUTATION_NETWORK_SWITCH_BE = REGISTRUM
        .blockEntity("computation_network_switch", ComputationMemberBlockEntity::new)
        .validBlock(COMPUTATION_NETWORK_SWITCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_NETWORK_SWITCH.get().asItem()))
        .register();

    public static final BlockEntityEntry<ComputationMemberBlockEntity> COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH_BE = REGISTRUM
        .blockEntity("computation_high_energy_network_switch", ComputationMemberBlockEntity::new)
        .validBlock(COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get().asItem()))
        .register();

    public static final BlockEntityEntry<ComputationMemberBlockEntity> COMPUTATION_TRANSMITTER_BE = REGISTRUM
        .blockEntity("computation_transmitter", ComputationMemberBlockEntity::new)
        .validBlock(COMPUTATION_TRANSMITTER)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_TRANSMITTER.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationDriveBlockEntity> COMPUTATION_DRIVE_BE = REGISTRUM
        .blockEntity("computation_drive", EcoComputationDriveBlockEntity::new)
        .validBlock(COMPUTATION_DRIVE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_DRIVE.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationThreadingCoreBlockEntity> COMPUTATION_THREADING_CORE_L4_BE = REGISTRUM
        .<EcoComputationThreadingCoreBlockEntity>blockEntity(
            "computation_threading_core_l4",
            (type, pos, state) -> new EcoComputationThreadingCoreBlockEntity(type, pos, state, NETiers.L4)
        )
        .validBlock(COMPUTATION_THREADING_CORE_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_THREADING_CORE_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationThreadingCoreBlockEntity> COMPUTATION_THREADING_CORE_L6_BE = REGISTRUM
        .<EcoComputationThreadingCoreBlockEntity>blockEntity(
            "computation_threading_core_l6",
            (type, pos, state) -> new EcoComputationThreadingCoreBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(COMPUTATION_THREADING_CORE_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_THREADING_CORE_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationThreadingCoreBlockEntity> COMPUTATION_THREADING_CORE_L9_BE = REGISTRUM
        .<EcoComputationThreadingCoreBlockEntity>blockEntity(
            "computation_threading_core_l9",
            (type, pos, state) -> new EcoComputationThreadingCoreBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(COMPUTATION_THREADING_CORE_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_THREADING_CORE_L9.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationParallelCoreBlockEntity> COMPUTATION_PARALLEL_CORE_L4_BE = REGISTRUM
        .<EcoComputationParallelCoreBlockEntity>blockEntity(
            "computation_parallel_core_l4",
            (type, pos, state) -> new EcoComputationParallelCoreBlockEntity(type, pos, state, NETiers.L4)
        )
        .validBlock(COMPUTATION_PARALLEL_CORE_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_PARALLEL_CORE_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationParallelCoreBlockEntity> COMPUTATION_PARALLEL_CORE_L6_BE = REGISTRUM
        .<EcoComputationParallelCoreBlockEntity>blockEntity(
            "computation_parallel_core_l6",
            (type, pos, state) -> new EcoComputationParallelCoreBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(COMPUTATION_PARALLEL_CORE_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_PARALLEL_CORE_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationParallelCoreBlockEntity> COMPUTATION_PARALLEL_CORE_L9_BE = REGISTRUM
        .<EcoComputationParallelCoreBlockEntity>blockEntity(
            "computation_parallel_core_l9",
            (type, pos, state) -> new EcoComputationParallelCoreBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(COMPUTATION_PARALLEL_CORE_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_PARALLEL_CORE_L9.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationCoolingControllerBlockEntity> COMPUTATION_COOLING_CONTROLLER_L4_BE = REGISTRUM
        .<EcoComputationCoolingControllerBlockEntity>blockEntity(
            "computation_cooling_controller_l4",
            (type, pos, state) -> new EcoComputationCoolingControllerBlockEntity(type, pos, state, NETiers.L4)
        )
        .validBlock(COMPUTATION_COOLING_CONTROLLER_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_COOLING_CONTROLLER_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationCoolingControllerBlockEntity> COMPUTATION_COOLING_CONTROLLER_L6_BE = REGISTRUM
        .<EcoComputationCoolingControllerBlockEntity>blockEntity(
            "computation_cooling_controller_l6",
            (type, pos, state) -> new EcoComputationCoolingControllerBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(COMPUTATION_COOLING_CONTROLLER_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_COOLING_CONTROLLER_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationCoolingControllerBlockEntity> COMPUTATION_COOLING_CONTROLLER_L9_BE = REGISTRUM
        .<EcoComputationCoolingControllerBlockEntity>blockEntity(
            "computation_cooling_controller_l9",
            (type, pos, state) -> new EcoComputationCoolingControllerBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(COMPUTATION_COOLING_CONTROLLER_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_COOLING_CONTROLLER_L9.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationSystemBlockEntity> COMPUTATION_SYSTEM_L4_BE = REGISTRUM
        .<EcoComputationSystemBlockEntity>blockEntity(
            "computation_system_l4",
            (type, pos, state) -> new EcoComputationSystemBlockEntity(type, pos, state, NETiers.L4)
        )
        .validBlock(COMPUTATION_SYSTEM_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_SYSTEM_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationSystemBlockEntity> COMPUTATION_SYSTEM_L6_BE = REGISTRUM
        .<EcoComputationSystemBlockEntity>blockEntity(
            "computation_system_l6",
            (type, pos, state) -> new EcoComputationSystemBlockEntity(type, pos, state, NETiers.L6)
        )
        .validBlock(COMPUTATION_SYSTEM_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_SYSTEM_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoComputationSystemBlockEntity> COMPUTATION_SYSTEM_L9_BE = REGISTRUM
        .<EcoComputationSystemBlockEntity>blockEntity(
            "computation_system_l9",
            (type, pos, state) -> new EcoComputationSystemBlockEntity(type, pos, state, NETiers.L9)
        )
        .validBlock(COMPUTATION_SYSTEM_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, COMPUTATION_SYSTEM_L9.get().asItem()))
        .register();

    static {
        REGISTRUM.addRawLang("tooltip.neoecoae.computation_cell", "Provides %s bytes of computation memory");
        REGISTRUM.addRawLang("tooltip.neoecoae.computation_cell.install", "Install in an ECO - CD Crystal Matrix Drive");
        REGISTRUM.addRawLang("gui.neoecoae.computation.title", "Computation Controller");
        REGISTRUM.addRawLang("gui.neoecoae.computation.interface.title", "ECO Computation Interface");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder_hint", "Preview, mirror and build the Computation Subsystem");
        REGISTRUM.addRawLang("gui.neoecoae.computation.host.status_formed", "Formed: %s Columns");
        REGISTRUM.addRawLang("gui.neoecoae.computation.host.status_unformed", "Unformed (use Auto-Builder to assemble)");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.controls", "Controls");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.cpu", "CPU");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.storage", "Memory");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.threads", "Threads");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.parallel", "Parallel");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.depth", "Depth");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.cycle", "Cycle");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.fast", "Fast");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.depth_title", "Deep Pattern Substitution");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.depth_desc", "Allow crafting planner to evaluate fuzzy / substitute pattern inputs");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.cycle_title", "Cycle Planning");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.cycle_desc", "Allow recursive and cyclic catalyst recipes during planning");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.fast_title", "Fast Planner");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.fast_desc", "Prioritize high-throughput batch scheduling over minimal byte overhead");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.on", "Enabled");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.switch.off", "Disabled");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.used", "Used");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.cap", "Cap");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.free", "Free");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.run", "Run");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.tot", "Tot");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.par", "Par");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.mult", "Mult");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.stat.thr", "Thr");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.jobs_title", "Active Crafting Jobs");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.processors_header", "Processors (%s)");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.jobs_empty", "No active crafting jobs");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.jobs_toggle", "Active CPU Jobs");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.jobs_toggle_hint", "Show or hide active jobs on this computation host");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.job_pause", "Pause Job");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.job_resume", "Resume Job");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.job_cancel", "Cancel Job");
        REGISTRUM.addRawLang("gui.neoecoae.computation.ui.job_controls_hint", "Left-click: Pause/Resume | Right-click: Cancel");
        REGISTRUM.addRawLang("gui.neoecoae.computation.status.endgame_active", "Endgame Mode Active (Unbounded CPU)");
        REGISTRUM.addRawLang("gui.neoecoae.computation.status.endgame_hint", "Pool 8 max-length C9 hosts with High-Energy Switches & all CE9 matrices");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder.variant_standard", "Standard Casing");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder.variant_standard_desc", "Standalone C9 Computation Subsystem");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder.variant_switch", "Network Switch (x2)");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder.variant_switch_desc", "Installs a Network Switch Module for x2 pooled scaling");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder.variant_he_switch", "High-Energy Switch (x8)");
        REGISTRUM.addRawLang("gui.neoecoae.computation.builder.variant_he_switch_desc", "Installs a High-Energy Switch Module for x8 scaling and Endgame Mode");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.title", "Crafting Plan");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.title_bytes", "Crafting Plan - %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.title_partial", "Plan (%s/%s) - %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.calculating", "Calculating Crafting Plan...");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.meta_cycles", "Cycles: %s · %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_btn", "Crafting CPU: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_none", "None");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_eco_tier", "ECO-%s Cluster");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_vanilla", "AE2 CPU");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_auto", "Auto (%s)");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_status", "Bytes: %s · Parallel: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_tooltip_title", "Selected Crafting CPU");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_coprocessors", "Co-Processors");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cpu_cycle_hint", "Left/Right click or scroll to switch CPU");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cancel", "Cancel");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.start", "Start");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.status_undecided", "Planner timed out or exceeded graph budget");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.borrowed_seed_eco_only", "Borrowed seeds require an ECO Computation CPU");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.cancelled", "Calculation cancelled");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.failed", "Crafting calculation failed");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.incomplete", "Missing required ingredients");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.no_cpu", "No crafting CPUs available");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.no_suitable_cpu", "No suitable crafting CPU available");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.cpu_busy", "Selected crafting CPU is busy");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.cpu_offline", "Selected crafting CPU is offline");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.cpu_too_small", "Crafting CPU storage is too small");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.error.missing_ingredient", "Missing ingredient: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.missing_seed", "Seed -%s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.missing", "Miss: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.borrowed", "Loan: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.cycle", "Cycle: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.craft", "Craft: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.emitted", "Emit: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.stored", "Stored: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.cell.return_seed", "Keep: %s");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.missing_seed", "Missing Seed");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.missing", "Missing");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.self_amplifying", "Self-Amplifying");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.cycle", "Cycle");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.borrowed", "Borrowed Seed");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.emitted", "Emitted");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.craft", "To Craft");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.badge.stored", "Stored");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.missing", "Missing");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.stored", "From Storage");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.borrowed", "Borrowed from Active CPU");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.cycle_craft", "Cyclic Craft");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.craft", "To Craft");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.emitted", "ME Level Emitter");
        REGISTRUM.addRawLang("gui.neoecoae.craft_confirm.tip.return_seed", "Returned Seed");
    }

    private ComputationContent() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_CASING_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_INTERFACE_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_NETWORK_SWITCH_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_TRANSMITTER_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_DRIVE_BE.get(), (be, side) -> be);
        event.registerBlockEntity(Capabilities.Item.BLOCK, COMPUTATION_DRIVE_BE.get(), (be, side) -> be.cellHandler());
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_THREADING_CORE_L4_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_THREADING_CORE_L6_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_THREADING_CORE_L9_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_PARALLEL_CORE_L4_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_PARALLEL_CORE_L6_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_PARALLEL_CORE_L9_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_COOLING_CONTROLLER_L4_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_COOLING_CONTROLLER_L6_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_COOLING_CONTROLLER_L9_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_SYSTEM_L4_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_SYSTEM_L6_BE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COMPUTATION_SYSTEM_L9_BE.get(), (be, side) -> be);
    }

    private static ItemEntry<EcoComputationCellItem> computationCell(
        String name,
        String lang,
        Rarity rarity,
        Supplier<EcoTierSpec> tier
    ) {
        return REGISTRUM
            .item(name, p -> new EcoComputationCellItem(p.stacksTo(8).rarity(rarity), tier))
            .lang(lang)
            .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
                ctx.get(),
                net.minecraft.client.data.models.model.ItemModelUtils.plainModel(NeoECOAE.id("item/" + name))
            ))
            .register();
    }

    private static BlockEntry<EcoComputationThreadingCoreBlock> threadingCoreBlock(
        String name,
        String lang,
        String level,
        Rarity rarity,
        Supplier<EcoTierSpec> tier,
        Supplier<BlockEntityType<EcoComputationThreadingCoreBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoComputationThreadingCoreBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/computation_core/threading_core_" + level);
                MultiVariant off = BlockModelGenerators.plainVariant(offId);
                MultiVariant formed = BlockModelGenerators.plainVariant(NeoECOAE.id("block/computation_core/threading_core_" + level + "_formed"));
                MultiVariant working = BlockModelGenerators.plainVariant(NeoECOAE.id("block/computation_core/threading_core_" + level + "_working"));
                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(
                            EcoComputationThreadingCoreBlock.FORMED,
                            EcoComputationThreadingCoreBlock.WORKING
                        ).generate((isFormed, isWorking) -> isWorking ? working : (isFormed ? formed : off)))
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

    private static BlockEntry<EcoComputationParallelCoreBlock> parallelCoreBlock(
        String name,
        String lang,
        String level,
        Rarity rarity,
        Supplier<EcoTierSpec> tier,
        Supplier<BlockEntityType<EcoComputationParallelCoreBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoComputationParallelCoreBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/computation_core/parallel_core_" + level);
                Identifier formedId = NeoECOAE.id("block/computation_core/parallel_core_" + level + "_formed");
                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(EcoComputationParallelCoreBlock.FORMED)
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

    private static BlockEntry<EcoComputationCoolingControllerBlock> coolingControllerBlock(
        String name,
        String lang,
        String level,
        Rarity rarity,
        Supplier<EcoTierSpec> tier,
        Supplier<BlockEntityType<EcoComputationCoolingControllerBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoComputationCoolingControllerBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/computation_cooling_controller/controller_" + level + "_off");
                MultiVariant off = BlockModelGenerators.plainVariant(offId);
                MultiVariant formed = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/computation_cooling_controller/controller_" + level + "_formed"), offId
                );
                MultiVariant formedM = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/computation_cooling_controller/controller_" + level + "_formed_mirrored"), offId
                );
                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(
                            EcoComputationCoolingControllerBlock.FORMED,
                            EcoComputationCoolingControllerBlock.MIRRORED
                        ).generate((isFormed, mirrored) -> !isFormed ? off : (mirrored ? formedM : formed)))
                        .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(EcoComputationCoolingControllerBlock.FACING))
                );
                prov.registerSimpleItemModel(ctx.get(), offId);
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model(() -> NonNullBiConsumer.noop())
            .build()
            .register();
    }

    private static BlockEntry<EcoComputationSystemBlock> computationHostBlock(
        String name,
        String lang,
        String level,
        Rarity rarity,
        boolean hasSwitchModels,
        Supplier<EcoTierSpec> tier,
        Supplier<BlockEntityType<EcoComputationSystemBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoComputationSystemBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/computation_controller/controller_" + level + "_off");
                MultiVariant off = BlockModelGenerators.plainVariant(offId);
                MultiVariant formed = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/computation_controller/controller_" + level + "_formed"), offId
                );
                MultiVariant formedM = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/computation_controller/controller_" + level + "_formed_mirrored"), offId
                );
                MultiVariant swFormed = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/computation_controller/controller_" + level + "_network_switch_formed"), offId)
                    : formed;
                MultiVariant swFormedM = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/computation_controller/controller_" + level + "_network_switch_formed_mirrored"), offId)
                    : formedM;
                MultiVariant heFormed = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/computation_controller/controller_" + level + "_power_network_switch_formed"), offId)
                    : formed;
                MultiVariant heFormedM = hasSwitchModels
                    ? MultiblockPartModel.formedVariant(
                        NeoECOAE.id("block/computation_controller/controller_" + level + "_power_network_switch_formed_mirrored"), offId)
                    : formedM;

                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(
                            EcoComputationSystemBlock.FORMED,
                            EcoComputationSystemBlock.MIRRORED,
                            EcoComputationSystemBlock.NETWORK_SWITCH,
                            EcoComputationSystemBlock.HIGH_ENERGY_NETWORK_SWITCH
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
                        .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(EcoComputationSystemBlock.FACING))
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
