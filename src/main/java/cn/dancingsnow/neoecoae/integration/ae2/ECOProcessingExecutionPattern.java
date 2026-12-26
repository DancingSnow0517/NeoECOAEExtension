package cn.dancingsnow.neoecoae.integration.ae2;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.pattern.AEProcessingPattern;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOPatternWrappers;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;
import java.util.ArrayList;
import java.util.function.Predicate;
import net.minecraft.world.level.Level;

/** An execution-only view. The multiplier is chosen by ECO, never by provider settings. */
public final class ECOProcessingExecutionPattern implements IPatternDetails, ECOPatternWrappers.Wrapper {
    private final IPatternDetails original;
    private final long copies;
    private final ECOBatchInputScaling inputScaling;
    private long targetCopies;
    private long retryCopies;
    private boolean machineRejected;

    public ECOProcessingExecutionPattern(IPatternDetails original, long copies) {
        this(original, copies, ECOBatchInputScaling.LINEAR);
    }

    public ECOProcessingExecutionPattern(IPatternDetails original, long copies, ECOBatchInputScaling inputScaling) {
        if (copies < 1) throw new IllegalArgumentException("Non-positive batch");
        this.original = original;
        this.copies = copies;
        this.inputScaling = inputScaling;
    }

    public static boolean hasMultipleItems(KeyCounter[] inputs) {
        boolean found = false;
        for (var input : inputs) {
            for (var entry : input) {
                if (entry.getKey() instanceof AEItemKey && entry.getLongValue() > 0) {
                    if (found) {
                        return true;
                    }
                    found = true;
                }
            }
        }
        return false;
    }

    /** Keep the original pattern visible to machines even when a one-copy retry needs joint slot checks. */
    public IPatternDetails patternForPush() {
        return copies == 1 ? original : this;
    }

    public boolean simulateTarget(KeyCounter[] totals, Predicate<KeyCounter[]> acceptsAll) {
        targetCopies = copies;
        if (!hasMultipleItems(totals)) {
            return finishTarget(acceptsAll.test(totals), false);
        }

        var ordered = totals;
        if (needsEmissionOrder(totals.length)) {
            // Keep the aggregate check for stores without slots before replaying repeated keys in emission order.
            boolean accepted = acceptsAll.test(totals);
            if (!accepted || targetCopies < copies) {
                return finishTarget(accepted, false);
            }
            ordered = orderedInputs(totals);
        }

        try (var slots = new ECOItemSlotSimulation()) {
            boolean accepted = acceptsAll.test(ordered);
            return finishTarget(accepted, slots.encounteredSharedSlot());
        }
    }

    private boolean needsEmissionOrder(int inputCount) {
        if (original.getClass() != AEProcessingPattern.class) {
            return true;
        }

        // AE2 preserves first occurrence order. Empty positions alone do not require a second simulation.
        int occupied = 0;
        for (var stack : ((AEProcessingPattern) original).getSparseInputs()) {
            if (stack != null && ++occupied > inputCount) {
                return true;
            }
        }
        return false;
    }

    private KeyCounter[] orderedInputs(KeyCounter[] totals) {
        var ordered = new ArrayList<KeyCounter>(totals.length);
        pushInputsToExternalInventory(totals, (key, amount) -> {
            var input = new KeyCounter();
            input.add(key, amount);
            ordered.add(input);
        });
        return ordered.toArray(KeyCounter[]::new);
    }

    /** A zero insertion already stops AE2. Keep any tighter upper bound from earlier inputs for a retry. */
    public void observeSimulation(long requested, long inserted) {
        if (inserted == 0 || inserted >= requested) {
            return;
        }

        long available = requested % copies == 0 && requested >= copies
                ? Math.max(0L, inserted) / (requested / copies) : 0L;
        targetCopies = Math.min(targetCopies, available);
    }

