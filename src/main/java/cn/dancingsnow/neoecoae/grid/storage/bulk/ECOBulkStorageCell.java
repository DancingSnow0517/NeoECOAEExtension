package cn.dancingsnow.neoecoae.grid.storage.bulk;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import cn.dancingsnow.neoecoae.api.storage.IECOBulkDisplayCell;
import cn.dancingsnow.neoecoae.api.storage.ECOBigIntegerStorage;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.grid.crafting.amount.ExactAmount;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.ExactAmountSource;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell;
import cn.dancingsnow.neoecoae.items.ECOBulkStorageCellItem;
import cn.dancingsnow.neoecoae.platform.nbt.NEItemData;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Unlimited exact balances with an immutable historical denomination table for every account. */
public final class ECOBulkStorageCell extends ECOStorageCell implements IECOBulkDisplayCell, ExactAmountSource, ECOBigIntegerStorage {
    private static final String DATA_TAG = "neoecoae_bulk";
    private static final String LEGACY_TAG = "neoecoae_mega_long_bulk";
    private final ItemStack stack;
    @Nullable
    private final ISaveProvider container;
    private final boolean allowUnconfiguredInserts;
    private final Map<AEItemKey, Account> accounts = new LinkedHashMap<>();
    private final Map<AEItemKey, AEItemKey> cutoffs = new LinkedHashMap<>();
    private final Map<AEItemKey, PlannerAmount> pending = new LinkedHashMap<>();
    private final ListTag unresolved = new ListTag();
    private int storagePriority = 1;
    private boolean persisted = true;
    private long checkedRevision = -1;
    private boolean recovering;
    private List<GenericStack> cachedMarkers;
    private int cachedSlots;
    private long filterRevision = -1;
    private List<AEItemKey> cachedFilters = List.of();
    private List<IPatternDetails> conversionPatterns;
    private Set<IPatternDetails> conversionPatternSet = Set.of();
    private long conversionRevision = -1;
    private List<AEItemKey> conversionFilters = List.of();
    @Nullable private Runnable conversionChanged;
    private record Account(BulkUnits units, PlannerAmount amount) {}

    public void setConversionChangeListener(@Nullable Runnable listener) {
        conversionChanged = listener;
    }

    public void invalidateConversionPatterns() {
        conversionPatterns = null;
        if (conversionChanged != null) conversionChanged.run();
    }

    public boolean hasPendingOutputs() {
        return !pending.isEmpty();
    }

    public ECOBulkStorageCell(ItemStack stack, @Nullable ISaveProvider container) {
        this(stack, container, Map.of(), false);
    }

    /** Allows ordinary unfiltered storage until the user configures resource markers. */
    public ECOBulkStorageCell(ItemStack stack, @Nullable ISaveProvider container, boolean allowUnconfiguredInserts) {
        this(stack, container, Map.of(), allowUnconfiguredInserts);
    }

    /** Imports physical item quantities from an older exact cell format without a long projection. */
    public ECOBulkStorageCell(ItemStack stack, @Nullable ISaveProvider container,
            Map<AEItemKey, BigInteger> legacyContents) {
        this(stack, container, legacyContents, false);
    }

