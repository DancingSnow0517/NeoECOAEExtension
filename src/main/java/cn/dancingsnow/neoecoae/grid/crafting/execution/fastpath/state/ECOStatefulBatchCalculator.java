package cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.state;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.GenericStack;
import appeng.crafting.inv.ListCraftingInventory;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOExtractedPatternExecution;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOVerifiedFastPathRecipe;

/**
 * Calculates the physical material contract for a verified reusable/durability batch.
 *
 * <p>Unlike an ordinary linear batch, a stateful batch cannot multiply every first-craft input by the
 * requested craft count. The verified state model owns that calculation: an unlimited reusable crystal,
 * for example, is extracted once for the whole batch and returned once after it completes.</p>
 */
public final class ECOStatefulBatchCalculator {
    private final ECOVerifiedFastPathRecipe recipe;
    private final IPatternDetails pattern;

    private ECOStatefulBatchCalculator(ECOVerifiedFastPathRecipe recipe, IPatternDetails pattern) {
        this.pattern = pattern;
        this.recipe = recipe;
    }

    @Nullable
    public static ECOStatefulBatchCalculator create(
            @Nullable ECOVerifiedFastPathRecipe recipe, ECOExtractedPatternExecution execution) {
        if (recipe == null || recipe.reusableStateModel() == null || !recipe.isVerifiedFor(execution)) {
            return null;
        }
        return new ECOStatefulBatchCalculator(recipe, execution.details());
    }

    public long arithmeticBatchLimit() {
        long limit = recipe.statefulDispatchArithmeticBatchLimit();
        return fixedDurability() == null ? limit : Math.min(limit, ECODurabilityBatchModel.MAX_VERIFIED_USES);
    }

    @Nullable
    private ECODurabilityBatchModel fixedDurability() {
        if (recipe.reusableStateModel() instanceof ECOCombinedStateModel combined
                && combined.durability() instanceof ECODurabilityBatchModel durability) return durability;
        var durability = recipe.durabilityModel();
        return durability != null && !durability.supportsToolPool() ? durability : null;
    }

    public long maxCraftsFromInventory(ListCraftingInventory inventory, long requested) {
        var batch = prepareBatch(inventory, requested);
        return batch == null ? 0 : batch.craftCount();
    }

    @Nullable
    public BatchContract prepareBatch(ListCraftingInventory inventory, long requested) {
        long bounded = Math.min(Math.max(0L, requested), arithmeticBatchLimit());
        if (bounded <= 0L) return null;
        ECODurabilityBatchModel durability = recipe.durabilityModel();
        if (durability != null && durability.supportsToolPool()) {
            var batch =
                    durability.prepareToolPoolBatch(
                            inventory,
                            recipe.inputsPerCraft(),
                            recipe.remainingPerCraft(),
                            bounded,
                            pattern);
            return batch == null ? null
                : new BatchContract(batch.craftCount(), batch.inputs(), batch.remainders());
        }
        long crafts = ECOBatchCraftingHelper.maxBatchSizeFromBatchInputs(
            inventory, bounded, (java.util.function.LongFunction<List<GenericStack>>) recipe::batchInputs);
        var fixed = fixedDurability();
        return crafts <= 0L || fixed != null && !fixed.confirmsFixedTools(pattern, crafts) ? null
            : new BatchContract(crafts, recipe.batchInputs(crafts), recipe.batchRemainders(crafts));
    }

    public List<GenericStack> batchInputs(long craftCount) {
        return recipe.batchInputs(craftCount);
    }

    public List<GenericStack> batchRemainders(long craftCount) {
        return recipe.batchRemainders(craftCount);
    }

    public record BatchContract(long craftCount, List<GenericStack> inputs, List<GenericStack> remainders) {
        public BatchContract {
            if (craftCount <= 0L) throw new IllegalArgumentException("craftCount must be positive");


        }
    }
}