    /** Never combine capacities from different sides. A retry goes through AE2 again. */
    private boolean finishTarget(boolean accepted, boolean sharedSlot) {
        long capacity = targetCopies;
        if (accepted && capacity == copies) {
            retryCopies = 0;
            return true;
        }

        if (!accepted && !sharedSlot) {
            return false;
        }
        if (sharedSlot && (capacity == 0 || capacity == copies)) {
            // Earlier inputs may have taken every free slot. Shrinking them can make the next input fit.
            capacity = copies / 2;
        }

        retryCopies = Math.max(retryCopies, capacity);
        return false;
    }

    public void recordMachineRejection() {
        machineRejected = true;
    }

    public long retryCopies() {
        return retryCopies(0L);
    }

    public long retryCopies(long lastAccepted) {
        if (retryCopies > 0) {
            return retryCopies;
        }

        if (!machineRejected) {
            return 1L;
        }

        // A boolean-only machine gives no capacity estimate. Retry the prior fit through AE2.
        return lastAccepted > 0 && lastAccepted < copies ? lastAccepted : copies / 2;
    }

    public IPatternDetails providerLookupPattern() { return original; }
    @Override public IPatternDetails ecoProviderPattern() { return original; }
    @Override public AEItemKey getDefinition() { return original.getDefinition(); }
    @Override public IInput[] getInputs() {
        var source = original.getInputs();
        var result = new IInput[source.length];
        for (int i = 0; i < source.length; i++) result[i] = new Input(source[i], copies, inputScaling);
        return result;
    }
    @Override public GenericStack[] getOutputs() {
        return ECOBatchCraftingHelper.multiply(original.getOutputs(), copies);
    }
    @Override public boolean supportsPushInputsToExternalInventory() { return true; }
    @Override public void pushInputsToExternalInventory(KeyCounter[] totals, PatternInputSink sink) {
        // Reconstruct a disposable one-copy input table and let the original pattern emit
        // its sparse order. Scaling the emitted amounts also preserves duplicate slots.
        var single = new KeyCounter[totals.length];
        for (int i = 0; i < totals.length; i++) {
            single[i] = new KeyCounter();
            for (var entry : totals[i]) {
                long multiplier = inputScaling.multiplier(entry.getKey(), copies);
                if (entry.getLongValue() % multiplier != 0) throw new IllegalArgumentException("Invalid scaled inputs");
                single[i].add(entry.getKey(), entry.getLongValue() / multiplier);
            }
        }
        // Validate the entire emission before the first physical insertion.
        var emissions = new ArrayList<GenericStack>();
        original.pushInputsToExternalInventory(single,
                (key, amount) -> emissions.add(new GenericStack(key,
                        Math.multiplyExact(amount, inputScaling.multiplier(key, copies)))));
        var expected = new KeyCounter();
        for (var counter : totals) expected.addAll(counter);
        for (var entry : emissions) expected.remove(entry.what(), entry.amount());
        expected.removeZeros();
        if (!expected.isEmpty()) throw new IllegalArgumentException("Pattern did not emit the complete batch");
        for (var entry : emissions) sink.pushInput(entry.what(), entry.amount());
    }
    @Override public boolean equals(Object other) {
        if (other instanceof ECOProcessingExecutionPattern p) {
            return original.equals(p.original) && copies == p.copies && inputScaling.equals(p.inputScaling);
        }
        // Provider catalogs may decode an equal physical pattern into a different object.
        return original.equals(other);
    }
    @Override public int hashCode() { return original.hashCode(); }
    private record Input(IInput original, long copies, ECOBatchInputScaling scaling) implements IInput {
        public GenericStack[] getPossibleInputs() { return original.getPossibleInputs(); }
        public long getMultiplier() {
            if (scaling == ECOBatchInputScaling.LINEAR) return Math.multiplyExact(original.getMultiplier(), copies);
            var possible = original.getPossibleInputs();
            long multiplier = possible.length == 0 ? copies : scaling.multiplier(possible[0].what(), copies);
            return Math.multiplyExact(original.getMultiplier(), multiplier);
        }
        public boolean isValid(AEKey key, Level level) { return original.isValid(key, level); }
        public AEKey getRemainingKey(AEKey key) { return original.getRemainingKey(key); }
    }
}
