package cn.dancingsnow.neoecoae.api.computation;

import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Contract for ECO Flash Crystal Matrix items installed inside {@code computation_drive} bays.
 */
public interface IEcoComputationCellItem {
    EcoTierSpec tier();

    default long computationBytes(ItemStack stack) {
        return tier().cpuTotalBytes();
    }

    static @Nullable IEcoComputationCellItem of(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        return stack.getItem() instanceof IEcoComputationCellItem cell ? cell : null;
    }
}
