package cn.dancingsnow.neoecoae.blocks.entity.computation;

import cn.dancingsnow.neoecoae.api.power.ECOPowerRole;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockDefinitions;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMachineKind;
import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.orientation.OrientationStrategies;
import appeng.api.orientation.RelativeSide;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.api.IHostPanelTextureProvider;
import cn.dancingsnow.neoecoae.api.IHostPanelTextureProvider.Part;
import cn.dancingsnow.neoecoae.gui.computation.ComputationControllerPanelState.Member;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.gui.common.ECOModularUI;
import cn.dancingsnow.neoecoae.gui.common.GuideButton;
import cn.dancingsnow.neoecoae.gui.computation.ComputationControllerPanelState;
import cn.dancingsnow.neoecoae.gui.computation.ComputationControllerUI;
import cn.dancingsnow.neoecoae.gui.computation.ComputationDriveEntry;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEComputationClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.network.NEFrequencyAllocator;
import cn.dancingsnow.neoecoae.multiblock.network.NELogicalNetworkManager;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController;
import cn.dancingsnow.neoecoae.gui.common.MultiblockBuildUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.UIElement;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import cn.dancingsnow.neoecoae.platform.sync.NEManagedBlockEntity;
import com.lowdragmc.lowdraglib.syncdata.field.FieldManagedStorage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class ECOComputationSystemBlockEntity extends NEBlockEntity<NEComputationCluster, ECOComputationSystemBlockEntity>
        implements NEManagedBlockEntity, MultiBlockBuildController.Host, BlockUIMenuType.MenuData {
    @Getter
    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);

    @Getter
    private final IECOTier tier;

    @Persisted
    @DescSynced
    private int selectedBuildLength = NEConfig.computationSystemMaxLength - 4;
    @Persisted
    @DescSynced
    private boolean mirrorBuild;
    @Persisted
    @DescSynced
    private int cpuSelectionMode = CpuSelectionMode.ANY.ordinal();
    @Persisted
    @DescSynced
    private int networkFrequency = NEFrequencyAllocator.DEFAULT_FREQUENCY;
    @Persisted
    private boolean liteCraftingMode = true;
    @Persisted
    @DescSynced
    private boolean fastCraftingPlannerEnabled = true;
    @Persisted
    @DescSynced
    private boolean cyclePlanningEnabled = true;
    @Persisted
    @DescSynced
    private boolean smartDoublingEnabled = true;
    @DescSynced
    private boolean buildInProgress;
    @Getter
    private final MultiBlockBuildController buildController = new MultiBlockBuildController(this);
    // Transient derived state rebuilt by the calculator; the BlockState property is render-only persistence.
    @lombok.Getter
    @Setter
    private boolean mirrored;

    public ECOComputationSystemBlockEntity(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState blockState,
            IECOTier tier
    ) {
        super(type, pos, blockState, NEComputationClusterCalculator::new);
        this.tier = tier;
    }

    @Override
    public void onReady() {
        super.onReady();
        applyIdlePower(ECOPowerRole.COMPUTATION_CONTROLLER, getTier().getComponentIdlePower(), 0);
    }

    @Override
    public void updateState(boolean updateExposed) {
        if (isServerStopping() || isMultiblockReplacementInProgress()) {
            return;
        }
        super.updateState(updateExposed);
        if (this.level == null || this.notLoaded() || this.isRemoved()) {
            return;
        }
        BlockState state = level.getBlockState(worldPosition);
        if (state.hasProperty(ECOComputationSystem.MIRRORED)) {
            BlockState newState = state.setValue(ECOComputationSystem.MIRRORED, formed && mirrored);
            if (newState != state) {
                level.setBlock(
                        worldPosition,
                        newState,
                        Block.UPDATE_CLIENTS
                );
            }
        }
    }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (isMultiblockReplacementInProgress()) return;
        buildController.tick(level);
    }

    @Override
    public java.util.function.BooleanSupplier captureMenuValidity() {
        var openingCluster = cluster;
        return () -> cluster == openingCluster && (openingCluster == null || !openingCluster.isDestroyed());
    }

    @Override
    public net.minecraft.nbt.CompoundTag createMenuData(Player player) {
        var data = new net.minecraft.nbt.CompoundTag();
        var drives = new net.minecraft.nbt.ListTag();
        int rowIndex = 0;
        for (var row : List.of(getComputationUiDrives(true), getComputationUiDrives(false))) {
            for (int column = 0; column < row.size(); column++) {
                var position = row.get(column).position();
                if (position == null) continue;
                var entry = new net.minecraft.nbt.CompoundTag();
                entry.putInt("slot", rowIndex * ComputationControllerPanelState.SLOT_COUNT + column);
                entry.putLong("pos", position.asLong());
                drives.add(entry);
            }
            rowIndex++;
        }
        data.put("drives", drives);
        return data;
    }

    private Map<Integer, net.minecraft.world.inventory.Slot> driveMenuSlots(BlockUIMenuType.BlockUIHolder holder) {
        var slots = new HashMap<Integer, net.minecraft.world.inventory.Slot>();
        var openingCluster = cluster;
        var drives = holder.menuData().getList("drives", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var members = new java.util.HashMap<BlockPos, ECOComputationDriveBlockEntity>();
        if (!holder.player.level().isClientSide && openingCluster != null) {
            for (var member : openingCluster.getUpperDrives()) members.put(member.getBlockPos(), member);
            for (var member : openingCluster.getLowerDrives()) members.put(member.getBlockPos(), member);
        }
        for (int index = 0; index < drives.size(); index++) {
            var entry = drives.getCompound(index);
            var position = BlockPos.of(entry.getLong("pos"));
            var drive = members.get(position);
            slots.put(entry.getInt("slot"), new cn.dancingsnow.neoecoae.gui.common.DriveMenuSlot(holder.player, drive,
                () -> drive != null && cluster == openingCluster && drive.getCluster() == openingCluster
                    && !drive.isRemoved() && isFormed() && canPlayerInteract(holder.player)));
        }
        return slots;
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        var openingCluster = cluster;
        ComputationControllerUI.Config panelConfig = createComputationPanelConfig(holder.player);
        UIElement root = ComputationControllerUI.create(panelConfig,
            this::getComputationControllerPanelState,
            GuideButton.create(holder.player, "neoecoae:neoecoae_intro/computation_system.md"), this::getTier, this::getBlockState,
            MultiblockBuildUI.create(this, holder.player), driveMenuSlots(holder));
        return ECOModularUI.create(root, holder.player,
            (stack, simulate) -> cluster == openingCluster
                ? ComputationCellUi.quickMove(this, holder.player, stack, simulate) : stack);
    }

    private ComputationControllerUI.Config createComputationPanelConfig(Player player) {
        return new ComputationControllerUI.Config(
                () -> getMainNode().isOnline() && getMainNode().getGrid() != null,
                () -> cluster == null ? 1 : cluster.getNetworkMultiplier(),
                () -> cluster == null ? (hasNormalNetworkSwitch() ? 1 : 0) : cluster.getNormalSwitchHostCount(),
                () -> cluster == null ? (hasHighEnergyNetworkSwitch() ? 1 : 0) : cluster.getHighEnergySwitchHostCount(),
                this::getUsedComputationBytes,
                this::getTotalBytes,
                this::getAvailableBytes,
                this::getUsedThread,
                this::getTotalThread,
                this::getParallelCount,
                this::getFullParallelCount,
                this::getCpuSelectionMode,
                delta -> adjustCpuSelectionMode(player, delta),
                this::isIgnoringPatternSubstitutions,
                this::getSubstitutionPatternCount,
                () -> toggleIgnoringPatternSubstitutions(player),
                this::isCyclePlanningEnabled,
                () -> toggleCyclePlanning(player),
                this::isFastCraftingPlannerEnabled,
                () -> toggleFastCraftingPlanner(player),
                this::getNetworkFrequency,
                delta -> {
                    if (canPlayerInteract(player)) adjustNetworkFrequency(delta);
                },
                () -> new ItemStack(getBlockState().getBlock()),
                () -> getComputationUiDrives(true),
                () -> getComputationUiDrives(false),
                player,
                (position, expected, toInventory) -> ComputationCellUi.extract(this, player, position, expected, toInventory),
                (position, expected) -> ComputationCellUi.insert(this, player, position, expected),
                () -> level == null ? 0L : level.getGameTime(),
                () -> canPlayerInteract(player),
                this::collectDisplayedCpus,
                cpu -> {
                    if (canPlayerInteract(player)) {
                        cpu.getLogic().setJobSuspended(!cpu.getLogic().isJobSuspended());
                    }
                },
                cpu -> {
                    if (canPlayerInteract(player)) cpu.cancelJob();
                },
                this::getEndgameStatusTooltip,
                this::isSmartDoublingEnabled,
                () -> toggleSmartDoubling(player)
        );
    }

    Component getEndgameStatusTooltip() {
        List<String> blockers = cluster == null ? List.of("host_count") : cluster.getEndgameBlockers();
        if (blockers.isEmpty()) {
            return Component.translatable("gui.neoecoae.computation.endgame.active").withStyle(neColor -> neColor.withColor(0xFF55FF8A));
        }
        MutableComponent result = Component.translatable("gui.neoecoae.computation.endgame.title")
            .withStyle(neColor -> neColor.withColor(0xFFD8B4FE));
        int memberCount = cluster == null ? 1 : cluster.getNetworkMemberCount();
        for (String key : blockers) {
            MutableComponent reason = "host_count".equals(key)
                ? Component.translatable("gui.neoecoae.computation.endgame.reason.host_count", memberCount, 8)
                : Component.translatable("gui.neoecoae.computation.endgame.reason." + key);
            result.append("\n").append(reason.withStyle(neColor -> neColor.withColor(0xFFFF5555)));
        }
        return result;
    }

    public ComputationControllerPanelState getComputationControllerPanelState() {
        if (!formed || cluster == null) {
            return ComputationControllerPanelState.UNFORMED;
        }
        Direction top = OrientationStrategies.horizontalFacing().getSide(getBlockState(), RelativeSide.TOP);
        Map<BlockPos, ECOComputationParallelCoreBlockEntity> parallel = new HashMap<>();
        for (ECOComputationParallelCoreBlockEntity core : cluster.getParallelCores()) {
            parallel.put(core.getBlockPos(), core);
        }
        List<ECOComputationThreadingCoreBlockEntity> cores = cluster.getThreadingCores().stream()
            .sorted(Comparator.comparingDouble(core -> core.getBlockPos().distSqr(getBlockPos())))
            .limit(ComputationControllerPanelState.SLOT_COUNT)
            .toList();
        List<Member> upper = new ArrayList<>(cores.size());
        List<Member> mid = new ArrayList<>(cores.size());
        List<Member> lower = new ArrayList<>(cores.size());
        for (ECOComputationThreadingCoreBlockEntity core : cores) {
            var above = parallel.get(core.getBlockPos().relative(top));
            upper.add(above == null ? Member.ABSENT : new Member(true, above.getTier().getTier(),
                IHostPanelTextureProvider.texture(above.getBlockState(), Part.COMPUTATION_UPPER)));
            mid.add(new Member(true, core.getTier().getTier(),
                IHostPanelTextureProvider.texture(core.getBlockState(), Part.COMPUTATION_CORE)));
            var below = parallel.get(core.getBlockPos().relative(top.getOpposite()));
            lower.add(below == null ? Member.ABSENT : new Member(true, below.getTier().getTier(),
                IHostPanelTextureProvider.texture(below.getBlockState(), Part.COMPUTATION_LOWER)));
        }
        return ComputationControllerPanelState.ofMembers(getTier().getTier(), upper, mid, lower, mirrored);
    }

    public List<ComputationDriveEntry> getComputationUiDrives(boolean upper) {
        if (!formed || cluster == null) return List.of();
        return ComputationDriveLayout.entries(upper ? cluster.getUpperDrives() : cluster.getLowerDrives(), getBlockPos(), mirrored);
    }

    /** The list and capacity readouts cover the same logical computation network. */
    public List<ECOCraftingCPU> collectDisplayedCpus() {
        if (cluster == null || !getMainNode().isOnline()) return List.of();
        var network = cluster.getNetworkCluster();
        var members = network == null ? List.of(cluster) : network.getMembers();
        List<ECOCraftingCPU> cpus = new ArrayList<>();
        for (NEComputationCluster member : members) {
            if (!member.isActive()) continue;
            cpus.addAll(member.getActiveCPUs());
            if (member.isNetworkRepresentative() && member.getActiveCPUCount() < member.getMaxThreads()) {
                cpus.add(member.getFakeCPU());
            }
        }
        return cpus;
    }

    public boolean isLocallyIgnoringPatternSubstitutions() {
        return liteCraftingMode;
    }

    public void applyNetworkIgnoringPatternSubstitutions(boolean value) {
        if (liteCraftingMode == value) return;
        liteCraftingMode = value;
        setChanged();
        markForUpdate();
    }

    private boolean isIgnoringPatternSubstitutions() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings != null
                ? settings.neoecoae$isIgnoringPatternSubstitutions()
                : liteCraftingMode;
    }

    private int getSubstitutionPatternCount() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings == null ? 0 : settings.neoecoae$getSubstitutionPatternCount();
    }

    private void toggleIgnoringPatternSubstitutions(Player player) {
        if (!canPlayerInteract(player)) return;
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        if (settings != null) {
            settings.neoecoae$setIgnoringPatternSubstitutions(
                    !settings.neoecoae$isIgnoringPatternSubstitutions());
        } else {
            applyNetworkIgnoringPatternSubstitutions(!liteCraftingMode);
        }
    }

    public boolean isLocallyFastCraftingPlannerEnabled() {
        return fastCraftingPlannerEnabled;
    }

    public void applyNetworkFastCraftingPlannerEnabled(boolean enabled) {
        if (fastCraftingPlannerEnabled == enabled) return;
        fastCraftingPlannerEnabled = enabled;
        setChanged();
        markForUpdate();
    }

    public boolean isLocallyCyclePlanningEnabled() {
        return cyclePlanningEnabled;
    }

    public boolean isLocallySmartDoublingEnabled() {
        return smartDoublingEnabled;
    }

    public void applyNetworkSmartDoublingEnabled(boolean enabled) {
        if (smartDoublingEnabled == enabled) return;
        smartDoublingEnabled = enabled;
        setChanged();
        markForUpdate();
    }

    public boolean isSmartDoublingEnabled() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings != null ? settings.neoecoae$isSmartDoublingEnabled() : smartDoublingEnabled;
    }

    private void toggleSmartDoubling(Player player) {
        if (!canPlayerInteract(player)) return;
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        if (settings != null) {
            settings.neoecoae$setSmartDoublingEnabled(!settings.neoecoae$isSmartDoublingEnabled());
        } else {
            applyNetworkSmartDoublingEnabled(!smartDoublingEnabled);
        }
    }

    public void applyNetworkCyclePlanningEnabled(boolean enabled) {
        if (cyclePlanningEnabled == enabled) return;
        cyclePlanningEnabled = enabled;
        setChanged();
        markForUpdate();
    }

    public boolean isFastCraftingPlannerEnabled() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings != null
                ? settings.neoecoae$isFastPlannerEnabled()
                : fastCraftingPlannerEnabled;
    }

    private void toggleFastCraftingPlanner(Player player) {
        if (!canPlayerInteract(player)) return;
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        if (settings != null) {
            settings.neoecoae$setFastPlannerEnabled(!settings.neoecoae$isFastPlannerEnabled());
        } else {
            applyNetworkFastCraftingPlannerEnabled(!fastCraftingPlannerEnabled);
        }
    }

    public boolean isCyclePlanningEnabled() {
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        return settings != null
                ? settings.neoecoae$isCyclePlanningEnabled()
                : cyclePlanningEnabled;
    }

    private void toggleCyclePlanning(Player player) {
        if (!canPlayerInteract(player)) return;
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(getMainNode().getGrid());
        if (settings != null) {
            settings.neoecoae$setCyclePlanningEnabled(!settings.neoecoae$isCyclePlanningEnabled());
        } else {
            applyNetworkCyclePlanningEnabled(!cyclePlanningEnabled);
        }
    }

    public CpuSelectionMode getCpuSelectionMode() {
        CpuSelectionMode[] values = CpuSelectionMode.values();
        if (cpuSelectionMode < 0 || cpuSelectionMode >= values.length) {
            return CpuSelectionMode.ANY;
        }
        return values[cpuSelectionMode];
    }

    public void setCpuSelectionMode(CpuSelectionMode mode) {
        this.cpuSelectionMode = mode.ordinal();
        setChanged();
        markForUpdate();
    }

    private void adjustCpuSelectionMode(Player player, int delta) {
        if (!canPlayerInteract(player)) return;
        CpuSelectionMode[] modes = CpuSelectionMode.values();
        CpuSelectionMode mode = modes[Math.floorMod(getCpuSelectionMode().ordinal() + delta, modes.length)];
        if (cluster != null) {
            cluster.setSelectionMode(mode);
        } else {
            setCpuSelectionMode(mode);
        }
    }

    public boolean hasNormalNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(ECOComputationSystem.NETWORK_SWITCH) && state.getValue(ECOComputationSystem.NETWORK_SWITCH);
    }

    public boolean hasHighEnergyNetworkSwitch() {
        BlockState state = getBlockState();
        return state.hasProperty(ECOComputationSystem.HIGH_ENERGY_NETWORK_SWITCH) && state.getValue(ECOComputationSystem.HIGH_ENERGY_NETWORK_SWITCH);
    }

    public boolean hasNetworkSwitch() {
        return hasNormalNetworkSwitch() || hasHighEnergyNetworkSwitch();
    }

    public boolean hasNetworkFrequency() {
        return networkFrequency >= 1 && networkFrequency <= NEFrequencyAllocator.FREQUENCY_COUNT;
    }

    public int getNetworkFrequency() {
        return hasNetworkFrequency() ? networkFrequency : NEFrequencyAllocator.DEFAULT_FREQUENCY;
    }

    /**
     * Manager-only: assigns a frequency to a newly-eligible host that has none yet.
     */
    public void assignNetworkFrequency(int frequency) {
        if (hasNetworkFrequency()) {
            return;
        }
        this.networkFrequency = NEFrequencyAllocator.normalize(frequency);
        setChanged();
        markForUpdate();
    }

    public void cycleNetworkFrequency(Player player) {
        if (!canPlayerInteract(player)) return;
        adjustNetworkFrequency(1);
    }

    public void adjustNetworkFrequency(int delta) {
        int current = hasNetworkFrequency() ? networkFrequency : NEFrequencyAllocator.DEFAULT_FREQUENCY;
        setNetworkFrequency(NEFrequencyAllocator.normalize(current + delta));
    }

    /**
     * Player-facing: manually reassigns this host's frequency, splitting/rejoining groups.
     */
    public void setNetworkFrequency(int frequency) {
        this.networkFrequency = NEFrequencyAllocator.normalize(frequency);
        setChanged();
        markForUpdate();
        if (cluster != null) {
            NELogicalNetworkManager.refresh(cluster);
        }
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        if (!isServerStopping()) {
            // Becoming online does not necessarily change the grid identity.
            onMainNodeGridChanged();
            if (cluster != null) {
                // Custom ECO CPUs are not discovered from the node state change by
                // AE2's native CPU cache; publish the transition explicitly.
                cluster.notifyGridCpuChange();
            }
        }
    }

    @Override
    protected void onMainNodeGridChanged() {
        if (cluster != null) {
            NELogicalNetworkManager.refreshAfterGridChange(cluster);
        }
    }

    private long getUsedComputationBytes() {
        return Math.max(getTotalBytes() - getAvailableBytes(), 0);
    }

    private int getUsedThread() {
        return cluster == null ? 0 : cluster.getActiveCPUCount();
    }

    private int getTotalThread() {
        return cluster == null ? 0 : cluster.getMaxThreads();
    }

    private int getParallelCount() {
        return cluster == null ? 0 : cluster.getPooledParallelism();
    }

    private int getFullParallelCount() {
        return cluster == null ? 0 : cluster.getPooledFullParallelism();
    }

    private long getAvailableBytes() {
        return cluster == null ? 0 : cluster.getAvailableStorage();
    }

    private long getTotalBytes() {
        return cluster == null ? 0 : cluster.getPooledTotalStorage();
    }

    /**
     * Fills empty computation drives from a held flash crystal matrix stack, up to one stack per use.
     */
    public int insertComputationCells(ItemStack stack) {
        if (cluster == null || stack.isEmpty()) {
            return 0;
        }

        int maxInsertions = Math.min(8, stack.getCount());
        int inserted = 0;
        for (var drive : cluster.getUpperDrives()) {
            if (inserted >= maxInsertions) {
                break;
            }
            if (drive.getCellStack() == null && drive.isItemValid(stack)) {
                drive.setCellStack(stack.copyWithCount(1));
                inserted++;
            }
        }
        for (var drive : cluster.getLowerDrives()) {
            if (inserted >= maxInsertions) {
                break;
            }
            if (drive.getCellStack() == null && drive.isItemValid(stack)) {
                drive.setCellStack(stack.copyWithCount(1));
                inserted++;
            }
        }
        return inserted;
    }

    @Override
    public @Nullable MultiBlockDefinition getBuildDefinition() {
        return ECOMultiblockDefinitions.resolve(
                this, ECOMachineKind.COMPUTATION, tier, () -> NEMultiBlocks.getComputationSystemDefinition(tier)
        );
    }

    @Override
    public int getMinBuildLength() {
        MultiBlockDefinition definition = getBuildDefinition();
        return definition == null ? 1 : definition.getExpandMin();
    }

    @Override
    public int getMaxBuildLength() {
        MultiBlockDefinition definition = getBuildDefinition();
        return definition == null ? 1 : definition.getExpandMax();
    }

    @Override
    public boolean canPlayerInteract(Player player) {
        return level != null && ECOComputationSystem.isPlayerCloseEnough(level, worldPosition, player);
    }

    @Override
    public Level getBuildLevel() {
        return level;
    }

    @Override
    public BlockPos getBuildPosition() {
        return worldPosition;
    }

    @Override
    public BlockState getBuildState() {
        return getBlockState();
    }

    @Override
    public int getSelectedBuildLength() {
        return selectedBuildLength;
    }

    @Override
    public void setSelectedBuildLength(int length) {
        selectedBuildLength = length;
    }

    @Override
    public boolean isMirrorBuild() {
        return mirrorBuild;
    }

    @Override
    public void setMirrorBuild(boolean mirrorBuild) {
        this.mirrorBuild = mirrorBuild;
    }

    @Override
    public boolean isBuildInProgress() {
        return buildInProgress;
    }

    @Override
    public void setBuildInProgress(boolean buildInProgress) {
        this.buildInProgress = buildInProgress;
    }

    @Override
    public boolean isFormed() {
        return formed;
    }

    @Override
    public void rebuildAfterBuild() {
        rebuildMultiblock();
    }

    @Override
    public void buildStateChanged() {
        setChanged();
        markForUpdate();
    }

    @Override
    public void saveAdditional(net.minecraft.nbt.CompoundTag data) {
        super.saveAdditional(data);
        buildController.writeTerminalPreview(data);
    }

    @Override
    public void loadTag(net.minecraft.nbt.CompoundTag data) {
        super.loadTag(data);
        buildController.readTerminalPreview(data);
    }
}
