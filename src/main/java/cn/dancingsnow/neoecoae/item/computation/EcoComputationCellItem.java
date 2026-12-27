package cn.dancingsnow.neoecoae.item.computation;

import appeng.core.localization.Tooltips;
import cn.dancingsnow.neoecoae.api.computation.IEcoComputationCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Flash Crystal Matrix item (L4 / L6 / L9) installed into {@code computation_drive} bays to supply
 * shared crafting calculation byte capacity to an ECO Computation Subsystem.
 */
public final class EcoComputationCellItem extends Item implements IEcoComputationCellItem {
    private final Supplier<EcoTierSpec> tierSupplier;

    public EcoComputationCellItem(Properties properties, Supplier<EcoTierSpec> tierSupplier) {
        super(properties);
        this.tierSupplier = tierSupplier;
    }

    @Override
    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    @Override
    public void appendHoverText(
        ItemStack stack,
        TooltipContext context,
        TooltipDisplay display,
        Consumer<Component> tooltipAdder,
        TooltipFlag flag
    ) {
        tooltipAdder.accept(Component.translatable(
            "tooltip.neoecoae.computation_cell",
            Tooltips.ofUnformattedNumber(computationBytes(stack))
        ).withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("tooltip.neoecoae.computation_cell.install")
            .withStyle(ChatFormatting.DARK_GRAY));
    }
}
