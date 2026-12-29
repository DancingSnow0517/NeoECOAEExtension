package cn.dancingsnow.neoecoae.integration.ae2ltpp;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi;
import com.mojang.logging.LogUtils;
import com.moakiee.thunderbolt.api.crafting.batch.IBatchCraftingProvider;
import org.jetbrains.annotations.Nullable;

/** Packaged providers advertise capacity per pattern and tick, including disk-backed subclasses. */
public final class ECOPackagedPatternBatch {
    private static final String LOGIC = "com.moakiee.ae2lt.packaged.logic.PackagedPatternProviderLogic";

    private ECOPackagedPatternBatch() {}

    public static @Nullable ECOProcessingBatch open(ICraftingProvider provider, IPatternDetails pattern) {
        if (!ThunderboltApi.isInstance(ThunderboltApi.BATCH_PROVIDER, provider)
                || !ProcessingReflection.is(provider, LOGIC)) {
            return null;
        }
        return Session.open(provider, pattern);
    }

    // Only resolve Thunderbolt when the optional packaged provider is present.
    private record Session(IBatchCraftingProvider provider, long capacity) implements ECOProcessingBatch {
        static @Nullable Session open(ICraftingProvider provider, IPatternDetails pattern) {
            if (!(provider instanceof IBatchCraftingProvider batch)) {
                return null;
            }

            long capacity;
            try {
                capacity = batch.getBatchCapacity(pattern);
            } catch (RuntimeException | LinkageError unavailable) {
                LogUtils.getLogger().debug("Cannot inspect packaged pattern capacity", unavailable);
                return new Session(batch, 0L);
            }
            // One selects ordinary pushPattern (locks and single-only adapters). Zero must wait.
            return capacity == 1L ? null : new Session(batch, capacity);
        }

        @Override
        public long inspect(IPatternDetails pattern, KeyCounter[] inputs, long requested) {
            return Math.min(requested, capacity);
        }

        @Override
        public long submit(IPatternDetails pattern, KeyCounter[] inputs, long copies) {
            return provider.pushBatch(pattern, inputs, copies);
        }
    }
}
