package cn.dancingsnow.neoecoae.blocks.entity.storage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

import org.jetbrains.annotations.Nullable;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageCell;
import cn.dancingsnow.neoecoae.blocks.entity.ECOMachineInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.amount.ExactAmount;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.CombinedExactAmountSource;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.ExactAmountCollector;
import cn.dancingsnow.neoecoae.grid.storage.listing.SaturatingStackAccumulator;
import cn.dancingsnow.neoecoae.grid.storage.listing.NetworkInventoryCache;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageEngine;
import cn.dancingsnow.neoecoae.grid.storage.transfer.ECOIOPortTransfer;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;

/** Moves storage contents in full-key batches using AE2 ME IO Port transfer semantics. */
final class ECOStorageInterfaceTransfer {
    private final ECOStorageSystemBlockEntity host;
    private final ECOIOPortTransfer ioPortTransfer = new ECOIOPortTransfer();
    private ECOInfiniteStorageEngine cachedStorageEngine;
    private MEStorage cachedInfiniteStorage;
    private CombinedStorage cachedCombinedStorage;
    private final List<MEStorage> candidateCells = new ArrayList<>();

    ECOStorageInterfaceTransfer(ECOStorageSystemBlockEntity host) {
        this.host = host;
    }

    private long viewGeneration;

    void cellContentsChanged(ECOStorageCell cell) {
        if (cachedCombinedStorage != null) cachedCombinedStorage.contentsChanged(cell);
    }

    void invalidateInfiniteStorageView() {
        viewGeneration++;
        cachedStorageEngine = null;
        cachedInfiniteStorage = null;
        cachedCombinedStorage = null;
        candidateCells.clear();
        ioPortTransfer.reset();
    }

    long transferStorageInterfaceContents(ECOMachineInterfaceBlockEntity<NEStorageCluster> storageInterface) {
        if (!host.isFormed() || !storageInterface.isStorageTransferMode() || !storageInterface.isTargetOnline()) {
            return 0L;
        }
        var grid = storageInterface.getMainNode().getGrid();
        if (grid == null) return 0L;

        long bulkMoved = 0;
        if (storageInterface.isStorageInputMode() && host.isFormedInfiniteMode()
                && host.canUseHostDomainStorage()
                && host.getInfiniteEngine() instanceof cn.dancingsnow.neoecoae.grid.storage.infinite.persist.SavedDataInfiniteStorageEngine saved) {
            bulkMoved = cn.dancingsnow.neoecoae.grid.storage.transfer.GTLFastInfinityTransfer.transfer(
                grid.getStorageService().getInventory(), host.infiniteDomainId(), saved,
                storageInterface.isExcludingStorageBusContainers(), IActionSource.ofMachine(storageInterface),
                storageInterface::acceptsStorageResource);
        }

        MEStorage hostStorage = getStorageInterfaceHostStorage();
        if (hostStorage == null) return bulkMoved;

        long moved = ioPortTransfer.transfer(
            grid,
            hostStorage,
            storageInterface.isStorageInputMode(),
            storageInterface.isIgnoringCreativeStorageInput(),
            storageInterface.isExcludingStorageBusContainers(),
            IActionSource.ofMachine(storageInterface),
            storageInterface.storageResourceFilter(),
            host.getLevel() == null ? 0L : host.getLevel().getGameTime(),
            cn.dancingsnow.neoecoae.config.NEConfig.storageOutputTransferIntervalTicks,
            cn.dancingsnow.neoecoae.config.NEConfig.storageOutputFlushThreshold
        );
        moved = bulkMoved > Long.MAX_VALUE - moved ? Long.MAX_VALUE : moved + bulkMoved;
        if (moved > 0L) {
            host.setChanged();
            host.markForUpdate();
        }
        return moved;
    }

