package cn.dancingsnow.neoecoae.multiblock.placement;

import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockReplacement;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.network.NENetworkSwitchUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Shared state machine for the three system multiblock builders.
 * Persisted and description-synced values remain on the owning block entity so
 * their existing NBT keys and network field layout do not change.
 */
public final class MultiBlockBuildController {
    private static final int FIXED_COLUMNS = 4;
    private final Host host;
    private MultiBlockBuildSession buildSession;
    private UUID buildPlayerId;
    private SwitchMode selectedSwitch = SwitchMode.NORMAL;
    private SwitchMode extensionSwitch = SwitchMode.CASING;

    public enum SwitchMode {
        UNSUPPORTED, CASING, NORMAL, HIGH_ENERGY;

        SwitchMode next(SwitchMode installed) {
            return switch (this) {
                case CASING -> NORMAL;
                case NORMAL -> HIGH_ENERGY;
                case HIGH_ENERGY -> installed;
                case UNSUPPORTED -> UNSUPPORTED;
            };
        }
    }

    public MultiBlockBuildController(Host host) {
        this.host = host;
    }

    public void tick(Level level) {
        if (!(level instanceof ServerLevel serverLevel) || !host.isBuildInProgress() || buildSession == null) {
            return;
        }

        ServerPlayer buildPlayer = buildPlayerId == null
            ? null
            : serverLevel.getServer().getPlayerList().getPlayer(buildPlayerId);
        if (buildPlayer == null) {
            finish(false);
            return;
        }

        switch (MultiBlockPlacementService.tickBuild(serverLevel, buildSession, buildPlayer)) {
            case WAITING, ADVANCED -> {
            }
            case COMPLETED -> finish(true);
            case BLOCKED -> finish(false);
        }
    }

    public void increaseBuildLength(Player player) {
        changeBuildLength(player, 1);
    }

    public void decreaseBuildLength(Player player) {
        changeBuildLength(player, -1);
    }

    private boolean isBusy() {
        return host.isBuildInProgress() || ECOMultiblockReplacement.isActive(host.getBuildLevel(), host.getBuildPosition());
    }

    private void changeBuildLength(Player player, int delta) {
        if (!host.canPlayerInteract(player) || isBusy()) {
            return;
        }
        host.setSelectedBuildLength(Math.clamp(
            host.getSelectedBuildLength() + delta,
            host.getMinBuildLength(),
            host.getMaxBuildLength()
        ));
        host.buildStateChanged();
    }

    public SwitchMode switchMode() {
        return switchMode(host.getBuildDefinition());
    }

    private SwitchMode switchMode(@Nullable MultiBlockDefinition base) {
        if ((base != NEMultiBlocks.CRAFTING_SYSTEM_L9 && base != NEMultiBlocks.COMPUTATION_SYSTEM_L9)
            || !(host instanceof NEBlockEntity<?, ?> entity) || entity.getTier() == null
            || !NENetworkSwitchUtil.canUseNetworkSwitch(entity.getTier())) {
            return SwitchMode.UNSUPPORTED;
        }
        if (!host.isFormed()) {
            return selectedSwitch;
        }
        SwitchMode installed = installedSwitch();
        return switch (installed) {
            case HIGH_ENERGY -> installed;
            case NORMAL -> extensionSwitch == SwitchMode.HIGH_ENERGY ? extensionSwitch : installed;
            default -> extensionSwitch;
        };
    }

    private SwitchMode installedSwitch() {
        if (host.hasHighEnergyNetworkSwitch()) {
            return SwitchMode.HIGH_ENERGY;
        }
        return host.hasNormalNetworkSwitch() ? SwitchMode.NORMAL : SwitchMode.CASING;
    }

    public void cycleSwitch(Player player) {
        if (!host.canPlayerInteract(player) || isBusy()) {
            return;
        }
        SwitchMode current = switchMode();
        if (current == SwitchMode.UNSUPPORTED) {
            return;
        }
        if (host.isFormed()) {
            extensionSwitch = current.next(installedSwitch());
        } else {
            selectedSwitch = current.next(SwitchMode.CASING);
        }
    }

    private @Nullable MultiBlockDefinition selectedDefinition() {
        MultiBlockDefinition base = host.getBuildDefinition();
        return withSwitch(base, switchMode(base));
    }

    public static @Nullable MultiBlockDefinition withSwitch(@Nullable MultiBlockDefinition base, SwitchMode mode) {
        if (base == NEMultiBlocks.CRAFTING_SYSTEM_L9) {
            if (mode == SwitchMode.NORMAL) {
                return NEMultiBlocks.CRAFTING_L9_NORMAL;
            }
            if (mode == SwitchMode.HIGH_ENERGY) {
                return NEMultiBlocks.CRAFTING_L9_HIGH_ENERGY;
            }
        } else if (base == NEMultiBlocks.COMPUTATION_SYSTEM_L9) {
            if (mode == SwitchMode.NORMAL) {
                return NEMultiBlocks.COMPUTATION_L9_NORMAL;
            }
            if (mode == SwitchMode.HIGH_ENERGY) {
                return NEMultiBlocks.COMPUTATION_L9_HIGH_ENERGY;
            }
        }
        return base;
    }

