package cn.dancingsnow.neoecoae.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import cn.dancingsnow.neoecoae.multiblock.StructureMatcherAndLifecycleTest.TestWorld;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class BuildPlannerAndSessionTest {

    private static SlotPredicate<String> upgradeable(String target, String previous) {
        return new SlotPredicate<>() {
            @Override
            public boolean matches(String state) {
                return target.equals(state);
            }

            @Override
            public String targetState() {
                return target;
            }

            @Override
            public boolean canUpgradeFrom(String existingState) {
                return previous.equals(existingState);
            }
        };
    }

    private static StructureSpec<String> expandableWithSwitch() {
        return StructureSpec.<String>builder("expandable", MultiblockKind.CRAFTING)
            .repeats(1, 4)
            .mirrorable(true)
            .controller(StructureMatcherAndLifecycleTest.exact("controller"))
            .slot(1, 0, 0, SlotRole.NETWORK_SWITCH, upgradeable("switch", "casing"))
            .repeatable(-1, 0, 0, Direction.WEST, SlotRole.WORKER, StructureMatcherAndLifecycleTest.exact("worker"))
            .shifted(-1, 0, 0, Direction.WEST, 0, SlotRole.CASING, StructureMatcherAndLifecycleTest.exact("end_cap"))
            .build();
    }

    @Test
    void plansIncrementalExpansionAndPlacesOldEndCapAndUpgradesLast() {
        StructureSpec<String> spec = expandableWithSwitch();
        TestWorld world = new TestWorld();
        BlockPos origin = BlockPos.ZERO;
        StructureOrientation north = StructureOrientation.of(Direction.NORTH, false);

        // Existing length-1 formed structure with casing in switch slot
        world.set(new BlockPos(0, 0, 0), "controller");
        world.set(new BlockPos(1, 0, 0), "casing");
        world.set(new BlockPos(-1, 0, 0), "worker");
        world.set(new BlockPos(-2, 0, 0), "end_cap");

        BuildPlan<String> plan = BuildPlanner.plan(spec, world, origin, north, 3, 1, "air"::equals);
        assertTrue(plan.canBuild());
        assertEquals(1, plan.reusedCount(), "Existing worker at (-1,0,0) must be reused");
        assertEquals(4, plan.placeQueue().size());

        // First two placements must be fresh air slots (-3,0,0) worker and (-4,0,0) end_cap
        List<BlockPos> order = plan.placeQueue().stream().map(BuildPlan.PlannedSlot::worldPos).toList();
        assertEquals(new BlockPos(-3, 0, 0), order.get(0));
        assertEquals(new BlockPos(-4, 0, 0), order.get(1));
        assertFalse(plan.placeQueue().get(0).isReplacement());
        assertFalse(plan.placeQueue().get(1).isReplacement());

        // Last two placements must be the in-place upgrade (+1,0,0) and old end-cap replacement (-2,0,0)
        assertTrue(plan.placeQueue().get(2).isReplacement());
        assertTrue(plan.placeQueue().get(3).isReplacement());
        assertEquals(Set.of(new BlockPos(1, 0, 0), new BlockPos(-2, 0, 0)), Set.of(order.get(2), order.get(3)));
    }

    @Test
    void detectsConflictsAndUnloadedBlocks() {
        StructureSpec<String> spec = expandableWithSwitch();
        TestWorld world = new TestWorld();
        BlockPos origin = BlockPos.ZERO;
        StructureOrientation north = StructureOrientation.of(Direction.NORTH, false);

        world.set(new BlockPos(-1, 0, 0), "bedrock");
        world.unload(new BlockPos(-2, 0, 0));

        BuildPlan<String> plan = BuildPlanner.plan(spec, world, origin, north, 1, null, "air"::equals);
        assertFalse(plan.canBuild());
        assertEquals(List.of(new BlockPos(-1, 0, 0)), plan.conflicts());
        assertEquals(List.of(new BlockPos(-2, 0, 0)), plan.unloadedPositions());
    }

    @Test
    void sessionRespectsDelayPausesWhenBlockedAndResumesToCompletion() {
        StructureSpec<String> spec = expandableWithSwitch();
        TestWorld world = new TestWorld();
        world.set(BlockPos.ZERO, "controller");

        BuildPlan<String> plan = BuildPlanner.plan(spec, world, BlockPos.ZERO,
            StructureOrientation.of(Direction.NORTH, false), 1, null, "air"::equals);
        assertTrue(plan.canBuild());
        assertEquals(3, plan.placeQueue().size());

        BuildSession<String> session = new BuildSession<>(plan, 1);

        // First tick waits for initial delay (1 tick)
        assertEquals(BuildSession.TickResult.WAITING, session.tick(slot -> true));
        // Second tick places slot 0
        assertEquals(BuildSession.TickResult.PLACED, session.tick(slot -> true));
        assertEquals(1, session.placedCount());
        // Cooldown 1 tick
        assertEquals(BuildSession.TickResult.WAITING, session.tick(slot -> true));
        // Blocked when material missing (cursor stays at slot 1)
        assertEquals(BuildSession.TickResult.BLOCKED, session.tick(slot -> false));
        assertEquals(1, session.placedCount());
        // Resumes immediately on next tick once material is available
        assertEquals(BuildSession.TickResult.PLACED, session.tick(slot -> true));
        assertEquals(2, session.placedCount());
        // Cooldown then final slot completes
        assertEquals(BuildSession.TickResult.WAITING, session.tick(slot -> true));
        assertEquals(BuildSession.TickResult.COMPLETED, session.tick(slot -> true));
        assertTrue(session.isFinished());
        assertEquals(3, session.placedCount());
    }

    @Test
    void withRoleRuleDerivesVariantSpecAndResolvesWorldStatesCleanly() {
        StructureSpec<String> base = expandableWithSwitch();
        StructureSpec<String> highEnergy = base.withRoleRule(
            "expandable_high_energy",
            SlotRole.NETWORK_SWITCH,
            upgradeable("high_energy_switch", "switch")
        );

        var states = highEnergy.resolveWorldStates(BlockPos.ZERO, StructureOrientation.of(Direction.NORTH, false), 1);
        assertEquals("high_energy_switch", states.get(new BlockPos(1, 0, 0)));
        assertEquals("worker", states.get(new BlockPos(-1, 0, 0)));
        assertEquals("end_cap", states.get(new BlockPos(-2, 0, 0)));

        // Base spec remains immutable
        var baseStates = base.resolveWorldStates(BlockPos.ZERO, StructureOrientation.of(Direction.NORTH, false), 1);
        assertEquals("switch", baseStates.get(new BlockPos(1, 0, 0)));
    }
}
