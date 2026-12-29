package cn.dancingsnow.neoecoae.api.storage;

/** Priority rules shared by storage hosts and addon drives. */
public final class StoragePriority {
    private StoragePriority() {}

    /**
     * Applies the legacy bulk cell rule. A marked cell gains one level, up to {@link Integer#MAX_VALUE}.
     * The infinite storage view uses {@code false}, which caps the priority at {@code Integer.MAX_VALUE - 1}.
     * Use {@link #mountPriority(int, int)} for cells with a configured offset.
     */
    public static int mountPriority(int hostPriority, boolean markedBulk) {
        return markedBulk ? adjust(hostPriority, 1) : Math.min(hostPriority, Integer.MAX_VALUE - 1);
    }

    /** Adds a cell-local offset to the host baseline, with integer saturation. */
    public static int mountPriority(int hostPriority, int cellPriority) {
        return adjust(hostPriority, cellPriority);
    }

    public static int adjust(int current, int delta) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, (long) current + delta));
    }
}
