package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.CraftingToolUse;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledInput;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.SpecialPatternAnalysis;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.item.ItemStack;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.SolveState;

/** Validates the physical material contract of a supposedly successful executable plan. */
public final class ECOPlanMaterialValidator {
    private ECOPlanMaterialValidator() {
    }

    /**
     * Returns the first material deficit, or {@code null} when every primary pattern input can be supplied by the
     * plan's reserved initial items, emitted items, and physical pattern outputs. This check intentionally uses the
     * raw AE2 pattern contract, with the same explicit processing item-ID overrides retained by the CPU job.
     */
    public static @Nullable Issue firstDeficit(SolveState state, AEKey finalGoal, long finalAmount,
            @Nullable CompiledNetwork network, boolean liteCrafting) {
        if (state == null || finalGoal == null || finalAmount <= 0L) {
            return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "INVALID_PLAN_ARGUMENT");
        }

        Map<AEKey, PlannerAmount> supply = new LinkedHashMap<>();
        Map<AEKey, PlannerAmount> demand = new LinkedHashMap<>();
        Map<AEKey, PlannerAmount> workingStock = new LinkedHashMap<>();
        List<InputDemand> componentInsensitiveDemands = new ArrayList<>();
        Map<IPatternDetails, CompiledPattern> compiledPatterns = compiledPatterns(network);
        PlannerAmount toolUses = PlannerAmount.ZERO;
        AEKey firstTool = null;
        // Only usedItems are transferred into the crafting CPU when the plan is submitted. Unreserved network
        // inventory is therefore not executable supply and must not be allowed to close this material balance.
        state.usedAmounts().forEach((key, amount) -> add(supply, key, amount));
        state.emittedAmounts().forEach((key, amount) -> add(supply, key, amount));

