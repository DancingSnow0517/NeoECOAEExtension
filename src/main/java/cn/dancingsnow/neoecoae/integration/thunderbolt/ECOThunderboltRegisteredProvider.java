package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;
import com.moakiee.thunderbolt.api.crafting.batch.BatchJobView;
import com.moakiee.thunderbolt.api.crafting.batch.BatchProviderAdapters;
import com.moakiee.thunderbolt.api.crafting.batch.IBatchCraftingProvider;
import java.util.List;

/** Runs after Thunderbolt's native ECO and furnace adapters. The caller owns input and energy accounting. */
record ECOThunderboltRegisteredProvider(ICraftingProvider provider) implements IBatchCraftingProvider {
    static void register() {
        BatchProviderAdapters.register(NeoECOAE.id("registered_fast_path"), -200, (provider, pattern, job) -> {
            if (provider instanceof ECOFastPathDispatchProvider
                    || !ECOFastPathFacade.supportsNativeProvider(provider)) {
                return null;
            }
            return new ECOThunderboltRegisteredProvider(provider);
        });
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        return provider.getAvailablePatterns();
    }

    @Override
    public boolean isBusy() {
        return provider.isBusy();
    }

    @Override
    public long pushBatch(IPatternDetails pattern, KeyCounter[] oneCopy, long maxCraft) {
        return maxCraft;
    }

    @Override
    public long pushBatch(IPatternDetails pattern, KeyCounter[] oneCopy, long maxCraft, BatchJobView job) {
        if (maxCraft <= 0 || job == null || isBusy()) {
            return maxCraft;
        }

        var batch = ECOFastPathFacade.prepareAllocated(
                provider, pattern, oneCopy, maxCraft, job.level(), job.craftingId()
        );
        if (batch != null) {
            return batch.submit(ECOThunderboltBatchBridge.ALLOCATED_ENERGY)
                    ? maxCraft - batch.craftCount()
                    : maxCraft;
        }

        var inputs = ECOBatchInputScaling.LINEAR.scale(oneCopy, 1L);
        return ECOFastPathFacade.pushPatternForJob(provider, pattern, inputs, job.craftingId())
                ? maxCraft - 1
                : maxCraft;
    }
}
