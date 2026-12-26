package cn.dancingsnow.neoecoae.block.entity.storage;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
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
 * Base {@link EcoNetworkedBlockEntity} for non-interface ECO Storage Subsystem members (Casings and Vents).
 * Rejects all external ME cable connections and links exclusively through the Storage Host's internal grid.
 */
public class StorageMemberBlockEntity extends EcoNetworkedBlockEntity implements StorageMember {
    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    public StorageMemberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setIdlePowerUsage(0.0)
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
        BlockPos immutable = pos == null ? null : pos.immutable();
        if ((this.controllerPos == null && immutable == null)
            || (this.controllerPos != null && this.controllerPos.equals(immutable))) {
            return;
        }
        this.controllerPos = immutable;
        saveChanges();
    }

    public @Nullable EcoStorageSystemBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof EcoStorageSystemBlockEntity host) {
            return host;
        }
        return null;
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            EcoStorageSystemBlockEntity host = findController();
            if (host != null) {
                host.onMemberChunkLoaded(worldPosition);
                host.syncInternalGridLinks();
            } else {
                EcoStorageSystemBlock.tryFormAround(serverLevel, worldPosition);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberChunkUnloaded(worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        EcoStorageSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberBroken(pos);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
