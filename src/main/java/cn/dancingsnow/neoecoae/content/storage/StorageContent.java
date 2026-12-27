package cn.dancingsnow.neoecoae.content.storage;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.api.AECapabilities;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.upgrades.Upgrades;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoEnergyCellBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageCasingBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageInterfaceBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageVentBlock;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoEnergyCellBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.StorageMemberBlockEntity;
import cn.dancingsnow.neoecoae.client.color.EcoCellStateTintSource;
import cn.dancingsnow.neoecoae.client.model.EcoDriveModel;
import cn.dancingsnow.neoecoae.client.model.MultiblockPartModel;
import cn.dancingsnow.neoecoae.client.renderer.EcoDriveRenderer;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.item.storage.EcoInfiniteKeyCellItem;
import cn.dancingsnow.neoecoae.item.storage.EcoStorageCellItem;
import cn.dancingsnow.neoecoae.registration.EcoCellTypeEntry;
import cn.dancingsnow.neoecoae.util.EcoDropSaved;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntityEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.model.generators.blockstate.CustomBlockStateModelBuilder;
import net.neoforged.neoforge.client.model.generators.blockstate.UnbakedMutator;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Phase 3 ECO Storage System registrations: native {@code ECO_CELL_TYPE} channels, storage components,
 * housings, L4/L6/L9 Item & Fluid matrices, Infinite Base Resource & Creative matrices, and the 6
 * variable-length mirrorable multiblock blocks & AE2-networked block entities.
 */
public final class StorageContent {
    // -------------------------------------------------------------------------
    // 1. Native Game Registry: neoecoae:eco_cell_type
    // -------------------------------------------------------------------------
    public static final EcoCellTypeEntry CELL_TYPE_ITEM = REGISTRUM
        .ecoCellType("item", AEKeyType.items())
        .displayName(Component.translatable("cell_type.neoecoae.item"))
        .maxTypes(315)
        .accentColor(0xFFFFAC38)
        .register();

    public static final EcoCellTypeEntry CELL_TYPE_FLUID = REGISTRUM
        .ecoCellType("fluid", AEKeyType.fluids())
        .displayName(Component.translatable("cell_type.neoecoae.fluid"))
        .maxTypes(25)
        .accentColor(0xFF4EC2FF)
        .register();

    // -------------------------------------------------------------------------
    // 2. Storage Components & Matrix Housings
    // -------------------------------------------------------------------------
    public static final ItemEntry<Item> ECO_CELL_COMPONENT_16M = REGISTRUM
        .item("eco_cell_component_16m", Item::new)
        .lang("16M ECO Storage Component")
        .register();

    public static final ItemEntry<Item> ECO_CELL_COMPONENT_64M = REGISTRUM
        .item("eco_cell_component_64m", Item::new)
        .lang("64M ECO Storage Component")
        .register();

    public static final ItemEntry<Item> ECO_CELL_COMPONENT_256M = REGISTRUM
        .item("eco_cell_component_256m", Item::new)
        .lang("256M ECO Storage Component")
        .register();

    public static final ItemEntry<Item> ECO_INFINITE_CELL_COMPONENT = REGISTRUM
        .<Item>item("eco_infinite_cell_component", p -> new Item(p.rarity(Rarity.EPIC)) {
            @Override
            public void appendHoverText(
                ItemStack stack,
                TooltipContext context,
                TooltipDisplay tooltipDisplay,
                java.util.function.Consumer<Component> lines,
                TooltipFlag flag
            ) {
                lines.accept(Component.translatable("tooltip.neoecoae.infinite_component.header")
                    .withStyle(ChatFormatting.AQUA));
                lines.accept(Component.translatable("tooltip.neoecoae.infinite_component.components")
                    .withStyle(ChatFormatting.GRAY));
                lines.accept(Component.translatable("tooltip.neoecoae.infinite_component.matrices")
                    .withStyle(ChatFormatting.GRAY));
            }
        })
        .lang("ECO Infinite Storage Component")
        .tag(NETags.Items.INFINITE_CELL_COMPONENTS)
        .register();

