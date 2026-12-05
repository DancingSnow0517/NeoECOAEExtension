package cn.dancingsnow.neoecoae.mixins.ae2.storage;

import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.AEKey;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.MEStorage;
import appeng.me.storage.NetworkStorage;
import cn.dancingsnow.neoecoae.api.storage.ECOBigIntegerStorage;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.StorageListingAccumulator;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.TerminalInventorySnapshot;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOCreativeCell;
import cn.dancingsnow.neoecoae.grid.storage.supply.ECOCreativeSupply;
import cn.dancingsnow.neoecoae.grid.storage.listing.NetworkInventoryCache;
import cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.math.BigInteger;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraftforge.server.ServerLifecycleHooks;

/** Prevents storage totals from disappearing when an unbounded stack is combined with another inventory. */
@Mixin(value = NetworkStorage.class, remap = false)
public abstract class NetworkStorageMixin implements ECOBigIntegerStorage, NetworkInventoryCache.Mounts,
        TerminalInventorySnapshot.Source, ECOCreativeSupply.Source {
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    @Unique private final StorageListingAccumulator neoecoae$listing = new StorageListingAccumulator();
    @Unique private List<MEStorage> neoecoae$mounted = List.of();
    @Unique private long neoecoae$mountGeneration;
    @Unique private long neoecoae$listedMountGeneration = Long.MIN_VALUE;
    @Unique private boolean neoecoae$distinctMounts;
    @Unique private TerminalInventorySnapshot.Cache neoecoae$terminalCache;
    @Unique private ECOCreativeSupply neoecoae$creativeSupply;
    @Unique private ECOCreativeSupply.Probe neoecoae$requestedCreativeProbe;
    @Unique private ECOCreativeSupply.Probe neoecoae$creativeProbe;

    @Shadow private boolean mountsInUse;
    @Shadow @Final private NavigableMap<Integer, List<MEStorage>> priorityInventory;
    @Shadow @Final private List<MEStorage> secondPassInventories;

    @Shadow private boolean isQueuedForRemoval(MEStorage inventory) { throw new AssertionError(); }
    @Shadow private void flushQueuedOperations() { throw new AssertionError(); }
    @Shadow public abstract long extract(AEKey what, long amount, Actionable mode, IActionSource source);

    @Inject(method = {"mount", "unmount"}, at = @At("HEAD"))
    private void neoecoae$countMountChange(CallbackInfo ci) {
        neoecoae$mountGeneration++;
    }

    @Inject(method = "mount", at = @At("RETURN"))
    private void neoecoae$indexCreativeMount(int priority, MEStorage inventory, CallbackInfo ci) {
        if (!mountsInUse && inventory instanceof ECOCreativeCell cell && cell.drive() != null) {
            neoecoae$creativeSupply().mounted(cell);
        }
    }

    @Inject(method = "unmount", at = @At("RETURN"))
    private void neoecoae$indexCreativeUnmount(MEStorage inventory, CallbackInfo ci) {
        if (!mountsInUse && inventory instanceof ECOCreativeCell cell && neoecoae$creativeSupply != null) {
            neoecoae$creativeSupply.unmounted(cell);
        }
    }

    @Override
    public ECOCreativeSupply neoecoae$creativeSupply() {
        if (neoecoae$creativeSupply == null) neoecoae$creativeSupply = new ECOCreativeSupply();
        return neoecoae$creativeSupply;
    }

    @Override
    public ECOCreativeSupply neoecoae$activeRefillSupply() {
        return neoecoae$creativeSupply;
    }

    @Override
    public long neoecoae$probeCreative(ECOCreativeCell cell, AEKey key, IActionSource source) {
        if (mountsInUse || neoecoae$requestedCreativeProbe != null) return 0;
        var probe = new ECOCreativeSupply.Probe(cell, key, source);
        neoecoae$requestedCreativeProbe = probe;
        try {
            return extract(key, 1, Actionable.SIMULATE, source) == 1 && probe.supplied ? 1 : 0;
        } finally {
            neoecoae$requestedCreativeProbe = null;
        }
    }

    @WrapMethod(method = "extract")
    private long neoecoae$bindCreativeProbe(AEKey key, long amount, Actionable mode, IActionSource source,
            Operation<Long> original) {
        var requested = neoecoae$requestedCreativeProbe;
        if (requested == null) return original.call(key, amount, mode, source);
        var enclosing = neoecoae$creativeProbe;
        if (!requested.bound && requested.key == key && requested.source == source
                && amount == 1 && mode == Actionable.SIMULATE) {
            requested.bound = true;
            neoecoae$creativeProbe = requested;
        } else {
            neoecoae$creativeProbe = null;
        }
        try {
            return original.call(key, amount, mode, source);
        } finally {
            neoecoae$creativeProbe = enclosing;
        }
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE",
        target = "Ljava/util/NavigableMap;values()Ljava/util/Collection;"))
    private Collection<List<MEStorage>> neoecoae$creativeProbeOnly(NavigableMap<Integer, List<MEStorage>> mounts,
            Operation<Collection<List<MEStorage>>> original) {
        var probe = neoecoae$creativeProbe;
        return probe == null ? original.call(mounts) : probe.mounts;
    }

    @Inject(method = "insert", at = @At("RETURN"))
    private void neoecoae$signalAcceptedInsertion(AEKey key, long amount, Actionable mode, IActionSource source,
            CallbackInfoReturnable<Long> ci) {
        if (mode == Actionable.MODULATE && ci.getReturnValueJ() > 0) neoecoae$refillStockChanged(key);
    }

    @Unique
    private void neoecoae$refillStockChanged(AEKey key) {
        if (neoecoae$creativeSupply == null) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) neoecoae$creativeSupply.stockChanged(key);
    }

    @Override
    public long neoecoae$mountGeneration() {
        return neoecoae$mountGeneration;
    }

    @Override
    public boolean neoecoae$distinctMountsGuaranteed() { return neoecoae$distinctMounts; }

    @Override
    public TerminalInventorySnapshot.Cache neoecoae$terminalCache() {
        if (neoecoae$terminalCache == null) neoecoae$terminalCache = new TerminalInventorySnapshot.Cache();
        return neoecoae$terminalCache;
    }

    @Override
    public boolean neoecoae$withMounts(Consumer<List<MEStorage>> action) {
        // Same lock as getAvailableStacks: blocks recursive listing and defers mount changes.
        if (mountsInUse) return false;
        mountsInUse = true;
        try {
            if (neoecoae$listedMountGeneration != neoecoae$mountGeneration) {
                var mounted = new ArrayList<MEStorage>();
                for (var inventories : priorityInventory.values()) mounted.addAll(inventories);
                var identities = new it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<MEStorage>();
                neoecoae$distinctMounts = true;
                for (MEStorage inventory : mounted) neoecoae$distinctMounts &= identities.add(inventory);
                neoecoae$mounted = List.copyOf(mounted);
                neoecoae$listedMountGeneration = neoecoae$mountGeneration;
            }
            action.accept(neoecoae$mounted);
        } finally {
            mountsInUse = false;
        }
        return true;
    }

    @Override
    public BigInteger insertBigInteger(AEKey what, BigInteger amount, Actionable mode, IActionSource source) {
        Objects.requireNonNull(what, "what");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(source, "source");
        if (amount.signum() < 0) throw new IllegalArgumentException("Amount must not be negative");
        if (amount.signum() == 0) return BigInteger.ZERO;
        if (amount.compareTo(MAX_LONG) <= 0) {
            long offered = amount.longValueExact();
            return checked(amount, BigInteger.valueOf(((MEStorage) (Object) this)
                    .insert(what, offered, mode, source)));
        }
        if (mountsInUse) return BigInteger.ZERO;

        // Let ordinary ME storage handle one standard-sized window, using AE2's original priority routing.
        BigInteger accepted = checked(MAX_LONG, BigInteger.valueOf(((MEStorage) (Object) this)
                .insert(what, Long.MAX_VALUE, mode, source)));
        PlannerAmount requested = PlannerAmount.of(amount);
        PlannerAmount remaining = requested.subtract(PlannerAmount.of(accepted));
        if (remaining.signum() == 0) return accepted;

        // Only storage that explicitly implements the exact side-channel receives the amount beyond that window.
        mountsInUse = true;
        try {
            for (var inventoryList : priorityInventory.values()) {
                secondPassInventories.clear();
                var iterator = inventoryList.iterator();
                while (iterator.hasNext() && remaining.signum() > 0) {
                    MEStorage inventory = iterator.next();
                    if (isQueuedForRemoval(inventory) || ECOCreativeExtractionFilter.excludesInsert(inventory)
                            || !(inventory instanceof ECOBigIntegerStorage exact)) continue;
                    if (inventory.isPreferredStorageFor(what, source)) {
                        remaining = remaining.subtract(insertExact(exact, what, remaining, mode, source));
                    } else {
                        secondPassInventories.add(inventory);
                    }
                }
                for (MEStorage inventory : secondPassInventories) {
                    if (remaining.signum() <= 0) break;
                    if (!isQueuedForRemoval(inventory) && !ECOCreativeExtractionFilter.excludesInsert(inventory)
                            && inventory instanceof ECOBigIntegerStorage exact) {
                        remaining = remaining.subtract(insertExact(exact, what, remaining, mode, source));
                    }
                }
            }
        } finally {
            mountsInUse = false;
        }
        flushQueuedOperations();
        if (mode == Actionable.MODULATE && accepted.signum() == 0 && requested.compareTo(remaining) > 0) {
            neoecoae$refillStockChanged(what);
        }
        return requested.subtract(remaining).toBigInteger();
    }

    private static PlannerAmount insertExact(ECOBigIntegerStorage inventory, AEKey what, PlannerAmount amount,
            Actionable mode, IActionSource source) {
        BigInteger offered = amount.toBigInteger();
        return PlannerAmount.of(checked(offered, inventory.insertBigInteger(what, offered, mode, source)));
    }

    private static BigInteger checked(BigInteger offered, BigInteger inserted) {
        if (inserted == null || inserted.signum() < 0 || inserted.compareTo(offered) > 0) {
            throw new IllegalStateException("Invalid storage insertion result: " + inserted + " for " + offered);
        }
        return inserted;
    }

    @WrapOperation(
        method = "insert",
        at = @At(value = "INVOKE", target = "Lappeng/api/storage/MEStorage;insert(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;Lappeng/api/networking/security/IActionSource;)J")
    )
    private long neoecoae$excludeCreativeOutput(MEStorage storage, AEKey key, long amount,
            Actionable mode, IActionSource source, Operation<Long> original) {
        if (ECOCreativeExtractionFilter.excludesInsert(storage)) return 0L;
        return original.call(storage, key, amount, mode, source);
    }

    @WrapOperation(
        method = "extract",
        at = @At(value = "INVOKE", target = "Lappeng/api/storage/MEStorage;extract(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;Lappeng/api/networking/security/IActionSource;)J")
    )
    private long neoecoae$filterCreativeInput(MEStorage storage, appeng.api.stacks.AEKey key, long amount,
            appeng.api.config.Actionable mode, appeng.api.networking.security.IActionSource source,
            Operation<Long> original) {
        if (cn.dancingsnow.neoecoae.grid.storage.transfer.StorageExtractionExclusions.contains(storage)) {
            return 0L;
        }
        var probe = neoecoae$creativeProbe;
        if (probe != null) {
            long supplied = original.call(storage, key, amount, mode, source);
            probe.supplied = storage == probe.cell && key == probe.key && source == probe.source
                    && amount == 1 && mode == Actionable.SIMULATE && supplied == 1;
            return supplied;
        }
        // Keep the Operation chain for other Mixins, but do not capture a supplier for the ordinary path.
        if (!cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter.isActive(mode)) {
            return original.call(storage, key, amount, mode, source);
        }
        return cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter.extractSource(
            storage, key, mode, () -> original.call(storage, key, amount, mode, source));
    }

    @WrapOperation(
        method = "getAvailableStacks",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/api/storage/MEStorage;getAvailableStacks(Lappeng/api/stacks/KeyCounter;)V"
        )
    )
    private void neoecoae$getAvailableStacksSaturated(
        MEStorage storage, KeyCounter output, Operation<Void> original
    ) {
        // Reuse an isolated counter for sources without a saturating listing. This keeps
        // Long.MAX_VALUE + ordinary stock safe in either mount order, while trusted ECO
        // sources can append directly without copying their entire inventory.
        neoecoae$listing.append(storage, output, counter -> original.call(storage, counter));
    }
}
