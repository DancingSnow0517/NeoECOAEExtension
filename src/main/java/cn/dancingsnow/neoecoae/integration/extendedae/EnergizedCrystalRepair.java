package cn.dancingsnow.neoecoae.integration.extendedae;

import appeng.api.inventories.InternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.all.NETags;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** ExtendedAE 1.20 uses a fixed machine behavior instead of crystal_fixer recipes. */
public enum EnergizedCrystalRepair {
    DAMAGED(NEBlocks.ENERGIZED_CRYSTAL_BLOCK, NEBlocks.DAMAGED_BUDDING_ENERGIZED_CRYSTAL, 80),
    CHIPPED(NEBlocks.DAMAGED_BUDDING_ENERGIZED_CRYSTAL, NEBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL, 80),
    FLAWED(NEBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL, NEBlocks.FLAWED_BUDDING_ENERGIZED_CRYSTAL, 5);

    private static final EnergizedCrystalRepair[] STEPS = values();
    private final BlockEntry<?> input, output;
    private final int chance;

    EnergizedCrystalRepair(BlockEntry<?> input, BlockEntry<?> output, int chance) {
        this.input = input;
        this.output = output;
        this.chance = chance;
    }

    public static @Nullable EnergizedCrystalRepair forBlock(BlockState state) {
        for (var step : STEPS) if (state.is(step.input.get())) return step;
        return null;
    }

    public @Nullable BlockState roll(RandomSource random) {
        return random.nextInt(100) < chance ? output.get().defaultBlockState() : null;
    }

    public record FuelFilter(IAEItemFilter original) implements IAEItemFilter {
        @Override public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
            return original.allowInsert(inv, slot, stack) || stack.is(NETags.Items.ENERGIZED_CRYSTAL);
        }
        @Override public boolean allowExtract(InternalInventory inv, int slot, int amount) {
            return original.allowExtract(inv, slot, amount);
        }
    }
}
