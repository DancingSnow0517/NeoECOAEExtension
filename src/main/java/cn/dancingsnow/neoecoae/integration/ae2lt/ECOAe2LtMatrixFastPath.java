package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.networking.crafting.ICraftingProvider;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.crafting.execution.ECOCraftingDispatchRequest;
import cn.dancingsnow.neoecoae.integration.common.ECOMolecularBatchVerification;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import com.moakiee.ae2lt.blockentity.MatrixPatternStorageBlockEntity;
import org.jetbrains.annotations.Nullable;

/** Matrix inputs are a single-copy template. The returned remainder determines the CPU's actual debit. */
public final class ECOAe2LtMatrixFastPath {
    private ECOAe2LtMatrixFastPath() {
    }

    public static void register() {
        ECOParallelCraftingProviders.registerFastPath(MatrixPatternStorageBlockEntity.class, Matrix::new);
    }

    public static @Nullable ECOProcessingBatch verifiedBatch(
            ICraftingProvider provider,
            ECOCraftingDispatchRequest request
    ) {
        if (!(provider instanceof MatrixPatternStorageBlockEntity storage)) {
            return null;
        }
        try {
            var context = ECOBatchDispatchContext.create(
                    request.pattern(), request.inputs(), request.outputs(), request.remainders(),
                    request.level(), null
            );
            return supports(storage, context) ? new ECOAe2LtCallbacks.ProviderBatch(storage) : null;
        } catch (RuntimeException unavailable) {
            // Verification is read-only. A recipe without a one-copy proof can still use ordinary dispatch.
            return null;
        }
    }

    private static boolean supports(MatrixPatternStorageBlockEntity storage, ECOBatchDispatchContext context) {
        var pattern = context.pattern();
        return pattern instanceof IMolecularAssemblerSupportedPattern
                && pattern.getDefinition() != null
                && !storage.isBusy() && storage.hasPattern(pattern)
                && context.containerItems().isEmpty()
                && ECOMolecularBatchVerification.matchesOneCopy(context);
    }

    private record Matrix(MatrixPatternStorageBlockEntity storage) implements ECOFastPathDispatchProvider {
        @Override
        public @Nullable Preparation eco$prepareFastPath(ECOBatchDispatchContext context) {
            if (!supports(storage, context) || storage.getBatchCapacity(context.pattern()) <= 0) {
                return null;
            }
            // The public boolean contract can only express an indivisible offer. ECO uses verifiedBatch above.
            return new Preparation(1L, null, false, batch -> {
                var inputs = context.inputCounters();
                try {
                    long remaining = storage.pushBatch(context.pattern(), inputs, 1L);
                    if (remaining < 0 || remaining > 1) {
                        throw new IllegalStateException("Invalid matrix remainder: " + remaining);
                    }
                    return remaining == 0;
                } catch (RuntimeException failure) {
                    throw new ECOIndeterminateBatchException("AE2LT matrix acceptance is unknown", failure);
                }
            });
        }
    }
}