    @Nullable
    MEStorage getStorageInterfaceHostStorage() {
        if (!host.canUseNormalStorage()) return null;
        if (cachedCombinedStorage != null) return cachedCombinedStorage;
        List<MEStorage> cells = candidateCells;
        cells.clear();
        if (host.canUseHostDomainStorage()) {
            ECOInfiniteStorageEngine engine = host.getInfiniteEngine();
            if (engine != cachedStorageEngine) {
                cachedStorageEngine = engine;
                cachedInfiniteStorage = engine == null ? null : host.createInfiniteStorageView(engine);
            }
            if (cachedInfiniteStorage != null) cells.add(cachedInfiniteStorage);
        }
        if (host.getCluster() == null) return null;

        for (ECODriveBlockEntity drive : host.getCluster().getDrives()) {
            if (!drive.isInstalledStorageAvailable() || drive.getStorageController() != host) continue;
            IECOStorageCell cell = drive.getCellInventory();
            if (cell != null
                && host.getTier().compareTo(cell.getTier()) >= 0
                && !drive.isLockedByInfiniteMode()
                && !cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageMember.isSealed(drive.getCellStack())) {
                cells.add(cell);
            }
        }
        if (cells.isEmpty()) {
            cachedCombinedStorage = null;
            return null;
        }
        if (cachedCombinedStorage == null || !cachedCombinedStorage.hasInventories(cells)) {
            long issued = viewGeneration;
            cachedCombinedStorage = new CombinedStorage(cells, host.getBlockState().getBlock().getName(),
                    () -> issued == viewGeneration && host.canUseNormalStorage());
        }
        return cachedCombinedStorage;
    }

