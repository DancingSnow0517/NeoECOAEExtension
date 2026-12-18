package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchDispatchRequest;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ECOExecutionRuntime;
import cn.dancingsnow.neoecoae.grid.crafting.execution.job.ExecutingCraftingJob;
import net.minecraft.world.level.Level;

/** One candidate and its resolved, still-virtual input set for provider dispatch. */
public record ECOCraftingDispatchRequest(
        ExecutingCraftingJob job,
        ECOExecutionRuntime.DispatchCandidate candidate,
        IPatternDetails pattern,
        KeyCounter[] inputs,
        KeyCounter outputs,
        KeyCounter remainders,
        long allowedCrafts,
        ListCraftingInventory inventory,
        Level level
) {

    ECOCraftingDispatchRequest limitedTo(long limit) {
        return allowedCrafts <= limit
                ? this
                : new ECOCraftingDispatchRequest(
                        job,
                        candidate,
                        pattern,
                        inputs,
                        outputs,
                        remainders,
                        limit,
                        inventory,
                        level
                );
    }

    ECOCraftingDispatchRequest forPush(IPatternDetails executionPattern, ECOBatchDispatchRequest batch) {
        return new ECOCraftingDispatchRequest(
                job,
                candidate,
                executionPattern,
                batch.inputCounters(),
                batch.outputCounter(),
                batch.remainderCounter(),
                batch.craftCount(),
                inventory,
                level
        );
    }
}
