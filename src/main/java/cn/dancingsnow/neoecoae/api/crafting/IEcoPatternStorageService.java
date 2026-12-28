package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.networking.IGridService;
import net.minecraft.world.item.ItemStack;

/**
 * Grid-wide service for uploading encoded crafting patterns into available ECO Crafting Systems
 * connected to the ME network.
 */
public interface IEcoPatternStorageService extends IGridService {
    /**
     * Attempts to insert a single copy of {@code stack} into an available formed ECO Crafting
     * System on the grid, avoiding duplicate patterns and overflowing across pattern buses.
     *
     * @return {@code true} if inserted into a pattern bus slot; {@code false} if unsupported,
     *         already present on the grid, or no free slot is available
     */
    boolean insertPattern(ItemStack stack);

    /**
     * @return {@code true} if at least one active {@link IEcoPatternStorage} node is available
     */
    boolean hasAvailableStorage();
}
