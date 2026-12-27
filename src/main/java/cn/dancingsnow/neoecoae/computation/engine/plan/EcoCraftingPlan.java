package cn.dancingsnow.neoecoae.computation.engine.plan;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * AE2 {@link ICraftingPlan} implementation produced by {@link Ae2CraftingPlannerBridge}.
 *
 * <p>Exposes full AE2-compatible plan summaries ({@link #usedItems()}, {@link #emittedItems()},
 * {@link #missingItems()}, {@link #patternTimes()}, {@link #bytes()}) for native AE2 confirmation
 * screens and vanilla CPUs, while also attaching the stage-ordered {@link CompiledExecutionPlan}
 * so ECO Computation CPUs execute with reactive wave streaming and batch dispatch.</p>
 */
public final class EcoCraftingPlan implements ICraftingPlan {
    private final GenericStack finalOutput;
    private final long bytes;
    private final boolean simulation;
    private final boolean multiplePaths;
    private final KeyCounter usedItems;
    private final KeyCounter emittedItems;
    private final KeyCounter missingItems;
    private final Map<IPatternDetails, Long> patternTimes;
    private final @Nullable CompiledExecutionPlan<AEKey, IPatternDetails> executionPlan;

    public EcoCraftingPlan(
        GenericStack finalOutput,
        long bytes,
        boolean simulation,
        boolean multiplePaths,
        KeyCounter usedItems,
        KeyCounter emittedItems,
        KeyCounter missingItems,
        Map<IPatternDetails, Long> patternTimes,
        @Nullable CompiledExecutionPlan<AEKey, IPatternDetails> executionPlan
    ) {
        this.finalOutput = finalOutput;
        this.bytes = Math.max(0L, bytes);
        this.simulation = simulation;
        this.multiplePaths = multiplePaths;
        this.usedItems = usedItems;
        this.emittedItems = emittedItems;
        this.missingItems = missingItems;
        this.patternTimes = Collections.unmodifiableMap(new LinkedHashMap<>(patternTimes));
        this.executionPlan = executionPlan;
    }

    @Override
    public GenericStack finalOutput() {
        return finalOutput;
    }

    @Override
    public long bytes() {
        return bytes;
    }

    @Override
    public boolean simulation() {
        return simulation;
    }

    @Override
    public boolean multiplePaths() {
        return multiplePaths;
    }

    @Override
    public KeyCounter usedItems() {
        return usedItems;
    }

    @Override
    public KeyCounter emittedItems() {
        return emittedItems;
    }

    @Override
    public KeyCounter missingItems() {
        return missingItems;
    }

    @Override
    public Map<IPatternDetails, Long> patternTimes() {
        return patternTimes;
    }

    public @Nullable CompiledExecutionPlan<AEKey, IPatternDetails> executionPlan() {
        return executionPlan;
    }
}
