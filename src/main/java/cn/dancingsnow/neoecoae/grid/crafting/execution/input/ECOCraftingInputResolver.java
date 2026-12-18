package cn.dancingsnow.neoecoae.grid.crafting.execution.input;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** ECO dispatch equivalent of AE2 input extraction with reload-aware remainder memoization. */
public final class ECOCraftingInputResolver {
    private ECOCraftingInputResolver() {}

    /** Resolve against a fresh overlay whose virtual removals are discarded after a failed attempt. */
    @Nullable
    public static KeyCounter[] extractPatternInputsFromDisposablePreview(
            IPatternDetails details,
            ECOCraftingInputPreview preview,
            Level level,
            ECOCraftingInputBuffer buffer,
            ECOCraftingRemainderCache remainderCache
    ) {
        var inputs = details.getInputs();
        var inputHolder = buffer.prepare(inputs.length);
        var expectedContainerItems = buffer.remainders();

        for (int slot = 0; slot < inputs.length; slot++) {
            var input = inputs[slot];
            var extractedInputs = inputHolder[slot];
            long remainingMultiplier = input.getMultiplier();

            long primaryCrafts = preview.extractPrimaryInput(
                    input,
                    remainingMultiplier,
                    level,
                    extractedInputs,
                    expectedContainerItems,
                    remainderCache
            );
            if (primaryCrafts >= 0L) {
                if (primaryCrafts < remainingMultiplier) {
                    return null;
                }

                continue;
            }

            for (var template : preview.inputTemplates(input, level)) {
                if (preview.needsTemplateValidation() && !input.isValid(template.key(), level)) {
                    continue;
                }

                long extracted = preview.extractTemplates(template, remainingMultiplier);
                if (extracted <= 0L) {
                    continue;
                }

                extractedInputs.add(template.key(), extracted * template.amount());

                var remainder = remainderCache.get(input, template.key());
                if (remainder != null) {
                    expectedContainerItems.add(remainder, extracted);
                }

                remainingMultiplier -= extracted;
                if (remainingMultiplier == 0L) {
                    break;
                }
            }

            if (remainingMultiplier > 0L) {
                return null;
            }
        }

        for (var output : details.getOutputs()) {
            buffer.outputs().add(output.what(), output.amount());
        }

        return inputHolder;
    }
}
