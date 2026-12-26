package cn.dancingsnow.neoecoae.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class StructureMatcherAndLifecycleTest {

    static final class TestWorld implements WorldView<String> {
        private final Map<BlockPos, String> blocks = new HashMap<>();
        private final Set<BlockPos> unloaded = new HashSet<>();

        void set(BlockPos pos, String block) {
            blocks.put(pos.immutable(), block);
        }

        void unload(BlockPos pos) {
            unloaded.add(pos.immutable());
        }

        void reload(BlockPos pos) {
            unloaded.remove(pos.immutable());
        }

        @Override
        public boolean isLoaded(BlockPos pos) {
            return !unloaded.contains(pos);
        }

        @Override
        public String get(BlockPos pos) {
            if (unloaded.contains(pos)) {
                fail("Engine must never read block state from unloaded position: " + pos);
            }
            return blocks.getOrDefault(pos, "air");
        }
    }

    static SlotPredicate<String> exact(String id) {
        return new SlotPredicate<>() {
            @Override
            public boolean matches(String state) {
                return id.equals(state);
            }

            @Override
            public String targetState() {
                return id;
            }
        };
    }

    static SlotPredicate<String> anyOf(String canonical, String... accepted) {
        Set<String> set = new HashSet<>();
        set.add(canonical);
        set.addAll(Set.of(accepted));
        return new SlotPredicate<>() {
            @Override
            public boolean matches(String state) {
                return set.contains(state);
            }

            @Override
            public String targetState() {
                return canonical;
            }
        };
    }

    private static StructureSpec<String> workstation3x2x2() {
        SlotPredicate<String> casing = exact("casing");
        return StructureSpec.<String>builder("test_workstation", MultiblockKind.WORKSTATION)
            .controller(exact("controller"))
            .slot(-1, 0, 0, SlotRole.CASING, casing)
            .slot(1, 0, 0, SlotRole.CASING, casing)
            .slot(-1, 0, 1, SlotRole.CASING, casing)
            .slot(0, 0, 1, SlotRole.COOLING_MODULE, anyOf("casing", "smart_cooling"))
            .slot(1, 0, 1, SlotRole.CASING, casing)
            .slot(-1, -1, 0, SlotRole.CASING, casing)
            .slot(0, -1, 0, SlotRole.CASING, casing)
            .slot(1, -1, 0, SlotRole.CASING, casing)
            .slot(-1, -1, 1, SlotRole.OUTPUT_HATCH, exact("output_hatch"))
            .slot(0, -1, 1, SlotRole.INTERFACE, exact("interface"))
            .slot(1, -1, 1, SlotRole.INPUT_HATCH, exact("input_hatch"))
            .build();
    }

    private static StructureSpec<String> variableLineSpec() {
        return StructureSpec.<String>builder("test_var", MultiblockKind.STORAGE)
            .repeats(1, 5)
            .mirrorable(true)
            .controller(exact("controller"))
            .repeatable(-1, 0, 0, Direction.WEST, SlotRole.DRIVE, exact("drive"))
            .shifted(-1, 0, 0, Direction.WEST, 0, SlotRole.CASING, exact("end_cap"))
            .build();
    }

    private static void stamp(TestWorld world, StructureSpec<String> spec, BlockPos origin, StructureOrientation o, int repeats) {
        for (StructureSlot<String> slot : spec.resolveSlots(repeats)) {
            world.set(o.localToWorld(origin, slot.localPos()), slot.rule().targetState());
        }
    }

    @Test
    void formsFixedWorkstationWithOptionalSmartCoolingAndEnforcesAdjacentIsolation() {
        StructureSpec<String> spec = workstation3x2x2();
        TestWorld world = new TestWorld();
        OwnershipRegistry ownership = new OwnershipRegistry();

        BlockPos c1 = new BlockPos(0, 10, 0);
        StructureOrientation north = StructureOrientation.of(Direction.NORTH, false);
        stamp(world, spec, c1, north, 0);
        world.set(new BlockPos(0, 10, 1), "smart_cooling");

        MultiblockInstance<String> m1 = new MultiblockInstance<>(spec, c1);
        var t1 = m1.recheck(world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.FORMED, t1.kind());
        assertEquals(12, m1.members().size());
        assertEquals(12, ownership.claimedBlockCount());

        // Place a second controller overlapping c1's rightmost casing column (distance 0 overlap)
        BlockPos c2 = new BlockPos(2, 10, 0);
        stamp(world, spec, c2, north, 0);
        // Restore c1's claimed casing at (1, 10, 0) (which is also c2's left casing)
        MultiblockInstance<String> m2 = new MultiblockInstance<>(spec, c2);
        var t2 = m2.recheck(world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.UNCHANGED, t2.kind());
        assertFalse(m2.isFormed(), "Second multiblock must never steal blocks owned by first");

        // Once first disbands on genuine break, second can immediately form
        var breakTransition = m1.onMemberBroken(new BlockPos(-1, 10, 0), ownership);
        assertEquals(MultiblockInstance.TransitionKind.DISBANDED, breakTransition.kind());
        assertEquals(0, ownership.claimedBlockCount());

        var t2After = m2.recheck(world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.FORMED, t2After.kind());
        assertTrue(m2.isFormed());
    }

    @Test
    void chunkUnloadHibernatesWithoutReadingUnloadedBlocksAndResumesCleanly() {
        StructureSpec<String> spec = workstation3x2x2();
        TestWorld world = new TestWorld();
        OwnershipRegistry ownership = new OwnershipRegistry();

        BlockPos origin = new BlockPos(0, 64, 0);
        stamp(world, spec, origin, StructureOrientation.of(Direction.NORTH, false), 0);

        MultiblockInstance<String> instance = new MultiblockInstance<>(spec, origin);
        assertEquals(MultiblockInstance.TransitionKind.FORMED, instance.recheck(world, ownership, Direction.NORTH).kind());

        BlockPos remoteMember = new BlockPos(1, 63, 1);
        world.unload(remoteMember);

        // Unload notification never touches world and preserves claims
        var unloadT = instance.onMemberChunkUnloaded(remoteMember);
        assertEquals(MultiblockInstance.TransitionKind.HIBERNATED, unloadT.kind());
        assertTrue(instance.isHibernated());
        assertEquals(12, ownership.claimedBlockCount());

        // Recheck while unloaded stays hibernated and NEVER calls world.get(remoteMember)
        assertEquals(MultiblockInstance.TransitionKind.UNCHANGED, instance.recheck(world, ownership, Direction.NORTH).kind());
        assertTrue(instance.isHibernated());

        // Reload resumes seamlessly
        world.reload(remoteMember);
        var resumeT = instance.onMemberChunkLoaded(remoteMember, world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.RESUMED, resumeT.kind());
        assertTrue(instance.isFormed());

        // Unload again, corrupt block while unloaded, reload -> cleanly disbands
        world.unload(remoteMember);
        instance.onMemberChunkUnloaded(remoteMember);
        world.set(remoteMember, "air");
        world.reload(remoteMember);
        var disbandT = instance.onMemberChunkLoaded(remoteMember, world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.DISBANDED, disbandT.kind());
        assertEquals(MultiblockLifecycleState.UNFORMED, instance.state());
        assertEquals(0, ownership.claimedBlockCount());
    }

    @Test
    void variableLengthFormsMirroredAndIgnoresDistantUnloadedChunksAndExpands() {
        StructureSpec<String> spec = variableLineSpec();
        TestWorld world = new TestWorld();
        OwnershipRegistry ownership = new OwnershipRegistry();

        BlockPos origin = new BlockPos(0, 64, 0);
        // Mirrored length 2: controller at 0, drives at +1, +2, end_cap at +3
        StructureOrientation mirrored = StructureOrientation.of(Direction.NORTH, true);
        stamp(world, spec, origin, mirrored, 2);
        // Unload distant positions beyond length 2: matcher must never touch them
        world.unload(new BlockPos(4, 64, 0));
        world.unload(new BlockPos(5, 64, 0));
        // Also ensure unmirrored side (-1) fails immediately with air
        world.set(new BlockPos(-1, 64, 0), "air");

        MultiblockInstance<String> instance = new MultiblockInstance<>(spec, origin);
        var formed = instance.recheck(world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.FORMED, formed.kind());
        assertEquals(mirrored, instance.orientation());
        assertEquals(2, instance.repeats());
        assertEquals(4, instance.members().size());

        // Expand from repeats 2 -> 4
        world.reload(new BlockPos(4, 64, 0));
        world.reload(new BlockPos(5, 64, 0));
        world.set(new BlockPos(3, 64, 0), "drive");
        world.set(new BlockPos(4, 64, 0), "drive");
        world.set(new BlockPos(5, 64, 0), "end_cap");

        var expanded = instance.recheck(world, ownership, Direction.NORTH);
        assertEquals(MultiblockInstance.TransitionKind.RECONFIGURED, expanded.kind());
        assertEquals(4, instance.repeats());
        assertEquals(Set.of(new BlockPos(4, 64, 0), new BlockPos(5, 64, 0)), expanded.addedMembers());
        assertTrue(expanded.removedMembers().isEmpty());
        assertEquals(6, ownership.claimedBlockCount());
    }
}
