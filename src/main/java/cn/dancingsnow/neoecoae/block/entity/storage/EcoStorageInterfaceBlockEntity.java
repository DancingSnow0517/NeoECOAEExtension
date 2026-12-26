package cn.dancingsnow.neoecoae.block.entity.storage;

import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import appeng.api.networking.GridFlags;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Sole ME cable connection point for an ECO Storage Subsystem.
 * Carries {@link GridFlags#REQUIRE_CHANNEL} and stores the interface operating mode
 * (fast-transfer engine and Storage Interface UI wired in Phase 3B).
 */
public final class EcoStorageInterfaceBlockEntity extends EcoNetworkedBlockEntity implements StorageMember {
    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    @Persisted(key = "storage_mode")
    @DescSynced
    private EcoStorageMode storageMode = EcoStorageMode.STORAGE;

    public EcoStorageInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setIdlePowerUsage(2.0D)
            .setVisualRepresentation(state.getBlock());
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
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

    public EcoStorageMode storageMode() {
        return storageMode;
    }

    public void setStorageMode(EcoStorageMode mode) {
        if (this.storageMode != mode) {
            this.storageMode = mode;
            saveChanges();
            EcoStorageSystemBlockEntity host = findController();
            if (host != null) {
                host.syncControllerBlockState();
            }
        }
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
