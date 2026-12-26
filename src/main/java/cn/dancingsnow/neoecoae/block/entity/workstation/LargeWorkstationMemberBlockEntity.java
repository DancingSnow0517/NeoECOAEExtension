package cn.dancingsnow.neoecoae.block.entity.workstation;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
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
 * Base for Large Integrated Working Station member BEs (casings, fluid hatches, smart cooling controller).
 *
 * <p>Extends {@link EcoNetworkedBlockEntity} with {@code setExposedOnSides(Set.of())} and {@link AECableType#NONE},
 * so every member rejects external ME cable connections and enters the ME network exclusively through internal
 * {@code GridHelper.createConnection} links bridged by the formed controller and Pattern Bus Interface.
 */
public abstract class LargeWorkstationMemberBlockEntity extends EcoNetworkedBlockEntity
    implements LargeWorkstationMember {

    @Persisted(key = "controller_pos")
    @DescSynced
    protected @Nullable BlockPos controllerPos;

    protected LargeWorkstationMemberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setIdlePowerUsage(0.0)
            .setExposedOnSides(Set.of());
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
        BlockPos immutable = pos == null ? null : pos.immutable();
        if ((this.controllerPos == null && immutable == null)
            || (this.controllerPos != null && this.controllerPos.equals(immutable))) {
            return;
        }
        BlockPos previous = this.controllerPos;
        this.controllerPos = immutable;
        saveChanges();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.invalidateCapabilities(this.worldPosition);
        }
        onControllerChanged(previous, immutable);
    }

    protected void onControllerChanged(@Nullable BlockPos previous, @Nullable BlockPos current) {
    }

    public void wakeGrid() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    public @Nullable LargeIntegratedWorkingStationBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof LargeIntegratedWorkingStationBlockEntity controller) {
            return controller;
        }
        return null;
    }

    @Override
    public void onChunkUnloaded() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            controller.onMemberChunkUnloaded(worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            LargeIntegratedWorkingStationBlockEntity controller = findController();
            if (controller != null) {
                controller.onMemberChunkLoaded(worldPosition);
                controller.syncInternalGridLinks();
            } else {
                IntegratedWorkingStationBlock.tryFormLargeAround(serverLevel, worldPosition);
            }
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        if (controller != null) {
            controller.onMemberBroken(pos);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
