package cn.dancingsnow.neoecoae.client.multiblock;

import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSlot;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import com.lowdragmc.lowdraglib2.utils.data.BlockInfo;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pure client-side reusable {@link TrackedDummyWorld} wrapper populated directly from any
 * {@link StructureSpec}{@code <BlockState>}.
 *
 * <p>Never instantiates block entities in the virtual world ({@code new BlockInfo(state, false)}), keeping
 * previews lightweight and safe across auto-builder windows, JEI/EMI recipe previews, and GuideME scenes.
 */
public final class ClientMultiblockPreviewWorld {
    private final TrackedDummyWorld world = new TrackedDummyWorld();

    public TrackedDummyWorld world() {
        return world;
    }

    public void clear() {
        world.setBlockFilter(pos -> true);
        world.clear();
    }

    public Set<BlockPos> populate(
        StructureSpec<BlockState> spec,
        StructureOrientation orientation,
        int repeats
    ) {
        return populate(spec, orientation, repeats, (slot, state) -> state);
    }

    public Set<BlockPos> populate(
        StructureSpec<BlockState> spec,
        StructureOrientation orientation,
        int repeats,
        BiFunction<StructureSlot<BlockState>, BlockState, BlockState> stateDecorator
    ) {
        int clampedRepeats = Math.clamp(repeats, spec.minRepeats(), spec.maxRepeats());
        Map<BlockPos, BlockState> resolved = spec.resolveWorldStates(
            BlockPos.ZERO,
            orientation,
            clampedRepeats,
            stateDecorator
        );
        Map<BlockPos, BlockInfo> blocks = new LinkedHashMap<>(resolved.size());
        for (Map.Entry<BlockPos, BlockState> entry : resolved.entrySet()) {
            blocks.put(entry.getKey(), new BlockInfo(entry.getValue(), false));
        }

        world.setBlockFilter(pos -> true);
        world.clear();
        world.addBlocks(blocks);
        Set<BlockPos> positions = Set.copyOf(blocks.keySet());
        world.setBlockFilter(positions::contains);
        return positions;
    }
}