    public void autoBuild(Player player) {
        if (!host.canPlayerInteract(player)
            || !(host.getBuildLevel() instanceof ServerLevel serverLevel)
            || !(player instanceof ServerPlayer serverPlayer)
            || isBusy()) {
            return;
        }

        MultiBlockDefinition definition = selectedDefinition();
        if (definition == null) {
            return;
        }
        int buildLength = Math.clamp(
            host.getSelectedBuildLength(),
            definition.getExpandMin(),
            definition.getExpandMax()
        );
        host.setSelectedBuildLength(buildLength);
        MultiBlockPlacementPlan plan = createPlan(serverLevel, definition, buildLength);
        if (plan == null) {
            return;
        }

        if (plan.getMissingBlocks().isEmpty()) {
            if (host.isFormed()) {
                return;
            }
            host.rebuildAfterBuild();
            serverPlayer.closeContainer();
            return;
        }
        if (serverPlayer.isCreative()) {
            if (!MultiBlockPlacementService.buildInstant(serverLevel, plan, serverPlayer)) {
                return;
            }
            host.rebuildAfterBuild();
            serverPlayer.closeContainer();
            return;
        }

        buildSession = MultiBlockPlacementService.createBuildSession(serverLevel, plan);
        buildPlayerId = serverPlayer.getUUID();
        host.setBuildInProgress(true);
        host.buildStateChanged();
        serverPlayer.closeContainer();
    }

    public void setMirrorBuild(Player player, boolean mirrorBuild) {
        // A formed structure's mirroring is fixed; extensions follow it.
        if (!host.canPlayerInteract(player) || isBusy() || host.isFormed()) {
            return;
        }
        host.setMirrorBuild(mirrorBuild);
        host.buildStateChanged();
    }

    public @Nullable MultiBlockPlacementPlan createLocalPreviewPlan() {
        Level level = host.getBuildLevel();
        MultiBlockDefinition definition = selectedDefinition();
        if (level == null || definition == null) {
            return null;
        }
        int buildLength = Math.clamp(
            host.getSelectedBuildLength(),
            definition.getExpandMin(),
            definition.getExpandMax()
        );
        return createPlan(level, definition, buildLength);
    }

    /** A formed system may upgrade its switch without adding another column. */
    private @Nullable MultiBlockPlacementPlan createPlan(
            Level level,
            MultiBlockDefinition definition,
            int buildLength
    ) {
        if (!host.isFormed()) {
            return MultiBlockPlacementService.preview(
                    level,
                    host.getBuildPosition(),
                    host.getBuildState(),
                    definition,
                    buildLength,
                    host.isMirrorBuild()
            );
        }
        int formedLength = getFormedBuildLength();
        if (formedLength < definition.getExpandMin() || buildLength < formedLength
            || (buildLength == formedLength && !hasPendingUpgrade())) {
            return null;
        }
        return MultiBlockPlacementService.previewExtension(
                level,
                host.getBuildPosition(),
                host.getBuildState(),
                definition,
                formedLength,
                buildLength,
                host.isMirrored()
        );
    }

    private boolean hasPendingUpgrade() {
        SwitchMode mode = switchMode();
        return mode != SwitchMode.UNSUPPORTED && mode != installedSwitch();
    }

    /** Repeat count of the formed structure: its footprint spans the repeats plus four fixed columns. */
    private int getFormedBuildLength() {
        if (!(host instanceof NEBlockEntity<?, ?> entity) || entity.getCluster() == null) {
            return 0;
        }
        BlockPos min = entity.getCluster().getBoundsMin();
        BlockPos max = entity.getCluster().getBoundsMax();
        return Math.max(max.getX() - min.getX(), max.getZ() - min.getZ()) + 1 - FIXED_COLUMNS;
    }

    private void finish(boolean rebuild) {
        buildSession = null;
        buildPlayerId = null;
        host.setBuildInProgress(false);
        if (rebuild) {
            host.rebuildAfterBuild();
        }
        host.buildStateChanged();
    }

    public interface Host {
        @Nullable Level getBuildLevel();

        BlockPos getBuildPosition();

        BlockState getBuildState();

        @Nullable MultiBlockDefinition getBuildDefinition();

        int getMinBuildLength();

        int getMaxBuildLength();

        int getSelectedBuildLength();

        void setSelectedBuildLength(int length);

        boolean isMirrorBuild();

        /** Mirroring of the formed structure, which extensions must follow regardless of the mirror toggle. */
        boolean isMirrored();

        void setMirrorBuild(boolean mirrorBuild);

        boolean isBuildInProgress();

        void setBuildInProgress(boolean buildInProgress);

        boolean isFormed();

        default boolean hasNormalNetworkSwitch() {
            return false;
        }

        default boolean hasHighEnergyNetworkSwitch() {
            return false;
        }

        boolean canPlayerInteract(Player player);

        void rebuildAfterBuild();

        void buildStateChanged();
    }
}
