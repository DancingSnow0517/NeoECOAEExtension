package cn.dancingsnow.neoecoae.multiblock.world;

import cn.dancingsnow.neoecoae.multiblock.BuildPlan;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Aggregated material requirement extracted from a {@link BuildPlan} for UI previews and inventory checks.
 */
public record RequiredMaterial(Item item, int count) {
    public RequiredMaterial {
        Objects.requireNonNull(item, "item");
        if (count <= 0) {
            throw new IllegalArgumentException("RequiredMaterial count must be positive, got " + count);
        }
    }

    public static List<RequiredMaterial> summarize(BuildPlan<BlockState> plan) {
        Map<Item, Integer> counts = new LinkedHashMap<>();
        for (BuildPlan.PlannedSlot<BlockState> slot : plan.placeQueue()) {
            Item item = slot.rule() instanceof BlockSlotRule blockRule
                ? blockRule.requiredItem()
                : slot.targetState().getBlock().asItem();
            if (item != Items.AIR) {
                counts.merge(item, 1, Integer::sum);
            }
        }
        List<RequiredMaterial> result = new ArrayList<>(counts.size());
        for (Map.Entry<Item, Integer> entry : counts.entrySet()) {
            result.add(new RequiredMaterial(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(result);
    }
}
