package cn.dancingsnow.neoecoae.blocks.entity;

import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import cn.dancingsnow.neoecoae.platform.JdkCompat;

import appeng.api.config.Actionable;
import appeng.api.orientation.BlockOrientation;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.core.definitions.AEItems;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import cn.dancingsnow.neoecoae.api.CraftingPatternMenuHost;
import cn.dancingsnow.neoecoae.api.ECOPatternSourceSlot;
import cn.dancingsnow.neoecoae.api.ECOPreparedPattern;
import cn.dancingsnow.neoecoae.api.ECOPatternInsertionResult;
import cn.dancingsnow.neoecoae.api.IECOPatternStorageService;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.grid.pattern.PatternMigrationCoordinator;
import cn.dancingsnow.neoecoae.grid.pattern.PatternCatalog;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.calculator.NECraftingClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEComputationClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEIntegratedWorkingStationClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEIntegratedWorkingStationCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEStorageClusterCalculator;
import cn.dancingsnow.neoecoae.grid.storage.transfer.ECOStorageInterfaceMode;
import cn.dancingsnow.neoecoae.grid.storage.transfer.StorageInterfaceFilter;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.NEMachineLookup;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingInterfaceUI;
import cn.dancingsnow.neoecoae.gui.crafting.PatternMenuActions;
import cn.dancingsnow.neoecoae.gui.crafting.PatternPreviewEntry;
import cn.dancingsnow.neoecoae.gui.crafting.PatternPreviewSync;
import cn.dancingsnow.neoecoae.util.PatternSearchKeywords;
import cn.dancingsnow.neoecoae.gui.computation.ComputationInterfaceUI;
import cn.dancingsnow.neoecoae.gui.storage.StorageInterfaceUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.annotation.RPCMethod;
import cn.dancingsnow.neoecoae.platform.sync.NEManagedBlockEntity;
import com.lowdragmc.lowdraglib.syncdata.rpc.RPCSender;
import com.lowdragmc.lowdraglib.syncdata.field.FieldManagedStorage;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