    public ECOBulkStorageCell(ItemStack stack, @Nullable ISaveProvider container,
            Map<AEItemKey, BigInteger> legacyContents, boolean allowUnconfiguredInserts) {
        super(stack, container);
        this.stack = stack;
        this.container = container;
        this.allowUnconfiguredInserts = allowUnconfiguredInserts;
        load();
        if (!legacyContents.isEmpty()) {
            for (var entry : legacyContents.entrySet()) {
                if (entry.getValue().signum() <= 0) throw new IllegalArgumentException("Nonpositive legacy amount");
                BulkUnits units = allowUnconfiguredInserts ? BulkUnits.single(entry.getKey())
                    : ECOCompressionService.units(entry.getKey());
                merge(entry.getKey(), new Account(units,
                    units.factorQuantity(entry.getKey()).multiply(PlannerAmount.of(entry.getValue()))));
            }
            if (!allowUnconfiguredInserts) {
                List<GenericStack> markers = new ArrayList<>(ECOBulkStorageCellItem.configuredStacks(stack));
                for (AEItemKey key : accounts.keySet()) {
                    if (markers.stream().noneMatch(marker -> marker != null && marker.what() instanceof AEItemKey item
                            && ECOCompressionService.sameChain(item, key))) {
                        // 1.20.1 stores a fixed slot list; use the first empty slot instead of appending.
                        int free = markers.indexOf(null);
                        if (free < 0) throw new IllegalStateException("No marker slot for imported bulk contents");
                        markers.set(free, new GenericStack(key, 0));
                    }
                }
                ECOBulkStorageCellItem.writeConfiguredStacks(stack, markers);
            }
            persisted = false;
        }
    }

    @Override public boolean isInfiniteStorageEligible() { return false; }
    @Override public boolean prioritizesMarkedInserts() { return storagePriority > 0; }
    public int getConfiguredStoragePriority() { return storagePriority; }
    public void setConfiguredStoragePriority(int priority) {
        if (storagePriority == priority) return;
        storagePriority = priority;
        saveChanges();
        persist();
    }
    @Override public CellState getStatus() {
        return canFitInsideCell() ? CellState.EMPTY : getRemainingItemCount() > 0 ? CellState.NOT_EMPTY : CellState.FULL;
    }
    @Override public long getTotalItemTypes() { return ((ECOBulkStorageCellItem) stack.getItem()).activeSlots(stack); }
    @Override public long getStoredItemTypes() { return effectiveAccounts().size() + unresolved.size(); }
    @Override public long getRemainingItemTypes() { return Math.max(0, getTotalItemTypes() - getStoredItemTypes()); }
    @Override public long getStoredItemCount() {
        return BulkUnits.clamp(storedQuantity());
    }
    @Override public long getRemainingItemCount() {
        List<AEItemKey> filters = getEffectiveConfiguredFilters();
        if (allowUnconfiguredInserts && filters.isEmpty()) {
            if (getRemainingItemTypes() > 0) return Long.MAX_VALUE;
            return effectiveAccounts().keySet().stream().anyMatch(key -> insert(key, 1, Actionable.SIMULATE, null) > 0)
                ? Long.MAX_VALUE : 0;
        }
        return filters.stream().anyMatch(key -> insert(key, 1, Actionable.SIMULATE, null) > 0)
            ? Long.MAX_VALUE : 0;
    }
    @Override public long getUsedBytes() { return getStoredItemCount(); }
    @Override public BigInteger getStoredItemCountExact() { return getExactUsedBytes(); }
    public BigInteger getExactUsedBytes() {
        return storedQuantity().toBigInteger();
    }
    private PlannerAmount storedQuantity() {
        return effectiveAccounts().values().stream().map(Account::amount).reduce(PlannerAmount.ZERO, PlannerAmount::add);
    }
    @Override public long getTotalBytes() { return Long.MAX_VALUE; }
    @Override public long getFreeBytes() { return Long.MAX_VALUE; }
    @Override public int getUnusedItemCount() { return 0; }
    @Override public boolean canFitInsideCell() { return accounts.isEmpty() && pending.isEmpty() && unresolved.isEmpty(); }

