package cn.dancingsnow.neoecoae.api.me.provider;

import java.util.List;
import java.util.ArrayList;
import java.util.Objects;
import java.util.UUID;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.classify.ECORecipeClassifier;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOExtractedPatternExecution;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Internal concrete input/output contract for one complete pattern copy, never batch totals. */
public final class ECOBatchDispatchContext {
    private final IPatternDetails pattern;
    private final List<List<GenericStack>> inputs;
    private final List<GenericStack> outputs;
    private final List<GenericStack> containerItems;
    private final Level level;
    @Nullable
    private final UUID craftingJobId;
    private final List<GenericStack> inputItems;
    private final KeyCounter outputCounter;
    private final KeyCounter containerCounter;
    @Nullable
    private ECOExtractedPatternExecution execution;

    public ECOBatchDispatchContext(IPatternDetails pattern, List<List<GenericStack>> inputs,
            List<GenericStack> outputs, List<GenericStack> containerItems, Level level,
            @Nullable UUID craftingJobId) {
        this.pattern = Objects.requireNonNull(pattern);
        this.inputs = inputs;
        this.outputs = outputs;
        this.containerItems = containerItems;
        this.level = level;
        this.craftingJobId = craftingJobId;
        var totalInputs = new KeyCounter();
        for (var slot : this.inputs) {
            addChecked(totalInputs, slot);
        }
        this.inputItems = ECOFastPathStacks.copyCounter(totalInputs);
        // Retain checked counters for execution instead of discarding validation work.
        this.outputCounter = counter(this.outputs);
        this.containerCounter = counter(this.containerItems);
    }

    public IPatternDetails pattern() { return pattern; }
    public List<List<GenericStack>> inputs() { return inputs; }
    public List<GenericStack> outputs() { return outputs; }
    public List<GenericStack> containerItems() { return containerItems; }
    public Level level() { return level; }
    public @Nullable UUID craftingJobId() { return craftingJobId; }

    public static ECOBatchDispatchContext create(IPatternDetails pattern, KeyCounter[] inputs,
            KeyCounter outputs, KeyCounter containers, Level level, @Nullable UUID jobId) {
        var inputSnapshots = new ArrayList<List<GenericStack>>(inputs.length);
        for (var input : inputs) inputSnapshots.add(ECOFastPathStacks.copyCounter(input));
        return new ECOBatchDispatchContext(pattern, inputSnapshots,
            ECOFastPathStacks.copyCounter(outputs), ECOFastPathStacks.copyCounter(containers), level, jobId);
    }

    public KeyCounter[] inputCounters() {
        var counters = new KeyCounter[inputs.size()];
        for (int slot = 0; slot < counters.length; slot++) counters[slot] = counter(inputs.get(slot));
        return counters;
    }

    public List<GenericStack> inputItems() {
        return inputItems;
    }

    public ECOExtractedPatternExecution execution() {
        // Capacity probing and commit share one synchronous server-thread dispatch.
        var result = execution;
        if (result == null) {
            result = ECOExtractedPatternExecution.create(pattern, inputCounters(), outputCounter,
                containerCounter, level);
            execution = result;
        }
        return result;
    }

    /** True when this copy has no durability or reusable-component state, so a batch scales its plain vector. */
    public boolean isNormalRecipe() {
        return execution().fastPathType() == ECORecipeClassifier.Type.NORMAL;
    }

    private static KeyCounter counter(List<GenericStack> stacks) {
        var counter = new KeyCounter();
        addChecked(counter, stacks);
        return counter;
    }

    private static void addChecked(KeyCounter counter, List<GenericStack> stacks) {
        for (var stack : stacks) {
            if (stack.amount() <= 0) throw new IllegalArgumentException("Non-positive per-copy amount");
            Math.addExact(counter.get(stack.what()), stack.amount());
            counter.add(stack.what(), stack.amount());
        }
    }
}