public class ECOMachineInterfaceBlockEntity<C extends NECluster<C>> extends NEBlockEntity<C, ECOMachineInterfaceBlockEntity<C>>
    implements NEManagedBlockEntity, InternalInventoryHost, BlockUIMenuType.MenuData {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOMachineInterfaceBlockEntity.class);
    private static final int PATTERN_TRANSFER_SAFETY_LIMIT_PER_TICK = 256;
    private static final int PATTERN_ORGANIZE_SAFETY_LIMIT_PER_TICK = 256;
    // Interfaces sharing a live domain must not refund a copy that an add-on refused to remove.
    private static final Map<Object, UnsettledMove> UNSETTLED_MOVES = new WeakHashMap<>();
    private static final Map<Object, Map<Integer, AuxiliaryRefund>> AUXILIARY_REFUNDS = new WeakHashMap<>();
    public static final int FUZZY_PLANNING_SLOT_COUNT = 63;
    public static final int PATTERN_INTERFACE_VISIBLE_SLOTS = 54;
    private static final String PATTERN_BUS_POSITIONS_SYNC_KEY = "patternBusPositions";
    private static final String PATTERN_BUS_SLOT_COUNTS_SYNC_KEY = "patternBusSlotCounts";

    @Getter
    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);
    @Persisted
    @DescSynced
    private ECOStorageInterfaceMode storageInterfaceMode = ECOStorageInterfaceMode.STORAGE;
    @Persisted
    @DescSynced
    private boolean ignoreCreativeStorageInput = false;
    // Persist the opt-in so older saves without this field also default to exclusion.
    @Persisted
    @DescSynced
    private boolean includeStorageBusContainers = false;
    @Persisted
    private CompoundTag storageResourceFilters = new CompoundTag();
    private transient CompoundTag cachedStorageResourceFilters;
    private transient StorageInterfaceFilter storageResourceFilter;
    @Persisted
    private final AppEngInternalInventory fuzzyPlanningInventory = new AppEngInternalInventory(
        this, FUZZY_PLANNING_SLOT_COUNT, 1
    );
    private final IItemHandlerModifiable fuzzyPlanningItemHandler =
        (IItemHandlerModifiable) fuzzyPlanningInventory.toItemHandler();
    // Menu-only counters: LDLib UI bindings provide their S2C values.
    private long transferredLastTick;
    private int patternTransferInserted;
    private int patternTransferAlreadyPresent;
    private int patternTransferNoSpace;
    private int patternTransferNoTarget;
    private int patternTransferIncompatible;
    private boolean patternTransferUnavailable;
    private boolean patternTransferPerformed;
    private boolean patternTransferInProgress;
    private boolean patternTransferIndexing;
    private int patternTransferScannedSlots;
    private int patternTransferTotalSlots;
    @Nullable
    private PatternTransferTask patternTransferTask;
    private boolean patternOrganizeInProgress;
    private int patternOrganizeScannedSlots;
    private int patternOrganizeTotalSlots;
    private boolean patternOrganizePerformed;
    private int patternOrganizeInvalidRecovered;
    private int patternOrganizeDuplicatesRecovered;
    private int patternOrganizeRecoveryBlocked;

    /** Rows the organize pass cleared by handing them to a disk, counted for the pass's own report. */
    private int patternOrganizeAuxiliaryMoved;
    @Nullable
    private PatternOrganizeTask patternOrganizeTask;
    private long[] patternBusPositions = new long[0];
    private int[] patternBusSlotCounts = new int[0];
    private transient int[] patternBusOffsets = new int[0];
    private int patternContentRevision;
    private transient List<PatternSlotRef> patternSlotRefs = List.of();
    private transient boolean patternInterfaceMappingInitialized;
    private transient boolean patternInterfaceMappingDirty;
    /** Identity of the local crafting host or its shared Network Switch domain. */
    private transient Object patternInterfaceDomain;
    private transient long patternInterfaceDomainGeneration;
    private transient List<ECOCraftingPatternBusBlockEntity> mappedPatternBuses = List.of();
    @Getter
    private final transient PatternPreviewSync patternPreviewSync = new PatternPreviewSync(this);
    private transient PatternMenuOpening patternMenuOpening;
    private transient int migrationScannedThisTick;
    private transient int migrationInsertedThisTick;
    public ECOMachineInterfaceBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState,
        NEClusterCalculator.Factory<C> calculator
    ) {
        super(type, pos, blockState, calculator);
    }

    @Override
    public synchronized void writeCustomSyncData(CompoundTag tag) {
        // LDLib2's DirectArrayRef can expose a partially rebuilt element-ref array while a dynamically sized
        // primitive array is replaced. Serialize both mapping arrays as one custom snapshot instead.
        tag.putLongArray(PATTERN_BUS_POSITIONS_SYNC_KEY, patternBusPositions);
        tag.putIntArray(PATTERN_BUS_SLOT_COUNTS_SYNC_KEY, patternBusSlotCounts);
    }

    @Override
    public synchronized void readCustomSyncData(CompoundTag tag) {
        long[] positions = tag.getLongArray(PATTERN_BUS_POSITIONS_SYNC_KEY);
        int[] slotCounts = tag.getIntArray(PATTERN_BUS_SLOT_COUNTS_SYNC_KEY);
        if (positions.length != slotCounts.length) {
            patternBusPositions = new long[0];
            patternBusSlotCounts = new int[0];
            return;
        }
        for (int index = 0; index < slotCounts.length; index++) {
            slotCounts[index] = Math.max(0, slotCounts[index]);
        }
        patternBusPositions = positions;
        patternBusSlotCounts = slotCounts;
    }

    public ECOStorageInterfaceMode getStorageInterfaceMode() {
        return storageInterfaceMode == null ? ECOStorageInterfaceMode.STORAGE : storageInterfaceMode;
    }
    public long getTransferredLastTick() { return transferredLastTick; }
    public boolean isIgnoringCreativeStorageInput() { return ignoreCreativeStorageInput; }
    public boolean isExcludingStorageBusContainers() { return !includeStorageBusContainers; }

    public void toggleExcludeStorageBusContainers() {
        if (level == null || level.isClientSide || !supportsStorageInterfaceUi()) return;
        includeStorageBusContainers = !includeStorageBusContainers;
        transferredLastTick = 0L;
        setChanged();
        markForUpdate();
    }

    public CompoundTag getStorageResourceFilters() { return storageResourceFilters.copy(); }

    public boolean acceptsStorageResource(AEKey key) {
        return storageResourceFilter().test(key);
    }

    /** Immutable parsed rules; identity changes with the persisted filter configuration. */
    public StorageInterfaceFilter storageResourceFilter() {
        if (storageResourceFilter == null || cachedStorageResourceFilters != storageResourceFilters) {
            storageResourceFilter = new StorageInterfaceFilter(storageResourceFilters);
            cachedStorageResourceFilters = storageResourceFilters;
        }
        return storageResourceFilter;
    }

    /** Menu RPCs validate the player and decode a complete AE key before reaching this setter. */
    public void setStorageResourceFilter(int slot, @Nullable AEKey key) {
        if (level == null || level.isClientSide || !supportsStorageInterfaceUi()
            || slot < 0 || slot >= StorageInterfaceFilter.SLOTS) return;
        CompoundTag updated = StorageInterfaceFilter.with(storageResourceFilters, slot, key);
        if (updated.equals(storageResourceFilters)) return;
        storageResourceFilters = updated;
        transferredLastTick = 0;
        setChanged();
    }

    public void toggleIgnoreCreativeStorageInput() {
        if (level == null || level.isClientSide || !supportsStorageInterfaceUi()) return;
        ignoreCreativeStorageInput = !ignoreCreativeStorageInput;
        setChanged();
        markForUpdate();
    }
    public boolean isStorageInputMode() { return getStorageInterfaceMode() == ECOStorageInterfaceMode.INPUT; }
    public boolean isStorageTransferMode() { return getStorageInterfaceMode() != ECOStorageInterfaceMode.STORAGE; }
    public boolean isInfiniteTransferAvailable() {
        return formed && cluster instanceof NEStorageCluster storage && storage.getController() != null
            && storage.getController().isFormedInfiniteMode();
    }
    public boolean isTargetOnline() { return getMainNode().isOnline() && getMainNode().getGrid() != null; }
    public boolean supportsStorageInterfaceUi() {
        return cluster instanceof NEStorageCluster || calculator instanceof NEStorageClusterCalculator;
    }
    public boolean supportsCraftingInterfaceUi() {
        return cluster instanceof NECraftingCluster || calculator instanceof NECraftingClusterCalculator;
    }
    public boolean supportsIntegratedWorkingStationInterfaceUi() {
        return cluster instanceof NEIntegratedWorkingStationCluster
            || calculator instanceof NEIntegratedWorkingStationClusterCalculator;
    }
    public boolean supportsComputationInterfaceUi() {
        return cluster instanceof NEComputationCluster || calculator instanceof NEComputationClusterCalculator;
    }
    public boolean supportsInterfaceUi() {
        return supportsStorageInterfaceUi() || supportsCraftingInterfaceUi()
            || supportsIntegratedWorkingStationInterfaceUi() || supportsComputationInterfaceUi();
    }

    public IItemHandlerModifiable getFuzzyPlanningItemHandler() {
        return fuzzyPlanningItemHandler;
    }

    public Set<ResourceLocation> getFuzzyPlanningItemIds() {
        Set<ResourceLocation> result = new java.util.LinkedHashSet<>();
        for (int slot = 0; slot < fuzzyPlanningInventory.size(); slot++) {
            ItemStack stack = fuzzyPlanningInventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                result.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            }
        }
        return result;
    }

    /** Stores a client-selected filter sample without moving a real item. */
    @RPCMethod
    public void setFuzzyPlanningFilter(RPCSender sender, int slot, ItemStack stack) {
        if (sender.isServer() || !(level instanceof ServerLevel serverLevel)
            || slot < 0 || slot >= fuzzyPlanningInventory.size() || !supportsComputationInterfaceUi()) {
            return;
        }
        ServerPlayer player = cn.dancingsnow.neoecoae.platform.sync.NERpcSenders.asPlayer(sender);
        if (player == null || player.level() != serverLevel
            || player.blockPosition().distSqr(worldPosition) > 64.0D) {
            return;
        }
        fuzzyPlanningItemHandler.setStackInSlot(
            slot,
            stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1)
        );
        setChanged();
    }

    public void setStorageInterfaceMode(ECOStorageInterfaceMode mode) {
        ECOStorageInterfaceMode next = mode == null ? ECOStorageInterfaceMode.STORAGE : mode;
        if (getStorageInterfaceMode() == next && storageInterfaceMode != null) return;
        storageInterfaceMode = next;
        if (level != null && !level.isClientSide && getBlockState().getBlock() instanceof cn.dancingsnow.neoecoae.blocks.ECOMachineInterface<?>) {
            level.setBlockAndUpdate(worldPosition, getBlockState()
                .setValue(cn.dancingsnow.neoecoae.blocks.ECOMachineInterface.STORAGE_MODE, next));
        }
        transferredLastTick = 0L;
        setChanged();
        markForUpdate();
        if (cluster instanceof NEStorageCluster storage && storage.getController() != null) {
            storage.getController().onStorageInterfaceModeChanged();
        }
    }

    public void recordStorageInterfaceTransfer(long amount) {
        transferredLastTick = Math.max(0L, amount);
    }

    public void startNetworkPatternTransfer() {
        if (patternTransferTask != null || patternOrganizeTask != null || !(level instanceof ServerLevel)) {
            return;
        }
        PatternTransferTask task = createPatternTransferTask();
        clearPatternTransferResults();
        patternTransferPerformed = true;
        if (task == null) {
            patternTransferUnavailable = true;
            return;
        }
        if (!task.coordinator().tryAcquire(this)) {
            return;
        }
        clearPatternOrganizeResults();
        patternTransferTask = task;
        patternTransferInProgress = true;
        patternTransferIndexing = true;
        patternTransferTotalSlots = task.totalSlots();
    }

    public Component getPatternTransferPrimaryStatus() {
        if (patternOrganizeInProgress) {
            return Component.translatable(
                    "gui.neoecoae.crafting_interface.preview.organizing",
                    getPatternTransferProgressPercent());
        }
        if (patternTransferInProgress) {
            return Component.translatable(
                    patternTransferIndexing
                            ? "gui.neoecoae.host.crafting.pattern_transfer.indexing"
                            : "gui.neoecoae.host.crafting.pattern_transfer.progress",
                    getPatternTransferProgressPercent());
        }
        if (patternOrganizePerformed) {
            return Component.translatable(
                    "gui.neoecoae.crafting_interface.preview.organize.result_primary",
                    patternOrganizeInvalidRecovered,
                    patternOrganizeDuplicatesRecovered);
        }
        if (!patternTransferPerformed) {
            return Component.translatable("gui.neoecoae.host.crafting.pattern_transfer.ready");
        }
        if (patternTransferUnavailable) {
            return Component.translatable("gui.neoecoae.host.crafting.pattern_transfer.unavailable");
        }
        if (patternTransferInserted == 0 && patternTransferAlreadyPresent == 0 && patternTransferNoTarget > 0) {
            return Component.translatable("gui.neoecoae.host.crafting.pattern_transfer.no_target");
        }
        return Component.translatable(
                "gui.neoecoae.host.crafting.pattern_transfer.result_primary",
                patternTransferInserted,
                patternTransferAlreadyPresent);
    }

    public Component getPatternTransferSecondaryStatus() {
        if (patternOrganizePerformed) {
            return patternOrganizeRecoveryBlocked > 0
                    ? Component.translatable(
                            "gui.neoecoae.crafting_interface.preview.organize.result_secondary",
                            patternOrganizeRecoveryBlocked)
                    : Component.empty();
        }
        if (patternOrganizeInProgress || !patternTransferPerformed || patternTransferUnavailable
                || (patternTransferInserted == 0 && patternTransferAlreadyPresent == 0 && patternTransferNoTarget > 0)
                || (patternTransferNoSpace == 0 && patternTransferIncompatible == 0)) {
            return Component.empty();
        }
        return Component.translatable(
                "gui.neoecoae.host.crafting.pattern_transfer.result_secondary",
                patternTransferNoSpace,
                patternTransferIncompatible);
    }

    public boolean hasPatternTransferSecondaryStatus() {
        return (patternOrganizePerformed && patternOrganizeRecoveryBlocked > 0)
                || (!patternOrganizeInProgress && patternTransferPerformed && !patternTransferUnavailable
                && !(patternTransferInserted == 0 && patternTransferAlreadyPresent == 0 && patternTransferNoTarget > 0)
                && (patternTransferNoSpace > 0 || patternTransferIncompatible > 0));
    }

    /** Provider capacities travel once; only occupied slots need individual preview entries. */
    public ListTag getPatternPreviewLayout() {
        ensurePatternInterfaceMapping();
        ListTag layout = new ListTag();
        for (int bus = 0; bus < patternBusPositions.length; bus++) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("bus", patternBusPositions[bus]);
            entry.putInt("count", patternBusSlotCounts[bus]);
            layout.add(entry);
        }
        return layout;
    }

    public java.util.BitSet getOccupiedPatternPreviewSlots() {
        ensurePatternInterfaceMapping();
        java.util.BitSet occupied = new java.util.BitSet();
        IGrid grid = getMainNode().getGrid();
        if (grid == null) return occupied;
        IECOPatternStorageService service = grid.getService(IECOPatternStorageService.class);
        for (int busIndex = 0; busIndex < patternBusOffsets.length; busIndex++) {
            int offset = patternBusOffsets[busIndex];
            int count = patternBusSlotCounts[busIndex];
            if (count <= 0) continue;
            var bus = patternSlotRefs.get(offset).bus();
            if (service instanceof PatternCatalog catalog) {
                var slots = catalog.occupiedPatternSlots(bus);
                for (int slot = slots.nextSetBit(0); slot >= 0 && slot < count; slot = slots.nextSetBit(slot + 1)) {
                    occupied.set(offset + slot);
                }
            } else {
                var inventory = PatternCatalog.sourceSlots(bus);
                int limit = Math.min(count, inventory.size());
                for (int slot = 0; slot < limit; slot++) {
                    if (!inventory.getStackInSlot(slot).isEmpty()) {
                        occupied.set(offset + slot);
                    }
                }
            }
        }
        return occupied;
    }

    public PatternPreviewEntry getPatternPreviewEntry(int index) {
        PatternSlotRef ref = patternSlotRefs.get(index);
        PatternCatalog.PatternRecord record = getCatalogRecord(ref);
        if (record == null && ref.inRange() && holdsAuxiliaryDisk(ref)) {
            return auxiliaryPreviewEntry(ref);
        }
        ItemStack stack = record == null ? ItemStack.EMPTY : record.stack().copy();
        var keywords = PatternSearchKeywords.directions(record == null ? null : record.details());
        return new PatternPreviewEntry(ref.bus().getBlockPos().asLong(), ref.slot(), stack,
                keywords.inputs(), keywords.output(), List.of(), false);
    }

    /** Auxiliary revision each bus's preview rows were last drawn from, keyed by bus position. */
    private final Long2ObjectOpenHashMap<AuxiliaryPreviewSnapshot> auxiliaryPreviewCache = new Long2ObjectOpenHashMap<>();
    private record AuxiliaryPreviewSnapshot(long revision, List<PatternPreviewEntry.DiskPattern> rows) {}

    protected boolean holdsAuxiliaryDisk(PatternSlotRef ref) {
        return ref.bus().ownsAuxiliary(ref.bus().getPatternSlotInventory().getStackInSlot(ref.slot()));
    }

    protected PatternPreviewEntry auxiliaryPreviewEntry(PatternSlotRef ref) {
        var bus = ref.bus();
        // The auxiliary API publishes a bus-wide list, not a per-disk list. Attach it once only.
        boolean firstDisk = true;
        for (int slot = 0; slot < ref.slot(); slot++) {
            if (bus.ownsAuxiliary(bus.getPatternSlotInventory().getStackInSlot(slot))) {
                firstDisk = false;
                break;
            }
        }
        List<PatternPreviewEntry.DiskPattern> rows = List.of();
        if (firstDisk) {
            long position = bus.getBlockPos().asLong();
            long revision = bus.getAuxiliaryRevision();
            AuxiliaryPreviewSnapshot snapshot = auxiliaryPreviewCache.get(position);
            if (snapshot == null || snapshot.revision() != revision) {
                snapshot = new AuxiliaryPreviewSnapshot(revision, auxiliaryPreviewRows(bus));
                auxiliaryPreviewCache.put(position, snapshot);
            }
            rows = snapshot.rows();
        }
        // Render the container icon without synchronizing its embedded recipe data a second time.
        ItemStack icon = new ItemStack(bus.getPatternSlotInventory().getStackInSlot(ref.slot()).getItem());
        return new PatternPreviewEntry(bus.getBlockPos().asLong(), ref.slot(), icon, "", "",
                rows, true);
    }

    protected List<PatternPreviewEntry.DiskPattern> auxiliaryPreviewRows(ECOCraftingPatternBusBlockEntity bus) {
        var patterns = bus.getAuxiliaryEncodedPatterns();
        var keywords = bus.getAuxiliaryPatternSearchDirections();
        var rows = new ArrayList<PatternPreviewEntry.DiskPattern>(patterns.size());
        for (int index = 0; index < patterns.size(); index++) {
            var terms = index < keywords.size() ? keywords.get(index) : PatternSearchKeywords.Directions.EMPTY;
            rows.add(new PatternPreviewEntry.DiskPattern(patterns.get(index).copy(), terms.inputs(), terms.output()));
        }
        return rows;
    }

    @Nullable
    private PatternCatalog.PatternRecord getCatalogRecord(PatternSlotRef ref) {
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return null;
        }
        IECOPatternStorageService service = grid.getService(IECOPatternStorageService.class);
        return service instanceof PatternCatalog catalog
                ? catalog.getPatternRecord(ref.bus(), ref.slot())
                : null;
    }

    public void refreshPatternCatalog() {
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        IECOPatternStorageService service = grid.getService(IECOPatternStorageService.class);
        if (service instanceof PatternCatalog catalog) {
            catalog.refresh();
        }
    }

    @RPCMethod
    public void setPatternPreview(RPCSender sender, CompoundTag payload) {
        if (sender.isServer() && level != null && level.isClientSide && payload != null) {
            patternPreviewSync.receive(payload);
        }
    }

    /** Client menu handshake used to reuse an unchanged preview snapshot without a full resend. */
    @RPCMethod
    public void openPatternPreview(RPCSender sender, CompoundTag payload) {
        if (sender.isServer() || !(level instanceof ServerLevel) || payload == null
                || !formed || !supportsPatternPreview()) {
            return;
        }
        ServerPlayer player = cn.dancingsnow.neoecoae.platform.sync.NERpcSenders.asPlayer(sender);
        if (player == null) {
            return;
        }
        int menuId = payload.getInt("menu");
        if (player.containerMenu.containerId != menuId || !patternPreviewSync.isViewer(player)) {
            return;
        }
        patternPreviewSync.open(player, menuId, payload.getInt("revision"), payload.getLong("epoch"));
    }

    private record PatternMenuOpening(ServerPlayer viewer, CompoundTag data) {}

    @Override
    public CompoundTag createMenuData(Player player) {
        if (patternMenuOpening != null && patternMenuOpening.viewer() == player) return patternMenuOpening.data();
        return new CompoundTag();
    }

    public boolean openNativePatternWindow(ServerPlayer player, long epoch, long request, int[] slots) {
        if (!canUsePatternMenu(player)) return false;
        ensurePatternInterfaceMapping();
        if (epoch != patternPreviewSync.epoch()) return false;

        var seen = new java.util.BitSet();
        int[] approved = slots.clone();
        for (int index = 0; index < approved.length; index++) {
            int slot = approved[index];
            if (slot < 0 || slot >= patternSlotRefs.size() || seen.get(slot)) {
                approved[index] = -1;
                continue;
            }
            var ref = patternSlotRefs.get(slot);
            if (!ref.inRange() || holdsAuxiliaryDisk(ref)) {
                approved[index] = -1;
            } else {
                seen.set(slot);
            }
        }
        if (Arrays.stream(approved).allMatch(slot -> slot < 0)) return false;

        var data = new CompoundTag();
        data.putLong("epoch", epoch);
        data.putLong("request", request);
        data.putIntArray("slots", approved);
        patternMenuOpening = new PatternMenuOpening(player, data);
        try {
            return PatternMenuActions.reopen(player, worldPosition);
        } finally {
            patternMenuOpening = null;
        }
    }

    private boolean canUsePatternMenu(Player viewer) {
        return viewer instanceof ServerPlayer player && formed && supportsPatternPreview()
            && patternPreviewSync.isViewer(player);
    }

    private boolean isCurrentPatternBus(ECOCraftingPatternBusBlockEntity bus) {
        if (level == null || !level.hasChunkAt(bus.getBlockPos()) || bus.isRemoved()) {
            return false;
        }
        var owner = level.getBlockEntity(bus.getBlockPos());
        // Compact F9 uses its current aggregate bus as the menu layout key.
        return owner == bus || owner instanceof CraftingPatternMenuHost host
                && host.getCraftingPatternMenuLayoutKey() == bus;
    }

    public Slot createNativePatternSlot(Player viewer, long epoch, int index, BooleanSupplier visible) {
        boolean client = viewer.level().isClientSide;
        PatternSlotRef target = !client && index >= 0 && index < patternSlotRefs.size()
            ? patternSlotRefs.get(index) : null;
        return new Slot(new SimpleContainer(1), 0, 0, 0) {
            private boolean bound() {
                if (target == null || !formed) return false;
                ensurePatternInterfaceMapping();
                return epoch == patternPreviewSync.epoch() && isCurrentPatternBus(target.bus())
                    && target.bus().getGrid() == getMainNode().getGrid()
                    && target.inRange() && !holdsAuxiliaryDisk(target);
            }

            @Override public boolean isActive() { return client ? visible.getAsBoolean() : bound(); }

            @Override public ItemStack getItem() {
                return client ? super.getItem() : bound() ? getPatternStack(target) : ItemStack.EMPTY;
            }

            @Override public boolean mayPlace(ItemStack stack) {
                if (!PatternDetailsHelper.isEncodedPattern(stack)) return false;
                return client ? isActive() : canUsePatternMenu(viewer) && bound() && !isPatternMutationLocked()
                    && target.bus().getPatternSlotInventory().isItemValid(target.slot(), stack)
                    && !hasDuplicatePattern(target, stack);
            }

            @Override public boolean mayPickup(Player player) {
                return client ? isActive() : canUsePatternMenu(viewer) && bound() && !isPatternMutationLocked()
                    && !target.bus().getPatternSlotInventory().extractItem(target.slot(), 1, true).isEmpty();
            }

            @Override public void set(ItemStack stack) {
                if (client) super.set(stack);
                else if (canUsePatternMenu(viewer) && bound() && !isPatternMutationLocked()
                        && (PatternMenuActions.isRemainder(getItem(), stack)
                            || mayPlace(stack) && stack.getCount() <= getMaxStackSize(stack))) {
                    setPatternStack(target, stack.copy());
                }
            }

            @Override public ItemStack remove(int amount) {
                if (client) return super.remove(amount);
                if (!canUsePatternMenu(viewer) || !bound() || isPatternMutationLocked()) return ItemStack.EMPTY;
                return target.bus().getPatternSlotInventory().extractItem(target.slot(), amount, false);
            }

            @Override public int getMaxStackSize() { return 1; }
            @Override public int getMaxStackSize(ItemStack stack) { return 1; }
        };
    }

    public ItemStack insertNativePatternPreview(Player viewer, ItemStack stack, boolean simulate) {
        if (!canUsePatternMenu(viewer) || isPatternMutationLocked() || !PatternDetailsHelper.isEncodedPattern(stack))
            return stack;
        ensurePatternInterfaceMapping();
        boolean checkedDuplicates = false;
        for (PatternSlotRef ref : patternSlotRefs) {
            var inventory = ref.bus().getPatternSlotInventory();
            if (!ref.bus().isRemoved() && ref.bus().getGrid() == getMainNode().getGrid()
                    && ref.isEmpty()
                    && inventory.isItemValid(ref.slot(), stack)) {
                if (!checkedDuplicates && hasDuplicatePattern(ref, stack)) return stack;
                checkedDuplicates = true;
                ItemStack one = stack.copyWithCount(1);
                if (inventory.insertItem(ref.slot(), one, simulate).isEmpty())
                    return stack.copyWithCount(stack.getCount() - 1);
            }
        }
        return stack;
    }

    public boolean isPatternTransferInProgress() {
        return patternTransferInProgress || patternOrganizeInProgress;
    }

    public boolean isPatternOrganizeInProgress() {
        return patternOrganizeInProgress;
    }

    private boolean isPatternMutationLocked() {
        return patternTransferTask != null || patternOrganizeTask != null;
    }

    public float getPatternTransferProgress() {
        if (patternOrganizeInProgress) {
            if (patternOrganizeTotalSlots <= 0) {
                return 1.0F;
            }
            return JdkCompat.clamp(
                    (float) patternOrganizeScannedSlots / patternOrganizeTotalSlots,
                    0.0F,
                    1.0F);
        }
        if (patternTransferTotalSlots <= 0) {
            return patternTransferInProgress ? 0.0F : 1.0F;
        }
        return JdkCompat.clamp((float) patternTransferScannedSlots / patternTransferTotalSlots, 0.0F, 1.0F);
    }

    private int getPatternTransferProgressPercent() {
        return Math.round(getPatternTransferProgress() * 100.0F);
    }

    public int getPatternInterfaceSlotCount() {
        ensurePatternInterfaceMapping();
        if (level != null && level.isClientSide) {
            int total = 0;
            for (int count : patternBusSlotCounts) {
                total += Math.max(0, count);
            }
            return total;
        }
        return patternSlotRefs.size();
    }

    public ItemStack getPatternInterfaceStack(int slot) {
        ensurePatternInterfaceMapping();
        return getPatternStack(slot);
    }

    public int getPatternContentRevision() {
        return patternContentRevision;
    }

    @Override
    public void updateCluster(@Nullable C nextCluster) {
        releasePatternMigrationLease();
        clearPatternBusSubscriptions();
        super.updateCluster(nextCluster);
        patternInterfaceMappingInitialized = false;
        patternSlotRefs = List.of();
        onInterfaceTopologyChanged();
        if (level instanceof ServerLevel) {
            closePatternInterfaceMenus();
        }
    }

    @Override
    protected void onMainNodeGridChanged() {
        releasePatternMigrationLease();
        super.onMainNodeGridChanged();
        if (!(level instanceof ServerLevel)) {
            return;
        }
        clearPatternBusSubscriptions();
        patternInterfaceMappingInitialized = false;
        patternSlotRefs = List.of();
        onInterfaceTopologyChanged();
    }

    @Override
    public void onChunkUnloaded() {
        releasePatternMigrationLease();
        clearPatternBusSubscriptions();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        releasePatternMigrationLease();
        clearPatternBusSubscriptions();
        super.setRemoved();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        if (isServerStopping()) {
            return;
        }
        super.onMainNodeStateChanged(reason);
        if (handleSpecializedMainNodeStateChanged(reason)) {
            return;
        }
        if (reason == IGridNodeListener.State.POWER || reason == IGridNodeListener.State.GRID_BOOT) {
            // AE2 notifies both ends of a reboot. Validate once on the next read/tick, after it settles.
            patternInterfaceMappingDirty = true;
        }
    }

    /** Hook for interface variants that own additional grid services. */
    protected void onInterfaceTopologyChanged() {
    }

    /**
     * @return true when a specialized interface handled the state change and the generic pattern-bus refresh should
     *         be skipped
     */
    protected boolean handleSpecializedMainNodeStateChanged(IGridNodeListener.State reason) {
        return false;
    }

    /** Called when a Pattern Bus joins or leaves the grid. */
    public void onPatternBusTopologyChanged(ECOCraftingPatternBusBlockEntity bus) {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        patternInterfaceMappingDirty = true;
    }

    public boolean mayMapPatternBus(ECOCraftingPatternBusBlockEntity bus) {
        if (!formed || !supportsPatternPreview()) return false;
        if (!(cluster instanceof NECraftingCluster)) return true;
        var busCluster = bus.getCraftingCluster();
        return busCluster != null && patternDomain() == busCluster.getPatternDomain();
    }

    private void clearPatternBusSubscriptions() {
        for (var bus : mappedPatternBuses) bus.setPatternPreviewSubscriber(this, false);
        mappedPatternBuses = List.of();
    }

    /** Called by a Pattern Bus after a real slot mutation; this path never scans the inventory. */
    public void onPatternBusInventoryChanged(ECOCraftingPatternBusBlockEntity bus) {
        onPatternBusInventoryChanged(bus, -1);
    }

    public void onPatternBusInventoryChanged(ECOCraftingPatternBusBlockEntity bus, int changedSlot) {
        if (!(level instanceof ServerLevel) || !patternInterfaceMappingInitialized) {
            return;
        }
        int busIndex = Arrays.binarySearch(patternBusPositions, bus.getBlockPos().asLong());
        int slotCount = PatternCatalog.sourceSlots(bus).size();
        boolean mappingInvalid = busIndex < 0 || busIndex >= patternBusSlotCounts.length
                || patternBusSlotCounts[busIndex] != slotCount
                || !isMappedBus(busIndex, bus);
        if (mappingInvalid) {
            patternInterfaceMappingInitialized = false;
            ensurePatternInterfaceMapping();
        }
        busIndex = Arrays.binarySearch(patternBusPositions, bus.getBlockPos().asLong());
        if (busIndex < 0) return;
        int offset = patternBusOffsets[busIndex];
        if (changedSlot >= 0 && changedSlot < slotCount) patternPreviewSync.dirty(offset + changedSlot, 1);
        else patternPreviewSync.dirty(offset, slotCount);
        patternContentRevision = nextPatternContentRevision();
    }

    public void onPatternBusInventoryChanged(ECOCraftingPatternBusBlockEntity bus, int[] changedSlots) {
        if (!(level instanceof ServerLevel) || !patternInterfaceMappingInitialized) {
            return;
        }
        int busIndex = Arrays.binarySearch(patternBusPositions, bus.getBlockPos().asLong());
        int slotCount = PatternCatalog.sourceSlots(bus).size();
        if (busIndex < 0 || busIndex >= patternBusSlotCounts.length
                || patternBusSlotCounts[busIndex] != slotCount || !isMappedBus(busIndex, bus)) {
            patternInterfaceMappingInitialized = false;
            ensurePatternInterfaceMapping();
            busIndex = Arrays.binarySearch(patternBusPositions, bus.getBlockPos().asLong());
        }
        if (busIndex < 0) {
            return;
        }
        int offset = patternBusOffsets[busIndex];
        for (int changedSlot : changedSlots) {
            if (changedSlot >= 0 && changedSlot < slotCount) {
                patternPreviewSync.dirty(offset + changedSlot, 1);
            }
        }
        patternContentRevision = nextPatternContentRevision();
    }

    private boolean isMappedBus(int busIndex, ECOCraftingPatternBusBlockEntity bus) {
        return busIndex < mappedPatternBuses.size() && mappedPatternBuses.get(busIndex) == bus;
    }

    private void ensurePatternInterfaceMapping() {
        if (level == null || level.isClientSide) {
            return;
        }
        Object domain = patternDomain();
        long domainGeneration = patternDomainGeneration();
        if (patternInterfaceMappingInitialized && !patternInterfaceMappingDirty && patternInterfaceDomain == domain
                && patternInterfaceDomainGeneration == domainGeneration) {
            return;
        }
        IGrid grid = getMainNode().getGrid();
        List<ECOCraftingPatternBusBlockEntity> buses = new ArrayList<>();
        if (formed && supportsPatternPreview() && grid != null) {
            if (cluster instanceof NECraftingCluster craftingCluster) {
                // AE2 is only the transport. Pattern visibility follows this host's local
                // Network Switch domain, so a standalone host does not borrow another host's
                // slots just because both are attached to the same ME network.
                buses.addAll(craftingCluster.getPatternDomainBuses());
            } else {
                buses.addAll(NEMachineLookup.getActiveMachines(grid, ECOCraftingPatternBusBlockEntity.class));
            }
            buses.removeIf(bus -> {
                var node = bus.getGridNode();
                return node == null
                    || node.getGrid() != grid
                    || bus.isRemoved()
                    || bus.getBlockPos() == null;
            });
            buses.sort(Comparator.comparingLong(bus -> bus.getBlockPos().asLong()));
        }

        long[] positions = new long[buses.size()];
        int[] slotCounts = new int[buses.size()];
        int[] offsets = new int[buses.size()];
        int totalSlots = 0;
        for (int busIndex = 0; busIndex < buses.size(); busIndex++) {
            ECOCraftingPatternBusBlockEntity bus = buses.get(busIndex);
            int slotCount = PatternCatalog.sourceSlots(bus).size();
            offsets[busIndex] = totalSlots;
            positions[busIndex] = bus.getBlockPos().asLong();
            slotCounts[busIndex] = slotCount;
            totalSlots += slotCount;
        }
        boolean sameMapping = mappedPatternBuses.equals(buses) && patternInterfaceDomain == domain
                && patternInterfaceDomainGeneration == domainGeneration
                && patternSlotRefs.size() == totalSlots
                && Arrays.equals(patternBusPositions, positions)
                && Arrays.equals(patternBusSlotCounts, slotCounts);
        for (int busIndex = 0; sameMapping && busIndex < buses.size(); busIndex++) {
            // Positions alone cannot distinguish a removed bus from its replacement.
            if (slotCounts[busIndex] > 0 && patternSlotRefs.get(offsets[busIndex]).bus() != buses.get(busIndex)) {
                sameMapping = false;
            }
        }
        if (sameMapping) {
            patternInterfaceMappingInitialized = true;
            patternInterfaceMappingDirty = false;
            return;
        }

        clearPatternBusSubscriptions();
        mappedPatternBuses = List.copyOf(buses);
        for (var bus : mappedPatternBuses) bus.setPatternPreviewSubscriber(this, true);

        List<PatternSlotRef> refs = new ArrayList<>(totalSlots);
        for (int busIndex = 0; busIndex < buses.size(); busIndex++) {
            for (int slot = 0; slot < slotCounts[busIndex]; slot++) {
                refs.add(new PatternSlotRef(buses.get(busIndex), slot));
            }
        }
        synchronized (this) {
            patternBusPositions = positions;
            patternBusSlotCounts = slotCounts;
            patternBusOffsets = offsets;
        }
        patternSlotRefs = refs;
        patternInterfaceDomain = domain;
        patternInterfaceDomainGeneration = domainGeneration;
        auxiliaryPreviewCache.clear();
        patternInterfaceMappingInitialized = true;
        patternInterfaceMappingDirty = false;
        patternPreviewSync.reset();
        // Equal positions can still refer to replacement block entities or inventories.
        patternContentRevision = nextPatternContentRevision();
        markForUpdate();
    }

    private int nextPatternContentRevision() {
        return patternContentRevision == Integer.MAX_VALUE ? 1 : patternContentRevision + 1;
    }

    private void closePatternInterfaceMenus() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        for (ServerPlayer player : serverLevel.players()) {
            if (!(player.containerMenu instanceof ModularUIContainer menu)
                    || !(menu.getModularUI().holder instanceof BlockUIMenuType.BlockUIHolder holder)
                    || holder.patternInterface() != this) {
                continue;
            }
            player.closeContainer();
            patternPreviewSync.resend(player);
        }
    }

    private ItemStack getPatternStack(int slot) {
        if (slot < 0 || slot >= patternSlotRefs.size()) {
            return ItemStack.EMPTY;
        }
        return getPatternStack(patternSlotRefs.get(slot));
    }

    private ItemStack getPatternStack(PatternSlotRef ref) {
        var inventory = PatternCatalog.sourceSlots(ref.bus());
        return ref.slot() < inventory.size() ? inventory.getStackInSlot(ref.slot()) : ItemStack.EMPTY;
    }

    private void setPatternStack(PatternSlotRef ref, ItemStack stack) {
        if (ref.inRange()) {
            ref.bus().setPatternDirect(ref.slot(), stack == null ? ItemStack.EMPTY : stack);
        }
    }

    private boolean hasDuplicatePattern(PatternSlotRef target, ItemStack candidate) {
        AEItemKey candidateKey = ECOKeyFactory.item(candidate);
        if (candidateKey == null) {
            return false;
        }
        IGrid grid = getMainNode().getGrid();
        IECOPatternStorageService service = grid == null
                ? null
                : grid.getService(IECOPatternStorageService.class);
        if (service instanceof PatternCatalog catalog) {
            return catalog.containsPatternOtherThan(target.bus(), target.slot(), candidateKey, patternDomain());
        }
        for (PatternSlotRef ref : patternSlotRefs) {
            if (ref.equals(target)) {
                continue;
            }
            if (candidateKey.equals(ECOKeyFactory.item(getPatternStack(ref)))) {
                return true;
            }
        }
        return false;
    }

    private record PatternSlotRef(ECOCraftingPatternBusBlockEntity bus, int slot) {
        private boolean inRange() {
            return slot < PatternCatalog.sourceSlots(bus).size();
        }

        private boolean isEmpty() {
            var inventory = PatternCatalog.sourceSlots(bus);
            return slot < inventory.size() && inventory.getStackInSlot(slot).isEmpty();
        }

        // A hidden slot may still hold the original. Only read it to verify an in-flight move.
        @Nullable
        private ItemStack readPhysical(@Nullable InternalInventory expectedView) {
            var inventory = bus.getPatternSlotInventory();
            if ((expectedView != null && inventory != expectedView) || slot >= inventory.size()) {
                return null;
            }
            return inventory.getStackInSlot(slot);
        }
    }

    public void organizePatternBuses(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel)
                || !formed
                || !(supportsCraftingInterfaceUi() || supportsIntegratedWorkingStationInterfaceUi())
                || patternTransferTask != null
                || patternOrganizeTask != null
                || !isPatternInterfacePlayer(player, serverLevel)) {
            return;
        }
        ensurePatternInterfaceMapping();
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        PatternMigrationCoordinator coordinator = PatternMigrationCoordinator.forGrid(grid);
        if (!coordinator.tryAcquire(this)) {
            return;
        }
        IECOPatternStorageService service = grid.getService(IECOPatternStorageService.class);
        if (!(service instanceof PatternCatalog catalog)) {
            coordinator.release(this);
            return;
        }
        clearPatternTransferResults();
        clearPatternOrganizeResults();
        patternOrganizeTask = new PatternOrganizeTask(
                patternSlotRefs, catalog.occupiedPatterns(patternDomain()),
                catalog.auxiliaryPatternKeys(patternDomain()), coordinator,
                player.getUUID());
        patternOrganizeInProgress = true;
        patternOrganizeScannedSlots = 0;
        patternOrganizeTotalSlots = patternOrganizeTask.totalSlots();
    }

    /** Validates the player-inventory quick-move fallback for clients without a normal menu click. */
    @RPCMethod
    public void insertPatternFromPlayer(RPCSender sender, int inventorySlot) {
        if (sender.isServer() || !(level instanceof ServerLevel serverLevel)
                || inventorySlot < 0 || inventorySlot >= 36 || !formed || !(supportsCraftingInterfaceUi() || supportsIntegratedWorkingStationInterfaceUi())) {
            return;
        }
        ServerPlayer player = cn.dancingsnow.neoecoae.platform.sync.NERpcSenders.asPlayer(sender);
        if (!isPatternInterfacePlayer(player, serverLevel)) {
            return;
        }
        tryInsertPatternFromPlayer(player, inventorySlot);
    }

    /** Server-authoritative single-slot quick move shared by RPC and menu integrations. */
    public boolean tryInsertPatternFromPlayer(ServerPlayer player, int inventorySlot) {
        if (player == null || inventorySlot < 0 || inventorySlot >= 36 || level == null || level.isClientSide
                || !formed || !(supportsCraftingInterfaceUi() || supportsIntegratedWorkingStationInterfaceUi()) || isPatternMutationLocked()
                || !isPatternInterfacePlayer(player, (ServerLevel) level)) {
            return false;
        }
        ItemStack source = player.getInventory().getItem(inventorySlot);
        if (source.isEmpty()) {
            return false;
        }
        // A pattern disk is not an encoded pattern, which is why the pattern test cannot be a precondition
        // here: a bus holds one in the same slot, and its own screen accepts it. So neither kind gates the
        // search - every slot below asks its own bus whether it takes this stack, and a stack no bus takes
        // finds no slot.
        boolean encodedPattern = PatternDetailsHelper.isEncodedPattern(source)
                && PatternDetailsHelper.decodePattern(source, level) instanceof IMolecularAssemblerSupportedPattern;
        ensurePatternInterfaceMapping();
        for (int slot = 0; slot < patternSlotRefs.size(); slot++) {
            PatternSlotRef ref = patternSlotRefs.get(slot);
            if (!encodedPattern && !ref.bus().ownsAuxiliary(source)) {
                continue;
            }
            if (!ref.isEmpty() || hasDuplicatePattern(ref, source)) {
                continue;
            }
            InternalInventory target = ref.bus().getPatternSlotInventory();
            if (!target.isItemValid(ref.slot(), source)) {
                continue;
            }
            ItemStack remainder = target.insertItem(ref.slot(), source.copy(), false);
            if (remainder.getCount() < source.getCount()) {
                player.getInventory().setItem(inventorySlot, remainder);
                return true;
            }
        }
        return false;
    }

    /**
     * @return whether this interface maintains the pattern preview rows
     *
     * <p>Gated on the interface rather than on the cluster type so a variant can opt in by overriding this one
     * method: the rows, the dirty tracking driven by a container's contents moving, and the session-scoped view
     * the rows describe are all maintained here, and an interface that shows patterns needs all three running.
     * The crafting interface is the one that does, so it is the default.</p>
     *
     * <p>The same judgement also decides whether the bus-to-slot mapping is built at all, so overriding this one
     * method is also what gives the interface something to show; an interface that is not mapped has no rows to
     * report however the rest of the preview code behaves.</p>
     */
    protected boolean supportsPatternPreview() {
        return supportsCraftingInterfaceUi();
    }

    /** Pattern visibility scope for this interface. */
    private Object patternDomain() {
        return cluster instanceof NECraftingCluster craftingCluster
                ? craftingCluster.getPatternDomain()
                : cluster == null ? this : cluster;
    }

    private long patternDomainGeneration() {
        return cluster instanceof NECraftingCluster craftingCluster
                ? craftingCluster.getPatternDomainGeneration()
                : 0L;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (supportsPatternPreview()) {
            // Network Switch regrouping is asynchronous to this block entity tick. Rebuild the
            // mapping when the domain identity changes so an open menu cannot retain stale rows.
            ensurePatternInterfaceMapping();
            patternPreviewSync.tick(serverLevel);
        }
        long startedNanos = System.nanoTime();
        migrationScannedThisTick = 0;
        migrationInsertedThisTick = 0;
        PatternMigrationCoordinator coordinator = patternTransferTask != null
                ? patternTransferTask.coordinator()
                : patternOrganizeTask != null ? patternOrganizeTask.coordinator() : null;
        long deadline = coordinator == null
                ? 0L
                : coordinator.beginSlice(this, serverLevel.getGameTime());
        if (deadline == 0L) {
            if (patternTransferTask != null) {
                finishPatternTransfer(serverLevel, true);
            } else if (patternOrganizeTask != null) {
                finishPatternOrganize(serverLevel);
            }
            return;
        }
        if (patternTransferTask != null) {
            tickPatternTransfer(serverLevel, deadline);
        } else if (patternOrganizeTask != null) {
            tickPatternOrganize(serverLevel, deadline);
        }
        coordinator.recordSlice(System.nanoTime() - startedNanos,
                migrationScannedThisTick, migrationInsertedThisTick);
    }

    private void tickPatternOrganize(ServerLevel serverLevel, long deadline) {
        PatternOrganizeTask task = patternOrganizeTask;
        if (task == null) {
            return;
        }
        if (!formed || !(supportsCraftingInterfaceUi() || supportsIntegratedWorkingStationInterfaceUi()) || !task.matches(patternSlotRefs)) {
            finishPatternOrganize(serverLevel);
            return;
        }

        if (task.nextReadSlot == 0 && hasUnsettledMove()) {
            patternOrganizeRecoveryBlocked++;
            finishPatternOrganize(serverLevel);
            return;
        }

        PatternMove pending = null;
        int operationsThisTick = 0;
        task.beginBatch();
        try {
        while (operationsThisTick < PATTERN_ORGANIZE_SAFETY_LIMIT_PER_TICK
                && System.nanoTime() < deadline && !task.isFinished()) {
            int readSlot = task.nextReadSlot();
            patternOrganizeScannedSlots = readSlot + 1;
            operationsThisTick++;
            migrationScannedThisTick++;

            PatternCatalog.PatternRecord record = task.record(readSlot);
            PatternSlotRef sourceRef = task.sourceRef(readSlot);
            ItemStack stack = getPatternStack(sourceRef);
            if (stack.isEmpty()) {
                continue;
            }

            if (!task.isSourceUnchanged(record, stack)) {
                task.blockRecovery();
                patternOrganizeRecoveryBlocked++;
                continue;
            }

            // A disk may already advertise this recipe while its source still awaits a network refund.
            var refund = pendingAuxiliaryRefund(sourceRef, record.stack());
            var disposition = refund == null ? task.classify(record) : PatternOrganizeDisposition.VALID;
            if (disposition != PatternOrganizeDisposition.VALID) {
                if (task.recoveryBlocked() || !returnBlankPattern(serverLevel, task.playerId(), stack)) {
                    task.blockRecovery();
                    patternOrganizeRecoveryBlocked++;
                    continue;
                }
                task.ensureBatch(sourceRef.bus());
                setPatternStack(sourceRef, ItemStack.EMPTY);
                if (disposition == PatternOrganizeDisposition.INVALID) {
                    patternOrganizeInvalidRecovered++;
                } else {
                    patternOrganizeDuplicatesRecovered++;
                }
                continue;
            }

            if (task.recoveryBlocked()) {
                continue;
            }

            if (refund == null) {
                refund = offerToAuxiliary(sourceRef, stack, record.stack());
            }
            if (refund != null) {
                if (!settleAuxiliaryRefund(sourceRef, stack, refund)) {
                    task.blockRecovery();
                    patternOrganizeRecoveryBlocked++;
                }
                continue;
            }

            int writeSlot = task.nextWriteSlot();
            while (writeSlot < task.slotCount()) {
                PatternSlotRef candidate = task.targetRef(writeSlot);
                if (candidate.equals(sourceRef) || candidate.isEmpty()) {
                    break;
                }
                // Occupied by something the compaction does not own - a pattern disk parked in the bus, most
                // of the time. A disk cannot be moved into, and abandoning the pass on the first one is what
                // made this button look unresponsive: the layout never changes, so every retry aborted at
                // the same slot. Step over it instead and keep the remaining records compacting.
                writeSlot++;
                task.advanceWriteSlot();
            }
            if (writeSlot >= task.slotCount()) {
                break;
            }
            PatternSlotRef targetRef = task.targetRef(writeSlot);
            if (!sourceRef.equals(targetRef)) {
                var move = new PatternMove(sourceRef, targetRef, record.stack(), stack);
                task.ensureBatch(targetRef.bus());
                task.ensureBatch(sourceRef.bus());
                if (!move.writeTarget(task)) {
                    task.advanceWriteSlot();
                    continue;
                }
                if (!move.clearSource(task)) {
                    // A batch may publish the clear only when endPatternBatch returns.
                    pending = move;
                    break;
                }
            }
            task.advanceWriteSlot();
        }
        } finally {
            task.endBatch();
        }
        if (pending != null) {
            if (!pending.sourceCleared()) {
                pending.withdrawIfOwned();
                patternOrganizeRecoveryBlocked++;
                finishPatternOrganize(serverLevel);
                return;
            }
            task.advanceWriteSlot();
        }
        if (task.isFinished()) {
            finishPatternOrganize(serverLevel);
        }
    }

    private final class PatternMove {
        private final PatternSlotRef source;
        private final PatternSlotRef target;
        @Nullable
        private final InternalInventory sourceInventory;
        private final InternalInventory targetInventory;
        private final ItemStack expected;
        private final ItemStack original;
        private final ItemStack placed;
        private final Object domain = patternDomain();
        @Nullable
        private final IGrid grid = getMainNode().getGrid();
        private final boolean liveSource;

        private PatternMove(PatternSlotRef source, PatternSlotRef target, ItemStack expected, ItemStack original) {
            this.source = source;
            this.target = target;
            // Inventory views and their stacks can each be live objects or fresh copies.
            var inventory = source.bus().getPatternSlotInventory();
            this.liveSource = source.slot() < inventory.size() && inventory.getStackInSlot(source.slot()) == original;
            this.sourceInventory = inventory == source.bus().getPatternSlotInventory() ? inventory : null;
            this.targetInventory = target.bus().getPatternSlotInventory();
            this.expected = expected;
            this.original = original;
            this.placed = expected.copy();
        }

        private boolean writeTarget(PatternOrganizeTask task) {
            if (!canMoveSource(task) || !target.isEmpty()) {
                return false;
            }
            setPatternStack(target, placed);
            return ItemStack.matches(getPatternStack(target), expected);
        }

        private boolean currentHosts() {
            return grid != null && getMainNode().getGrid() == grid && domain == patternDomain()
                    && !source.bus().isRemoved() && source.bus().getGrid() == grid
                    && !target.bus().isRemoved() && target.bus().getGrid() == grid;
        }

        private boolean canMoveSource(PatternOrganizeTask task) {
            if (!currentHosts() || task.refs != patternSlotRefs || !source.inRange()) {
                return false;
            }
            var current = source.readPhysical(sourceInventory);
            return current != null && (!liveSource || current == original) && ItemStack.matches(current, expected);
        }

        private boolean clearSource(PatternOrganizeTask task) {
            ensurePatternInterfaceMapping();
            if (!canMoveSource(task)) {
                return false;
            }
            setPatternStack(source, ItemStack.EMPTY);
            return sourceCleared();
        }

        private boolean sourceCleared() {
            var current = source.readPhysical(sourceInventory);
            return current != null && current.isEmpty();
        }

        private boolean ownsBothStacks() {
            return currentHosts() && isMapped(source) && isMapped(target) && target.inRange()
                    && source.readPhysical(sourceInventory) == original && ItemStack.matches(original, expected)
                    && target.readPhysical(targetInventory) == placed && ItemStack.matches(placed, expected);
        }

        private boolean isMapped(PatternSlotRef ref) {
            int index = Arrays.binarySearch(patternBusPositions, ref.bus().getBlockPos().asLong());
            return index >= 0 && isMappedBus(index, ref.bus());
        }

        private void withdrawIfOwned() {
            ensurePatternInterfaceMapping();
            if (ownsBothStacks()) {
                target.bus().beginPatternBatch();
                try {
                    // A callback can replace a stack with an equal one. Equality alone cannot authorize removal.
                    if (ownsBothStacks()) {
                        setPatternStack(target, ItemStack.EMPTY);
                    }
                } finally {
                    target.bus().endPatternBatch();
                }
                var current = target.readPhysical(targetInventory);
                if (current != null && current.isEmpty()) {
                    return;
                }
            }
            UNSETTLED_MOVES.put(domain, new UnsettledMove(
                    source.bus().getBlockPos().asLong(), source.slot(),
                    target.bus().getBlockPos().asLong(), target.slot(), expected
            ));
        }
    }

    private record UnsettledMove(long sourceBus, int sourceSlot, long targetBus, int targetSlot, ItemStack expected) {}

    private boolean hasUnsettledMove() {
        var domain = patternDomain();
        var move = UNSETTLED_MOVES.get(domain);
        if (move == null) {
            return false;
        }
        var source = readMappedSlot(move.sourceBus(), move.sourceSlot());
        var target = readMappedSlot(move.targetBus(), move.targetSlot());
        if (source == null || target == null) {
            // A page can disappear after a successful clear. Keep the evidence if it reopens.
            return false;
        }
        if (!ItemStack.matches(source, move.expected()) || !ItemStack.matches(target, move.expected())) {
            UNSETTLED_MOVES.remove(domain);
            return false;
        }
        return true;
    }

    @Nullable
    private ItemStack readMappedSlot(long position, int slot) {
        int index = Arrays.binarySearch(patternBusPositions, position);
        if (index < 0) {
            return null;
        }
        var inventory = mappedPatternBuses.get(index).getPatternSlotInventory();
        return slot < inventory.size() ? inventory.getStackInSlot(slot) : null;
    }

    @Nullable
    private PatternTransferTask createPatternTransferTask() {
        if (!formed || !(supportsCraftingInterfaceUi() || supportsIntegratedWorkingStationInterfaceUi())) {
            return null;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return null;
        }
        IECOPatternStorageService storageService = grid.getService(IECOPatternStorageService.class);
        if (storageService == null) {
            return null;
        }
        if (!(storageService instanceof PatternCatalog catalog)) {
            return null;
        }
        return new PatternTransferTask(grid, storageService, catalog, patternDomain());
    }

    // Keep receipts on the physical source while it is loaded, including across interface changes.
    private static final class AuxiliaryRefund {
        private final WeakReference<IGrid> grid;
        private final WeakReference<ItemStack> original;
        private final ItemStack expected;
        private final AEItemKey blank;
        private final int amount;
        private final boolean liveSource;
        private long paid;
        private boolean uncertain;

        private AuxiliaryRefund(
                IGrid grid, ItemStack original, ItemStack expected, boolean liveSource,
                AEItemKey blank, int amount
        ) {
            this.grid = new WeakReference<>(grid);
            this.original = new WeakReference<>(original);
            this.expected = expected;
            this.liveSource = liveSource;
            this.blank = blank;
            this.amount = amount;
        }
    }

    private static Object refundOwner(PatternSlotRef source) {
        var inventory = source.bus().getPatternSlotInventory();
        // Some add-ons construct a fresh slice on every access.
        return inventory == source.bus().getPatternSlotInventory() ? inventory : source.bus();
    }

    @Nullable
    private static AuxiliaryRefund pendingAuxiliaryRefund(PatternSlotRef source, ItemStack expected) {
        if (AUXILIARY_REFUNDS.isEmpty()) {
            return null;
        }
        var refunds = AUXILIARY_REFUNDS.get(refundOwner(source));
        if (refunds == null) {
            return null;
        }
        var refund = refunds.get(source.slot());
        if (refund != null && !ItemStack.matches(refund.expected, expected)) {
            refunds.remove(source.slot());
            return null;
        }
        return refund;
    }

    /** Only a declined offer may fall through to physical compaction. */
    @Nullable
    private AuxiliaryRefund offerToAuxiliary(PatternSlotRef source, ItemStack stack, ItemStack expected) {
        var grid = getMainNode().getGrid();
        if (grid == null || !(grid.getService(IECOPatternStorageService.class) instanceof PatternCatalog catalog)) {
            return null;
        }
        var replacement = catalog.blankPatternReplacementFor(stack);
        var blank = ECOKeyFactory.item(replacement);
        int amount = replacement.getCount();
        if (blank == null || amount <= 0 || !canRefundAuxiliary(grid, blank, amount)) {
            return null;
        }

        var owner = refundOwner(source);
        var refund = new AuxiliaryRefund(grid, stack, expected, getPatternStack(source) == stack, blank, amount);
        try {
            if (catalog.insertPatternIntoAuxiliaryOnly(patternDomain(), stack, null) == null) {
                return null;
            }
        } catch (RuntimeException failure) {
            refund.uncertain = true;
            LOGGER.warn(
                    "Unconfirmed auxiliary insertion at {} slot {}",
                    source.bus().getBlockPos(), source.slot(), failure
            );
        }
        AUXILIARY_REFUNDS.computeIfAbsent(owner, ignored -> new HashMap<>()).put(source.slot(), refund);
        return refund;
    }

    private boolean canRefundAuxiliary(IGrid grid, AEItemKey blank, long amount) {
        var storage = grid.getStorageService();
        return storage != null && storage.getInventory().insert(
                blank, amount, Actionable.SIMULATE, IActionSource.ofMachine(this)
        ) == amount;
    }

    private boolean settleAuxiliaryRefund(PatternSlotRef source, ItemStack stack, AuxiliaryRefund refund) {
        var grid = refund.grid.get();
        var owner = refundOwner(source);
        var refunds = AUXILIARY_REFUNDS.get(owner);
        if (refund.uncertain || grid == null || refunds == null || refunds.get(source.slot()) != refund
                || refund.original.get() != stack || !canSettleAuxiliary(source, refund, owner, grid)) {
            return false;
        }
        long remaining = refund.amount - refund.paid;
        if (remaining > 0) {
            long accepted;
            try {
                if (!canRefundAuxiliary(grid, refund.blank, remaining)
                        || !canSettleAuxiliary(source, refund, owner, grid)) {
                    return false;
                }
                accepted = grid.getStorageService().getInventory().insert(
                        refund.blank, remaining, Actionable.MODULATE, IActionSource.ofMachine(this)
                );
            } catch (RuntimeException failure) {
                refund.uncertain = true;
                LOGGER.warn(
                        "Unconfirmed blank pattern refund at {} slot {}",
                        source.bus().getBlockPos(), source.slot(), failure
                );
                return false;
            }
            if (accepted < 0 || accepted > remaining) {
                refund.uncertain = true;
                return false;
            }
            refund.paid += accepted;
            if (refund.paid != refund.amount) {
                return false;
            }
        }

        if (!canSettleAuxiliary(source, refund, owner, grid)) {
            return false;
        }
        setPatternStack(source, ItemStack.EMPTY);
        var current = source.readPhysical(null);
        if (refundOwner(source) != owner || current == null || !current.isEmpty()) {
            return false;
        }
        refunds.remove(source.slot());
        if (refunds.isEmpty()) {
            AUXILIARY_REFUNDS.remove(owner);
        }
        patternOrganizeAuxiliaryMoved++;
        return true;
    }

    private boolean canSettleAuxiliary(PatternSlotRef source, AuxiliaryRefund refund, Object owner, IGrid grid) {
        if (getMainNode().getGrid() != grid || source.bus().getGrid() != grid || refundOwner(source) != owner) {
            return false;
        }
        var current = getPatternStack(source);
        return (!refund.liveSource || refund.original.get() == current) && ItemStack.matches(current, refund.expected);
    }

    private boolean refundConsumedPattern(ItemStack replacement) {
        ItemStack blank = replacement;
        if (blank.isEmpty()) {
            return false;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return false;
        }
        var storage = grid.getStorageService();
        if (storage == null) {
            return false;
        }
        AEItemKey key = ECOKeyFactory.item(blank);
        if (key == null) {
            return false;
        }
        long accepted = storage.getInventory().insert(key, blank.getCount(),
                appeng.api.config.Actionable.SIMULATE, appeng.api.networking.security.IActionSource.ofMachine(this));
        if (!cn.dancingsnow.neoecoae.grid.pattern.PatternRefund.covers(blank, accepted)) {
            return false;
        }
        // Only commit once the whole amount fits: a committed insert cannot be rolled back, and a retry after
        // a partial one would hand out the accepted part a second time.
        storage.getInventory().insert(key, blank.getCount(),
                appeng.api.config.Actionable.MODULATE, appeng.api.networking.security.IActionSource.ofMachine(this));
        return true;
    }

    private void tickPatternTransfer(ServerLevel serverLevel, long deadline) {
        PatternTransferTask task = patternTransferTask;
        if (task == null) {
            return;
        }
        if (!formed || getMainNode().getGrid() != task.grid() || patternDomain() != task.domain()) {
            finishPatternTransfer(serverLevel, true);
            return;
        }

        if (!task.prepare()) {
            patternTransferIndexing = true;
            patternTransferScannedSlots = task.indexScannedSlots();
            patternTransferTotalSlots = task.indexTotalSlots();
            return;
        }
        if (task.justPrepared()) {
            patternTransferIndexing = !task.indexReady();
            patternTransferScannedSlots = 0;
            patternTransferTotalSlots = task.totalSlots();
        }

        int operationsThisTick = 0;
        while (operationsThisTick < PATTERN_TRANSFER_SAFETY_LIMIT_PER_TICK
                && System.nanoTime() < deadline && !task.isFinished()) {
            PatternTransferStep step = task.nextStep();
            patternTransferIndexing = !task.indexReady();
            patternTransferTotalSlots = Math.max(patternTransferTotalSlots, task.indexTotalSlots());
            if (step == null) {
                break;
            }
            operationsThisTick++;
            migrationScannedThisTick++;
            patternTransferScannedSlots++;
            if (task.catalog().isPatternInDomain(step.candidate().source(), task.domain())) {
                task.skipCandidate(step.candidate());
                continue;
            }
            ItemStack stack = step.inventory().getStackInSlot(step.slot());
            if (stack.isEmpty() || !PatternDetailsHelper.isEncodedPattern(stack)) {
                task.removeCandidate(step.candidate());
                continue;
            }
            var details = PatternDetailsHelper.decodePattern(stack, level);
            if (!(details instanceof IMolecularAssemblerSupportedPattern)) {
                task.removeCandidate(step.candidate());
                patternTransferIncompatible++;
                continue;
            }

            ECOPreparedPattern prepared = new ECOPreparedPattern(stack, details, ECOKeyFactory.item(stack));
            cn.dancingsnow.neoecoae.api.ECOPatternInsertion insertion =
                    task.catalog().insertPreparedPatternReporting(task.domain(), prepared);
            switch (insertion.result()) {
                case INSERTED -> {
                    if (!task.isSourceUnchanged(step)) {
                        // Somebody else touched the source between the snapshot and now. Leave it to a later
                        // pass rather than refunding for a pattern this pass did not take.
                        break;
                    }
                    // Only a container consumes the pattern's item. A slot stores it as a stack, so the network
                    // already holds that exact item and the source is cleared without a refund - refunding
                    // there would mint a blank for a pattern that was merely moved.
                    boolean consumed = insertion.consumedSource();
                    boolean covered = !consumed || refundConsumedPattern(insertion.blankReplacement());
                    if (!cn.dancingsnow.neoecoae.grid.pattern.PatternRefund.mayClearSource(consumed, covered)) {
                        patternTransferNoSpace++;
                        continue;
                    }
                    step.inventory().setItemDirect(step.slot(), ItemStack.EMPTY);
                    task.removeCandidate(step.candidate());
                    patternTransferInserted++;
                    migrationInsertedThisTick++;
                }
                case ALREADY_PRESENT -> {
                    if (!task.isSourceUnchanged(step)) {
                        break;
                    }
                    // The network already reaches this recipe, so the source item would be destroyed without
                    // ever being stored. The player still owns that pattern, so the blank is owed here too - a
                    // recipe the storage counts must not make the caller's copy disappear.
                    if (!cn.dancingsnow.neoecoae.grid.pattern.PatternRefund.mayClearSource(true,
                            refundConsumedPattern(task.storageService().blankPatternReplacementFor(stack)))) {
                        patternTransferNoSpace++;
                        continue;
                    }
                    step.inventory().setItemDirect(step.slot(), ItemStack.EMPTY);
                    task.removeCandidate(step.candidate());
                    patternTransferAlreadyPresent++;
                    migrationInsertedThisTick++;
                }
                case NO_SPACE -> {
                    task.skipCandidate(step.candidate());
                    patternTransferNoSpace++;
                }
                case NO_TARGET -> {
                    patternTransferNoTarget++;
                    finishPatternTransfer(serverLevel, false);
                    return;
                }
                case INCOMPATIBLE -> patternTransferIncompatible++;
            }
        }
        if (task.isFinished()) {
            finishPatternTransfer(serverLevel, false);
        }
    }

    private boolean isPatternInterfacePlayer(@Nullable ServerPlayer player, ServerLevel serverLevel) {
        return player != null && player.level() == serverLevel
                && player.blockPosition().distSqr(worldPosition) <= 64.0D;
    }

    private void clearPatternTransferResults() {
        patternTransferInserted = 0;
        patternTransferAlreadyPresent = 0;
        patternTransferNoSpace = 0;
        patternTransferNoTarget = 0;
        patternTransferIncompatible = 0;
        patternTransferUnavailable = false;
        patternTransferScannedSlots = 0;
        patternTransferTotalSlots = 0;
        patternTransferInProgress = false;
        patternTransferIndexing = false;
    }

    private void clearPatternOrganizeResults() {
        patternOrganizePerformed = false;
        patternOrganizeInvalidRecovered = 0;
        patternOrganizeDuplicatesRecovered = 0;
        patternOrganizeRecoveryBlocked = 0;
        patternOrganizeAuxiliaryMoved = 0;
    }

    private void finishPatternTransfer(ServerLevel level, boolean unavailable) {
        PatternTransferTask task = patternTransferTask;
        if (task != null) {
            task.releaseClaims();
            task.coordinator().release(this);
        }
        patternTransferTask = null;
        patternTransferInProgress = false;
        patternTransferIndexing = false;
        patternTransferUnavailable |= unavailable;
    }

    private void finishPatternOrganize(ServerLevel level) {
        PatternOrganizeTask task = patternOrganizeTask;
        if (task != null) {
            task.coordinator().release(this);
        }
        patternOrganizeTask = null;
        patternOrganizeInProgress = false;
        patternOrganizeScannedSlots = patternOrganizeTotalSlots;
        patternOrganizePerformed = true;
    }

    private boolean returnBlankPattern(ServerLevel serverLevel, UUID playerId, ItemStack encodedPattern) {
        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(playerId);
        if (player == null || encodedPattern.isEmpty()) {
            return false;
        }
        ItemStack blankPattern = AEItems.BLANK_PATTERN.stack(encodedPattern.getCount());
        if (!canStoreInPlayerInventory(player, blankPattern)) {
            return false;
        }
        player.getInventory().add(blankPattern);
        return blankPattern.isEmpty();
    }

    private static boolean canStoreInPlayerInventory(ServerPlayer player, ItemStack stack) {
        int remaining = stack.getCount();
        int stackLimit = Math.min(player.getInventory().getMaxStackSize(), stack.getMaxStackSize());
        for (int slot = 0; slot < player.getInventory().getContainerSize() && remaining > 0; slot++) {
            ItemStack existing = player.getInventory().getItem(slot);
            if (existing.isEmpty()) {
                remaining -= stackLimit;
            } else if (ItemStack.isSameItemSameTags(existing, stack)) {
                remaining -= Math.max(0, Math.min(stackLimit, existing.getMaxStackSize()) - existing.getCount());
            }
        }
        return remaining <= 0;
    }

    private void releasePatternMigrationLease() {
        if (patternTransferTask != null) {
            patternTransferTask.releaseClaims();
            patternTransferTask.coordinator().release(this);
        }
        if (patternOrganizeTask != null) {
            patternOrganizeTask.coordinator().release(this);
        }
    }

    private final class PatternOrganizeTask {
        private final List<PatternSlotRef> refs;
        private final List<PatternCatalog.PatternRecord> records;
        private final Set<AEItemKey> auxiliaryPatternKeys;
        private final PatternMigrationCoordinator coordinator;
        private final UUID playerId;
        private final Set<AEItemKey> retainedPatternKeys = new HashSet<>();
        private int nextReadSlot;
        private int nextWriteSlot;
        private boolean recoveryBlocked;
        private final Set<ECOCraftingPatternBusBlockEntity> batchBuses = new LinkedHashSet<>();

        private PatternOrganizeTask(List<PatternSlotRef> refs,
                                    List<PatternCatalog.PatternRecord> records,
                                    Set<AEItemKey> auxiliaryPatternKeys,
                                    PatternMigrationCoordinator coordinator,
                                    UUID playerId) {
            this.refs = refs;
            this.records = records;
            this.auxiliaryPatternKeys = auxiliaryPatternKeys;
            this.coordinator = coordinator;
            this.playerId = playerId;
        }

        private PatternMigrationCoordinator coordinator() {
            return coordinator;
        }

        private int totalSlots() {
            return records.size();
        }

        private int slotCount() {
            return refs.size();
        }

        private boolean isFinished() {
            return nextReadSlot >= records.size();
        }

        private int nextReadSlot() {
            return nextReadSlot++;
        }

        private int nextWriteSlot() {
            return nextWriteSlot;
        }

        private PatternSlotRef targetRef(int slot) {
            return refs.get(slot);
        }

        private PatternCatalog.PatternRecord record(int index) {
            return records.get(index);
        }

        private PatternSlotRef sourceRef(int index) {
            PatternCatalog.PatternLocation location = records.get(index).location();
            // The preview mapping only ever collects buses, so a record here always came from one.
            return new PatternSlotRef(
                    (ECOCraftingPatternBusBlockEntity) java.util.Objects.requireNonNull(location.bus()),
                    location.physicalSlot());
        }

        private boolean matches(List<PatternSlotRef> currentRefs) {
            return refs.equals(currentRefs);
        }

        private void advanceWriteSlot() {
            nextWriteSlot++;
        }

        private UUID playerId() {
            return playerId;
        }

        private boolean recoveryBlocked() {
            return recoveryBlocked;
        }

        private void blockRecovery() {
            recoveryBlocked = true;
        }

        private void beginBatch() {
            batchBuses.clear();
        }

        private void ensureBatch(ECOCraftingPatternBusBlockEntity bus) {
            if (batchBuses.add(bus)) {
                bus.beginPatternBatch();
            }
        }

        private void endBatch() {
            // Destinations are at or before their sources. Publishing in physical order makes a
            // cross-bus move briefly duplicated rather than briefly unavailable to providers.
            List<ECOCraftingPatternBusBlockEntity> ordered = new ArrayList<>(batchBuses);
            ordered.sort(Comparator.comparingLong(bus -> bus.getBlockPos().asLong()));
            for (ECOCraftingPatternBusBlockEntity bus : ordered) {
                bus.endPatternBatch();
            }
        }

        private boolean isSourceUnchanged(PatternCatalog.PatternRecord record, ItemStack stack) {
            return ItemStack.matches(record.stack(), stack);
        }

        private PatternOrganizeDisposition classify(PatternCatalog.PatternRecord record) {
            if (!record.supported()) {
                return PatternOrganizeDisposition.INVALID;
            }
            AEItemKey key = record.key();
            if (key == null) {
                return PatternOrganizeDisposition.INVALID;
            }
            if (auxiliaryPatternKeys.contains(key)) {
                return PatternOrganizeDisposition.DUPLICATE;
            }
            return retainedPatternKeys.add(key)
                    ? PatternOrganizeDisposition.VALID
                    : PatternOrganizeDisposition.DUPLICATE;
        }
    }

    private enum PatternOrganizeDisposition {
        VALID,
        INVALID,
        DUPLICATE
    }

    private final class PatternTransferTask {
        private static final int CANDIDATE_BATCH_SIZE = 64;
        private final IGrid grid;
        private final IECOPatternStorageService storageService;
        private final PatternCatalog catalog;
        private final Object domain;
        private final PatternMigrationCoordinator coordinator;
        private final UUID owner = UUID.randomUUID();
        private final Set<ECOPatternSourceSlot> skippedCandidates = new HashSet<>();
        private List<ECOPatternSourceSlot> candidates = List.of();
        private int candidateIndex;
        private boolean prepared;
        private boolean justPrepared;
        private boolean noMoreCandidates;
        private int indexScannedSlots;
        private int indexTotalSlots;
        private boolean indexReady;

        private PatternTransferTask(
                IGrid grid,
                IECOPatternStorageService storageService,
                PatternCatalog catalog,
                Object domain) {
            this.grid = grid;
            this.storageService = storageService;
            this.catalog = catalog;
            this.domain = domain;
            this.coordinator = PatternMigrationCoordinator.forGrid(grid);
        }

        private IGrid grid() {
            return grid;
        }

        private IECOPatternStorageService storageService() {
            return storageService;
        }

        private PatternCatalog catalog() {
            return catalog;
        }

        private Object domain() {
            return domain;
        }

        private PatternMigrationCoordinator coordinator() {
            return coordinator;
        }

        private int totalSlots() {
            return prepared && indexTotalSlots <= 0 ? candidates.size() : indexTotalSlots;
        }

        private boolean isFinished() {
            return prepared && noMoreCandidates && candidateIndex >= candidates.size();
        }

        private boolean prepare() {
            justPrepared = false;
            if (prepared) {
                return true;
            }
            IECOPatternStorageService.ExternalPatternIndexState index = catalog.refreshExternalPatternIndexForMigration(grid);
            indexScannedSlots = index.scannedSlots();
            indexTotalSlots = index.totalSlots();
            indexReady = index.ready();
            candidates = List.of();
            candidateIndex = 0;
            noMoreCandidates = false;
            prepared = true;
            justPrepared = true;
            return true;
        }

        private boolean justPrepared() {
            return justPrepared;
        }

        private boolean indexReady() {
            return indexReady;
        }

        private int indexScannedSlots() {
            return indexScannedSlots;
        }

        private int indexTotalSlots() {
            return indexTotalSlots;
        }

        private void removeCandidate(ECOPatternSourceSlot candidate) {
            storageService.removeExternalPatternCandidate(candidate);
            skippedCandidates.add(candidate);
        }

        private void skipCandidate(ECOPatternSourceSlot candidate) {
            skippedCandidates.add(candidate);
        }

        private void releaseClaims() {
            storageService.releaseExternalPatternCandidates(owner);
        }

        private boolean isSourceUnchanged(PatternTransferStep step) {
            ItemStack current = step.inventory().getStackInSlot(step.slot());
            return current.getCount() == step.snapshot().getCount()
                    && ItemStack.isSameItemSameTags(current, step.snapshot());
        }

        @Nullable
        private PatternTransferStep nextStep() {
            while (true) {
                while (candidateIndex < candidates.size()) {
                    ECOPatternSourceSlot candidate = candidates.get(candidateIndex++);
                    if (skippedCandidates.contains(candidate)) {
                        continue;
                    }
                    PatternContainer source = candidate.source();
                    if (source.getGrid() != grid) {
                        removeCandidate(candidate);
                        continue;
                    }
                    InternalInventory inventory = PatternCatalog.sourceSlots(source);
                    if (candidate.slot() < inventory.size()) {
                        ItemStack snapshot = inventory.getStackInSlot(candidate.slot()).copy();
                        return new PatternTransferStep(candidate, inventory, candidate.slot(), snapshot);
                    }
                    removeCandidate(candidate);
                }

                if (noMoreCandidates) {
                    return null;
                }
                IECOPatternStorageService.ExternalPatternClaim claim =
                        storageService.claimExternalPatternCandidates(grid, owner, CANDIDATE_BATCH_SIZE);
                indexScannedSlots = claim.scannedSlots();
                indexTotalSlots = claim.totalSlots();
                indexReady = claim.ready();
                candidates = claim.candidates();
                candidateIndex = 0;
                if (candidates.isEmpty()) {
                    noMoreCandidates = claim.ready();
                    return null;
                }
            }
        }
    }

    private record PatternTransferStep(ECOPatternSourceSlot candidate,
                                       InternalInventory inventory,
                                       int slot,
                                       ItemStack snapshot) {
    }

    @SuppressWarnings("unchecked")
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (supportsStorageInterfaceUi()) {
            return StorageInterfaceUI.create((ECOMachineInterfaceBlockEntity<NEStorageCluster>) this, holder.player);
        }
        if (supportsIntegratedWorkingStationInterfaceUi()) {
            // The large workstation interface uses the copied AE2/ExtendedAE menu opened
            // from useWithoutItem. It must never fall back to the old LDLib2 panel.
            return null;
        }
        if (supportsCraftingInterfaceUi()) {
            return CraftingInterfaceUI.create(this, holder);
        }
        if (supportsComputationInterfaceUi()) {
            return ComputationInterfaceUI.create((ECOMachineInterfaceBlockEntity<NEComputationCluster>) this, holder.player);
        }
        return null;
    }

    public void saveChangedInventory(appeng.util.inv.AppEngInternalInventory inventory) {
        setChanged();
        if (inventory != fuzzyPlanningInventory) {
            markForUpdate();
        }
    }

    @Override
    public void onChangeInventory(appeng.api.inventories.InternalInventory inventory,int slot){
        setChanged();if(inventory!=fuzzyPlanningInventory)markForUpdate();
    }

    @Override
    public boolean isClientSide() {
        return level != null && level.isClientSide;
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        if (!formed) {
            return EnumSet.noneOf(Direction.class);
        }
        return EnumSet.allOf(Direction.class);
    }
}
