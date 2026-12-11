package cn.dancingsnow.neoecoae.integration.common;

import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.menu.AutoCraftingMenu;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;

/** Checks that one copy assembles to the outputs the CPU will wait for, for assemblers outside ECO. */
public final class ECOMolecularBatchVerification {
    private ECOMolecularBatchVerification() {
    }

    public static boolean matchesOneCopy(ECOBatchDispatchContext context) {
        var copy = inspect(context);
        return copy != null && copy.independent();
    }

    public record Copy(
            List<ItemStack> inputs,
            ItemStack product,
            List<ItemStack> remainders,
            boolean independent) {}

    public static @org.jetbrains.annotations.Nullable Copy inspect(
            ECOBatchDispatchContext context) {
        var pattern = (IMolecularAssemblerSupportedPattern) context.pattern();
        var grid = new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);
        var counters = context.inputCounters();
        pattern.fillCraftingGrid(counters, grid::setItem);
        for (var counter : counters) {
            counter.removeZeros();
            if (!counter.isEmpty()) return null;
        }
        var materialized = new ArrayList<ItemStack>();
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            materialized.add(grid.getItem(slot).copy());
        }
        var product = pattern.assemble(grid, context.level());
        var output = ECOFastPathStacks.fromItemStack(product);
        var consumed = ECOFastPathStacks.fromItemStacks(materialized);
        var remainders = pattern.getRemainingItems(grid);
        if (output.isEmpty()
                || !output.get().equals(context.outputs())
                || consumed.isEmpty()
                || !consumed.get().equals(context.inputItems())
                || !ECOFastPathStacks.fromItemStacks(remainders)
                        .filter(context.containerItems()::equals)
                        .isPresent()) return null;
        return new Copy(
                materialized,
                product,
                remainders,
                independentReturns(context, materialized, remainders));
    }

    /** Returned containers are ordinary batch outputs only if no concrete input is fed back or mutated. */
    private static boolean independentReturns(ECOBatchDispatchContext context, List<ItemStack> inputs,
                                              List<ItemStack> remainders) {
        if (context.containerItems().isEmpty()) return remainders.stream().allMatch(ItemStack::isEmpty);
        if (remainders.size() != inputs.size()) return false;
        for (int slot = 0; slot < remainders.size(); slot++) {
            var returned = remainders.get(slot);
            if (returned.isEmpty()) continue;
            var input = inputs.get(slot);
            if (input.isEmpty() || !input.hasCraftingRemainingItem()
                    || !ItemStack.matches(input.getCraftingRemainingItem(), returned)) return false;
            if (inputs.stream().anyMatch(in -> !in.isEmpty() && ItemStack.isSameItem(in, returned))) {
                return false; // Includes reusable catalysts and damage/NBT transitions, even across grid slots.
            }
        }
        return true;
    }
}
