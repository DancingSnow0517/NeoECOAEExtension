package cn.dancingsnow.neoecoae.content.workstation;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.world.BlockSlotRule;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.Nullable;

/**
 * Authoritative {@link StructureSpec} definitions for the 3x2x2 Large Integrated Working Station.
 * Shared identically by formation matching, auto-building, and future LDLib2/JEI virtual previews.
 */
public final class WorkstationStructures {
    private static volatile @Nullable StructureSpec<BlockState> largeWorkstation;
    private static volatile @Nullable StructureSpec<BlockState> largeWorkstationSmartCooling;

    private WorkstationStructures() {
    }

    public static StructureSpec<BlockState> largeWorkstation() {
        StructureSpec<BlockState> cached = largeWorkstation;
        if (cached != null) {
            return cached;
        }
        var casing = BlockSlotRule.exactBlock(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING.get());
        var controller = BlockSlotRule.exactBlock(WorkstationContent.INTEGRATED_WORKING_STATION.get());
        var smartCooling = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.get()
            .defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        var coolingSlot = casing.accepting(smartCooling);
        var interfaceRule = BlockSlotRule.exactState(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.get()
                .defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
        );
        var inputHatch = BlockSlotRule.exactBlock(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH.get());
        var outputHatch = BlockSlotRule.exactBlock(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH.get());

        // Controller-anchored local coordinates (controller at (0,0,0) facing NORTH; +X=EAST, +Y=UP, +Z=SOUTH/BACK):
        // Upper layer (y = 0):  [-1,0,0]=casing, [0,0,0]=controller, [+1,0,0]=casing
        //                       [-1,0,1]=casing, [0,0,1]=casing|smart_cooling, [+1,0,1]=casing
        // Lower layer (y = -1): [-1,-1,0]=casing, [0,-1,0]=casing, [+1,-1,0]=casing
        //                       [-1,-1,1]=output_hatch, [0,-1,1]=interface, [+1,-1,1]=input_hatch
        StructureSpec<BlockState> spec = StructureSpec.<BlockState>builder(
                "large_integrated_working_station",
                MultiblockKind.WORKSTATION
            )
            .controller(controller)
            .slot(-1, 0, 0, SlotRole.CASING, casing)
            .slot(1, 0, 0, SlotRole.CASING, casing)
            .slot(-1, 0, 1, SlotRole.CASING, casing)
            .slot(0, 0, 1, SlotRole.COOLING_MODULE, coolingSlot)
            .slot(1, 0, 1, SlotRole.CASING, casing)
            .slot(-1, -1, 0, SlotRole.CASING, casing)
            .slot(0, -1, 0, SlotRole.CASING, casing)
            .slot(1, -1, 0, SlotRole.CASING, casing)
            .slot(-1, -1, 1, SlotRole.OUTPUT_HATCH, outputHatch)
            .slot(0, -1, 1, SlotRole.INTERFACE, interfaceRule)
            .slot(1, -1, 1, SlotRole.INPUT_HATCH, inputHatch)
            .build();
        largeWorkstation = spec;
        return spec;
    }

    public static StructureSpec<BlockState> largeWorkstationWithSmartCooling() {
        StructureSpec<BlockState> cached = largeWorkstationSmartCooling;
        if (cached != null) {
            return cached;
        }
        BlockState smartCooling = WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_SMART_COOLING_MODULE.get()
            .defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        BlockSlotRule rule = BlockSlotRule.exactState(smartCooling)
            .upgradeableFrom(WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_CASING.get());
        StructureSpec<BlockState> spec = largeWorkstation().withRoleRule(
            "large_integrated_working_station_smart_cooling",
            SlotRole.COOLING_MODULE,
            rule
        );
        largeWorkstationSmartCooling = spec;
        return spec;
    }
}
