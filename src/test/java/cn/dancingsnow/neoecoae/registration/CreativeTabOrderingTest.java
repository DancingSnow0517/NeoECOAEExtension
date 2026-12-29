package cn.dancingsnow.neoecoae.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.registration.CreativeTabOrdering.GenericPlacement;
import cn.dancingsnow.neoecoae.registration.CreativeTabOrdering.OrderedSink;
import cn.dancingsnow.neoecoae.registration.CreativeTabOrdering.PlacementKind;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class CreativeTabOrderingTest {
    private static final class ListSink implements OrderedSink<String, String> {
        private final List<String> entries;

        private ListSink(String... initial) {
            this.entries = new ArrayList<>(List.of(initial));
        }

        @Override
        public @Nullable String findByKey(String key) {
            return entries.contains(key) ? key : null;
        }

        @Override
        public boolean containsEntry(String entry) {
            return entries.contains(entry);
        }

        @Override
        public void insertFirst(String entry) {
            entries.addFirst(entry);
        }

        @Override
        public void insertBefore(String existingEntry, String newEntry) {
            int idx = entries.indexOf(existingEntry);
            if (idx < 0) {
                throw new IllegalArgumentException("Missing anchor: " + existingEntry);
            }
            entries.add(idx, newEntry);
        }

        @Override
        public void insertAfter(String existingEntry, String newEntry) {
            int idx = entries.indexOf(existingEntry);
            if (idx < 0) {
                throw new IllegalArgumentException("Missing anchor: " + existingEntry);
            }
            entries.add(idx + 1, newEntry);
        }

        @Override
        public void append(String entry) {
            entries.add(entry);
        }

        List<String> entries() {
            return List.copyOf(entries);
        }
    }

    @Test
    void preservesDeclarationOrderForMultipleAfterAndBeforeSharingAnchor() {
        ListSink sink = new ListSink("cell_16m", "cell_256m", "fluid_16m");
        List<GenericPlacement<String, String>> placements = List.of(
            new GenericPlacement<>(PlacementKind.AFTER, "cell_256m", "quantum_item", "quantum_item"),
            new GenericPlacement<>(PlacementKind.AFTER, "cell_256m", "singularity_item", "singularity_item"),
            new GenericPlacement<>(PlacementKind.BEFORE, "cell_16m", "housing_a", "housing_a"),
            new GenericPlacement<>(PlacementKind.BEFORE, "cell_16m", "housing_b", "housing_b")
        );

        List<GenericPlacement<String, String>> unresolved = CreativeTabOrdering.applyGeneric(sink, placements);

        assertTrue(unresolved.isEmpty());
        assertEquals(
            List.of("housing_a", "housing_b", "cell_16m", "cell_256m", "quantum_item", "singularity_item", "fluid_16m"),
            sink.entries()
        );
    }

    @Test
    void resolvesChainedAndForwardReferencedAnchorsAndFirstOrder() {
        ListSink sink = new ListSink("core", "storage");
        List<GenericPlacement<String, String>> placements = List.of(
            new GenericPlacement<>(PlacementKind.AFTER, "mid", "tail", "tail"),
            new GenericPlacement<>(PlacementKind.AFTER, "core", "mid", "mid"),
            new GenericPlacement<>(PlacementKind.FIRST, null, "banner_1", "banner_1"),
            new GenericPlacement<>(PlacementKind.FIRST, null, "banner_2", "banner_2")
        );

        List<GenericPlacement<String, String>> unresolved = CreativeTabOrdering.applyGeneric(sink, placements);

        assertTrue(unresolved.isEmpty());
        assertEquals(List.of("banner_1", "banner_2", "core", "mid", "tail", "storage"), sink.entries());
    }

    @Test
    void appendsGracefullyWhenAnchorIsMissingOrCyclic() {
        ListSink sink = new ListSink("base");
        List<GenericPlacement<String, String>> placements = List.of(
            new GenericPlacement<>(PlacementKind.AFTER, "absent_mod_item", "orphan", "orphan"),
            new GenericPlacement<>(PlacementKind.AFTER, "cycle_b", "cycle_a", "cycle_a"),
            new GenericPlacement<>(PlacementKind.AFTER, "cycle_a", "cycle_b", "cycle_b")
        );

        List<GenericPlacement<String, String>> unresolved = CreativeTabOrdering.applyGeneric(sink, placements);

        assertEquals(3, unresolved.size());
        assertEquals(List.of("base", "orphan", "cycle_a", "cycle_b"), sink.entries());
    }
}
