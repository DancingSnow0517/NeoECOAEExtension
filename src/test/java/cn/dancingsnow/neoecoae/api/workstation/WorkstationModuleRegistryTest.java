package cn.dancingsnow.neoecoae.api.workstation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationStructures;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.world.BlockSlotRule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.Test;

class WorkstationModuleRegistryTest {

    @Test
    void workstationModuleRegistryAndStructureSpecsAreValid() {
        assertNotNull(NERegistries.WORKSTATION_MODULE);
        assertEquals(NERegistries.Keys.WORKSTATION_MODULE, NERegistries.WORKSTATION_MODULE.key());

        var baseSpec = WorkstationStructures.largeWorkstation();
        var slots = baseSpec.resolveSlots(0);
        assertEquals(12, slots.size());
        assertTrue(slots.stream().anyMatch(s -> s.controller() && s.localPos().equals(BlockPos.ZERO)));

        var coolingSlot = slots.stream().filter(s -> s.role().equals(SlotRole.COOLING_MODULE)).findFirst().orElseThrow();
        var smartCoolingDefault = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.get().defaultBlockState();
        assertTrue(coolingSlot.rule().matches(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING.get().defaultBlockState()));
        assertTrue(coolingSlot.rule().matches(smartCoolingDefault.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)));
        assertFalse(coolingSlot.rule().matches(smartCoolingDefault.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)));
        assertEquals(2, ((BlockSlotRule) coolingSlot.rule()).acceptedItems().size());

        var smartSpec = WorkstationStructures.largeWorkstationWithSmartCooling();
        var smartSlot = smartSpec.resolveSlots(0).stream()
            .filter(s -> s.role().equals(SlotRole.COOLING_MODULE)).findFirst().orElseThrow();
        assertTrue(smartSlot.rule().canUpgradeFrom(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING.get().defaultBlockState()));
    }
}
