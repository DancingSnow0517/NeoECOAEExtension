package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize;

import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchDispatchRequest;
import java.util.Objects;

/** One-shot materialized dispatch attempt. It cannot be reused after commit or rollback. */
public final class ECOBatchMaterialized {
    private final ECOBatchDispatchRequest request;
    private final ECOBatchInputLease inputLease;
    private boolean settled;

    ECOBatchMaterialized(ECOBatchDispatchRequest request, ECOBatchInputLease inputLease) {
        this.request = Objects.requireNonNull(request, "request");
        this.inputLease = Objects.requireNonNull(inputLease, "inputLease");
    }

    public ECOBatchDispatchRequest request() {
        ensureOpen();
        return request;
    }

    public void commit() {
        ensureOpen();
        inputLease.commit();
        settled = true;
    }

    public void commitLinear(long accepted) {
        ensureOpen();
        inputLease.commitLinear(accepted, request.craftCount());
        settled = true;
    }

    public void rollback() {
        if (settled) {
            return;
        }
        inputLease.rollback();
        settled = true;
    }

    private void ensureOpen() {
        if (settled) {
            throw new IllegalStateException("Materialized batch is already settled");
        }
    }
}
