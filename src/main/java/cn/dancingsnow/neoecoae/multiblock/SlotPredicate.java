package cn.dancingsnow.neoecoae.multiblock;

/**
 * Pure matching and build-target rule for a single slot in a {@link StructureSpec}.
 *
 * @param <T> block-state representation (e.g. {@code BlockState} in production, {@code String} in pure unit tests)
 */
public interface SlotPredicate<T> {
    /** Returns whether an existing world state satisfies this slot for structure formation and reuse. */
    boolean matches(T state);

    /** Returns whether an existing world state satisfies this slot in the given world orientation. */
    default boolean matches(T state, StructureOrientation orientation) {
        return matches(state);
    }

    /** Canonical local-space target state to place when auto-building this slot. */
    T targetState();

    /**
     * Returns whether auto-building this slot is allowed to replace a non-matching existing block in place
     * (for example upgrading a casing to a smart cooling module or network switch).
     */
    default boolean canUpgradeFrom(T existingState) {
        return false;
    }

    /** Transforms this rule's target state into world space for the given orientation. */
    default T transformTarget(StructureOrientation orientation) {
        return targetState();
    }
}
