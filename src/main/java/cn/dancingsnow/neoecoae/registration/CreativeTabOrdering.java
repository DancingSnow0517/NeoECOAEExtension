package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.NeoECOAE;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.jspecify.annotations.Nullable;

/**
 * Deterministic relative-ordering engine for {@link BuildCreativeModeTabContentsEvent}.
 *
 * <p>Resolves {@link PlacementKind#FIRST}, {@link PlacementKind#BEFORE}, and {@link PlacementKind#AFTER}
 * placements after normal unanchored entries have been populated, supporting:
 * <ul>
 *   <li>Cross-file forward references (an earlier-registered item anchored to a later-registered item)</li>
 *   <li>Chained anchors ({@code C} after {@code B} after {@code A})</li>
 *   <li>Natural declaration order when multiple items share the same {@code addAfter(X)} or {@code addBefore(X)} anchor</li>
 *   <li>Safe append fallback if an anchor never appears (e.g. optional mod absent or cyclic reference)</li>
 * </ul>
 */
public final class CreativeTabOrdering {
    public enum PlacementKind {
        FIRST,
        BEFORE,
        AFTER
    }

    public record TabPlacement(
        PlacementKind kind,
        @Nullable Supplier<? extends ItemLike> anchor,
        Supplier<ItemStack> stackSupplier,
        CreativeModeTab.TabVisibility visibility
    ) {
        public TabPlacement {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(stackSupplier, "stackSupplier");
            Objects.requireNonNull(visibility, "visibility");
            if (kind != PlacementKind.FIRST && anchor == null) {
                throw new IllegalArgumentException("Anchor supplier is required for " + kind);
            }
        }
    }

    /**
     * Minimal abstraction over a creative tab entry list so ordering logic can be unit-tested
     * without constructing a live {@link BuildCreativeModeTabContentsEvent}.
     */
    public interface OrderedSink<K, E> {
        @Nullable E findByKey(K key);

        boolean containsEntry(E entry);

        void insertFirst(E entry);

        void insertBefore(E existingEntry, E newEntry);

        void insertAfter(E existingEntry, E newEntry);

        void append(E entry);
    }

    public record GenericPlacement<K, E>(
        PlacementKind kind,
        @Nullable K anchorKey,
        K entryKey,
        E entry
    ) {
    }

    private CreativeTabOrdering() {
    }

    public static void apply(BuildCreativeModeTabContentsEvent event, List<TabPlacement> placements) {
        if (placements.isEmpty()) {
            return;
        }
        List<TabPlacement> firsts = new ArrayList<>();
        List<TabPlacement> anchored = new ArrayList<>();
        for (TabPlacement placement : placements) {
            if (placement.kind() == PlacementKind.FIRST) {
                firsts.add(placement);
            } else {
                anchored.add(placement);
            }
        }

        // Insert FIRST entries in reverse so declaration order [F1, F2] ends up as [F1, F2, ...].
        for (int i = firsts.size() - 1; i >= 0; i--) {
            TabPlacement placement = firsts.get(i);
            ItemStack stack = placement.stackSupplier().get();
            if (stack.isEmpty() || containsInTab(event, stack, placement.visibility())) {
                continue;
            }
            event.insertFirst(stack, placement.visibility());
        }

        if (anchored.isEmpty()) {
            return;
        }

        List<TabPlacement> pending = new ArrayList<>(anchored);
        Map<Item, ItemStack> afterTail = new IdentityHashMap<>();

        boolean progress = true;
        while (progress && !pending.isEmpty()) {
            progress = false;
            Iterator<TabPlacement> iterator = pending.iterator();
            while (iterator.hasNext()) {
                TabPlacement placement = iterator.next();
                ItemStack newStack = placement.stackSupplier().get();
                if (newStack.isEmpty() || containsInTab(event, newStack, placement.visibility())) {
                    iterator.remove();
                    continue;
                }
                Supplier<? extends ItemLike> anchorSupplier = placement.anchor();
                if (anchorSupplier == null) {
                    iterator.remove();
                    continue;
                }
                Item anchorItem = anchorSupplier.get().asItem();
                ItemStack reference = placement.kind() == PlacementKind.AFTER
                    ? afterTail.getOrDefault(anchorItem, anchorItem.getDefaultInstance())
                    : anchorItem.getDefaultInstance();

                ItemStack matched = findMatching(event, reference, anchorItem, placement.visibility());
                if (matched == null) {
                    continue;
                }

                if (placement.kind() == PlacementKind.BEFORE) {
                    event.insertBefore(matched, newStack, placement.visibility());
                } else {
                    event.insertAfter(matched, newStack, placement.visibility());
                    afterTail.put(anchorItem, newStack);
                }
                iterator.remove();
                progress = true;
            }
        }

        for (TabPlacement unresolved : pending) {
            ItemStack stack = unresolved.stackSupplier().get();
            if (stack.isEmpty() || containsInTab(event, stack, unresolved.visibility())) {
                continue;
            }
            Item anchorItem = unresolved.anchor() != null ? unresolved.anchor().get().asItem() : null;
            NeoECOAE.LOGGER.warn(
                "Creative tab placement {} for {} could not find anchor {} in tab {}; appending to end.",
                unresolved.kind(),
                stack.getItem(),
                anchorItem,
                event.getTabKey().identifier()
            );
            event.accept(stack, unresolved.visibility());
        }
    }

