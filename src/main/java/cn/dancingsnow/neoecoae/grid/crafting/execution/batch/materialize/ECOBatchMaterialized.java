package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import java.util.Objects;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchExecutionView;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOPatternIdentity;

/** One-shot materialized dispatch attempt. It cannot be reused after commit or rollback. */
public final class ECOBatchMaterialized {
    private final ECOPatternIdentity identity;
    private final IPatternDetails originalPattern;
    private final long craftCount;
    private final KeyCounter[] inputCounters;
    private final KeyCounter outputCounter;
    private final KeyCounter remainderCounter;
    private final ECOBatchInputLease inputLease;
    private final ECOBatchExecutionView executionView;
    private final ECOBatchInputScaling inputScaling;
    private boolean settled;

    public ECOBatchMaterialized(ECOPatternIdentity identity, long craftCount, KeyCounter[] inputCounters,
            KeyCounter outputCounter, KeyCounter remainderCounter, ECOBatchInputLease inputLease,
            ECOBatchExecutionView executionView) {
        this(identity, craftCount, inputCounters, outputCounter, remainderCounter, inputLease,
                executionView, ECOBatchInputScaling.LINEAR);
    }

    public ECOBatchMaterialized(ECOPatternIdentity identity, long craftCount, KeyCounter[] inputCounters,
            KeyCounter outputCounter, KeyCounter remainderCounter, ECOBatchInputLease inputLease,
            ECOBatchExecutionView executionView, ECOBatchInputScaling inputScaling) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.originalPattern = identity.originalPattern();
        this.craftCount = craftCount;
        this.inputCounters = inputCounters;
        this.outputCounter = outputCounter;
        this.remainderCounter = remainderCounter;
        this.inputLease = Objects.requireNonNull(inputLease, "inputLease");
        this.executionView = Objects.requireNonNull(executionView, "executionView");
        this.inputScaling = Objects.requireNonNull(inputScaling, "inputScaling");
    }

    public ECOPatternIdentity identity() { return identity; }
    public IPatternDetails originalPattern() { return originalPattern; }
    public long craftCount() { return craftCount; }
    public KeyCounter[] inputCounters() { ensureOpen(); return inputCounters; }
    public KeyCounter outputCounter() { ensureOpen(); return outputCounter; }
    public KeyCounter remainderCounter() { ensureOpen(); return remainderCounter; }
    public ECOBatchInputLease inputLease() { ensureOpen(); return inputLease; }
    public ECOBatchExecutionView executionView() { ensureOpen(); return executionView; }

    public void commit() {
        ensureOpen();
        inputLease.commit();
        settled = true;
    }

    public void commitLinear(long accepted) {
        ensureOpen();
        inputLease.commitScaled(accepted, craftCount, inputScaling);
        settled = true;
    }

    public void rollback() {
        if (settled) return;
        inputLease.rollback();
        settled = true;
    }

    private void ensureOpen() {
        if (settled) throw new IllegalStateException("Materialized batch is already settled");
    }
}
