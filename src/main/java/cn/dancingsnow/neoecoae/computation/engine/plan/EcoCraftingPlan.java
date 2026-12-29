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
 * and rich cycle/seed metadata for the custom ECO confirmation UI and ECO Computation CPUs.</p>
 */
public final class EcoCraftingPlan implements ICraftingPlan {
    public record CycleRole(
        boolean selfAmplifying,
        boolean isSeed,
        long cycleRuns,
        long cycleOutputAmount,
        int stageOrder
    ) {
    }

    private final GenericStack finalOutput;
    private final long bytes;
    private final boolean simulation;
    private final boolean multiplePaths;
    private final KeyCounter usedItems;
    private final KeyCounter emittedItems;
    private final KeyCounter missingItems;
    private final Map<IPatternDetails, Long> patternTimes;
    private final @Nullable CompiledExecutionPlan<AEKey, IPatternDetails> executionPlan;
    private final PlanResult.Status status;
    private final long requestedAmount;
    private final long planningTimeNanos;
    private final Map<AEKey, Long> borrowedSeeds;
    private final Map<AEKey, Long> returnableSeeds;
    private final Map<AEKey, CycleRole> cycleRoles;
    private final Map<AEKey, Integer> stageByKey;
    private final int cycleTaskCount;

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
        this(
            finalOutput,
            bytes,
            simulation,
            multiplePaths,
            usedItems,
            emittedItems,
            missingItems,
            patternTimes,
            executionPlan,
            simulation ? PlanResult.Status.MISSING_ITEMS : PlanResult.Status.SOLVED,
            finalOutput.amount(),
            0L,
            Map.of(),
            executionPlan != null ? executionPlan.returnableSeeds() : Map.of(),
            Map.of(),
            Map.of(),
            0
        );
    }

    public EcoCraftingPlan(
        GenericStack finalOutput,
        long bytes,
        boolean simulation,
        boolean multiplePaths,
        KeyCounter usedItems,
        KeyCounter emittedItems,
        KeyCounter missingItems,
        Map<IPatternDetails, Long> patternTimes,
        @Nullable CompiledExecutionPlan<AEKey, IPatternDetails> executionPlan,
        PlanResult.Status status,
        long requestedAmount,
        long planningTimeNanos,
        Map<AEKey, Long> borrowedSeeds,
        Map<AEKey, Long> returnableSeeds,
        Map<AEKey, CycleRole> cycleRoles,
        Map<AEKey, Integer> stageByKey,
        int cycleTaskCount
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
        this.status = status;
        this.requestedAmount = Math.max(1L, requestedAmount);
        this.planningTimeNanos = Math.max(0L, planningTimeNanos);
        this.borrowedSeeds = Collections.unmodifiableMap(new LinkedHashMap<>(borrowedSeeds));
        this.returnableSeeds = Collections.unmodifiableMap(new LinkedHashMap<>(returnableSeeds));
        this.cycleRoles = Collections.unmodifiableMap(new LinkedHashMap<>(cycleRoles));
        this.stageByKey = Collections.unmodifiableMap(new LinkedHashMap<>(stageByKey));
        this.cycleTaskCount = Math.max(0, cycleTaskCount);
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

    public PlanResult.Status status() {
        return status;
    }

    public long requestedAmount() {
        return requestedAmount;
    }

    public long planningTimeNanos() {
        return planningTimeNanos;
    }

    public Map<AEKey, Long> borrowedSeeds() {
        return borrowedSeeds;
    }

    public boolean hasBorrowedSeeds() {
        return !borrowedSeeds.isEmpty();
    }

    public Map<AEKey, Long> returnableSeeds() {
        return returnableSeeds;
    }

    public Map<AEKey, CycleRole> cycleRoles() {
        return cycleRoles;
    }

    public Map<AEKey, Integer> stageByKey() {
        return stageByKey;
    }

    public int cycleTaskCount() {
        return cycleTaskCount;
    }
}