    public static final ItemEntry<Item> ECO_ITEM_CELL_HOUSING = REGISTRUM
        .item("eco_item_cell_housing", Item::new)
        .lang("ECO Storage Matrix Housing (Item)")
        .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.plainModel(ModelTemplates.FLAT_ITEM.create(
                ctx.get(),
                TextureMapping.layer0(new Material(NeoECOAE.id("item/eco_cells/item_cell_housing"))),
                prov.modelOutput
            ))
        ))
        .register();

    public static final ItemEntry<Item> ECO_FLUID_CELL_HOUSING = REGISTRUM
        .item("eco_fluid_cell_housing", Item::new)
        .lang("ECO Storage Matrix Housing (Fluid)")
        .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.plainModel(ModelTemplates.FLAT_ITEM.create(
                ctx.get(),
                TextureMapping.layer0(new Material(NeoECOAE.id("item/eco_cells/fluid_cell_housing"))),
                prov.modelOutput
            ))
        ))
        .register();

    // -------------------------------------------------------------------------
    // 3. ECO Storage Matrices (Standard L4/L6/L9 + Infinite Base Resource + Creative)
    // -------------------------------------------------------------------------
    public static final ItemEntry<EcoStorageCellItem> ECO_ITEM_CELL_16M = standardCell(
        "eco_item_storage_cell_16m", "ECO - LE4 Storage Matrix (Item)",
        NETiers.L4, CELL_TYPE_ITEM, "item_cell_housing", "cell_light_l4", Rarity.COMMON
    );

    public static final ItemEntry<EcoStorageCellItem> ECO_ITEM_CELL_64M = standardCell(
        "eco_item_storage_cell_64m", "ECO - LE6 Storage Matrix (Item)",
        NETiers.L6, CELL_TYPE_ITEM, "item_cell_housing", "cell_light_l6", Rarity.RARE
    );

    public static final ItemEntry<EcoStorageCellItem> ECO_ITEM_CELL_256M = standardCell(
        "eco_item_storage_cell_256m", "ECO - LE9 Storage Matrix (Item)",
        NETiers.L9, CELL_TYPE_ITEM, "item_cell_housing", "cell_light_l9", Rarity.EPIC
    );

    public static final ItemEntry<EcoStorageCellItem> ECO_FLUID_CELL_16M = standardCell(
        "eco_fluid_storage_cell_16m", "ECO - LE4 Storage Matrix (Fluid)",
        NETiers.L4, CELL_TYPE_FLUID, "fluid_cell_housing", "cell_light_l4", Rarity.COMMON
    );

    public static final ItemEntry<EcoStorageCellItem> ECO_FLUID_CELL_64M = standardCell(
        "eco_fluid_storage_cell_64m", "ECO - LE6 Storage Matrix (Fluid)",
        NETiers.L6, CELL_TYPE_FLUID, "fluid_cell_housing", "cell_light_l6", Rarity.RARE
    );

    public static final ItemEntry<EcoStorageCellItem> ECO_FLUID_CELL_256M = standardCell(
        "eco_fluid_storage_cell_256m", "ECO - LE9 Storage Matrix (Fluid)",
        NETiers.L9, CELL_TYPE_FLUID, "fluid_cell_housing", "cell_light_l9", Rarity.EPIC
    );

    public static final ItemEntry<EcoInfiniteKeyCellItem> ECO_INFINITE_ITEM_CELL = REGISTRUM
        .item("eco_infinite_item_cell", p -> new EcoInfiniteKeyCellItem(
            p.rarity(Rarity.EPIC),
            NETiers.L9,
            CELL_TYPE_ITEM,
            () -> EcoInfiniteKeyCellItem.orderedKeys(
                AEItemKey.of(Items.COBBLESTONE),
                AEFluidKey.of(Fluids.WATER),
                AEFluidKey.of(Fluids.LAVA)
            )
        ))
        .lang("ECO Infinite Base Resource Storage Matrix")
        .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.tintedModel(
                ModelTemplates.TWO_LAYERED_ITEM.create(
                    ctx.get(),
                    TextureMapping.layered(
                        new Material(NeoECOAE.id("item/eco_cells/infinite_resource_cell")),
                        new Material(NeoECOAE.id("item/eco_cells/cell_status_light"))
                    ),
                    prov.modelOutput
                ),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                EcoCellStateTintSource.INSTANCE
            )
        ))
        .register();

    public static final ItemEntry<EcoInfiniteKeyCellItem> ECO_CREATIVE_STORAGE_CELL = REGISTRUM
        .item("eco_creative_storage_cell", p -> EcoInfiniteKeyCellItem.creative(
            p.rarity(Rarity.EPIC),
            NETiers.L4,
            CELL_TYPE_ITEM
        ))
        .lang("ECO Creative Storage Matrix")
        .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.tintedModel(
                ModelTemplates.THREE_LAYERED_ITEM.create(
                    ctx.get(),
                    TextureMapping.layered(
                        new Material(NeoECOAE.id("item/eco_cells/item_cell_housing")),
                        new Material(NeoECOAE.id("item/eco_cells/cell_light_l9")),
                        new Material(NeoECOAE.id("item/eco_cells/cell_status_light"))
                    ),
                    prov.modelOutput
                ),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                EcoCellStateTintSource.INSTANCE
            )
        ))
        .register();

    // -------------------------------------------------------------------------
    // 4. Storage Multiblock Blocks
    // -------------------------------------------------------------------------
    public static final BlockEntry<EcoStorageCasingBlock> STORAGE_CASING = REGISTRUM
        .block("storage_casing", EcoStorageCasingBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Storage Casing")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/storage_casing");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoStorageCasingBlock.FORMED, EcoStorageCasingBlock.INVISIBLE)
                        .generate((formed, invisible) -> formed && invisible ? hidden : visible))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoStorageVentBlock> STORAGE_VENT = REGISTRUM
        .block("storage_vent", EcoStorageVentBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Storage Vent")
        .blockstate(() -> (ctx, prov) -> {
            MultiVariant model = BlockModelGenerators.plainVariant(NeoECOAE.id("block/storage_vent"));
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get(), model)
                    .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
            );
            prov.registerSimpleItemModel(ctx.get(), NeoECOAE.id("block/storage_vent"));
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoStorageInterfaceBlock> STORAGE_INTERFACE = REGISTRUM
        .block("storage_interface", EcoStorageInterfaceBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Storage Interface")
        .blockstate(() -> (ctx, prov) -> {
            Identifier modelId = NeoECOAE.id("block/storage_interface");
            MultiVariant visible = BlockModelGenerators.plainVariant(modelId);
            MultiVariant hidden = MultiblockPartModel.hiddenVariant(modelId);
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoStorageInterfaceBlock.FORMED)
                        .select(false, visible)
                        .select(true, hidden))
            );
            prov.registerSimpleItemModel(ctx.get(), modelId);
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoDriveBlock> ECO_DRIVE = REGISTRUM
        .block("eco_drive", EcoDriveBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("ECO Storage Drive")
        .blockstate(() -> (ctx, prov) -> {
            MultiVariant empty = MultiVariant.of(
                new CustomBlockStateModelBuilder.Simple(
                    new EcoDriveModel.Unbaked(new Variant(NeoECOAE.id("block/eco_drive_empty")))
                )
            );
            MultiVariant full = MultiVariant.of(
                new CustomBlockStateModelBuilder.Simple(
                    new EcoDriveModel.Unbaked(new Variant(NeoECOAE.id("block/eco_drive_full")))
                )
            );
            PropertyDispatch<UnbakedMutator> facingDispatch = PropertyDispatch
                .modifyUnbaked(EcoDriveBlock.FACING)
                .generate(facing -> {
                    VariantMutator mutator = switch (facing) {
                        case EAST -> BlockModelGenerators.Y_ROT_90;
                        case SOUTH -> BlockModelGenerators.Y_ROT_180;
                        case WEST -> BlockModelGenerators.Y_ROT_270;
                        default -> BlockModelGenerators.NOP;
                    };
                    return UnbakedMutator.builder()
                        .add(EcoDriveModel.Unbaked.class, u -> new EcoDriveModel.Unbaked(u.variant().with(mutator)))
                        .build();
                });
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(PropertyDispatch.initial(EcoDriveBlock.HAS_CELL)
                        .select(false, empty)
                        .select(true, full))
                    .withUnbaked(facingDispatch)
            );
            prov.registerSimpleItemModel(ctx.get(), NeoECOAE.id("block/eco_drive_empty"));
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntry<EcoStorageSystemBlock> STORAGE_SYSTEM_L4 = storageHostBlock(
        "storage_system_l4", "ECO - LE4 Storage Subsystem Host", "l4", NETiers.L4, () -> StorageContent.STORAGE_SYSTEM_L4_BE.get()
    );

    public static final BlockEntry<EcoStorageSystemBlock> STORAGE_SYSTEM_L6 = storageHostBlock(
        "storage_system_l6", "ECO - LE6 Storage Subsystem Host", "l6", NETiers.L6, () -> StorageContent.STORAGE_SYSTEM_L6_BE.get()
    );

    public static final BlockEntry<EcoStorageSystemBlock> STORAGE_SYSTEM_L9 = storageHostBlock(
        "storage_system_l9", "ECO - LE9 Storage Subsystem Host", "l9", NETiers.L9, () -> StorageContent.STORAGE_SYSTEM_L9_BE.get()
    );

    public static final BlockEntry<EcoEnergyCellBlock> ENERGY_CELL_L4 = energyCellBlock(
        "energy_cell_l4", "ECO - LE4 Energy Cell", "l4", NETiers.L4, () -> StorageContent.ENERGY_CELL_L4_BE.get()
    );

    public static final BlockEntry<EcoEnergyCellBlock> ENERGY_CELL_L6 = energyCellBlock(
        "energy_cell_l6", "ECO - LE6 Energy Cell", "l6", NETiers.L6, () -> StorageContent.ENERGY_CELL_L6_BE.get()
    );

    public static final BlockEntry<EcoEnergyCellBlock> ENERGY_CELL_L9 = energyCellBlock(
        "energy_cell_l9", "ECO - LE9 Energy Cell", "l9", NETiers.L9, () -> StorageContent.ENERGY_CELL_L9_BE.get()
    );

    // -------------------------------------------------------------------------
    // 5. Block Entities (all AENetworkedBlockEntity + registerBlockEntityItem)
    // -------------------------------------------------------------------------
    public static final BlockEntityEntry<StorageMemberBlockEntity> STORAGE_CASING_BE = REGISTRUM
        .blockEntity("storage_casing", StorageMemberBlockEntity::new)
        .validBlock(STORAGE_CASING)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, STORAGE_CASING.get().asItem()))
        .register();

    public static final BlockEntityEntry<StorageMemberBlockEntity> STORAGE_VENT_BE = REGISTRUM
        .blockEntity("storage_vent", StorageMemberBlockEntity::new)
        .validBlock(STORAGE_VENT)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, STORAGE_VENT.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoStorageInterfaceBlockEntity> STORAGE_INTERFACE_BE = REGISTRUM
        .blockEntity("storage_interface", EcoStorageInterfaceBlockEntity::new)
        .validBlock(STORAGE_INTERFACE)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, STORAGE_INTERFACE.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            AECapabilities.IN_WORLD_GRID_NODE_HOST,
            StorageContent.STORAGE_INTERFACE_BE.get(),
            (be, unused) -> be
        ))
        .register();

    public static final BlockEntityEntry<EcoDriveBlockEntity> ECO_DRIVE_BE = REGISTRUM
        .blockEntity("eco_drive", EcoDriveBlockEntity::new)
        .validBlock(ECO_DRIVE)
        .renderer(() -> EcoDriveRenderer::new)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, ECO_DRIVE.get().asItem()))
        .registerCapability(event -> event.registerBlockEntity(
            Capabilities.Item.BLOCK,
            StorageContent.ECO_DRIVE_BE.get(),
            (drive, side) -> drive.cellHandler()
        ))
        .register();

    public static final BlockEntityEntry<EcoStorageSystemBlockEntity> STORAGE_SYSTEM_L4_BE = REGISTRUM
        .<EcoStorageSystemBlockEntity>blockEntity("storage_system_l4", (type, pos, state) -> new EcoStorageSystemBlockEntity(type, pos, state, NETiers.L4))
        .validBlock(STORAGE_SYSTEM_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, STORAGE_SYSTEM_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoStorageSystemBlockEntity> STORAGE_SYSTEM_L6_BE = REGISTRUM
        .<EcoStorageSystemBlockEntity>blockEntity("storage_system_l6", (type, pos, state) -> new EcoStorageSystemBlockEntity(type, pos, state, NETiers.L6))
        .validBlock(STORAGE_SYSTEM_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, STORAGE_SYSTEM_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoStorageSystemBlockEntity> STORAGE_SYSTEM_L9_BE = REGISTRUM
        .<EcoStorageSystemBlockEntity>blockEntity("storage_system_l9", (type, pos, state) -> new EcoStorageSystemBlockEntity(type, pos, state, NETiers.L9))
        .validBlock(STORAGE_SYSTEM_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, STORAGE_SYSTEM_L9.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoEnergyCellBlockEntity> ENERGY_CELL_L4_BE = REGISTRUM
        .<EcoEnergyCellBlockEntity>blockEntity("energy_cell_l4", (type, pos, state) -> new EcoEnergyCellBlockEntity(type, pos, state, NETiers.L4))
        .validBlock(ENERGY_CELL_L4)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, ENERGY_CELL_L4.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoEnergyCellBlockEntity> ENERGY_CELL_L6_BE = REGISTRUM
        .<EcoEnergyCellBlockEntity>blockEntity("energy_cell_l6", (type, pos, state) -> new EcoEnergyCellBlockEntity(type, pos, state, NETiers.L6))
        .validBlock(ENERGY_CELL_L6)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, ENERGY_CELL_L6.get().asItem()))
        .register();

    public static final BlockEntityEntry<EcoEnergyCellBlockEntity> ENERGY_CELL_L9_BE = REGISTRUM
        .<EcoEnergyCellBlockEntity>blockEntity("energy_cell_l9", (type, pos, state) -> new EcoEnergyCellBlockEntity(type, pos, state, NETiers.L9))
        .validBlock(ENERGY_CELL_L9)
        .onRegister(type -> AEBaseBlockEntity.registerBlockEntityItem(type, ENERGY_CELL_L9.get().asItem()))
        .register();

    static {
        REGISTRUM.addRawLang("cell_type.neoecoae.item", "Item");
        REGISTRUM.addRawLang("cell_type.neoecoae.fluid", "Fluid");
        REGISTRUM.addRawLang("tooltip.neoecoae.cell.priority", "Priority: %s");
        REGISTRUM.addRawLang("tooltip.neoecoae.infinite_component.header", "L9 Infinite Storage Activation Core");
        REGISTRUM.addRawLang("tooltip.neoecoae.infinite_component.components", "Insert 64 into an L9 Storage Subsystem Host");
        REGISTRUM.addRawLang("tooltip.neoecoae.infinite_component.matrices", "Requires at least 12 empty standard L9 Storage Matrices");
        REGISTRUM.addRawLang("gui.neoecoae.storage.status_formed", "Formed: %s Drives, %s Energy Cells");
        REGISTRUM.addRawLang("gui.neoecoae.storage.status_unformed", "Unformed (use Auto-Builder to assemble)");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.title", "Storage Controller");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.drive_page", "%s Drives (%s/%s)");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.drive_empty", "Empty Drive Bay");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.drive_empty_hint", "Click with an ECO Storage Matrix to install");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.cell_bytes", "Bytes: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.cell_types", "Types: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.cell_priority_tooltip", "Priority: %s (Effective: %s)");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.cell_middle_click_hint", "Middle-click to edit priority");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.energy_short", "Energy stored: %s / %s AE");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.drain_short", "Total energy: %s AE/t");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.energy_tooltip", "Energy stored: %s / %s AE");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.drain_tooltip", "Total energy: %s AE/t");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.bytes_short", "Total bytes: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.bytes_tooltip", "Total bytes: %s / %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.usage_tooltip", "Usage: %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.resource_distribution", "Resource distribution");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.resource_share", "%s: %s B (%s)");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.domain_normal", "Storage Domain: Normal");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.domain_infinite", "Storage Domain: Infinite");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.missing_components", "Need %s more Infinite Storage Components");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.missing_disks", "Need %s more empty L9 Storage Matrices");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_member_hint", "Active member of L9 Infinite Storage Domain");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.priority_line", "Host Priority: %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.mode_line", "Mode: %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.builder_hint", "Preview, mirror and build the Storage Subsystem");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_slot_title", "Infinite Storage Component Slot");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_card_name", "Infinite");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_card_title", "Infinite Resources (%s)");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_card_more", "... and %s more");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_card_hint", "Click to view all");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.channel_infinite_supplied", "Infinite supplied: %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_window.title", "Infinite Resources");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_window.close", "Close");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_window.footer", "%s infinite resources");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_window.footer_range", "Showing %s-%s of %s");
        REGISTRUM.addRawLang("gui.neoecoae.storage.host.infinite_supply_line", "∞ Infinite Supply (%s)");
        REGISTRUM.addRawLang("gui.neoecoae.storage_priority.close", "Close Priority");
        REGISTRUM.addRawLang("gui.neoecoae.storage.cell.priority.title", "Matrix Priority");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.title", "Storage Subsystem I/O Port");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.mode.storage", "Storage");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.mode.input", "Input");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.mode.output", "Output");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.structure", "Infinite");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.infinite_ready", "Ready");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.infinite_unavailable", "Not ready");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.network", "Network");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.connected", "Online");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.disconnected", "Offline");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.transfer", "Transfer: %s/tick");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.filter.title", "Resource Filters");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.filter.hint", "Left-click: Set | Right-click: Clear");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.filter.edit",
            "Left-click with a sample to set; right-click to clear. Fluid containers select the fluid; Shift selects the item.");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.filter.rule",
            "Input/output: an empty list allows all resources; otherwise only exact matches pass. Storage mode does not use this filter.");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.filter.unavailable",
            "This saved resource is unavailable. Clear or replace the filter to change it.");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.ignore_creative.on", "Ignore creative cell input: On");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.ignore_creative.off", "Ignore creative cell input: Off");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.ignore_creative.description",
            "Input mode only: skip resources whose stored amount does not change after extraction");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.exclude_storage_bus.on",
            "Exclude storage bus containers: On");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.exclude_storage_bus.off",
            "Exclude storage bus containers: Off");
        REGISTRUM.addRawLang("gui.neoecoae.storage_interface.exclude_storage_bus.description",
            "Input and output modes: skip storage exposed through ME storage buses");
    }

    private StorageContent() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (ItemEntry<EcoStorageCellItem> cell : java.util.List.of(
                ECO_ITEM_CELL_16M, ECO_ITEM_CELL_64M, ECO_ITEM_CELL_256M,
                ECO_FLUID_CELL_16M, ECO_FLUID_CELL_64M, ECO_FLUID_CELL_256M
            )) {
                Upgrades.add(AEItems.INVERTER_CARD, cell.get(), 1);
                Upgrades.add(AEItems.VOID_CARD, cell.get(), 1);
                Upgrades.add(AEItems.EQUAL_DISTRIBUTION_CARD, cell.get(), 1);
                if (cell == ECO_ITEM_CELL_16M || cell == ECO_ITEM_CELL_64M || cell == ECO_ITEM_CELL_256M) {
                    Upgrades.add(AEItems.FUZZY_CARD, cell.get(), 1);
                }
            }
        });
    }

    private static ItemEntry<EcoStorageCellItem> standardCell(
        String name,
        String lang,
        Supplier<EcoTierSpec> tier,
        EcoCellTypeEntry cellType,
        String housingTex,
        String lightTex,
        Rarity rarity
    ) {
        return REGISTRUM
            .item(name, p -> new EcoStorageCellItem(p.rarity(rarity), tier, cellType))
            .lang(lang)
            .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
                ctx.get(),
                ItemModelUtils.tintedModel(
                    ModelTemplates.THREE_LAYERED_ITEM.create(
                        ctx.get(),
                        TextureMapping.layered(
                            new Material(NeoECOAE.id("item/eco_cells/" + housingTex)),
                            new Material(NeoECOAE.id("item/eco_cells/" + lightTex)),
                            new Material(NeoECOAE.id("item/eco_cells/cell_status_light"))
                        ),
                        prov.modelOutput
                    ),
                    ItemModelUtils.constantTint(0xFFFFFFFF),
                    ItemModelUtils.constantTint(0xFFFFFFFF),
                    EcoCellStateTintSource.INSTANCE
                )
            ))
            .register();
    }

    private static BlockEntry<EcoStorageSystemBlock> storageHostBlock(
        String name,
        String lang,
        String level,
        Supplier<EcoTierSpec> tier,
        Supplier<net.minecraft.world.level.block.entity.BlockEntityType<EcoStorageSystemBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoStorageSystemBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                Identifier offId = NeoECOAE.id("block/storage_controller/controller_" + level + "_off");
                MultiVariant off = BlockModelGenerators.plainVariant(offId);
                MultiVariant formed = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/storage_controller/controller_" + level + "_formed"), offId
                );
                MultiVariant formedM = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/storage_controller/controller_" + level + "_formed_mirrored"), offId
                );
                MultiVariant input = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/storage_controller/controller_" + level + "_formed_input"), offId
                );
                MultiVariant inputM = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/storage_controller/controller_" + level + "_formed_input_mirrored"), offId
                );
                MultiVariant output = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/storage_controller/controller_" + level + "_formed_output"), offId
                );
                MultiVariant outputM = MultiblockPartModel.formedVariant(
                    NeoECOAE.id("block/storage_controller/controller_" + level + "_formed_output_mirrored"), offId
                );

                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(
                            EcoStorageSystemBlock.FORMED,
                            EcoStorageSystemBlock.MIRRORED,
                            EcoStorageSystemBlock.STORAGE_MODE
                        ).generate((isFormed, mirrored, mode) -> {
                            if (!isFormed) {
                                return off;
                            }
                            return switch (mode) {
                                case INPUT -> mirrored ? inputM : input;
                                case OUTPUT -> mirrored ? outputM : output;
                                case STORAGE -> mirrored ? formedM : formed;
                            };
                        }))
                        .withUnbaked(MultiblockPartModel.horizontalFacingDispatch(EcoStorageSystemBlock.FACING))
                );
                prov.registerSimpleItemModel(ctx.get(), offId);
            })
            .item((block, props) -> new BlockItem(block, props) {
                @Override
                public void appendHoverText(
                    ItemStack stack,
                    TooltipContext context,
                    TooltipDisplay tooltipDisplay,
                    java.util.function.Consumer<Component> lines,
                    TooltipFlag flag
                ) {
                    String domainId = EcoDropSaved.readManagedString(stack, "infinite_domain_id");
                    if (domainId != null) {
                        lines.accept(Component.literal("UUID: " + domainId).withStyle(ChatFormatting.AQUA));
                    }
                }
            })
            .model(() -> NonNullBiConsumer.noop())
            .build()
            .register();
    }

    private static BlockEntry<EcoEnergyCellBlock> energyCellBlock(
        String name,
        String lang,
        String level,
        Supplier<EcoTierSpec> tier,
        Supplier<net.minecraft.world.level.block.entity.BlockEntityType<EcoEnergyCellBlockEntity>> beType
    ) {
        return REGISTRUM
            .block(name, p -> new EcoEnergyCellBlock(p, tier, beType))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(p -> p.strength(5.0F, 6.0F).requiresCorrectToolForDrops())
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
            .lang(lang)
            .blockstate(() -> (ctx, prov) -> {
                MultiVariant[] variants = new MultiVariant[5];
                for (int i = 0; i <= 4; i++) {
                    variants[i] = BlockModelGenerators.plainVariant(
                        NeoECOAE.id("block/storage_energy_cell/cell_" + level + "_" + i)
                    );
                }
                prov.blockStateOutput.accept(
                    MultiVariantGenerator.dispatch(ctx.get())
                        .with(PropertyDispatch.initial(EcoEnergyCellBlock.LEVEL)
                            .generate(lvl -> variants[Math.clamp(lvl, 0, 4)]))
                        .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
                );
                prov.registerSimpleItemModel(ctx.get(), NeoECOAE.id("block/storage_energy_cell/cell_" + level + "_0"));
            })
            .item()
            .model(() -> NonNullBiConsumer.noop())
            .build()
            .register();
    }
}
