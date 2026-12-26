package cn.dancingsnow.neoecoae.util;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.IGrid;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * AE2 ME IO Port-style high-throughput round-robin full-key transfer engine for the ECO Storage Interface.
 *
 * <p>Moves up to {@link #KEYS_PER_TICK} distinct keys per tick with strict energy pre-checks and
 * lossless rollback when the destination accepts fewer units than extracted.
 */
public final class EcoStorageTransferEngine {
    public static final int KEYS_PER_TICK = 5;

    private final ObjectLinkedOpenHashSet<AEKey> queue = new ObjectLinkedOpenHashSet<>();
    private final KeyCounter scratchListing = new KeyCounter();
    private @Nullable MEStorage previousSource;
    private @Nullable MEStorage previousDestination;
    private long nextOutputTick = Long.MIN_VALUE;
    private long lastOutputTick = Long.MIN_VALUE;
    private boolean transferring = false;

    public void reset() {
        queue.clear();
        scratchListing.clear();
        previousSource = null;
        previousDestination = null;
        nextOutputTick = Long.MIN_VALUE;
        lastOutputTick = Long.MIN_VALUE;
    }

    public long transfer(
        IGrid grid,
        MEStorage hostStorage,
        boolean fillHost,
        boolean ignoreCreativeInput,
        boolean excludeStorageBuses,
        IActionSource source,
        Predicate<AEKey> filter,
        long tick,
        int outputIntervalTicks,
        long outputFlushThreshold
    ) {
        return transfer(
            grid.getStorageService().getInventory(),
            grid.getStorageService().getCachedInventory(),
            grid.getEnergyService(),
            hostStorage,
            fillHost,
            ignoreCreativeInput,
            excludeStorageBuses,
            source,
            filter,
            tick,
            outputIntervalTicks,
            outputFlushThreshold
        );
    }

    /**
     * Pure testable entry point decoupling transfer logic from {@link IGrid}.
     */
    public long transfer(
        MEStorage networkStorage,
        @Nullable KeyCounter cachedNetworkInventory,
        IEnergyService energyService,
        MEStorage hostStorage,
        boolean fillHost,
        boolean ignoreCreativeInput,
        boolean excludeStorageBuses,
        IActionSource source,
        Predicate<AEKey> filter,
        long tick,
        int outputIntervalTicks,
        long outputFlushThreshold
    ) {
        if (transferring) {
            return 0L;
        }
        transferring = true;
        try {
            int clampedInterval = Math.clamp(outputIntervalTicks, 1, 20);
            long clampedThreshold = Math.max(1L, outputFlushThreshold);
            return StorageBusTransferFilter.runScoped(
                excludeStorageBuses,
                () -> transferContents(
                    networkStorage,
                    cachedNetworkInventory,
                    energyService,
                    hostStorage,
                    fillHost,
                    ignoreCreativeInput,
                    excludeStorageBuses,
                    source,
                    filter,
                    tick,
                    clampedInterval,
                    clampedThreshold
                )
            );
        } finally {
            transferring = false;
        }
    }

    private long transferContents(
        MEStorage networkStorage,
        @Nullable KeyCounter cachedNetworkInventory,
        IEnergyService energyService,
        MEStorage hostStorage,
        boolean fillHost,
        boolean ignoreCreativeInput,
        boolean excludeStorageBuses,
        IActionSource source,
        Predicate<AEKey> filter,
        long tick,
        int outputIntervalTicks,
        long outputFlushThreshold
    ) {
        MEStorage from = fillHost ? networkStorage : hostStorage;
        MEStorage destination = fillHost ? hostStorage : networkStorage;

        boolean scheduled = !fillHost && tick != Long.MIN_VALUE && outputIntervalTicks > 1;
        if (destination != previousDestination || tick < lastOutputTick) {
            nextOutputTick = Long.MIN_VALUE;
        }
        previousDestination = destination;
        lastOutputTick = tick;
        boolean outputDue = !scheduled || tick >= nextOutputTick;

        if (from != previousSource) {
            previousSource = from;
            nextOutputTick = Long.MIN_VALUE;
            outputDue = true;
            queue.clear();
        }

        KeyCounter available;
        if (fillHost && !excludeStorageBuses && cachedNetworkInventory != null) {
            available = cachedNetworkInventory;
        } else {
            scratchListing.clear();
            from.getAvailableStacks(scratchListing);
            scratchListing.removeZeros();
            available = scratchListing;
        }

        int listed = 0;
        for (Object2LongMap.Entry<AEKey> entry : available) {
            if (entry.getLongValue() > 0L) {
                listed++;
                AEKey key = entry.getKey();
                if (filter.test(key)) {
                    queue.add(key);
                }
            }
        }
        if (queue.size() > listed) {
            queue.removeIf(key -> available.get(key) <= 0L);
        }

        long moved = 0L;
        boolean attempted = false;
        int keysRemaining = Math.min(KEYS_PER_TICK, queue.size());
        while (keysRemaining-- > 0 && !queue.isEmpty()) {
            AEKey key = queue.first();
            if (!filter.test(key)) {
                queue.removeFirst();
                continue;
            }
            long amount = available.get(key);
            if (amount <= 0L) {
                queue.removeFirst();
                continue;
            }
            if (!outputDue && amount < outputFlushThreshold) {
                break;
            }
            queue.removeFirst();
            attempted = true;

            long possible = destination.insert(key, amount, Actionable.SIMULATE, source);
            if (possible <= 0L) {
                queue.add(key);
                continue;
            }

            double energyFactor = Math.max(1.0D, key.getAmountPerOperation());
            double simulatedPower = energyService.extractAEPower(
                possible / energyFactor,
                Actionable.SIMULATE,
                PowerMultiplier.CONFIG
            );
            possible = Math.min(possible, (long) (simulatedPower * energyFactor + 0.9D));
            if (possible <= 0L) {
                queue.add(key);
                break;
            }

            long extracted = fillHost && ignoreCreativeInput
                ? EcoCreativeExtractionFilter.extract(from, key, possible, source)
                : from.extract(key, possible, Actionable.MODULATE, source);
            if (extracted <= 0L) {
                queue.add(key);
                continue;
            }

            long inserted = StorageHelper.poweredInsert(energyService, destination, key, extracted, source);
            if (inserted < extracted) {
                from.insert(key, extracted - inserted, Actionable.MODULATE, source);
            }
            if (inserted > 0L) {
                moved = inserted > Long.MAX_VALUE - moved ? Long.MAX_VALUE : moved + inserted;
            }
            queue.add(key);
        }

        if (scheduled && attempted) {
            nextOutputTick = tick > Long.MAX_VALUE - outputIntervalTicks
                ? Long.MAX_VALUE
                : tick + outputIntervalTicks;
        }
        if (available == scratchListing) {
            scratchListing.clear();
        }
        return moved;
    }
}
