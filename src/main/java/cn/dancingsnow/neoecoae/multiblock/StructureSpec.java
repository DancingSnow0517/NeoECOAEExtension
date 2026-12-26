package cn.dancingsnow.neoecoae.multiblock;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Single authoritative structure specification driving both deterministic formation matching and auto-building.
 *
 * <p>All slot coordinates are expressed in controller-anchored local space where the controller sits at
 * {@link BlockPos#ZERO} facing {@link Direction#NORTH}. Supports both fixed-size structures
 * ({@code minRepeats == maxRepeats == 0}) and variable-length repeatable slices with optional shifted end-caps.
 */
public final class StructureSpec<T> {
    private final String id;
    private final MultiblockKind kind;
    private final int minRepeats;
    private final int maxRepeats;
    private final boolean mirrorable;
    private final List<Entry<T>> entries;

    private StructureSpec(
        String id,
        MultiblockKind kind,
        int minRepeats,
        int maxRepeats,
        boolean mirrorable,
        List<Entry<T>> entries
    ) {
        this.id = id;
        this.kind = kind;
        this.minRepeats = minRepeats;
        this.maxRepeats = maxRepeats;
        this.mirrorable = mirrorable;
        this.entries = List.copyOf(entries);
    }

    public static <T> Builder<T> builder(String id, MultiblockKind kind) {
        return new Builder<>(id, kind);
    }

    public String id() {
        return id;
    }

    public MultiblockKind kind() {
        return kind;
    }

    public int minRepeats() {
        return minRepeats;
    }

    public int maxRepeats() {
        return maxRepeats;
    }

    public boolean mirrorable() {
        return mirrorable;
    }

    /**
     * Derives an immutable variant spec replacing the rule on every slot matching {@code targetRole}
     * (for example creating a Smart Cooling or High-Energy Switch preset without duplicating coordinates).
     */
    public StructureSpec<T> withRoleRule(String variantId, SlotRole targetRole, SlotPredicate<T> replacementRule) {
        Objects.requireNonNull(variantId, "variantId");
        Objects.requireNonNull(targetRole, "targetRole");
        Objects.requireNonNull(replacementRule, "replacementRule");
        List<Entry<T>> next = new ArrayList<>(entries.size());
        for (Entry<T> entry : entries) {
            next.add(entry.withRoleRule(targetRole, replacementRule));
        }
        return new StructureSpec<>(variantId, kind, minRepeats, maxRepeats, mirrorable, next);
    }

    /**
     * Resolves all local slots for the requested repeat count, guaranteeing unique positions and a controller at
     * {@link BlockPos#ZERO}.
     */
    public List<StructureSlot<T>> resolveSlots(int repeats) {
        if (repeats < minRepeats || repeats > maxRepeats) {
            throw new IllegalArgumentException(
                "Invalid repeat count " + repeats + " for structure " + id
                    + " (expected " + minRepeats + ".." + maxRepeats + ")"
            );
        }
        Map<BlockPos, StructureSlot<T>> resolved = new LinkedHashMap<>();
        for (Entry<T> entry : entries) {
            entry.resolveInto(repeats, resolved);
        }
        StructureSlot<T> origin = resolved.get(BlockPos.ZERO);
        if (origin == null || !origin.controller()) {
            throw new IllegalStateException("Structure " + id + " must declare a controller slot at (0, 0, 0)");
        }
        return List.copyOf(resolved.values());
    }

    /**
     * Resolves all slots directly into oriented world positions and transformed canonical states, suitable for
     * populating virtual preview worlds such as LDLib2 {@code TrackedDummyWorld} or GuideME scenes.
     */
    public Map<BlockPos, T> resolveWorldStates(BlockPos origin, StructureOrientation orientation, int repeats) {
        return resolveWorldStates(origin, orientation, repeats, (slot, state) -> state);
    }

    /**
     * Resolves all slots into oriented world positions with an optional per-slot state decorator (for example,
     * toggling formed states, hiding casings, or cycling alternative blocks in preview scenes).
     */
    public Map<BlockPos, T> resolveWorldStates(
        BlockPos origin,
        StructureOrientation orientation,
        int repeats,
        BiFunction<StructureSlot<T>, T, T> stateDecorator
    ) {
        List<StructureSlot<T>> slots = resolveSlots(repeats);
        Map<BlockPos, T> result = new LinkedHashMap<>(slots.size());
        for (StructureSlot<T> slot : slots) {
            BlockPos worldPos = orientation.localToWorld(origin, slot.localPos());
            T state = stateDecorator.apply(slot, slot.rule().transformTarget(orientation));
            result.put(worldPos, state);
        }
        return Collections.unmodifiableMap(result);
    }

    private sealed interface Entry<T> permits FixedEntry, RepeatableEntry, ShiftedEntry {
        void resolveInto(int repeats, Map<BlockPos, StructureSlot<T>> out);

        Entry<T> withRoleRule(SlotRole targetRole, SlotPredicate<T> replacementRule);
    }

    private static <T> void putUnique(Map<BlockPos, StructureSlot<T>> out, StructureSlot<T> slot) {
        StructureSlot<T> previous = out.putIfAbsent(slot.localPos(), slot);
        if (previous != null) {
            throw new IllegalStateException("Duplicate structure slot at local pos " + slot.localPos());
        }
    }

    private record FixedEntry<T>(StructureSlot<T> slot) implements Entry<T> {
        @Override
        public void resolveInto(int repeats, Map<BlockPos, StructureSlot<T>> out) {
            putUnique(out, slot);
        }

        @Override
        public Entry<T> withRoleRule(SlotRole targetRole, SlotPredicate<T> replacementRule) {
            if (!slot.role().equals(targetRole)) {
                return this;
            }
            return new FixedEntry<>(new StructureSlot<>(slot.localPos(), slot.role(), replacementRule, slot.controller()));
        }
    }

    private record RepeatableEntry<T>(
        BlockPos start,
        Direction stepDirection,
        SlotRole role,
        SlotPredicate<T> rule
    ) implements Entry<T> {
        @Override
        public void resolveInto(int repeats, Map<BlockPos, StructureSlot<T>> out) {
            for (int i = 0; i < repeats; i++) {
                BlockPos pos = start.relative(stepDirection, i);
                putUnique(out, new StructureSlot<>(pos, role, rule, false));
            }
        }

        @Override
        public Entry<T> withRoleRule(SlotRole targetRole, SlotPredicate<T> replacementRule) {
            return role.equals(targetRole) ? new RepeatableEntry<>(start, stepDirection, role, replacementRule) : this;
        }
    }

    private record ShiftedEntry<T>(
        BlockPos base,
        Direction stepDirection,
        int offset,
        SlotRole role,
        SlotPredicate<T> rule
    ) implements Entry<T> {
        @Override
        public void resolveInto(int repeats, Map<BlockPos, StructureSlot<T>> out) {
            BlockPos pos = base.relative(stepDirection, repeats + offset);
            putUnique(out, new StructureSlot<>(pos, role, rule, false));
        }

        @Override
        public Entry<T> withRoleRule(SlotRole targetRole, SlotPredicate<T> replacementRule) {
            return role.equals(targetRole) ? new ShiftedEntry<>(base, stepDirection, offset, role, replacementRule) : this;
        }
    }

    public static final class Builder<T> {
        private final String id;
        private final MultiblockKind kind;
        private int minRepeats = 0;
        private int maxRepeats = 0;
        private boolean mirrorable = false;
        private final List<Entry<T>> entries = new ArrayList<>();

        private Builder(String id, MultiblockKind kind) {
            this.id = Objects.requireNonNull(id, "id");
            this.kind = Objects.requireNonNull(kind, "kind");
        }

        public Builder<T> repeats(int min, int max) {
            if (min < 0 || max < min) {
                throw new IllegalArgumentException("Invalid repeat bounds: " + min + ".." + max);
            }
            this.minRepeats = min;
            this.maxRepeats = max;
            return this;
        }

        public Builder<T> mirrorable(boolean mirrorable) {
            this.mirrorable = mirrorable;
            return this;
        }

        public Builder<T> controller(SlotPredicate<T> rule) {
            entries.add(new FixedEntry<>(new StructureSlot<>(BlockPos.ZERO, SlotRole.CONTROLLER, rule, true)));
            return this;
        }

        public Builder<T> slot(int x, int y, int z, SlotRole role, SlotPredicate<T> rule) {
            entries.add(new FixedEntry<>(new StructureSlot<>(new BlockPos(x, y, z), role, rule, false)));
            return this;
        }

        public Builder<T> repeatable(
            int startX,
            int startY,
            int startZ,
            Direction stepDirection,
            SlotRole role,
            SlotPredicate<T> rule
        ) {
            entries.add(new RepeatableEntry<>(
                new BlockPos(startX, startY, startZ),
                Objects.requireNonNull(stepDirection, "stepDirection"),
                role,
                rule
            ));
            return this;
        }

        public Builder<T> shifted(
            int baseX,
            int baseY,
            int baseZ,
            Direction stepDirection,
            int offset,
            SlotRole role,
            SlotPredicate<T> rule
        ) {
            entries.add(new ShiftedEntry<>(
                new BlockPos(baseX, baseY, baseZ),
                Objects.requireNonNull(stepDirection, "stepDirection"),
                offset,
                role,
                rule
            ));
            return this;
        }

        public StructureSpec<T> build() {
            StructureSpec<T> spec = new StructureSpec<>(id, kind, minRepeats, maxRepeats, mirrorable, entries);
            // Validate both boundary lengths eagerly so duplicate/missing controller errors fail fast.
            spec.resolveSlots(minRepeats);
            if (maxRepeats != minRepeats) {
                spec.resolveSlots(maxRepeats);
            }
            return spec;
        }
    }
}
