package cn.dancingsnow.neoecoae.crafting.execution;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.crafting.execution.batch.ECOBatchDispatchRequest;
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
