package cn.dancingsnow.neoecoae.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import appeng.core.definitions.AEBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

class EnergizedCrystalConversionTest {
    @Test
    void mapsCertusBuddingBlocksWithDamagedPityUpgrade() {
        assertEquals(
            CoreBlocks.FLAWLESS_BUDDING_ENERGIZED_CRYSTAL.get(),
            EnergizedCrystalConversion.conversionTarget(AEBlocks.FLAWLESS_BUDDING_QUARTZ.block())
        );
        assertEquals(
            CoreBlocks.FLAWED_BUDDING_ENERGIZED_CRYSTAL.get(),
            EnergizedCrystalConversion.conversionTarget(AEBlocks.FLAWED_BUDDING_QUARTZ.block())
        );
        assertEquals(
            CoreBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL.get(),
            EnergizedCrystalConversion.conversionTarget(AEBlocks.CHIPPED_BUDDING_QUARTZ.block())
        );
        // Damaged certus intentionally upgrades to chipped energized.
        assertEquals(
            CoreBlocks.CHIPPED_BUDDING_ENERGIZED_CRYSTAL.get(),
            EnergizedCrystalConversion.conversionTarget(AEBlocks.DAMAGED_BUDDING_QUARTZ.block())
        );
        assertNull(EnergizedCrystalConversion.conversionTarget(Blocks.STONE));
    }

    @Test
    void chanceDenominatorDecaysByManhattanDistance() {
        assertEquals(2, EnergizedCrystalConversion.chanceDenominator(0, 0, 0));
        assertEquals(3, EnergizedCrystalConversion.chanceDenominator(1, 0, 0));
        assertEquals(4, EnergizedCrystalConversion.chanceDenominator(-1, 1, 0));
        assertEquals(5, EnergizedCrystalConversion.chanceDenominator(1, -1, 1));
    }
}
