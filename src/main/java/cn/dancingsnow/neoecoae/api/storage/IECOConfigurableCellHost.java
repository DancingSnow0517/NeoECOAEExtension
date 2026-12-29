package cn.dancingsnow.neoecoae.api.storage;

import appeng.menu.MenuOpener;
import appeng.menu.implementations.CellWorkbenchMenu;
import cn.dancingsnow.neoecoae.menu.StorageCellWorkbenchLocator;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Implement on the placed host block entity to expose installed cells to the shared workbench.
 * Workbench access allows both configuration and removal of eligible cells. There is no read-only mode.
 */
public interface IECOConfigurableCellHost {
    /** Return the placed block entity implementing this interface. */
    BlockEntity getCellWorkbenchBlockEntity();

    boolean isFormed();

    /**
     * The workbench may call this repeatedly on both logical sides. Keep the check free of side effects.
     * Check local conditions such as level and distance on both sides. Enforce any additional player
     * or network permissions on the server without requiring server-only data on the client.
     */
    boolean canPlayerInteract(Player player);

    /**
     * Return only current member drives. Exclude display-only entries.
     * {@link IECOCellWorkbenchDrive#canExtractCell()} checks whether the cell can be removed.
     * Use {@link #canPlayerInteract(Player)} for player access.
     */
    List<? extends IECOCellWorkbenchDrive> getStorageDrivesForIntegration();

    /**
     * Wire to {@code CellActions.openConfiguration} on the owning server thread.
     * The caller must validate the current menu or equivalent request context first.
     * The default implementation requires an empty cursor and a player in the host's level.
     * The workbench checks the viewer and revalidates the installation on the server.
     */
    default void openCellConfiguration(Player player, BlockPos drive, UUID installation) {
        var host = getCellWorkbenchBlockEntity();
        if (host.getLevel() == null || host.getLevel().isClientSide || player.level() != host.getLevel()
            || !player.containerMenu.getCarried().isEmpty()) {
            return;
        }
        // On the server the locator checks formation, host access, drive membership and the installed cell.
        MenuOpener.open(CellWorkbenchMenu.TYPE, player,
            new StorageCellWorkbenchLocator(host.getBlockPos(), drive, installation));
    }

    /** Reopen the host after cell removal. Override for menus other than LDLib's block UI. */
    default void returnToCellWorkbenchHost(ServerPlayer player) {
        BlockUIMenuType.openUI(player, getCellWorkbenchBlockEntity().getBlockPos());
    }
}