    public List<AEItemKey> getEffectiveConfiguredFilters() {
        List<GenericStack> markers = ECOBulkStorageCellItem.configuredStacks(stack);
        int slots = (int) getTotalItemTypes();
        long revision = ECOCompressionService.revision();
        if (filterRevision == revision && cachedSlots == slots && markers.equals(cachedMarkers)) {
            cachedMarkers = markers;
            return cachedFilters;
        }
        List<AEItemKey> result = new ArrayList<>();
        for (int i = 0; i < Math.min(markers.size(), slots); i++) {
            GenericStack marker = markers.get(i);
            if (marker != null && marker.what() instanceof AEItemKey item
                    && result.stream().noneMatch(existing -> ECOCompressionService.sameChain(existing, item))) result.add(item);
        }
        cachedMarkers = markers; cachedSlots = slots; filterRevision = revision;
        cachedFilters = List.copyOf(result);
        return cachedFilters;
    }
    public List<AEItemKey> getStoredChainFilters() { return List.copyOf(effectiveAccounts().keySet()); }
    public int getUnresolvedEntryCount() { refreshUnresolved(); return unresolved.size(); }
    public long getRecoveringEntryCount() { return accounts.values().stream().filter(account -> !isCurrent(account.units())).count(); }

    private Map<AEItemKey, Account> effectiveAccounts() {
        return allowUnconfiguredInserts ? effectiveAccounts(getEffectiveConfiguredFilters()) : accounts;
    }

    /** Project physical stock into marked chains without changing the persisted ledger during reads or simulations. */
    private Map<AEItemKey, Account> effectiveAccounts(List<AEItemKey> filters) {
        if (!allowUnconfiguredInserts) return accounts;
        Map<AEItemKey, Account> result = new LinkedHashMap<>(accounts);
        for (AEItemKey marker : filters) {
            BulkUnits current = ECOCompressionService.units(marker);
            boolean historicalConflict = result.values().stream().anyMatch(account -> account.units().compressible()
                && !account.units().equals(current) && account.units().items().stream().anyMatch(current::contains));
            if (historicalConflict) continue;
            PlannerAmount total = PlannerAmount.ZERO;
            for (var iterator = result.entrySet().iterator(); iterator.hasNext();) {
                Account account = iterator.next().getValue();
                if (account.units().equals(current)) {
                    total = total.add(account.amount());
                } else if (!account.units().compressible() && current.contains(account.units().items().get(0))) {
                    total = total.add(account.amount().multiply(current.factorQuantity(account.units().items().get(0))));
                } else continue;
                iterator.remove();
            }
            if (total.signum() > 0) result.put(marker, new Account(current, total));
        }
        return result;
    }

    private void commitAccounts(Map<AEItemKey, Account> updated) {
        if (updated == accounts) return;
        accounts.clear();
        accounts.putAll(updated);
    }

    /** Check exact balances, including lower remainders and outputs owned by this disk. */
    public boolean canRemoveMarker(AEItemKey marker) {
        refreshUnresolved();
        if (!unresolved.isEmpty()) return false;
        BulkUnits current = ECOCompressionService.units(marker);
        for (var entry : accounts.entrySet()) {
            Account account = entry.getValue();
            if (account.amount().signum() > 0 && (current.contains(entry.getKey())
                || account.units().items().stream().anyMatch(current::contains))) return false;
        }
        return pending.entrySet().stream().noneMatch(entry -> entry.getValue().signum() > 0
            && (current.contains(entry.getKey()) || accounts.values().stream()
                .anyMatch(account -> account.units().contains(marker) && account.units().contains(entry.getKey()))));
    }

    /** Keep occupied slots when any workbench, drag operation or clear-all action edits the config. */
    public void protectOccupiedMarkers(List<GenericStack> previous, appeng.util.ConfigInventory proposed) {
        proposed.beginBatch();
        try {
            for (int slot = 0; slot < Math.min(previous.size(), proposed.size()); slot++) {
                GenericStack before = previous.get(slot);
                if (before == null || !(before.what() instanceof AEItemKey marker)) continue;
                var after = proposed.getKey(slot);
                if (after instanceof AEItemKey item && ECOCompressionService.sameChain(marker, item)) continue;
                if (!canRemoveMarker(marker)) proposed.setStack(slot, before);
            }
        } finally {
            proposed.endBatchSuppressed();
        }
    }
    public Map<AEItemKey, BigInteger> getStoredEntries() {
        Map<AEItemKey, BigInteger> result = new LinkedHashMap<>();
        effectiveAccounts().forEach((key, account) -> result.put(key, account.amount().toBigInteger()));
        return Map.copyOf(result);
    }

