package cn.dancingsnow.neoecoae.content.workstation;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.api.AECapabilities;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.block.entity.IntegratedWorkingStationBlockEntity;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntityEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Standalone Integrated Working Station block, block entity, capabilities, upgrades, and UI lang keys.
 */
public final class WorkstationContent {
    public static final BlockEntry<IntegratedWorkingStationBlock> INTEGRATED_WORKING_STATION = REGISTRUM
        .block("integrated_working_station", IntegratedWorkingStationBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(p -> p.strength(3.5F, 6.0F).requiresCorrectToolForDrops())
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_IRON_TOOL)
        .lang("Integrated Working Station")
        .blockstate(() -> (ctx, prov) -> {
            MultiVariant offModel = BlockModelGenerators.plainVariant(NeoECOAE.id("block/integrated_working_station"));
            MultiVariant onModel = BlockModelGenerators.plainVariant(NeoECOAE.id("block/integrated_working_station_on"));
            prov.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(ctx.get())
                    .with(BlockModelGenerators.createBooleanModelDispatch(
                        IntegratedWorkingStationBlock.WORKING, onModel, offModel
                    ))
                    .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING)
            );
            prov.registerSimpleItemModel(ctx.get(), NeoECOAE.id("block/integrated_working_station"));
        })
        .item()
        .model(() -> NonNullBiConsumer.noop())
        .build()
        .register();

    public static final BlockEntityEntry<IntegratedWorkingStationBlockEntity> INTEGRATED_WORKING_STATION_BE = REGISTRUM
        .blockEntity("integrated_working_station", IntegratedWorkingStationBlockEntity::new)
        .validBlock(INTEGRATED_WORKING_STATION)
        .onRegister(type -> INTEGRATED_WORKING_STATION.get().setBlockEntity(
            IntegratedWorkingStationBlockEntity.class, type, null, null
        ))
        .registerCapability(event -> {
            var type = WorkstationContent.INTEGRATED_WORKING_STATION_BE.get();
            event.registerBlockEntity(Capabilities.Item.BLOCK, type, IntegratedWorkingStationBlockEntity::getExposedItemHandler);
            event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, IntegratedWorkingStationBlockEntity::getExposedFluidHandler);
            event.registerBlockEntity(Capabilities.Energy.BLOCK, type, IntegratedWorkingStationBlockEntity::getEnergyStorage);
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (be, unused) -> be);
        })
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
    }

    private WorkstationContent() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> Upgrades.add(
            AEItems.SPEED_CARD,
            INTEGRATED_WORKING_STATION.get(),
            IntegratedWorkingStationBlockEntity.UPGRADE_SLOTS
        ));
    }
}
