package cn.dancingsnow.neoecoae.integration.ae2_gvt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.pattern.AEProcessingPattern;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize.ECOBatchMaterializer;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import net.minecraft.core.Direction;

/** Newer gravity factories accept whole orders, unlike the older inventory-only factory. */
public final class GravityFactoryDispatch {
    private GravityFactoryDispatch() {}

    /** Implemented by the version-gated factory mixin only when whole orders are supported. */
    public interface WholeOrderMachine {}

    public static boolean supports(ICraftingMachine machine, IPatternDetails pattern) {
        // Other machine callbacks can mean one execution rather than one complete material batch.
        return machine instanceof WholeOrderMachine
                && pattern != null && pattern.getClass() == AEProcessingPattern.class;
    }

    /** No inventory fallback. A true native receipt owns exactly the offered number of encoded pattern copies. */
    public static boolean push(ICraftingMachine machine, IPatternDetails pattern, KeyCounter[] oneCopy,
            int copies, Direction face) {
        var scaled = new ECOProcessingExecutionPattern(pattern, copies);
        KeyCounter[] totals;
        try {
            if (scaled.getOutputs().isEmpty()) return false;
            totals = ECOBatchMaterializer.scaleCounters(oneCopy, copies);
            // The factory sums keys across holders with Long::sum. Reject overflow before its first mutation.
            var sums = new KeyCounter();
            for (var holder : totals) for (var entry : holder) {
                if (entry.getLongValue() <= 0) return false;
                sums.set(entry.getKey(), Math.addExact(sums.get(entry.getKey()), entry.getLongValue()));
            }
        } catch (ArithmeticException | IllegalArgumentException unrepresentable) {
            return false;
        }
        // Never translate an exception from the physical call into a rejection: ownership is then indeterminate.
        return machine.pushPattern(scaled, totals, face);
    }
}
