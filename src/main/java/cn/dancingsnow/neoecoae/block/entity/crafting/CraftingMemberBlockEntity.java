package cn.dancingsnow.neoecoae.block.entity.crafting;

import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingSystemBlock;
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
 * Base {@link EcoNetworkedBlockEntity} for non-interface ECO Crafting Subsystem members.
 * Rejects all external ME cable connections and links exclusively through the Crafting Host's
 * internal grid.
 */
public class CraftingMemberBlockEntity extends EcoNetworkedBlockEntity implements CraftingMember {
    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    public CraftingMemberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
        // Subclasses may wake grid ticking or refresh cached capability state.
    }

    public @Nullable EcoCraftingSystemBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof EcoCraftingSystemBlockEntity host) {
            return host;
        }
        return null;
    }

    public void wakeGrid() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
        if (level instanceof ServerLevel serverLevel) {
            EcoCraftingSystemBlockEntity host = findController();
            if (host != null) {
                host.onMemberChunkLoaded(worldPosition);
                host.syncInternalGridLinks();
            } else {
                EcoCraftingSystemBlock.tryFormAround(serverLevel, worldPosition);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        EcoCraftingSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberChunkUnloaded(worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        EcoCraftingSystemBlockEntity host = findController();
        if (host != null) {
            host.onMemberBroken(pos);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
