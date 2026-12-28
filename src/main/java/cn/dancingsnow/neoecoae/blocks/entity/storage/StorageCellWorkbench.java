package cn.dancingsnow.neoecoae.blocks.entity.storage;

import cn.dancingsnow.neoecoae.platform.nbt.NEItemData;
import net.minecraft.nbt.CompoundTag;
import appeng.api.inventories.ISegmentedInventory;
import appeng.api.inventories.InternalInventory;
import appeng.blockentity.misc.CellWorkbenchBlockEntity;
import appeng.core.definitions.AEBlockEntities;
import appeng.core.definitions.AEBlocks;
import appeng.menu.slot.AppEngSlot;
import cn.dancingsnow.neoecoae.api.storage.IECOCellWorkbenchDrive;
import cn.dancingsnow.neoecoae.api.storage.IECOConfigurableCellHost;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCellSettings;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** An AE2 workbench view of a drive's installed stack; it never owns a second physical cell. */
public final class StorageCellWorkbench extends CellWorkbenchBlockEntity {
    private final IECOConfigurableCellHost host;
    private final BlockEntity controller;
    private final BlockPos drivePosition;
    private final UUID installation;
    private final UUID viewer;
    // AE2 15 stores the partition under "list". Keep changing balances out of the comparison.
    private static final String[] CONFIG_KEYS = {"list", "upgrades", "neoecoae_fuzzy_mode", "FuzzyMode", "fuzzyMode"};
    private CompoundTag configuration = new CompoundTag();
    private boolean extracted;

    public StorageCellWorkbench(IECOConfigurableCellHost host, BlockPos drivePosition,
        UUID installation, Player player) {
        super(AEBlockEntities.CELL_WORKBENCH, host.getCellWorkbenchBlockEntity().getBlockPos(),
            AEBlocks.CELL_WORKBENCH.block().defaultBlockState());
        this.host = host;
        this.controller = host.getCellWorkbenchBlockEntity();
        this.drivePosition = drivePosition.immutable();
        this.installation = installation;
        this.viewer = player.getUUID();
        setLevel(player.level());
        if (!player.level().isClientSide) {
            var drive = drive();
            if (drive != null && drive.getCellStack() != null) {
                var cell = drive.getCellInventory();
                if (cell != null) {
                    cell.persist();
                }
                getSubInventory(ISegmentedInventory.CELLS).setItemDirect(0, drive.getCellStack());
                configuration = configurationOf(stack());
            }
        }
    }

    public BlockEntity controller() { return controller; }

    @Nullable
    public cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkStorageCell bulkCell() {
        var drive = drive();
        return drive != null && drive.getCellInventory() instanceof
            cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkStorageCell bulk ? bulk : null;
    }

    private ItemStack stack() {
        return getSubInventory(ISegmentedInventory.CELLS).getStackInSlot(0);
    }

    @Nullable
    private IECOCellWorkbenchDrive drive() {
        return host.getStorageDrivesForIntegration().stream()
            .filter(drive -> !drive.isRemoved() && drive.getBlockPos().equals(drivePosition)
                && installation.equals(drive.getCellInteractionId()))
            .findFirst().orElse(null);
    }

    public boolean isValidFor(Player player) {
        if (extracted || !viewer.equals(player.getUUID()) || controller.isRemoved()
            || player.level() != controller.getLevel()
            || !host.canPlayerInteract(player)
            || player.level().getBlockEntity(controller.getBlockPos()) != controller) {
            return false;
        }
        if (player.level().isClientSide) {
            return true;
        }
        var drive = drive();
        return host.isFormed() && drive != null && drive.canExtractCell()
            && drive.getCellStack() == stack() && stack().getCount() == 1
            && ECOStorageCellSettings.canConfigure(stack());
    }

    /** Rebuild the mounted handler only after a real filter, fuzzy-mode or upgrade change. */
    public void flushConfiguration(Player player) {
        if (player.level().isClientSide || !isValidFor(player)) {
            return;
        }
        ItemStack cell = stack();
        if (sameConfiguration(configuration, cell)) {
            return;
        }
        var drive = drive();
        if (drive == null || drive.getCellStack() != cell) {
            return;
        }
        drive.reloadCellConfiguration();
        configuration = configurationOf(cell);
    }

    private static CompoundTag configurationOf(ItemStack cell) {
        var tag = NEItemData.read(cell);
        var result = new CompoundTag();
        for (String key : CONFIG_KEYS) {
            var value = tag.get(key);
            if (value != null) {
                result.put(key, value.copy());
            }
        }
        return result;
    }

    private static boolean sameConfiguration(CompoundTag before, ItemStack cell) {
        var tag = NEItemData.read(cell);
        for (String key : CONFIG_KEYS) {
            if (!Objects.equals(before.get(key), tag.get(key))) {
                return false;
            }
        }
        return true;
    }

    public void extractToCursor(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || !isValidFor(player)
            || !player.containerMenu.getCarried().isEmpty()) {
            return;
        }
        flushConfiguration(player);
        var drive = drive();
        if (drive == null || !drive.canExtractCell() || drive.getCellStack() != stack()) {
            return;
        }
        var cell = stack();
        drive.setCellStack(null);
        if (drive.getCellStack() != null) {
            return;
        }
        extracted = true;
        // Opening another container disposes of its predecessor's cursor, so assign the cell afterwards.
        try {
            host.returnToCellWorkbenchHost(serverPlayer);
        } finally {
            if (player.containerMenu.getCarried().isEmpty()) {
                player.containerMenu.setCarried(cell);
                player.containerMenu.broadcastFullState();
            } else {
                player.getInventory().placeItemBackInInventory(cell);
            }
        }
    }

    @Override
    public void saveChanges() {
        // The real drive is persisted by flushConfiguration; this view is never placed in the world.
    }

    /** A live display slot. Only extractToCursor may remove the physical cell on the server. */
    public static final class CellSlot extends AppEngSlot {
        public CellSlot(InternalInventory inventory) { super(inventory, 0); }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return player.level().isClientSide; }
        @Override public ItemStack remove(int amount) { return ItemStack.EMPTY; }
    }
}
