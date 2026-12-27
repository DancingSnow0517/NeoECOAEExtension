package cn.dancingsnow.neoecoae.block.entity.crafting;

import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingSystemBlock;
import cn.dancingsnow.neoecoae.block.entity.EcoNetworkedBlockEntity;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingPatternManagerPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Sole external ME cable connection point for the ECO Crafting Subsystem and entry point for the
 * unified Pattern Manager UI.
 */
public final class EcoCraftingInterfaceBlockEntity extends EcoNetworkedBlockEntity implements CraftingMember {
    @Persisted(key = "controller_pos")
    @DescSynced
    private @Nullable BlockPos controllerPos;

    public EcoCraftingInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
            .setIdlePowerUsage(16.0D)
            .setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(state.getBlock());
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.DENSE_SMART;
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

    public @Nullable EcoCraftingSystemBlockEntity findController() {
        if (controllerPos == null || level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        if (level.getBlockEntity(controllerPos) instanceof EcoCraftingSystemBlockEntity host) {
            return host;
        }
        return null;
    }

    public List<EcoCraftingPatternBusBlockEntity> patternBuses() {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller == null ? List.of() : controller.patternDomainBuses();
    }

    public ModularUI createUI(Player player) {
        return CraftingPatternManagerPanel.createForInterface(this, player);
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
