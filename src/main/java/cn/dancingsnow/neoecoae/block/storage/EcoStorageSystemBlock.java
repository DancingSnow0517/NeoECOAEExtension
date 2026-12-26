package cn.dancingsnow.neoecoae.block.storage;

import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.content.storage.StorageStructures;
import cn.dancingsnow.neoecoae.ui.kit.EcoBuildPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoSideBar;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Storage Subsystem Host controller block (L4 / L6 / L9).
 */
public final class EcoStorageSystemBlock extends Block implements EntityBlock, BlockUIMenuType.BlockUI {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty FORMED = IntegratedWorkingStationBlock.FORMED;
    public static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");
    public static final EnumProperty<EcoStorageMode> STORAGE_MODE =
        EnumProperty.create("storage_mode", EcoStorageMode.class);

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<BlockEntityType<EcoStorageSystemBlockEntity>> beTypeSupplier;

    public EcoStorageSystemBlock(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<BlockEntityType<EcoStorageSystemBlockEntity>> beTypeSupplier
    ) {
        super(properties.noOcclusion());
        this.tierSupplier = tierSupplier;
        this.beTypeSupplier = beTypeSupplier;
        registerDefaultState(getStateDefinition().any()
            .setValue(FACING, Direction.NORTH)
            .setValue(FORMED, false)
            .setValue(MIRRORED, false)
            .setValue(STORAGE_MODE, EcoStorageMode.STORAGE));
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORMED, MIRRORED, STORAGE_MODE);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && !oldState.is(state.getBlock())) {
            if (serverLevel.getBlockEntity(pos) instanceof EcoStorageSystemBlockEntity host) {
                host.recheckStructure(serverLevel);
            }
        }
    }

    /**
     * Scans nearby blocks when any storage multiblock component is placed so the nearest host forms immediately.
     */
    public static void tryFormAround(ServerLevel level, BlockPos placedPos) {
        int maxHorizontal = StorageStructures.maxTotalLength();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -maxHorizontal; dx <= maxHorizontal; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos candidate = placedPos.offset(dx, dy, dz);
                    if (level.isLoaded(candidate)
                        && level.getBlockEntity(candidate) instanceof EcoStorageSystemBlockEntity host) {
                        host.recheckStructure(level);
                    }
                }
            }
        }
        // Also scan rotated axes (N/S expanded along Z)
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -maxHorizontal; dz <= maxHorizontal; dz++) {
                if (Math.abs(dz) <= 2) {
                    continue;
                }
                for (int dx = -2; dx <= 2; dx++) {
                    BlockPos candidate = placedPos.offset(dx, dy, dz);
                    if (level.isLoaded(candidate)
                        && level.getBlockEntity(candidate) instanceof EcoStorageSystemBlockEntity host) {
                        host.recheckStructure(level);
                    }
                }
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        BlockHitResult hitResult
    ) {
        if (!(level.getBlockEntity(pos) instanceof EcoStorageSystemBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BlockUIMenuType.openUI(serverPlayer, pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        if (!(holder.player.level().getBlockEntity(holder.pos) instanceof EcoStorageSystemBlockEntity host)) {
            return ModularUI.of(UI.empty(), holder.player);
        }
        // Phase 3A interim host panel exposing variable-length + mirror EcoBuildPanel for immediate testing
        // (replaced by full StorageHostPanel in Phase 3C).
        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(178).height(206));
        root.setOverflowVisible(true);

        TextElement title = new TextElement();
        title.setText(getName());
        title.addClass("eco-title");
        title.layout(l -> l.width(160).height(10));
        root.addChild(title);

        TextElement status = new TextElement();
        status.setText(Component.translatable(
            host.isMultiblockFormed()
                ? "gui.neoecoae.storage.status_formed"
                : "gui.neoecoae.storage.status_unformed",
            host.driveCount(),
            host.energyCellCount()
        ));
        status.addClass(host.isMultiblockFormed() ? "eco-label-ok" : "eco-label-muted");
        status.layout(l -> l.width(160).height(10));
        root.addChild(status);

        UIElement builderWindow = EcoBuildPanel.createFloatingWindow(
            Component.translatable("gui.neoecoae.builder.title"),
            holder.player,
            holder.pos,
            host::frontFacing,
            List.of(new EcoBuildPanel.VariantOption(
                getName(),
                () -> new ItemStack(this),
                () -> StorageStructures.storageSystem(host.tier())
            )),
            () -> {
                if (host.getLevel() instanceof ServerLevel serverLevel) {
                    host.recheckStructure(serverLevel);
                }
            }
        );
        builderWindow.layout(l -> l.display(TaffyDisplay.FLEX));
        root.addChild(builderWindow);

        Button builderBtn = EcoSideBar.createIconButton("eco-icon-builder");
        builderBtn.setOnClick(e -> builderWindow.layout(l -> l.display(TaffyDisplay.FLEX)));
        builderBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.title").withStyle(ChatFormatting.WHITE)
        ));
        root.addChild(EcoSideBar.leftButtons(List.of(EcoSideBar.createGuideButton(), builderBtn)));

        return EcoModularUI.create(root, holder.player);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EcoStorageSystemBlockEntity(beTypeSupplier.get(), pos, state, tierSupplier);
    }
}
