package cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic;

import cn.dancingsnow.neoecoae.grid.crafting.pattern.CraftingToolUse;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;

/** Recognizes remainder/catalyst state transitions before structural graph construction. */
public final class SpecialPatternAnalyzer {
    private final Function<CompiledInput, SpecialPatternAnalysis.Requirement> inspector;

    public SpecialPatternAnalyzer() {
        this(SpecialPatternAnalyzer::classify);
    }

    /** Injectable state inspector for integrations and registry-free planner tests. */
    public SpecialPatternAnalyzer(
            Function<CompiledInput, SpecialPatternAnalysis.Requirement> inspector) {
        this.inspector = Objects.requireNonNull(inspector);
    }

    public SpecialPatternAnalysis analyze(int patternId, IPatternDetails pattern, PatternSemantics semantics,
            List<CompiledInput> inputs) {
        // The compiled slot is the remainder contract, including the raw-input fallback. Optional aggregate
        // returnedOutputs must not gate catalyst/durability recognition or reintroduce these inputs into cycles.
        List<SpecialPatternAnalysis.Requirement> requirements = new ArrayList<>();
        for (CompiledInput input : inputs) {
            if (input.remainderKey() == null) {
                if (!input.ignoresComponents() && input.source() != null && input.key() instanceof AEItemKey item
                        && input.amountPerPattern().equals(PlannerAmount.of(input.source().getMultiplier()))) {
                    int wear = CraftingToolUse.terminalWear(input.source(), item);
                    if (wear > 0) requirements.add(new SpecialPatternAnalysis.Requirement(input, null,
                            SpecialPatternAnalysis.Type.DURABILITY, wear, item.toStack(1).getMaxDamage()));
                }
                continue;
            }
            if (input.remainderAmountPerPattern().signum() <= 0) continue;
            SpecialPatternAnalysis.Requirement requirement = inspector.apply(input);
            if (requirement != null) requirements.add(requirement);
        }
        if (requirements.isEmpty()) return SpecialPatternAnalysis.NONE;

        return new SpecialPatternAnalysis(requirements);
    }

    private static SpecialPatternAnalysis.Requirement classify(CompiledInput input) {
        if (!(input.key() instanceof AEItemKey sourceKey)
                || !(input.remainderKey() instanceof AEItemKey returnedKey)) return null;
        ItemStack source = sourceKey.toStack(1);
        ItemStack returned = returnedKey.toStack(1);
        if (source.isEmpty() || returned.isEmpty()) return null;

        SpecialPatternAnalysis.Type type;
        int damagePerUse = 0;
        int maxDamage = 0;
        if (ItemStack.isSameItem(source, returned)) {
            if (!input.amountPerPattern().equals(input.remainderAmountPerPattern())) return null;
            if (ItemStack.isSameItemSameTags(source, returned)) {
                type = SpecialPatternAnalysis.Type.REUSABLE;
            } else if (source.isDamageableItem() && returned.isDamageableItem()) {
                damagePerUse = CraftingToolUse.wear(sourceKey, returnedKey);
                if (damagePerUse <= 0) return null;
                maxDamage = source.getMaxDamage();
                type = SpecialPatternAnalysis.Type.DURABILITY;
            } else {
                type = SpecialPatternAnalysis.Type.CATALYST;
            }
        } else {
            type = SpecialPatternAnalysis.Type.CONTAINER;
        }
        return new SpecialPatternAnalysis.Requirement(input, input.remainderKey(), type, damagePerUse, maxDamage);
    }
}
