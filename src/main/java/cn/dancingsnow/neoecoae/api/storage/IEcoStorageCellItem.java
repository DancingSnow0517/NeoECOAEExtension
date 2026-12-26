package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ICellWorkbenchItem;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Contract for any ECO storage matrix item accepted by ECO Drives.
 * ECO matrices intentionally do not register into AE2's global {@code StorageCells} registry so
 * vanilla ME Drives reject them and only ECO Storage Subsystems can mount them.
 */
public interface IEcoStorageCellItem extends ICellWorkbenchItem {
    EcoTierSpec tier();

    EcoCellType cellType();

    long totalBytes();

    int bytesPerType();

    double idleDrain();

    boolean isInfinite();

    boolean isInfiniteStorageEligible();

    EcoStorageCell openCell(ItemStack stack, @Nullable Runnable onChanged);

    /**
     * Lightweight {@link CellState} lookup used by client item LED tinting without allocating a full
     * {@link EcoStorageCell} inventory when implementations can inspect components directly.
     */
    default CellState getStatus(ItemStack stack) {
        EcoStorageCell cell = openCell(stack, null);
        CellState state = cell.getStatus();
        return state != null ? state : CellState.ABSENT;
    }
}
