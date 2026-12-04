package cn.dancingsnow.neoecoae.integration.common;

import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.menu.AutoCraftingMenu;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import java.util.ArrayList;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;

/** Checks that one copy assembles to the outputs the CPU will wait for, for assemblers outside ECO. */
public final class ECOMolecularBatchVerification {
    private ECOMolecularBatchVerification() {
    }

    public static boolean matchesOneCopy(ECOBatchDispatchContext context) {
        var pattern = (IMolecularAssemblerSupportedPattern) context.pattern();
        var grid = new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);
        var counters = context.inputCounters();
        pattern.fillCraftingGrid(counters, grid::setItem);
        for (var counter : counters) {
            counter.removeZeros();
            if (!counter.isEmpty()) return false;
        }
        var materialized = new ArrayList<ItemStack>();
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            if (!grid.getItem(slot).isEmpty()) materialized.add(grid.getItem(slot).copy());
        }
        var input = grid.asPositionedCraftInput().input();
        var output = ECOFastPathStacks.fromItemStack(pattern.assemble(input, context.level()));
        var consumed = ECOFastPathStacks.fromItemStacks(materialized);
        return output.isPresent() && output.get().equals(context.outputs())
            && consumed.isPresent() && consumed.get().equals(context.inputItems())
            && pattern.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty);
    }
}
