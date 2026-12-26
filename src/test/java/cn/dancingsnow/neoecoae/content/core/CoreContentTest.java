package cn.dancingsnow.neoecoae.content.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.content.NECreativeTabs;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;

class CoreContentTest {
    @Test
    void phase1ABlocksItemsToolsAndFluidAreRegistered() {
        assertNotNull(NECreativeTabs.MAIN.get());

        // Representative blocks & crystal progression
        assertNotNull(CoreBlocks.ALUMINUM_ORE.get());
        assertNotNull(CoreBlocks.TUNGSTEN_ORE.get());
        assertNotNull(CoreBlocks.CRYOGENIC_ALUMINUM_ALLOY_CASING.get());
        assertNotNull(CoreBlocks.FLAWLESS_BUDDING_ENERGIZED_CRYSTAL.get());
        assertNotNull(CoreBlocks.ENERGIZED_CRYSTAL_CLUSTER.get());

        // Representative items
        assertNotNull(CoreItems.ENERGIZED_CRYSTAL.get());
        assertNotNull(CoreItems.SUPERCONDUCTING_PROCESSOR.get());
        assertNotNull(CoreItems.NETWORK_PULL_CARD.get());
        assertNotNull(CoreItems.ALUMINUM_ALLOY_UPGRADE_SMITHING_TEMPLATE.get());
        assertNotNull(CoreItems.BLACK_TUNGSTEN_ALLOY_UPGRADE_SMITHING_TEMPLATE.get());

        // All 4 x 5 = 20 tools registered
        List<CoreTools.ToolSet> sets = List.of(
            CoreTools.ALUMINUM,
            CoreTools.ALUMINUM_ALLOY,
            CoreTools.TUNGSTEN,
            CoreTools.BLACK_TUNGSTEN_ALLOY
        );
        int toolCount = 0;
        for (CoreTools.ToolSet set : sets) {
            for (var entry : set.all()) {
                assertNotNull(entry.get());
                assertTrue(BuiltInRegistries.ITEM.containsKey(entry.getId()));
                toolCount++;
            }
        }
        assertEquals(20, toolCount);

        // Cryotheum fluid + bucket + block
        assertNotNull(CoreFluids.CRYOTHEUM_SOLUTION.get());
        assertTrue(CoreFluids.CRYOTHEUM_SOLUTION.getBucket().isPresent());
        assertTrue(CoreFluids.CRYOTHEUM_SOLUTION.getBlock().isPresent());
    }
}
