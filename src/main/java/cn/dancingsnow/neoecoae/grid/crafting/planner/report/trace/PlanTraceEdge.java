package cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.math.BigInteger;
import org.jetbrains.annotations.Nullable;

public record PlanTraceEdge(AEKey from, AEKey to, long amount, BigInteger exactAmount,
        @Nullable IPatternDetails pattern, PlannerAmount amountPerPattern) {
    public PlanTraceEdge(AEKey from, AEKey to, long amount, BigInteger exactAmount) {
        this(from, to, amount, exactAmount, null, PlannerAmount.of(exactAmount));
    }

    public PlanTraceEdge(AEKey from, AEKey to, long amount) {
        this(from, to, amount, BigInteger.valueOf(amount));
    }
}
