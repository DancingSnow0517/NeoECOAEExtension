package cn.dancingsnow.neoecoae.api.crafting;

import appeng.api.networking.IGridNodeService;
import net.minecraft.world.item.ItemStack;

/**
 * Node-level pattern storage service exposed by ECO pattern containers (such as ECO - FD Smart
 * Pattern Buses) so the grid-wide {@link IEcoPatternStorageService} can route uploaded patterns
 * into formed crafting subsystems.
 */
public interface IEcoPatternStorage extends IGridNodeService {
    /**
     * @return {@code true} if this storage is currently formed/ready and supports the given encoded pattern
     */
    boolean canAcceptPattern(ItemStack stack);

    /**
     * @return {@code true} if this storage already holds an identical encoded pattern
     */
    boolean containsPattern(ItemStack stack);

    /**
     * Attempts to insert a single copy of {@code stack} into this storage.
     *
     * @return {@code true} if inserted; {@code false} if unsupported, already present, or full
     */
    boolean insertPattern(ItemStack stack);
}
