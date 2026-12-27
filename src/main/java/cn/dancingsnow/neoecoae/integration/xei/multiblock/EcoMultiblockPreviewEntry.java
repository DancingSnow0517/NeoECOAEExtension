package cn.dancingsnow.neoecoae.integration.xei.multiblock;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.computation.ComputationStructures;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.crafting.CraftingStructures;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.storage.StorageStructures;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationStructures;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.world.BlockSlotRule;
import cn.dancingsnow.neoecoae.multiblock.world.RequiredMaterial;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * XEI-agnostic descriptor of a previewable ECO multiblock structure (shared by JEI and future EMI/REI).
 */
public record EcoMultiblockPreviewEntry(
    Identifier id,
    Supplier<? extends Block> controllerSupplier,
    Component title,
    Supplier<StructureSpec<BlockState>> defaultSpec,
    @Nullable Supplier<StructureSpec<BlockState>> alternateSpec
) {
    public Block controllerBlock() {
        return controllerSupplier.get();
    }

    public boolean hasSmartCoolingVariant() {
        return alternateSpec != null;
    }

    public StructureSpec<BlockState> spec(boolean useAlternate) {
        if (useAlternate && alternateSpec != null) {
            return alternateSpec.get();
        }
        return defaultSpec.get();
    }

    public List<RequiredMaterial> requiredMaterials(int repeats, boolean useAlternate) {
        StructureSpec<BlockState> active = spec(useAlternate);
        int clamped = Math.clamp(repeats, active.minRepeats(), active.maxRepeats());
        Map<Item, Integer> counts = new LinkedHashMap<>();
        for (var slot : active.resolveSlots(clamped)) {
            BlockState canonical = slot.rule().targetState();
            Item item = slot.rule() instanceof BlockSlotRule blockRule
                ? blockRule.requiredItem()
                : canonical.getBlock().asItem();
            if (item != Items.AIR) {
                counts.merge(item, 1, Integer::sum);
            }
        }
        List<RequiredMaterial> result = new ArrayList<>(counts.size());
        for (Map.Entry<Item, Integer> entry : counts.entrySet()) {
            result.add(new RequiredMaterial(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(result);
    }

    /**
     * Builds a named dummy paper item representing this multiblock configuration for pseudo-crafting
     * processing patterns in AE2's Pattern Encoding Terminal.
     */
    public ItemStack namedPaperOutput(int repeats, boolean smartCooling) {
        ItemStack paper = new ItemStack(Items.PAPER);
        Component displayName = hasSmartCoolingVariant()
            ? (smartCooling
                ? title.copy().append(" (").append(Component.translatable("gui.neoecoae.builder.variant.smart_cooling")).append(")")
                : title.copy())
            : title.copy().append(" (").append(Component.translatable("gui.neoecoae.multiblock.preview.length", repeats + 4)).append(")");
        paper.set(DataComponents.CUSTOM_NAME, displayName.copy().withStyle(style -> style.withItalic(false)));
        return paper;
    }

    public static List<EcoMultiblockPreviewEntry> all() {
        return List.of(
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("storage_system_l4"),
                StorageContent.STORAGE_SYSTEM_L4,
                Component.translatable("block.neoecoae.storage_system_l4"),
                () -> StorageStructures.storageSystem(NETiers.L4.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("storage_system_l6"),
                StorageContent.STORAGE_SYSTEM_L6,
                Component.translatable("block.neoecoae.storage_system_l6"),
                () -> StorageStructures.storageSystem(NETiers.L6.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("storage_system_l9"),
                StorageContent.STORAGE_SYSTEM_L9,
                Component.translatable("block.neoecoae.storage_system_l9"),
                () -> StorageStructures.storageSystem(NETiers.L9.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("crafting_system_l4"),
                CraftingContent.CRAFTING_SYSTEM_L4,
                Component.translatable("block.neoecoae.crafting_system_l4"),
                () -> CraftingStructures.craftingSystem(NETiers.L4.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("crafting_system_l6"),
                CraftingContent.CRAFTING_SYSTEM_L6,
                Component.translatable("block.neoecoae.crafting_system_l6"),
                () -> CraftingStructures.craftingSystem(NETiers.L6.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("crafting_system_l9"),
                CraftingContent.CRAFTING_SYSTEM_L9,
                Component.translatable("block.neoecoae.crafting_system_l9"),
                () -> CraftingStructures.craftingSystem(NETiers.L9.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("computation_system_l4"),
                ComputationContent.COMPUTATION_SYSTEM_L4,
                Component.translatable("block.neoecoae.computation_system_l4"),
                () -> ComputationStructures.computationSystem(NETiers.L4.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("computation_system_l6"),
                ComputationContent.COMPUTATION_SYSTEM_L6,
                Component.translatable("block.neoecoae.computation_system_l6"),
                () -> ComputationStructures.computationSystem(NETiers.L6.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("computation_system_l9"),
                ComputationContent.COMPUTATION_SYSTEM_L9,
                Component.translatable("block.neoecoae.computation_system_l9"),
                () -> ComputationStructures.computationSystem(NETiers.L9.get()),
                null
            ),
            new EcoMultiblockPreviewEntry(
                NeoECOAE.id("large_integrated_working_station"),
                WorkstationContent.INTEGRATED_WORKING_STATION,
                Component.translatable("gui.neoecoae.large_workstation.title"),
                WorkstationStructures::largeWorkstation,
                WorkstationStructures::largeWorkstationWithSmartCooling
            )
        );
    }
}
