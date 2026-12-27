package cn.dancingsnow.neoecoae.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot.CoolantState;
import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot.Input;
import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot.VirtualHost;
import java.util.List;
import org.junit.jupiter.api.Test;

final class CraftingCapabilityTest {

    @Test
    void standaloneOverclockAndActiveCoolingCapFollowReferenceFormula() {
        // 2 FX workers, standalone L4 (4x overclock queue -> 128/fx, total 256), 4 FT cores with 640 parallel:
        // overflow = 640 - 256 = 384 -> ratio = 384/640 = 0.60 -> 0.60 / 0.05 = 12 -> clamped to 9
        CraftingCapabilitySnapshot ocUncooled = CraftingCapabilitySnapshot.calculate(new Input(
            2, 1, 0, 0, 128L, 640L, 1, true, false, 4, false,
            new CoolantState(false, 0, 1_000_000, -1)
        ));
        assertFalse(ocUncooled.exchangeNetwork());
        assertFalse(ocUncooled.virtualMode());
        assertEquals(128L, ocUncooled.batchPerFx().finiteValue());
        assertEquals(256L, ocUncooled.totalBatchCapacity().finiteValue());
        assertEquals(9, ocUncooled.theoreticalOverclock());
        assertEquals(9, ocUncooled.effectiveOverclock());
        assertEquals(9, ocUncooled.executionOverclock());
        assertEquals(256L * 100L * 4L, ocUncooled.energyUsage());
        assertEquals(100, CraftingCapabilitySnapshot.progressPerTick(9));
        assertEquals(1, CraftingCapabilitySnapshot.recipeTimeTicks(9));

        // With active cooling using Water (maxOverclock = 2): effective OC capped at 2, no power multiplier penalty
        CraftingCapabilitySnapshot ocWaterCooled = CraftingCapabilitySnapshot.calculate(new Input(
            2, 1, 0, 0, 128L, 640L, 1, true, true, 4, false,
            new CoolantState(true, 100_000, 1_000_000, 2)
        ));
        assertEquals(9, ocWaterCooled.theoreticalOverclock());
        assertEquals(2, ocWaterCooled.effectiveOverclock());
        assertEquals(2, ocWaterCooled.executionOverclock());
        assertEquals(256L * 100L, ocWaterCooled.energyUsage());
        assertEquals(30, CraftingCapabilitySnapshot.progressPerTick(2));
        assertEquals(4, CraftingCapabilitySnapshot.recipeTimeTicks(2));
    }

    @Test
    void exchangeNetworkPoolsMultipliersAndEnablesVirtualModeOnlyWithAllRequirements() {
        // 1 normal switch (x2) + 1 high-energy switch (x8) -> multiplier = 10, batchPerFx = 512 * 10 = 5120
        CraftingCapabilitySnapshot exchange = CraftingCapabilitySnapshot.calculate(new Input(
            10, 3, 1, 1, 512L, 50_000L, 3, true, true, 16, false,
            new CoolantState(true, 500_000, 2_000_000, 9)
        ));
        assertTrue(exchange.exchangeNetwork());
        assertEquals(10, exchange.networkMultiplier());
        assertEquals(5120L, exchange.batchPerFx().finiteValue());
        assertEquals(51_200L, exchange.totalBatchCapacity().finiteValue());
        assertEquals(9, exchange.executionOverclock());
        assertFalse(exchange.virtualMode());

        // 8 max-length F9 high-energy switch hosts -> virtualTopologyEligible
        List<VirtualHost> fullEight = List.of(
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11)
        );
        assertTrue(CraftingCapabilitySnapshot.isVirtualTopologyEligible(fullEight));

        // Short 8th host disqualifies virtual topology
        assertFalse(CraftingCapabilitySnapshot.isVirtualTopologyEligible(List.of(
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 11, 11),
            new VirtualHost(true, true, 10, 11)
        )));

        // Both overclock and active cooling must be ON to activate virtual mode
        CraftingCapabilitySnapshot virtualOn = CraftingCapabilitySnapshot.calculate(new Input(
            88, 0, 0, 8, 512L, 100_000L, 0, true, true, 16, true,
            new CoolantState(true, 8_000_000, 8_000_000, 9)
        ));
        assertTrue(virtualOn.virtualMode());
        assertTrue(virtualOn.batchPerFx().unlimited());
        assertTrue(virtualOn.totalBatchCapacity().unlimited());
        assertEquals(CraftingCapabilitySnapshot.VIRTUAL_CRAFTING_POWER_PER_TICK, virtualOn.energyUsage());

        CraftingCapabilitySnapshot virtualOff = CraftingCapabilitySnapshot.calculate(new Input(
            88, 0, 0, 8, 512L, 100_000L, 0, true, false, 16, true,
            new CoolantState(false, 8_000_000, 8_000_000, 9)
        ));
        assertFalse(virtualOff.virtualMode());
        assertFalse(virtualOff.batchPerFx().unlimited());
    }

    @Test
    void frequencyAllocatorNormalizesAndFillsUpToHostLimit() {
        assertEquals(1, EcoCraftingFrequency.normalize(1));
        assertEquals(4, EcoCraftingFrequency.normalize(0));
        assertEquals(1, EcoCraftingFrequency.normalize(5));

        assertEquals(1, EcoCraftingFrequency.allocate(List.of()));
        assertEquals(1, EcoCraftingFrequency.allocate(List.of(1, 1, 1)));
        assertEquals(2, EcoCraftingFrequency.allocate(List.of(1, 1, 1, 1, 1, 1, 1, 1)));
    }
}
