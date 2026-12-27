package cn.dancingsnow.neoecoae.block.entity.computation;

import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationSystemBlock;
import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Base {@link EcoNetworkedBlockEntity} for non-interface ECO Computation Subsystem members.
 * Rejects all external ME cable connections and links exclusively through the Computation Host's
 * internal grid.
 */
public class ComputationMemberBlockEntity extends EcoNetworkedBlockEntity implements ComputationMember {
    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    public ComputationMemberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setIdlePowerUsage(0.0D)
            .setExposedOnSides(Set.of())
            .setVisualRepresentation(state.getBlock());
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return Set.of();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.NONE;
    }

    @Override
    public @Nullable BlockPos controllerPos() {
        return controllerPos;
    }

    @Override
    public void bindController(@Nullable BlockPos pos) {
        BlockPos previous = this.controllerPos;
        BlockPos immutable = pos == null ? null : pos.immutable();
        if ((previous == null && immutable == null)
            || (previous != null && previous.equals(immutable))) {
            return;
        }
        this.controllerPos = immutable;
        onControllerChanged(previous, immutable);
        saveChanges();
    }

    protected void onControllerChanged(@Nullable BlockPos previous, @Nullable BlockPos current) {
        // Subclasses may react to multiblock attach/detach.
    }

    public @Nullable EcoComputationSystemBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof EcoComputationSystemBlockEntity host) {
            return host;
        }
        return null;
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            EcoComputationSystemBlockEntity host = findController();
            if (host != null) {
                host.onMemberChunkLoaded(worldPosition);
                host.syncInternalGridLinks();
            } else {
                EcoComputationSystemBlock.tryFormAround(serverLevel, worldPosition);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        EcoComputationSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberChunkUnloaded(worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        EcoComputationSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberBroken(pos);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
