package cn.dancingsnow.neoecoae.api.storage;

import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCellSettings;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Shared cell-priority target validation and per-player selection for built-in and addon hosts.
 * Keep one instance per host. All server calls must run on its owning server thread.
 * The caller must validate the player's menu or equivalent request context before handling a request.
 * A selection records an installation. It grants no permission to edit it.
 */
public final class ECOStorageCellPriorities {
    public record Target(BlockPos position, UUID installation) {
        public Target {
            if (position != null) position = position.immutable();
        }
    }

    private final Supplier<? extends Iterable<? extends IECOConfigurableCellDrive>> drives;
    private final Predicate<Player> canConfigure;
    private final Map<UUID, Target> selected = new HashMap<>();

    /**
     * Reads on either side may invoke the predicate repeatedly. Keep it free of side effects.
     * Check locally available conditions on the client and enforce all host rules on the server.
     *
     * @param drives current member drives of this host, excluding display-only entries
     * @param canConfigure host access check covering formation, level, distance and any additional
     *                     player or network permissions defined by the host
     */
    public ECOStorageCellPriorities(
        Supplier<? extends Iterable<? extends IECOConfigurableCellDrive>> drives, Predicate<Player> canConfigure) {
        this.drives = drives;
        this.canConfigure = canConfigure;
    }

    /**
     * Recheck host access, drive membership, position, installation UUID and cell eligibility.
     * {@link IECOConfigurableCellDrive#canExtractCell()} checks whether the cell can be removed.
     * The host predicate determines player access.
     *
     * @return the current drive, or {@code null} if the target is missing or any check fails
     */
    @Nullable
    public IECOConfigurableCellDrive resolve(Player player, @Nullable Target target) {
        if (target == null || target.position() == null || target.installation() == null
            || !canConfigure.test(player)) return null;
        for (var drive : drives.get()) {
            if (drive.isRemoved() || !target.position().equals(drive.getBlockPos())
                || !target.installation().equals(drive.getCellInteractionId()) || !drive.canExtractCell()) continue;
            var stack = drive.getCellStack();
            if (stack != null && ECOStorageCellSettings.canConfigure(stack)) return drive;
        }
        return null;
    }

    /** Resolve the target and return its priority. A failed lookup and a configured zero both return zero. */
    public int getPriority(Player player, @Nullable Target target) {
        var drive = resolve(player, target);
        return drive == null ? 0 : drive.getConfiguredCellPriority();
    }

    /** Recheck the player's selection through {@link #getPriority(Player, Target)}. */
    public int getSelectedPriority(Player player) {
        return getPriority(player, selected.get(player.getUUID()));
    }

    /** Return the stored target without validation. It may be absent or stale even while the host is loaded. */
    @Nullable
    public Target getSelectedTarget(Player player) {
        return selected.get(player.getUUID());
    }

    /** On the server, store a valid target or clear this player's selection if resolution fails. */
    public void select(Player player, Target target) {
        if (player.level().isClientSide) return;
        if (resolve(player, target) != null) selected.put(player.getUUID(), target);
        else selected.remove(player.getUUID());
    }

    /**
     * On the server, resolve the supplied target, select it and pass the priority to the drive.
     * No prior selection is required. A failed lookup leaves the selection and cell unchanged.
     */
    public void setPriority(Player player, @Nullable Target target, int priority) {
        if (player.level().isClientSide) return;
        var drive = resolve(player, target);
        if (drive == null) return;
        selected.put(player.getUUID(), target);
        drive.setConfiguredCellPriority(priority);
    }

    /**
     * Apply a delta within the {@code int} range using {@link StoragePriority#adjust(int, int)}.
     * Follows the same access and selection rules as {@link #setPriority(Player, Target, int)}.
     */
    public void changePriority(Player player, @Nullable Target target, int delta) {
        if (player.level().isClientSide) return;
        var drive = resolve(player, target);
        if (drive == null) return;
        selected.put(player.getUUID(), target);
        drive.setConfiguredCellPriority(StoragePriority.adjust(drive.getConfiguredCellPriority(), delta));
    }

    /** Forget a player's selection when the host/menu lifecycle no longer needs it. */
    public void clear(Player player) {
        selected.remove(player.getUUID());
    }
}
