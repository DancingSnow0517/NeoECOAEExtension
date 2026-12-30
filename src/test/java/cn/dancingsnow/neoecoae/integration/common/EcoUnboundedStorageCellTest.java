package cn.dancingsnow.neoecoae.integration.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.ids.AEComponents;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.UpgradeInventories;
import appeng.items.contents.CellConfig;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.storage.SingularityEcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.integration.bigger_ae2.BiggerAE2StorageCellItem;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class EcoUnboundedStorageCellTest {

    private static IEcoStorageCellItem createUnboundedItemCellSpec(int maxTypes) {
        SingularityEcoCellType type = new SingularityEcoCellType(
            AEKeyType.items(),
            Component.literal("Test Singularity"),
            maxTypes,
            0xFFF89737,
            0xFFEC8600,
            null,
            true
        );
        return new IEcoStorageCellItem() {
            @Override
            public Item asItem() {
                return Items.PAPER;
            }

            @Override
            public EcoTierSpec tier() {
                return NETiers.L9.get();
            }

            @Override
            public EcoCellType cellType() {
                return type;
            }

            @Override
            public long totalBytes() {
                return Long.MAX_VALUE;
            }

            @Override
            public int bytesPerType() {
                return BiggerAE2StorageCellItem.BYTES_PER_TYPE;
            }

            @Override
            public double idleDrain() {
                return BiggerAE2StorageCellItem.SINGULARITY_IDLE_DRAIN;
            }

            @Override
            public boolean isInfinite() {
                return false;
            }

            @Override
            public boolean isUnboundedCapacity() {
                return true;
            }

            @Override
            public boolean isInfiniteStorageEligible() {
                return false;
            }

            @Override
            public EcoStorageCell openCell(ItemStack stack, @Nullable Runnable onChanged) {
                return new EcoUnboundedStorageCell(stack, this, onChanged);
            }

            @Override
            public CellState getStatus(ItemStack stack) {
                return EcoUnboundedStorageCell.inspectStatus(stack, this);
            }

            @Override
            public ConfigInventory getConfigInventory(ItemStack stack) {
                return CellConfig.create(Set.of(type.keyType()), stack, maxTypes);
            }

            @Override
            public IUpgradeInventory getUpgrades(ItemStack stack) {
                return UpgradeInventories.forItem(stack, 4);
            }

            @Override
            public FuzzyMode getFuzzyMode(ItemStack stack) {
                FuzzyMode mode = stack.get(AEComponents.STORAGE_CELL_FUZZY_MODE);
                return mode == null ? FuzzyMode.IGNORE_ALL : mode;
            }

            @Override
            public void setFuzzyMode(ItemStack stack, FuzzyMode mode) {
                stack.set(AEComponents.STORAGE_CELL_FUZZY_MODE, mode);
            }
        };
    }

    @Test
    void storesBeyondLongMaxValueConservesExactAmountsAndEnforcesFiniteTypeLimit(MinecraftServer server) {
        IEcoStorageCellItem cellItem = createUnboundedItemCellSpec(2);
        ItemStack stack = new ItemStack(Items.PAPER);
        IActionSource src = IActionSource.empty();

        AEItemKey stone = AEItemKey.of(Items.STONE);
        AEItemKey dirt = AEItemKey.of(Items.DIRT);
        AEItemKey cobble = AEItemKey.of(Items.COBBLESTONE);
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);

        EcoStorageCell cell = cellItem.openCell(stack, null);
        assertFalse(cell.isInfinite(), "Singularity cell is real inventory, never an infinite resource source");
        assertTrue(cell.isUnboundedCapacity(), "Singularity cell must report unbounded byte capacity");
        assertFalse(cell.isInfiniteStorageEligible(), "Singularity cell must not qualify for L9 Infinite Domain");
        assertEquals(CellState.EMPTY, cell.getStatus());

        // Wrong key type rejected.
        assertEquals(0L, cell.insert(water, 1_000L, Actionable.MODULATE, src));

        // Insert 2 * Long.MAX_VALUE + 100 stone (overflows signed long cleanly into ExactAmount).
        long chunk = Long.MAX_VALUE / 2L;
        assertEquals(chunk, cell.insert(stone, chunk, Actionable.MODULATE, src));
        assertEquals(chunk, cell.insert(stone, chunk, Actionable.MODULATE, src));
        assertEquals(chunk, cell.insert(stone, chunk, Actionable.MODULATE, src));
        assertEquals(100L, cell.insert(stone, 100L, Actionable.MODULATE, src));

        ExactAmount expectedStone = ExactAmount.of(chunk).add(chunk).add(chunk).add(100L);
        assertFalse(expectedStone.fitsInLong());
        assertEquals(expectedStone, cell.exactAmount(stone));
        assertEquals(1L, cell.usedTypes());
        assertEquals(2L, cell.totalTypes());
        assertEquals(CellState.NOT_EMPTY, cell.getStatus());

        // Second distinct type fills type limit -> TYPES_FULL; third type rejected.
        assertEquals(500L, cell.insert(dirt, 500L, Actionable.MODULATE, src));
        assertEquals(CellState.TYPES_FULL, cell.getStatus());
        assertEquals(0L, cell.insert(cobble, 1L, Actionable.MODULATE, src));

        // Reopen from ItemStack DataComponent to verify exact persistence.
        cell.persist();
        assertEquals(CellState.TYPES_FULL, cellItem.getStatus(stack));
        EcoStorageCell reloaded = cellItem.openCell(stack, null);
        assertEquals(expectedStone, reloaded.exactAmount(stone));
        assertEquals(ExactAmount.of(500L), reloaded.exactAmount(dirt));

        // Available stacks saturates cleanly to Long.MAX_VALUE without signed overflow.
        KeyCounter listed = new KeyCounter();
        reloaded.getAvailableStacks(listed);
        assertEquals(Long.MAX_VALUE, listed.get(stone));
        assertEquals(500L, listed.get(dirt));

        // Exact conservation on extract down to zero frees the type slot.
        assertEquals(500L, reloaded.extract(dirt, 1_000L, Actionable.MODULATE, src));
        assertEquals(ExactAmount.ZERO, reloaded.exactAmount(dirt));
        assertEquals(1L, reloaded.usedTypes());
        assertEquals(10L, reloaded.insert(cobble, 10L, Actionable.MODULATE, src));
        assertEquals(ExactAmount.of(10L), reloaded.exactAmount(cobble));

        // Extract exact stone chunks back down to zero.
        assertEquals(chunk, reloaded.extract(stone, chunk, Actionable.MODULATE, src));
        assertEquals(chunk, reloaded.extract(stone, chunk, Actionable.MODULATE, src));
        assertEquals(chunk, reloaded.extract(stone, chunk, Actionable.MODULATE, src));
        assertEquals(100L, reloaded.extract(stone, 1_000L, Actionable.MODULATE, src));
        assertEquals(ExactAmount.ZERO, reloaded.exactAmount(stone));
    }
}
