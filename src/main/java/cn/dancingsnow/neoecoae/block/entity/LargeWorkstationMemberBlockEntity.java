package cn.dancingsnow.neoecoae.block.entity;

import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import cn.dancingsnow.neoecoae.block.IntegratedWorkingStationBlock;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Base for Large Integrated Working Station member BEs (casings, fluid hatches, smart cooling controller).
 *
 * <p>Extends {@link AENetworkedBlockEntity} with {@code setExposedOnSides(Set.of())} and {@link AECableType#NONE},
 * so every member rejects external ME cable connections and enters the ME network exclusively through internal
 * {@code GridHelper.createConnection} links bridged by the formed controller and Pattern Bus Interface.
 */
public abstract class LargeWorkstationMemberBlockEntity extends AENetworkedBlockEntity
    implements LargeWorkstationMember {

    private static final String KEY_CONTROLLER = "controller_pos";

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
        this.controllerPos = immutable;
        saveChanges();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.invalidateCapabilities(this.worldPosition);
        }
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

    @Override
    public void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (controllerPos != null) {
            output.store(KEY_CONTROLLER, BlockPos.CODEC, controllerPos);
        }
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        controllerPos = input.read(KEY_CONTROLLER, BlockPos.CODEC).orElse(null);
    }
}