    @Override public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount <= 0 ? 0 : insertQuantity(what, PlannerAmount.of(amount), mode, source).longValueExact();
    }
    @Override public BigInteger insertBigInteger(AEKey what, BigInteger amount, Actionable mode, IActionSource source) {
        return insertQuantity(what, PlannerAmount.of(amount), mode, source).toBigInteger();
    }
    private PlannerAmount insertQuantity(AEKey what, PlannerAmount amount, Actionable mode, IActionSource source) {
        refreshUnresolved();
        if (amount.signum() <= 0 || !(what instanceof AEItemKey item) || !canStoreKeyInsideStorageCell(what)) return PlannerAmount.ZERO;
        if (item.getReadOnlyStack().getItem() instanceof cn.dancingsnow.neoecoae.items.ECOStorageCellItem) {
            var nested = cn.dancingsnow.neoecoae.items.ECOStorageCellItem.getCellInventory(item.toStack());
            if (nested != null && !nested.canFitInsideCell()) return PlannerAmount.ZERO;
        }
        List<AEItemKey> filters = getEffectiveConfiguredFilters();
        AEItemKey marker = filters.stream()
            .filter(key -> ECOCompressionService.sameChain(key, item)).findFirst().orElse(null);
        if (marker == null && !(allowUnconfiguredInserts && filters.isEmpty())) return PlannerAmount.ZERO;
        BulkUnits current = marker == null ? BulkUnits.single(item) : ECOCompressionService.units(item);
        Map<AEItemKey, Account> available = effectiveAccounts(filters);
        AEItemKey target = null;
        for (var entry : available.entrySet()) {
            BulkUnits saved = entry.getValue().units();
            if (saved.items().stream().anyMatch(current::contains)) {
                // Reloads may not reinterpret old units, nor open another account for the same stock.
                if (!saved.equals(current)) return PlannerAmount.ZERO;
                target = entry.getKey();
                break;
            }
        }
        if (target == null && getRemainingItemTypes() == 0) return PlannerAmount.ZERO;
        if (mode == Actionable.MODULATE) {
            if (target == null) target = marker != null ? marker : item;
            Account previous = available.get(target);
            PlannerAmount before = previous == null ? PlannerAmount.ZERO : previous.amount();
            available.put(target, new Account(current, before.add(current.factorQuantity(item).multiply(amount))));
            commitAccounts(available);
            if (previous == null) invalidateConversionPatterns();
            saveChanges();
        }
        return amount;
    }

    @Override public BigInteger insertForMigrationBigInteger(AEKey what, BigInteger amount, Actionable mode, IActionSource source) {
        return amount == null ? BigInteger.ZERO : insertBigInteger(what, amount, mode, source);
    }

    @Override public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount <= 0 ? 0 : extractQuantity(what, PlannerAmount.of(amount), mode, source).longValueExact();
    }
    /** Exact extraction; the long API is a bounded projection of the same accounting. */
    @Override public BigInteger extractBigInteger(AEKey what, BigInteger amount, Actionable mode, IActionSource source) {
        return amount == null ? BigInteger.ZERO : extractQuantity(what, PlannerAmount.of(amount), mode, source).toBigInteger();
    }
    private PlannerAmount extractQuantity(AEKey what, PlannerAmount amount, Actionable mode, IActionSource source) {
        if (cn.dancingsnow.neoecoae.grid.storage.transfer.StorageExtractionExclusions.contains(this)) return PlannerAmount.ZERO;
        refreshUnresolved();
        if (amount.signum() <= 0 || !(what instanceof AEItemKey item)) return PlannerAmount.ZERO;
        Map<AEItemKey, Account> available = effectiveAccounts();
        PlannerAmount remaining = amount;
        boolean definitionsChanged = false;
        for (var iterator = available.entrySet().iterator(); iterator.hasNext() && remaining.signum() > 0;) {
            var entry = iterator.next(); Account account = entry.getValue();
            PlannerAmount factor = account.units().factorQuantity(item);
            if (factor.signum() <= 0 || (!isCurrent(account.units()) || !compressionEnabled(account.units()))
                    && !item.equals(account.units().items().get(0))) continue;
            PlannerAmount taken = account.amount().divide(factor).min(remaining);
            if (taken.signum() == 0) continue;
            remaining = remaining.subtract(taken);
            if (mode == Actionable.MODULATE) {
                PlannerAmount after = account.amount().subtract(factor.multiply(taken));
                if (after.signum() == 0) { iterator.remove(); definitionsChanged = true; }
                else entry.setValue(new Account(account.units(), after));
            }
        }
        if (!remaining.equals(amount) && mode == Actionable.MODULATE) {
            commitAccounts(available);
            if (definitionsChanged) invalidateConversionPatterns();
            saveChanges();
        }
        return amount.subtract(remaining);
    }

    private boolean isCurrent(BulkUnits units) {
        return allowUnconfiguredInserts && !units.compressible()
            || units.equals(ECOCompressionService.units(units.items().get(0)));
    }
    private boolean compressionEnabled(BulkUnits units) {
        return !allowUnconfiguredInserts || getEffectiveConfiguredFilters().stream().anyMatch(units::contains);
    }
    private int cutoff(AEItemKey key, Account account, List<AEItemKey> filters) {
        BulkUnits units = account.units();
        if (!units.compressible() || !isCurrent(units)) return 0;
        return configuredCutoff(key, units, filters, allowUnconfiguredInserts);
    }
    private int configuredCutoff(AEItemKey key, BulkUnits units, List<AEItemKey> filters, boolean requiresMarker) {
        AEItemKey selected = cutoffs.get(units.items().get(0));
        if (selected != null && !requiresMarker) return units.cutoff(selected);
        for (AEItemKey marker : filters) {
            if (units.contains(marker)) return units.cutoff(selected != null ? selected : marker);
        }
        return requiresMarker ? 0 : units.cutoff(key);
    }
    private void visit(BiConsumer<AEItemKey, PlannerAmount> visitor) {
        refreshUnresolved();
        if (accounts.isEmpty()) return;
        List<AEItemKey> filters = getEffectiveConfiguredFilters();
        effectiveAccounts(filters).forEach((key, account) ->
            account.units().visitQuantities(account.amount(), cutoff(key, account, filters), visitor));
    }
    @Override public void getAvailableStacks(KeyCounter out) { visit((key, amount) -> BulkUnits.addSaturated(out, key, amount)); }
    @Override public void neoecoae$visitExactAmounts(BiConsumer<AEKey, ExactAmount> visitor) {
        Map<AEItemKey, PlannerAmount> totals = new LinkedHashMap<>();
        visit((key, amount) -> totals.merge(key, amount, PlannerAmount::add));
        totals.forEach((key, amount) -> visitor.accept(key, ExactAmount.finite(amount.toBigInteger())));
    }
    @Override public boolean neoecoae$hasSaturatingListing() { return true; }
    @Override public boolean isPreferredStorageFor(AEKey key, IActionSource source) { return insert(key, 1, Actionable.SIMULATE, source) > 0; }

    public List<IPatternDetails> getConversionPatterns() {
        refreshUnresolved();
        long currentRevision = ECOCompressionService.revision();
        if (conversionPatterns != null && conversionRevision == currentRevision && filterInputsUnchanged(currentRevision)) {
            return conversionPatterns;
        }
        Map<BulkUnits, Integer> definitions = new LinkedHashMap<>();
        List<AEItemKey> filters = getEffectiveConfiguredFilters();
        for (AEItemKey marker : filters) {
            BulkUnits units = ECOCompressionService.units(marker);
            definitions.put(units, units.cutoff(cutoffs.getOrDefault(units.items().get(0), marker)));
        }
        if (!allowUnconfiguredInserts) accounts.forEach((key, account) -> {
            if (isCurrent(account.units())) definitions.put(account.units(), cutoff(key, account, filters));
        });
        List<IPatternDetails> result = new ArrayList<>();
        definitions.forEach((units, cutoff) -> {
            for (int i = 0; i < units.items().size() - 1; i++) {
                long ratio = units.factorQuantity(i + 1).divide(units.factorQuantity(i)).longValueExact();
                if (i < cutoff) result.add(new ECOBulkConversionPattern(units.items().get(i + 1), 1, units.items().get(i), ratio));
                else result.add(new ECOBulkConversionPattern(units.items().get(i), ratio, units.items().get(i + 1), 1));
            }
        });
        conversionRevision = currentRevision;
        conversionFilters = filters;
        conversionPatternSet = Set.copyOf(result);
        return conversionPatterns = List.copyOf(result);
    }

    public boolean supportsConversion(IPatternDetails pattern) {
        getConversionPatterns();
        return conversionPatternSet.contains(pattern);
    }

    private boolean filterInputsUnchanged(long revision) {
        return filterRevision == revision && conversionFilters == getEffectiveConfiguredFilters();
    }
    @Override public AEItemKey cycleCompressionCutoff(AEItemKey item, int delta) {
        BulkUnits units = ECOCompressionService.units(item);
        AEItemKey before = cutoffs.getOrDefault(units.items().get(0), item);
        AEItemKey selected = units.items().get(Math.floorMod(units.cutoff(before) + delta, units.items().size()));
        setCompressionCutoff(selected);
        return selected;
    }

    @Override public List<AEItemKey> getCompressionChain(AEItemKey item) {
        return ECOCompressionService.units(item).items();
    }

    @Override public AEItemKey getCompressionCutoff(AEItemKey item) {
        refreshUnresolved();
        BulkUnits units = ECOCompressionService.units(item);
        List<AEItemKey> filters = getEffectiveConfiguredFilters();
        for (var entry : effectiveAccounts(filters).entrySet()) {
            Account account = entry.getValue();
            if (account.units().contains(item) || account.units().items().stream().anyMatch(units::contains)) {
                return account.units().items().get(cutoff(entry.getKey(), account, filters));
            }
        }
        return units.items().get(configuredCutoff(item, units, filters, false));
    }

    public void setCompressionCutoff(AEItemKey selected) {
        BulkUnits units = ECOCompressionService.units(selected);
        if (selected.equals(cutoffs.put(units.items().get(0), selected))) return;
        invalidateConversionPatterns();
        saveChanges();
    }

    /** Ownership of already-consumed crafting inputs is transferred to this disk, never to a grid pivot. */
    public void enqueueOutput(AEItemKey key, BigInteger amount) {
        enqueueOutputQuantity(key, PlannerAmount.of(amount));
    }
    public void enqueueOutputQuantity(AEItemKey key, PlannerAmount amount) {
        if (amount.signum() <= 0) throw new IllegalArgumentException("Non-positive conversion output");
        pending.merge(key, amount, PlannerAmount::add);
        saveChanges();
        persist();
    }
    public Map<AEItemKey, BigInteger> getPendingOutputs() { return Map.copyOf(ECOExactInventory.toBigIntegers(pending)); }
    public void drainOutputs(MEStorage network, IActionSource source) {
        for (var iterator = pending.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            long requested = BulkUnits.clamp(entry.getValue());
            long inserted = network.insert(entry.getKey(), requested, Actionable.MODULATE, source);
            if (inserted < 0 || inserted > requested) throw new IllegalStateException("Invalid conversion output acknowledgement");
            if (inserted == 0) continue;
            PlannerAmount remaining = entry.getValue().subtract(inserted);
            if (remaining.signum() == 0) iterator.remove(); else entry.setValue(remaining);
            saveChanges();
        }
    }

    @Override protected void saveChanges() {
        // Balances live in the item NBT, never in the shared ECO cell repository.
        persisted = false;
        if (deferMutationBatch()) return;
        persist();
        if (container != null) container.saveChanges();
    }
    @Override public void persist() {
        if (persisted) return;
        CompoundTag custom = NEItemData.copy(stack);
        CompoundTag data = new CompoundTag(); data.putInt("version", 2);
        ListTag entries = new ListTag();
        accounts.forEach((key, account) -> {
            CompoundTag entry = BulkItemKeys.write(key); entry.putString("units", account.amount().toString());
            ListTag table = new ListTag();
            for (int i = 0; i < account.units().items().size(); i++) {
                CompoundTag denomination = BulkItemKeys.write(account.units().items().get(i));
                denomination.putString("factor", account.units().factors().get(i).toString()); table.add(denomination);
            }
            entry.put("definition", table); entries.add(entry);
        });
        ListTag displays = new ListTag();
        cutoffs.forEach((key, display) -> { CompoundTag setting = BulkItemKeys.write(key); setting.put("display", BulkItemKeys.write(display)); displays.add(setting); });
        ListTag outputs = new ListTag();
        pending.forEach((key, amount) -> { CompoundTag entry = BulkItemKeys.write(key); entry.putString("amount", amount.toString()); outputs.add(entry); });
        data.put("entries", entries); data.put("cutoffs", displays); data.put("pending", outputs); data.put("unresolved", unresolved.copy());
        data.putInt("priority", storagePriority);
        custom.remove(LEGACY_TAG);
        if (accounts.isEmpty() && cutoffs.isEmpty() && pending.isEmpty() && unresolved.isEmpty()
            && storagePriority == 1) custom.remove(DATA_TAG);
        else custom.put(DATA_TAG, data);
        NEItemData.write(stack, custom);
        persisted = true;
    }

    private void load() {
        CompoundTag custom = NEItemData.copy(stack);
        boolean modern = custom.contains(DATA_TAG, Tag.TAG_COMPOUND);
        CompoundTag data = custom.getCompound(modern ? DATA_TAG : LEGACY_TAG);
        int version = data.getInt("version");
        if (version > 2) throw new IllegalStateException("Unsupported ECO bulk format " + version);
        if (data.contains("priority", Tag.TAG_INT)) storagePriority = data.getInt("priority");
        for (Tag raw : data.getList("entries", Tag.TAG_COMPOUND)) loadEntry((CompoundTag) raw, version);
        for (Tag raw : data.getList("unresolved", Tag.TAG_COMPOUND)) recover((CompoundTag) raw);
        for (Tag raw : data.getList("cutoffs", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            AEItemKey key = BulkItemKeys.read(entry), display = BulkItemKeys.read(entry.getCompound("display"));
            if (key != null && display != null) cutoffs.put(key, display);
        }
        for (Tag raw : data.getList("pending", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            try {
                AEItemKey key = BulkItemKeys.read(entry); PlannerAmount amount = PlannerAmount.parse(entry.getString("amount"));
                if (key == null || amount.signum() <= 0) throw new IllegalArgumentException();
                pending.merge(key, amount, PlannerAmount::add);
            } catch (RuntimeException invalid) { quarantine(entry, version, "pending"); }
        }
        if (!data.isEmpty()) persisted = false;
        checkedRevision = ECOCompressionService.revision();
    }
    private void refreshUnresolved() {
        long revision = ECOCompressionService.revision();
        if (recovering || revision == checkedRevision) return;
        checkedRevision = revision;
        if (unresolved.isEmpty()) return;
        recovering = true;
        try {
            var saved = unresolved.copy(); int previous = saved.size(); unresolved.clear();
            for (Tag raw : saved) recover((CompoundTag) raw);
            if (unresolved.size() != previous) {
                invalidateConversionPatterns();
                saveChanges();
            }
        } finally { recovering = false; }
    }
    private void recover(CompoundTag envelope) {
        if (envelope.contains("entry", Tag.TAG_COMPOUND)) loadEntry(envelope.getCompound("entry"), envelope.getInt("version"));
        else if (envelope.contains("pending", Tag.TAG_COMPOUND)) {
            CompoundTag entry = envelope.getCompound("pending");
            try {
                AEItemKey key = BulkItemKeys.read(entry); PlannerAmount amount = PlannerAmount.parse(entry.getString("amount"));
                if (key == null || amount.signum() <= 0) throw new IllegalArgumentException();
                pending.merge(key, amount, PlannerAmount::add);
            } catch (RuntimeException invalid) { unresolved.add(envelope.copy()); }
        } else unresolved.add(envelope.copy());
    }
    private void loadEntry(CompoundTag entry, int version) {
        try {
            AEItemKey key = BulkItemKeys.read(entry);
            PlannerAmount amount = version >= 2 ? PlannerAmount.parse(entry.getString("units")) : PlannerAmount.of(entry.getLong("units"));
            if (key == null || amount.signum() <= 0) throw new IllegalArgumentException();
            BulkUnits units;
            if (version == 0) {
                units = ECOCompressionService.units(key);
                if (!units.compressible()) throw new IllegalArgumentException("Legacy unit basis is unavailable");
            } else {
                List<AEItemKey> items = new ArrayList<>(); List<BigInteger> factors = new ArrayList<>();
                for (Tag raw : entry.getList("definition", Tag.TAG_COMPOUND)) {
                    CompoundTag value = (CompoundTag) raw; AEItemKey item = BulkItemKeys.read(value);
                    if (item == null) throw new IllegalArgumentException();
                    items.add(item); factors.add(version >= 2 ? new BigInteger(value.getString("factor")) : BigInteger.valueOf(value.getLong("factor")));
                }
                units = new BulkUnits(items, factors);
            }
            if (!units.contains(key)) throw new IllegalArgumentException();
            merge(key, new Account(units, amount));
        } catch (RuntimeException invalid) { quarantine(entry, version, "entry"); }
    }
    private void merge(AEItemKey key, Account incoming) {
        for (var entry : accounts.entrySet()) if (entry.getValue().units().equals(incoming.units())) {
            entry.setValue(new Account(incoming.units(), entry.getValue().amount().add(incoming.amount()))); return;
        }
        if (accounts.putIfAbsent(key, incoming) != null) throw new IllegalArgumentException("Conflicting historical bulk accounts");
    }
    private void quarantine(CompoundTag entry, int version, String kind) {
        CompoundTag envelope = new CompoundTag(); envelope.putInt("version", version); envelope.put(kind, entry.copy()); unresolved.add(envelope);
    }

    // Exact bulk balances cannot use the long-only infinite-domain migration protocol.
    @Override public long insertForMigration(AEKey key, long amount, Actionable mode) { return insert(key, amount, mode, null); }
    @Override public long insertForMigration(AEKey key, long amount, Actionable mode, IActionSource source) { return insert(key, amount, mode, source); }
    @Override public void getMigrationStacks(KeyCounter out) { throw new UnsupportedOperationException("Bulk migration requires exact balances"); }
    @Override public void clearMigrationStacks() { throw new UnsupportedOperationException("Bulk migration requires exact balances"); }
    @Override public void clearAllStoredStacks() { throw new UnsupportedOperationException("Bulk balances cannot be cleared by a long-only migration"); }
}
