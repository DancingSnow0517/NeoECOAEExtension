package cn.dancingsnow.neoecoae.block.entity;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import cn.dancingsnow.neoecoae.block.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
public final class LargeWorkstationInterfaceBlockEntity extends AENetworkedBlockEntity
    implements LargeWorkstationMember, ICraftingProvider, IUpgradeableObject, InternalInventoryHost {

    private static final String KEY_CONTROLLER = "controller_pos";

    public static final int BASE_PATTERN_SLOTS = 9;
    public static final int SLOTS_PER_CAPACITY_CARD = 9;
    public static final int MAX_CAPACITY_CARDS = 4;
    public static final int MAX_PATTERN_SLOTS = BASE_PATTERN_SLOTS + MAX_CAPACITY_CARDS * SLOTS_PER_CAPACITY_CARD;

    private final IActionSource actionSource;
    private final IUpgradeInventory upgrades;
    private final AppEngInternalInventory patternInv = new AppEngInternalInventory(this, MAX_PATTERN_SLOTS, 1);

    private @Nullable BlockPos controllerPos;
    private List<IPatternDetails> decodedPatterns = List.of();
    private final List<GenericStack> pendingOutputs = new ArrayList<>();

    public LargeWorkstationInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.upgrades = UpgradeInventories.forMachine(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get(),
            MAX_CAPACITY_CARDS,
            this::onUpgradesChanged
        );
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
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed() || isBusy()) {
            return false;
        }
        return controller.acceptPushedPattern(patternDetails, inputHolder, this);
    }

    @Override
    public boolean isBusy() {
        if (!pendingOutputs.isEmpty()) {
            return true;
        }
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        return controller == null || !controller.canAcceptJobs();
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
    public void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (controllerPos != null) {
            output.store(KEY_CONTROLLER, BlockPos.CODEC, controllerPos);
        }
        upgrades.writeToNBT(output, "upgrades");
        patternInv.writeToNBT(output, "patterns");
        if (!pendingOutputs.isEmpty()) {
            output.store("pending_outputs", GenericStack.CODEC.listOf(), pendingOutputs);
        }
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        controllerPos = input.read(KEY_CONTROLLER, BlockPos.CODEC).orElse(null);
        upgrades.readFromNBT(input, "upgrades");
        patternInv.readFromNBT(input, "patterns");
        pendingOutputs.clear();
        input.read("pending_outputs", GenericStack.CODEC.listOf()).ifPresent(pendingOutputs::addAll);
    }
}
