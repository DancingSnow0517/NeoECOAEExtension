package cn.dancingsnow.neoecoae.items;

import cn.dancingsnow.neoecoae.api.computation.ECOComputationCells;
import cn.dancingsnow.neoecoae.api.computation.IECOComputationCellItem;
import appeng.core.localization.Tooltips;
import cn.dancingsnow.neoecoae.api.IECOTier;
import lombok.Getter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ECOComputationCellItem extends Item implements IECOComputationCellItem {
    @Getter
    private final IECOTier tier;
    public ECOComputationCellItem(Properties properties, IECOTier tier) {
        super(properties);
        this.tier = tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        var memory = ECOComputationCells.describe(stack);
        if (memory != null) {
            tooltipComponents.add(Component.translatable(
                "tooltip.neoecoae.computation_cell",
                Tooltips.ofUnformattedNumber(memory.bytes())
            ));
            tooltipComponents.add(Component.translatable("tooltip.neoecoae.computation_cell.install"));
        }
    }
}