    static final class CombinedStorage
        implements MEStorage, CombinedExactAmountSource, cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingDelta,
            NetworkInventoryCache.Mounts {
        private final List<MEStorage> inventories;
        private final List<MEStorage> itemInserts;
        private final List<MEStorage> fluidInserts;
        private final net.minecraft.network.chat.Component description;
        private final BooleanSupplier allowAccess;
        private final java.util.Set<MEStorage> trackedListings = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        private final java.util.Set<MEStorage> changedListings = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        private final List<MEStorage> untrackedListings;

        CombinedStorage(List<MEStorage> inventories, net.minecraft.network.chat.Component description,
                BooleanSupplier allowAccess) {
            this.inventories = List.copyOf(inventories);
            this.description = description;
            this.allowAccess = allowAccess;
            for (MEStorage inventory : inventories) if (inventory.getClass() == ECOStorageCell.class) trackedListings.add(inventory);
            untrackedListings = inventories.stream().filter(inventory -> !trackedListings.contains(inventory)).toList();
            itemInserts = insertCandidates(AEKeyType.items());
            fluidInserts = insertCandidates(AEKeyType.fluids());
        }
        CombinedStorage(List<MEStorage> inventories, net.minecraft.network.chat.Component description) {
            this(inventories, description, () -> true);
        }

        boolean hasInventories(List<MEStorage> current) {
            if (inventories.size() != current.size()) return false;
            for (int i = 0; i < inventories.size(); i++) if (inventories.get(i) != current.get(i)) return false;
            return true;
        }

        private List<MEStorage> insertCandidates(AEKeyType requested) {
            List<MEStorage> result = new ArrayList<>();
            for (MEStorage inventory : inventories) {
                // Only these final native type predicates are known. Subclasses/custom types may accept both.
                if (inventory.getClass() == ECOStorageCell.class) {
                    AEKeyType type = ((ECOStorageCell) inventory).getKeyType();
                    if ((type == AEKeyType.items() || type == AEKeyType.fluids()) && type != requested) continue;
                }
                result.add(inventory);
            }
            return result.size() == inventories.size() ? inventories : List.copyOf(result);
        }

        void contentsChanged(MEStorage inventory) {
            if (trackedListings.contains(inventory)) changedListings.add(inventory);
        }
        @Override public boolean neoecoae$visitChangedMounts(java.util.function.Consumer<MEStorage> action) {
            if (!allowAccess.getAsBoolean()) return true;
            var snapshot = List.copyOf(changedListings);
            changedListings.clear();
            snapshot.forEach(action);
            untrackedListings.forEach(action);
            return true;
        }
        @Override public long neoecoae$mountGeneration() { return allowAccess.getAsBoolean() ? 0 : 1; }

        @Override public boolean neoecoae$withMounts(java.util.function.Consumer<List<MEStorage>> action) {
            action.accept(allowAccess.getAsBoolean() ? inventories : List.of());
            return true;
        }

        @Override public long neoecoae$listingVersion() {
            if (!allowAccess.getAsBoolean()) return -1;
            return inventories.size() == 1 && inventories.get(0) instanceof cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion source
                ? source.neoecoae$listingVersion() : UNKNOWN;
        }

        @Override public Object neoecoae$listingIdentity() {
            return inventories.size() == 1 && inventories.get(0) instanceof cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion source
                ? source.neoecoae$listingIdentity() : this;
        }

        @Override public boolean neoecoae$visitListingChanges(long since, long current, java.util.function.ObjLongConsumer<AEKey> visitor) {
            return allowAccess.getAsBoolean() && since >= 0 && current >= 0 && inventories.size() == 1
                && inventories.get(0) instanceof cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingDelta source
                && source.neoecoae$visitListingChanges(since,current,visitor);
        }

        @Override
        public long insert(AEKey key, long amount, appeng.api.config.Actionable mode, IActionSource source) {
            if (!allowAccess.getAsBoolean()) return 0L;
            List<MEStorage> candidates = key instanceof AEItemKey ? itemInserts
                : key instanceof AEFluidKey ? fluidInserts : inventories;
            long inserted = 0L;
            for (int pass = 0; pass < 2 && inserted < amount; pass++) {
                for (MEStorage inventory : candidates) {
                    if (inserted >= amount) break;
                    if (cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter.excludesInsert(inventory)) continue;
                    boolean bulk = inventory instanceof IECOStorageCell cell && cell.prioritizesMarkedInserts();
                    if (bulk != (pass == 0)) continue;
                    inserted += inventory.insert(key, amount - inserted, mode, source);
                }
            }
            return inserted;
        }

        @Override
        public long extract(AEKey key, long amount, appeng.api.config.Actionable mode, IActionSource source) {
            if (!allowAccess.getAsBoolean()) return 0L;
            long extracted = 0L;
            // Loaded/migrated stock can outlive an insertion rule. Never exclude it from extraction by type.
            for (MEStorage inventory : inventories) {
                if (extracted >= amount) break;
                long requested = amount - extracted;
                extracted += cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter.isActive(mode)
                    ? cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter.extractSource(inventory,
                        key, mode, () -> inventory.extract(key, requested, mode, source))
                    : inventory.extract(key, requested, mode, source);
            }
            return extracted;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            if (!allowAccess.getAsBoolean()) return;
            var accumulator = new cn.dancingsnow.neoecoae.grid.crafting.display.terminal.StorageListingAccumulator();
            for (MEStorage inventory : inventories) {
                accumulator.append(inventory, out, inventory::getAvailableStacks);
            }
        }

        @Override
        public boolean neoecoae$hasSaturatingListing() { return true; }

        @Override
        public void neoecoae$listWithExactAmounts(KeyCounter out, BiConsumer<AEKey, ExactAmount> visitor) {
            if (!allowAccess.getAsBoolean()) return;
            Map<AEKey, ExactAmount> totals = new HashMap<>();
            for (MEStorage inventory : inventories) {
                KeyCounter contribution = new KeyCounter();
                if (inventory instanceof CombinedExactAmountSource source) {
                    source.neoecoae$listWithExactAmounts(contribution,
                        (key, amount) -> totals.merge(key, amount, ExactAmount::add));
                } else {
                    inventory.getAvailableStacks(contribution);
                    ExactAmountCollector.visitAmounts(inventory, contribution,
                        (key, amount) -> totals.merge(key, amount, ExactAmount::add));
                }
                SaturatingStackAccumulator.addAll(out, contribution);
            }
            totals.forEach(visitor);
        }

        @Override
        public void neoecoae$visitExactAmounts(BiConsumer<AEKey, ExactAmount> visitor) {
            neoecoae$listWithExactAmounts(new KeyCounter(), visitor);
        }

        @Override
        public net.minecraft.network.chat.Component getDescription() {
            return description;
        }
    }
}
