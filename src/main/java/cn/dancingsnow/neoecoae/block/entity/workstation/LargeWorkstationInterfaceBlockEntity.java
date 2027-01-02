package cn.dancingsnow.neoecoae.block.entity.workstation;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.config.Actionable;
import appeng.api.config.LockCraftingMode;
import appeng.api.config.Setting;
import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.core.definitions.AEItems;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.IEcoBatchCraftingProvider;
import cn.dancingsnow.neoecoae.api.crafting.IEcoCraftingProgressProvider;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Independent ME Smart Pattern Bus / Interface for the Large Integrated Working Station.
 * Extends {@link AENetworkedBlockEntity} for native AE2 network status visibility, channel consumption
 * ({@link GridFlags#REQUIRE_CHANNEL}), and wrench/owner lifecycle.
 */
public final class LargeWorkstationInterfaceBlockEntity extends EcoNetworkedBlockEntity
    implements LargeWorkstationMember, IEcoBatchCraftingProvider, IEcoCraftingProgressProvider, IUpgradeableObject,
        IConfigurableObject, PatternContainer, InternalInventoryHost {

    public static final int BASE_PATTERN_SLOTS = 27;
    public static final int SLOTS_PER_CAPACITY_CARD = 9;
    public static final int MAX_CAPACITY_CARDS = 4;
    public static final int MAX_PATTERN_SLOTS = BASE_PATTERN_SLOTS + MAX_CAPACITY_CARDS * SLOTS_PER_CAPACITY_CARD;

    private final IActionSource actionSource;
    private final IUpgradeInventory upgrades;
    private final IConfigManager configManager;
    private final AppEngInternalInventory patternInv = new AppEngInternalInventory(this, MAX_PATTERN_SLOTS, 1);

    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    private List<IPatternDetails> decodedPatterns = List.of();

    @Persisted(key = "pending_outputs")
    private final List<GenericStack> pendingOutputs = new ArrayList<>();

    @Persisted(key = "unlock_pending")
    @DescSynced
    private boolean craftingLockedByEvent = false;

    @Persisted(key = "redstone_powered")
    private boolean redstonePowered = false;

    @DescSynced
    private int syncedUnlockedSlots = BASE_PATTERN_SLOTS;

    @DescSynced
    private YesNo syncedBlockingMode = YesNo.NO;

    @DescSynced
    private LockCraftingMode syncedLockCraftingMode = LockCraftingMode.NONE;

    @DescSynced
    private YesNo syncedShowInTerminal = YesNo.YES;

    public LargeWorkstationInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.upgrades = UpgradeInventories.forMachine(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get(),
            MAX_CAPACITY_CARDS,
            this::onUpgradesChanged
        );
        this.configManager = IConfigManager.builder(this::onConfigChanged)
            .registerSetting(Settings.BLOCKING_MODE, YesNo.NO)
            .registerSetting(Settings.LOCK_CRAFTING_MODE, LockCraftingMode.NONE)
            .registerSetting(Settings.PATTERN_ACCESS_TERMINAL, YesNo.YES)
            .build();
        this.getMainNode()
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setIdlePowerUsage(2.0)
            .setVisualRepresentation(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get())
            .addService(ICraftingProvider.class, this);
        this.actionSource = IActionSource.ofMachine(this);
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public @Nullable BlockPos controllerPos() {
        return controllerPos;
    }

    @Override
    public void bindController(@Nullable BlockPos pos) {
        BlockPos immutable = pos == null ? null : pos.immutable();
        if ((this.controllerPos == null && immutable == null)
            || (this.controllerPos != null && this.controllerPos.equals(immutable))) {
            return;
        }
        this.controllerPos = immutable;
        saveChanges();
        ICraftingProvider.requestUpdate(getMainNode());
    }

    public @Nullable LargeIntegratedWorkingStationBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof LargeIntegratedWorkingStationBlockEntity controller) {
            return controller;
        }
        return null;
    }

    public int unlockedPatternSlots() {
        if (level != null && level.isClientSide()) {
            return syncedUnlockedSlots;
        }
        int cards = upgrades.getInstalledUpgrades(AEItems.CAPACITY_CARD);
        return Math.min(MAX_PATTERN_SLOTS, BASE_PATTERN_SLOTS + cards * SLOTS_PER_CAPACITY_CARD);
    }

    public AppEngInternalInventory patternInventory() {
        return patternInv;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    @Override
    public IConfigManager getConfigManager() {
        return configManager;
    }

    public YesNo getBlockingMode() {
        if (level != null && level.isClientSide()) {
            return syncedBlockingMode;
        }
        return configManager.getSetting(Settings.BLOCKING_MODE);
    }

    public LockCraftingMode getLockCraftingMode() {
        if (level != null && level.isClientSide()) {
            return syncedLockCraftingMode;
        }
        return configManager.getSetting(Settings.LOCK_CRAFTING_MODE);
    }

    public YesNo getShowInAccessTerminal() {
        if (level != null && level.isClientSide()) {
            return syncedShowInTerminal;
        }
        return configManager.getSetting(Settings.PATTERN_ACCESS_TERMINAL);
    }

    public void toggleBlockingMode() {
        configManager.putSetting(
            Settings.BLOCKING_MODE,
            getBlockingMode() == YesNo.YES ? YesNo.NO : YesNo.YES
        );
    }

    public void cycleLockCraftingMode(boolean backwards) {
        LockCraftingMode[] values = LockCraftingMode.values();
        int idx = getLockCraftingMode().ordinal();
        int next = Math.floorMod(idx + (backwards ? -1 : 1), values.length);
        configManager.putSetting(Settings.LOCK_CRAFTING_MODE, values[next]);
    }

    public void togglePatternAccessTerminal() {
        configManager.putSetting(
            Settings.PATTERN_ACCESS_TERMINAL,
            getShowInAccessTerminal() == YesNo.YES ? YesNo.NO : YesNo.YES
        );
    }

    public void updateRedstoneState() {
        if (level == null) {
            return;
        }
        boolean poweredNow = level.hasNeighborSignal(worldPosition);
        if (poweredNow && !redstonePowered
            && getLockCraftingMode() == LockCraftingMode.LOCK_UNTIL_PULSE
            && craftingLockedByEvent) {
            craftingLockedByEvent = false;
            saveChanges();
        }
        redstonePowered = poweredNow;
    }

    private void onConfigChanged(IConfigManager manager, Setting<?> setting) {
        if (setting == Settings.LOCK_CRAFTING_MODE) {
            craftingLockedByEvent = false;
        }
        refreshSyncedUiState();
        saveChanges();
    }

    private void refreshSyncedUiState() {
        int cards = upgrades.getInstalledUpgrades(AEItems.CAPACITY_CARD);
        syncedUnlockedSlots = Math.min(MAX_PATTERN_SLOTS, BASE_PATTERN_SLOTS + cards * SLOTS_PER_CAPACITY_CARD);
        syncedBlockingMode = configManager.getSetting(Settings.BLOCKING_MODE);
        syncedLockCraftingMode = configManager.getSetting(Settings.LOCK_CRAFTING_MODE);
        syncedShowInTerminal = configManager.getSetting(Settings.PATTERN_ACCESS_TERMINAL);
    }

    @Override
    public @Nullable IGrid getGrid() {
        return getMainNode().getGrid();
    }

    @Override
    public boolean isVisibleInTerminal() {
        return getShowInAccessTerminal() == YesNo.YES;
    }

    @Override
    public InternalInventory getTerminalPatternInventory() {
        return patternInv.getSubInventory(0, unlockedPatternSlots());
    }

    @Override
    public long getTerminalSortOrder() {
        return getBlockPos().asLong();
    }

    @Override
    public PatternContainerGroup getTerminalGroup() {
        return new PatternContainerGroup(
            AEItemKey.of(WorkstationContent.INTEGRATED_WORKING_STATION.get()),
            Component.translatable("gui.neoecoae.large_workstation.title"),
            List.of()
        );
    }

    public @Nullable IGrid grid() {
        return getMainNode().getGrid();
    }

    public IActionSource actionSource() {
        return actionSource;
    }

    public boolean hasPendingOutputs() {
        return !pendingOutputs.isEmpty();
    }

    public void enqueueOutput(AEKey key, long amount) {
        if (amount <= 0L) {
            return;
        }
        IGrid grid = getMainNode().getGrid();
        long remaining = amount;
        if (grid != null) {
            long inserted = grid.getStorageService().getInventory()
                .insert(key, remaining, Actionable.MODULATE, actionSource);
            remaining -= inserted;
        }
        if (remaining > 0L) {
            pendingOutputs.add(new GenericStack(key, remaining));
            saveChanges();
        }
        if (getLockCraftingMode() == LockCraftingMode.LOCK_UNTIL_RESULT && craftingLockedByEvent) {
            craftingLockedByEvent = false;
            saveChanges();
        }
    }

    public void flushPendingOutputs() {
        if (pendingOutputs.isEmpty()) {
            return;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < pendingOutputs.size(); ) {
            GenericStack stack = pendingOutputs.get(i);
            long inserted = grid.getStorageService().getInventory()
                .insert(stack.what(), stack.amount(), Actionable.MODULATE, actionSource);
            if (inserted <= 0L) {
                i++;
                continue;
            }
            changed = true;
            long leftover = stack.amount() - inserted;
            if (leftover <= 0L) {
                pendingOutputs.remove(i);
            } else {
                pendingOutputs.set(i, new GenericStack(stack.what(), leftover));
                i++;
            }
        }
        if (changed) {
            saveChanges();
        }
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return List.of();
        }
        return decodedPatterns;
    }

    @Override
    public boolean pushPattern(IPatternDetails patternDetails, KeyCounter[] inputHolder) {
        return pushPatternBatch(patternDetails, inputHolder, 1L) > 0L;
    }

    @Override
    public long maxBatchSize(IPatternDetails patternDetails) {
        if (isBusy()) {
            return 0L;
        }
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed() || !controller.canAcceptJobs()) {
            return 0L;
        }
        return Math.max(0L, controller.currentMaxParallelism());
    }

    @Override
    public long totalParallelCapacity(IPatternDetails patternDetails) {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return 0L;
        }
        return Math.max(0L, controller.currentMaxParallelism());
    }

    @Override
    public long pushPatternBatch(IPatternDetails patternDetails, KeyCounter[] unitInputs, long maxBatchCount) {
        if (maxBatchCount <= 0L || isBusy()) {
            return 0L;
        }
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return 0L;
        }
        long accepted = controller.acceptPushedPatternBatch(patternDetails, unitInputs, maxBatchCount, this);
        if (accepted <= 0L) {
            return 0L;
        }
        LockCraftingMode lockMode = getLockCraftingMode();
        if (lockMode == LockCraftingMode.LOCK_UNTIL_RESULT || lockMode == LockCraftingMode.LOCK_UNTIL_PULSE) {
            craftingLockedByEvent = true;
            saveChanges();
        }
        return accepted;
    }

    @Override
    public boolean isBusy() {
        if (!pendingOutputs.isEmpty() || isCraftingLocked()) {
            return true;
        }
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.canAcceptJobs()) {
            return true;
        }
        return getBlockingMode() == YesNo.YES && !controller.activeJobs().isEmpty();
    }

    @Override
    public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        return controller != null ? controller.queryPatternProgress(pattern) : null;
    }

    @Override
    public int laneCapacity() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        return controller != null ? controller.laneCapacity() : 1;
    }

    @Override
    public @Nullable Component craftingMachineName() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        return controller != null ? controller.craftingMachineName() : getBlockState().getBlock().getName();
    }

    @Override
    public @Nullable ItemStack craftingMachineIcon() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            return new ItemStack(controller.getBlockState().getBlock().asItem());
        }
        return new ItemStack(getBlockState().getBlock().asItem());
    }

    @Override
    public @Nullable Object craftingMachineKey() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        return controller != null ? controller.craftingMachineKey() : null;
    }

    private boolean isCraftingLocked() {
        return switch (getLockCraftingMode()) {
            case NONE -> false;
            case LOCK_WHILE_HIGH -> level != null && level.hasNeighborSignal(worldPosition);
            case LOCK_WHILE_LOW -> level != null && !level.hasNeighborSignal(worldPosition);
            case LOCK_UNTIL_PULSE, LOCK_UNTIL_RESULT -> craftingLockedByEvent;
        };
    }

    public void rebuildPatterns() {
        if (level == null) {
            decodedPatterns = List.of();
            return;
        }
        int limit = unlockedPatternSlots();
        List<IPatternDetails> list = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            ItemStack stack = patternInv.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            IPatternDetails details = PatternDetailsHelper.decodePattern(stack, level);
            if (details != null) {
                list.add(details);
            }
        }
        decodedPatterns = Collections.unmodifiableList(list);
        ICraftingProvider.requestUpdate(getMainNode());
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            controller.wakeGrid();
        }
    }

    private void onUpgradesChanged() {
        refreshSyncedUiState();
        saveChanges();
        rebuildPatterns();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        saveChanges();
        rebuildPatterns();
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        saveChanges();
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            rebuildPatterns();
            LargeIntegratedWorkingStationBlockEntity controller = findController();
            if (controller != null) {
                controller.onMemberChunkLoaded(worldPosition);
                controller.syncInternalGridLinks();
            } else {
                IntegratedWorkingStationBlock.tryFormLargeAround(serverLevel, worldPosition);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            controller.onMemberChunkUnloaded(worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            controller.onMemberBroken(pos);
        }
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide()) {
            for (ItemStack stack : patternInv) {
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                }
            }
            for (ItemStack stack : upgrades) {
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                }
            }
        }
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    @Override
    public void saveCustomPersistedData(ValueOutput output, boolean forDrop) {
        upgrades.writeToNBT(output, "upgrades");
        patternInv.writeToNBT(output, "patterns");
        configManager.writeToNBT(output);
    }

    @Override
    public void loadCustomPersistedData(ValueInput input) {
        upgrades.readFromNBT(input, "upgrades");
        patternInv.readFromNBT(input, "patterns");
        configManager.readFromNBT(input);
        refreshSyncedUiState();
    }
}
