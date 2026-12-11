package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.integration.common.ECOMolecularBatchVerification;
import com.moakiee.ae2lt.blockentity.MatrixPatternStorageBlockEntity;

/**
 * Hands a whole ECO task slice to the matter-warping matrix in one call. Without it an ECO CPU feeds the
 * matrix one copy per provider call, which spends the matrix's per-tick call quota long before its threads.
 */
public final class ECOAe2LtMatrixFastPath {
    private ECOAe2LtMatrixFastPath() {
    }

    public static void register() {
        ECOParallelCraftingProviders.registerFastPath(MatrixPatternStorageBlockEntity.class,
            ECOAe2LtMatrixFastPath::adapt);
    }

    private static ECOFastPathDispatchProvider adapt(MatrixPatternStorageBlockEntity storage) {
        return context -> {
            var pattern = context.pattern();
            if (!(pattern instanceof IMolecularAssemblerSupportedPattern) || storage.isBusy()
                    || !storage.hasPattern(pattern) || !context.containerItems().isEmpty()
                    || !ECOMolecularBatchVerification.matchesOneCopy(context)) return null;
            long capacity = storage.getBatchCapacity(pattern);
            if (capacity <= 0L) return null;
            return new ECOFastPathDispatchProvider.Preparation(capacity, null, false, batch -> {
                long requested = batch.craftCount();
                long leftover;
                try {
                    // The matrix copies one-copy inputs per accepted copy; ECO has already debited the batch.
                    leftover = storage.pushBatch(pattern, context.inputCounters(), requested);
                } catch (RuntimeException failure) {
                    throw new ECOIndeterminateBatchException("AE2LT matrix acceptance is unknown", failure);
                }
                if (leftover == requested) return false;
                if (leftover != 0L) {
                    throw new ECOIndeterminateBatchException("AE2LT matrix accepted "
                        + (requested - leftover) + " of " + requested + " copies", null);
                }
                return true;
            });
        };
    }
}
