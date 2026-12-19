package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import cn.dancingsnow.neoecoae.api.me.provider.ECOCraftingProviderRevision;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.ArrayList;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import cn.dancingsnow.neoecoae.grid.storage.StoragePerformance;
import cn.dancingsnow.neoecoae.grid.storage.StoragePerformance.Counter;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.Predicate;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.me.service.CraftingService;

/** Transient provider traversal only; contains no job progress or material state. */
public final class ECOProviderCursor {
    private final Map<IPatternDetails, Cursor> cursors = new Object2ObjectOpenHashMap<>();
    private CraftingService service;
    private long revision;
    private long tick;

    public void beginPass(CraftingService currentService, long tick) {
        this.tick = tick;
        long currentRevision = currentService instanceof ECOCraftingProviderRevision source
            ? source.neoecoae$getProviderRevision() : 0;
        if (service != currentService) {
            cursors.clear();
            service = currentService;
        }
        revision = currentRevision;
    }

    Iterator<ICraftingProvider> availableProviders(
            IPatternDetails pattern,
            Supplier<Iterable<ICraftingProvider>> providers,
            BooleanSupplier hasTime,
            Predicate<ICraftingProvider> eligible,
            BiConsumer<ICraftingProvider, Boolean> observer,
            BiPredicate<ICraftingProvider, Boolean> availability
    ) {
        Cursor previous = cursors.get(pattern);
        Cursor cursor = previous;
        if (cursor == null || cursor.revision != revision
                || (!(service instanceof ECOCraftingProviderRevision) && cursor.tick != tick)) {
            var snapshot = new ArrayList<ICraftingProvider>();
            providers.get().forEach(snapshot::add);
            StoragePerformance.count(Counter.PROVIDER_SNAPSHOT_REBUILD);
            StoragePerformance.add(Counter.PROVIDER_SNAPSHOT_VISIT, snapshot.size());
            cursor = new Cursor(snapshot, tick, revision);
            if (previous != null && !previous.providers.isEmpty()) {
                var nextProvider = previous.providers.get(previous.next);
                int nextIndex = cursor.indices.getInt(nextProvider);
                if (nextIndex >= 0) cursor.next = nextIndex;
            }
            cursors.put(pattern, cursor);
        }
        var activeCursor = cursor;
        var snapshot = activeCursor.providers;
        int start = activeCursor.next;
        return new Iterator<>() {
            private int checked;
            private ICraftingProvider next;

            @Override
            public boolean hasNext() {
                while (next == null && checked < snapshot.size()) {
                    if (checked > 0 && !hasTime.getAsBoolean()) {
                        activeCursor.next = (start + checked) % snapshot.size();
                        return false;
                    }

                    StoragePerformance.count(Counter.PROVIDER_CANDIDATE_VISIT);
                    var provider = snapshot.get((start + checked++) % snapshot.size());
                    if (!eligible.test(provider)) {
                        continue;
                    }

                    boolean busy = provider.isBusy();
                    observer.accept(provider, busy);
                    if (availability.test(provider, busy)) {
                        next = provider;
                    }
                }
                return next != null;
            }

            @Override
            public ICraftingProvider next() {
                if (!hasNext()) throw new NoSuchElementException();
                var provider = next;
                next = null;
                return provider;
            }
        };
    }

    /** Records the provider currently being attempted so the next pass starts after it. */
    public void advanceAfter(IPatternDetails pattern, ICraftingProvider provider) {
        Cursor cursor = cursors.get(pattern);
        if (cursor == null || cursor.providers.isEmpty()) {
            return;
        }
        int index = cursor.indices.getInt(provider);
        if (index >= 0) {
            cursor.next = (index + 1) % cursor.providers.size();
        }
    }

    public void forget(IPatternDetails pattern) {
        cursors.remove(pattern);
    }

    public void clear() {
        cursors.clear();
        service = null;
    }

    private static final class Cursor {
        final List<ICraftingProvider> providers;
        final Reference2IntOpenHashMap<ICraftingProvider> indices;
        final long tick;
        final long revision;
        int next;

        Cursor(List<ICraftingProvider> providers, long tick, long revision) {
            this.providers = providers;
            this.indices = new Reference2IntOpenHashMap<>(providers.size());
            this.indices.defaultReturnValue(-1);
            for (int index = 0; index < providers.size(); index++) {
                this.indices.put(providers.get(index), index);
            }
            this.tick = tick;
            this.revision = revision;
        }
    }
}
