package cn.dancingsnow.neoecoae.blocks.entity;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Carries fractional coolant byproducts across processing ticks and batches. */
final class LargeWorkstationCoolingOutput implements ValueIOSerializable {
    private static final String TAG_KEY = "coolingOutputRemainders";
    private static final int MAX_REMAINDERS = 4096;
    private final Map<Identifier, Remainder> remainders = new HashMap<>();

    @Nullable
    Plan plan(Identifier recipeId, FluidStack output, int recipeInput, int recipeOutput, int coolantConsumed) {
        if (output.isEmpty()) return new Plan(recipeId, null, FluidStack.EMPTY);
        if (recipeInput <= 0 || recipeOutput <= 0 || coolantConsumed <= 0) return null;

        Remainder previous = remainders.get(recipeId);
        if (previous != null && (previous.recipeInput != recipeInput || previous.recipeOutput != recipeOutput
            || !FluidStack.isSameFluidSameComponents(previous.fluid, output))) previous = null;
        int oldAmount = previous == null ? 0 : previous.amount;
        long numerator = (long) recipeOutput * coolantConsumed + oldAmount;
        long produced = numerator / recipeInput;
        if (produced > Integer.MAX_VALUE) return null;
        int remainder = (int) (numerator % recipeInput);
        if (remainder > 0 && previous == null && !remainders.containsKey(recipeId)
            && remainders.size() >= MAX_REMAINDERS) return null;
        Remainder next = remainder == 0 ? null : new Remainder(recipeInput, recipeOutput, output.copyWithAmount(1), remainder);
        return new Plan(recipeId, next,
            produced == 0 ? FluidStack.EMPTY : output.copyWithAmount((int) produced));
    }

    void commit(Plan plan) {
        if (plan.next == null) remainders.remove(plan.recipeId);
        else remainders.put(plan.recipeId, plan.next);
    }

    @Override
    public void serialize(ValueOutput output) {
        var entries = output.childrenList(TAG_KEY);
        for (var entry : remainders.entrySet()) {
            var value = entries.addChild();
            value.putString("recipe", entry.getKey().toString());
            value.putInt("recipeInput", entry.getValue().recipeInput);
            value.putInt("recipeOutput", entry.getValue().recipeOutput);
            value.store("fluid", FluidStack.CODEC, entry.getValue().fluid);
            value.putInt("amount", entry.getValue().amount);
        }
    }

    @Override
    public void deserialize(ValueInput input) {
        var restored = new HashMap<Identifier, Remainder>();
        int nextIndex = 0;
        for (var value : input.childrenListOrEmpty(TAG_KEY)) {
            if (nextIndex >= MAX_REMAINDERS) break;
            int index = nextIndex++;
            if (!value.keySet().contains("fluid")) continue;
            FluidStack fluid = value.read("fluid", FluidStack.CODEC)
                .orElseThrow(() -> new IllegalArgumentException("Invalid " + TAG_KEY + "[" + index + "].fluid"));
            Identifier id = value.getString("recipe").map(Identifier::tryParse).orElse(null);
            int recipeInput = value.getIntOr("recipeInput", 0);
            int recipeOutput = value.getIntOr("recipeOutput", 0);
            int amount = value.getIntOr("amount", 0);
            if (id != null && recipeInput > 0 && recipeOutput > 0 && amount > 0 && amount < recipeInput) {
                restored.put(id, new Remainder(recipeInput, recipeOutput, fluid.copyWithAmount(1), amount));
            }
        }
        remainders.clear();
        remainders.putAll(restored);
    }

    record Plan(Identifier recipeId, @Nullable Remainder next, FluidStack output) {
        Plan { output = output.copy(); }
    }

    private record Remainder(int recipeInput, int recipeOutput, FluidStack fluid, int amount) {
    }
}