        try {
            for (var task : state.plannerPatternTimes().entrySet()) {
                IPatternDetails pattern = task.getKey();
                PlannerAmount times = task.getValue();
                if (pattern == null || times == null || times.signum() < 0) {
                    return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "INVALID_PATTERN_TASK");
                }
                if (times.isZero()) continue;

                GenericStack[] outputs = pattern.getOutputs();
                if (outputs == null) {
                    return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "NULL_PATTERN_OUTPUTS");
                }
                for (GenericStack output : outputs) {
                    if (output == null || output.what() == null || output.amount() <= 0L) {
                        return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "INVALID_PATTERN_OUTPUT");
                    }
                    add(supply, output.what(), PlannerAmount.of(output.amount()).multiply(times));
                }

                IPatternDetails.IInput[] inputs = pattern.getInputs();
                if (inputs == null) {
                    return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "NULL_PATTERN_INPUTS");
                }
                CompiledPattern owner = compiledPatterns.get(pattern);
                List<CompiledInput> compiled = owner == null ? null : owner.inputs();
                Map<AEKey, PlannerAmount> simultaneous = null;
                for (int slot = 0; slot < inputs.length; slot++) {
                    IPatternDetails.IInput input = inputs[slot];
                    if (input == null) {
                        return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "NULL_PATTERN_INPUT");
                    }
                    GenericStack[] possible = input.getPossibleInputs();
                    if (possible == null || possible.length == 0 || possible[0] == null
                            || possible[0].what() == null || possible[0].amount() <= 0L
                            || input.getMultiplier() <= 0L) {
                        return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO, "INVALID_PATTERN_INPUT");
                    }
                    GenericStack primary = possible[0];
                    PlannerAmount inputAmount = PlannerAmount.of(primary.amount()).multiply(input.getMultiplier());
                    if (owner != null) {
                        var special = owner.specialAnalysis().requirementFor(compiled.get(slot));
                        if (special != null && (special.type() == SpecialPatternAnalysis.Type.DURABILITY
                                || special.type() == SpecialPatternAnalysis.Type.REUSABLE)) {
                            if (firstTool == null) firstTool = primary.what();
                            toolUses = toolUses.add(inputAmount.multiply(times));
                            continue; // Charge the actual tools once, including a permitted substitute or worn tool.
                        }
                    }
                    AEKey remaining = liteCrafting ? null : input.getRemainingKey(primary.what());
                    if (sameItemStateTransition(primary.what(), remaining)) continue;
                    if (liteCrafting && compiled != null && compiled.get(slot).reusable()) {
                        if (simultaneous == null) simultaneous = new LinkedHashMap<>();
                        simultaneous.merge(primary.what(), inputAmount, PlannerAmount::add);
                        continue;
                    }
                    inputAmount = inputAmount.multiply(times);
                    if (ignoresComponents(compiled, input)) {
                        componentInsensitiveDemands.add(new InputDemand(primary.what(), inputAmount, pattern, input));
                    } else {
                        add(demand, primary.what(), inputAmount);
                    }

                    // AE2 retains a remainder/container when the input contract declares one. Include it as physical
                    // supply so a valid closed-loop plan is not rejected by this raw balance check.
                    if (remaining != null) {
                        add(supply, remaining, PlannerAmount.of(input.getMultiplier()).multiply(times));
                    }
                }
                if (simultaneous != null) {
                    simultaneous.forEach((key, count) -> workingStock.merge(key, count, PlannerAmount::max));
                }
            }
        } catch (RuntimeException rejected) {
            return new Issue(null, PlannerAmount.ZERO, PlannerAmount.ZERO,
                "PATTERN_CONTRACT_FAILED:" + rejected.getClass().getSimpleName());
        }

        workingStock.forEach((key, count) -> add(demand, key, count));
        add(demand, finalGoal, PlannerAmount.of(finalAmount));
        for (var entry : demand.entrySet()) {
            PlannerAmount supplied = consumeSupply(supply, entry.getKey(), entry.getValue(), false);
            if (supplied.compareTo(entry.getValue()) < 0) {
                return new Issue(entry.getKey(), entry.getValue(), supplied, "MATERIAL_DEFICIT");
            }
        }
        for (InputDemand entry : componentInsensitiveDemands) {
            PlannerAmount supplied = consumeSupply(supply, entry.key(), entry.amount(), true, entry);
            if (supplied.compareTo(entry.amount()) < 0) {
                return new Issue(entry.key(), entry.amount(), supplied, "ID_ONLY_MATERIAL_DEFICIT");
            }
        }
        if (toolUses.signum() > 0) {
            // Only actual physical supply left after ordinary consumption can back working tools.
            // Group by wear alone: a different name, enchantment or other tag remains a different family.
            Map<AEKey, PlannerAmount> tools = new LinkedHashMap<>();
            supply.forEach((key, amount) -> add(tools, CraftingToolUse.family(key), amount));
            PlannerAmount accounted = PlannerAmount.ZERO;
            for (var e : state.toolUsage.entrySet()) {
                var usage = e.getValue();
                var held = tools.getOrDefault(e.getKey(), PlannerAmount.ZERO);
                if (usage.held().isZero() || held.compareTo(usage.held()) < 0)
                    return new Issue(e.getKey(), usage.held().max(PlannerAmount.ONE), held, "TOOL_STOCK_DEFICIT");
                accounted = accounted.add(usage.uses().subtract(usage.missingUses()));
            }
            if (accounted.compareTo(toolUses) < 0) return new Issue(firstTool, PlannerAmount.ONE, PlannerAmount.ZERO, "UNPROVEN_TOOL_USES");
        }
        return null;
    }

    public static @Nullable Issue firstDeficit(SolveState state, AEKey finalGoal, long finalAmount) {
        return firstDeficit(state, finalGoal, finalAmount, null, false);
    }

    private static void add(Map<AEKey, PlannerAmount> counter, AEKey key, PlannerAmount amount) {
        if (key == null || amount == null || amount.signum() <= 0) return;
        counter.merge(key, amount, PlannerAmount::add);
    }

    private static Map<IPatternDetails, CompiledPattern> compiledPatterns(@Nullable CompiledNetwork network) {
        Map<IPatternDetails, CompiledPattern> result = new IdentityHashMap<>();
        if (network == null) return result;
        network.materialAlternatives().values().forEach(patterns -> patterns.forEach(pattern ->
            result.put(pattern.details(), pattern)));
        network.producers().values().forEach(patterns -> patterns.forEach(pattern ->
            result.put(pattern.details(), pattern)));
        return result;
    }

    private static boolean ignoresComponents(@Nullable List<CompiledInput> inputs,
            IPatternDetails.IInput source) {
        return inputs != null && inputs.stream().anyMatch(input -> input.source() == source
            && input.ignoresComponents());
    }

    private static PlannerAmount consumeSupply(Map<AEKey, PlannerAmount> supply, AEKey key,
            PlannerAmount requested, boolean ignoreComponents) {
        return consumeSupply(supply, key, requested, ignoreComponents, null);
    }

    private static PlannerAmount consumeSupply(Map<AEKey, PlannerAmount> supply, AEKey key,
            PlannerAmount requested, boolean ignoreComponents, @Nullable InputDemand demand) {
        if (requested.signum() <= 0) return PlannerAmount.ZERO;
        if (!ignoreComponents || !(key instanceof AEItemKey wanted)) {
            PlannerAmount available = supply.getOrDefault(key, PlannerAmount.ZERO);
            PlannerAmount taken = requested.min(available);
            remove(supply, key, taken);
            return taken;
        }
        PlannerAmount remaining = requested;
        PlannerAmount consumed = PlannerAmount.ZERO;
        for (var entry : new ArrayList<>(supply.entrySet())) {
            if (remaining.isZero()) break;
            if (!(entry.getKey() instanceof AEItemKey candidate) || candidate.getItem() != wanted.getItem()) continue;
            if (demand != null && !cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOProcessingComponentMatching
                    .isValid(demand.pattern(), demand.input(), key, entry.getKey(), null)) continue;
            PlannerAmount taken = remaining.min(entry.getValue());
            remove(supply, entry.getKey(), taken);
            consumed = consumed.add(taken);
            remaining = remaining.subtract(taken);
        }
        return consumed;
    }

    private static void remove(Map<AEKey, PlannerAmount> supply, AEKey key, PlannerAmount amount) {
        if (amount.signum() <= 0) return;
        PlannerAmount remaining = supply.getOrDefault(key, PlannerAmount.ZERO).subtract(amount);
        if (remaining.signum() > 0) supply.put(key, remaining);
        else supply.remove(key);
    }

    static boolean sameItemStateTransition(AEKey source, AEKey returned) {
        if (!(source instanceof AEItemKey sourceItem) || !(returned instanceof AEItemKey returnedItem)) return false;
        ItemStack left = sourceItem.toStack(1);
        ItemStack right = returnedItem.toStack(1);
        return !left.isEmpty() && !right.isEmpty() && ItemStack.isSameItem(left, right);
    }

    public record Issue(@Nullable AEKey key, PlannerAmount required, PlannerAmount supplied, String reason) {
        public Issue {
            required = required == null ? PlannerAmount.ZERO : required;
            supplied = supplied == null ? PlannerAmount.ZERO : supplied;
        }
    }

    private record InputDemand(AEKey key, PlannerAmount amount, IPatternDetails pattern, IPatternDetails.IInput input) {}
}