    /**
     * Pure generic version of {@link #apply} used for deterministic unit testing.
     */
    public static <K, E> List<GenericPlacement<K, E>> applyGeneric(
        OrderedSink<K, E> sink,
        List<GenericPlacement<K, E>> placements
    ) {
        List<GenericPlacement<K, E>> firsts = new ArrayList<>();
        List<GenericPlacement<K, E>> anchored = new ArrayList<>();
        for (GenericPlacement<K, E> placement : placements) {
            if (placement.kind() == PlacementKind.FIRST) {
                firsts.add(placement);
            } else {
                anchored.add(placement);
            }
        }

        for (int i = firsts.size() - 1; i >= 0; i--) {
            GenericPlacement<K, E> placement = firsts.get(i);
            if (!sink.containsEntry(placement.entry())) {
                sink.insertFirst(placement.entry());
            }
        }

        List<GenericPlacement<K, E>> pending = new ArrayList<>(anchored);
        Map<K, K> afterTailKey = new java.util.HashMap<>();

        boolean progress = true;
        while (progress && !pending.isEmpty()) {
            progress = false;
            Iterator<GenericPlacement<K, E>> iterator = pending.iterator();
            while (iterator.hasNext()) {
                GenericPlacement<K, E> placement = iterator.next();
                if (sink.containsEntry(placement.entry())) {
                    iterator.remove();
                    continue;
                }
                K anchorKey = placement.anchorKey();
                if (anchorKey == null) {
                    iterator.remove();
                    continue;
                }
                K lookupKey = placement.kind() == PlacementKind.AFTER
                    ? afterTailKey.getOrDefault(anchorKey, anchorKey)
                    : anchorKey;
                E matched = sink.findByKey(lookupKey);
                if (matched == null) {
                    continue;
                }
                if (placement.kind() == PlacementKind.BEFORE) {
                    sink.insertBefore(matched, placement.entry());
                } else {
                    sink.insertAfter(matched, placement.entry());
                    afterTailKey.put(anchorKey, placement.entryKey());
                }
                iterator.remove();
                progress = true;
            }
        }

        List<GenericPlacement<K, E>> unresolved = List.copyOf(pending);
        for (GenericPlacement<K, E> placement : pending) {
            if (!sink.containsEntry(placement.entry())) {
                sink.append(placement.entry());
            }
        }
        return unresolved;
    }

    private static boolean containsInTab(
        BuildCreativeModeTabContentsEvent event,
        ItemStack stack,
        CreativeModeTab.TabVisibility visibility
    ) {
        var entries = visibility == CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY
            ? event.getSearchEntries()
            : event.getParentEntries();
        for (ItemStack existing : entries) {
            if (ItemStack.isSameItemSameComponents(existing, stack)) {
                return true;
            }
        }
        return false;
    }

    private static @Nullable ItemStack findMatching(
        BuildCreativeModeTabContentsEvent event,
        ItemStack reference,
        Item anchorItem,
        CreativeModeTab.TabVisibility visibility
    ) {
        var entries = visibility == CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY
            ? event.getSearchEntries()
            : event.getParentEntries();
        ItemStack itemFallback = null;
        for (ItemStack existing : entries) {
            if (ItemStack.isSameItemSameComponents(existing, reference)) {
                return existing;
            }
            if (itemFallback == null && existing.is(anchorItem)) {
                itemFallback = existing;
            }
        }
        return itemFallback;
    }
}
