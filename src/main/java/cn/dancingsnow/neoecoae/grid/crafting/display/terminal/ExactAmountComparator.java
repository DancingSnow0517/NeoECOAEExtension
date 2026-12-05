package cn.dancingsnow.neoecoae.grid.crafting.display.terminal;

import appeng.menu.me.common.GridInventoryEntry;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.util.Comparator;

/** Compares displayed units without narrowing exact counts to long or double. */
public final class ExactAmountComparator {
    private ExactAmountComparator() {}

    public static Comparator<GridInventoryEntry> ascending(int containerId) {
        return (left, right) -> {
            var leftExact = ExactAmountClientCache.get(containerId, left.getWhat());
            var rightExact = ExactAmountClientCache.get(containerId, right.getWhat());
            boolean leftInfinite = leftExact != null && leftExact.infinite();
            boolean rightInfinite = rightExact != null && rightExact.infinite();
            if (leftInfinite || rightInfinite) {
                return Boolean.compare(leftInfinite, rightInfinite);
            }
            PlannerAmount leftAmount = leftExact == null
                ? PlannerAmount.of(left.getStoredAmount()) : leftExact.quantity();
            PlannerAmount rightAmount = rightExact == null
                ? PlannerAmount.of(right.getStoredAmount()) : rightExact.quantity();
            // Cross-multiplication preserves fractional units (e.g. fluid buckets).
            return leftAmount.multiply(right.getWhat().getAmountPerUnit())
                .compareTo(rightAmount.multiply(left.getWhat().getAmountPerUnit()));
        };
    }
}
