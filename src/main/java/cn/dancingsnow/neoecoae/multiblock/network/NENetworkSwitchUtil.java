package cn.dancingsnow.neoecoae.multiblock.network;

import cn.dancingsnow.neoecoae.api.capability.ECOFeature;
import cn.dancingsnow.neoecoae.api.multiblock.ECOMultiblockReplacement;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.api.orientation.RelativeSide;
import cn.dancingsnow.neoecoae.api.ECOTier;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.blocks.NENetworkSwitchBlock;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public final class NENetworkSwitchUtil {
    private static final IOrientationStrategy HORIZONTAL = OrientationStrategies.horizontalFacing();
    private NENetworkSwitchUtil() {}
    public static Direction rightOfController(BlockState state) { return HORIZONTAL.getSide(state, RelativeSide.RIGHT); }
    public static BlockPos switchPosition(BlockPos controllerPos, BlockState state, boolean mirrored) {
        Direction side = mirrored ? HORIZONTAL.getSide(state, RelativeSide.LEFT) : rightOfController(state);
        return controllerPos.relative(side);
    }
    public static boolean isSwitchPosition(BlockPos switchPos, BlockPos controllerPos, BlockState state) {
        return switchPos.equals(switchPosition(controllerPos, state, false))
            || switchPos.equals(switchPosition(controllerPos, state, true));
    }
    public static boolean canUseNetworkSwitch(IECOTier tier) { return tier.supportsFeature(ECOFeature.NETWORK_SWITCH); }
    /** Both exchange modules replace the casing of their own subsystem only. */
    public static boolean isCompatibleSwitch(BlockState state, BlockState casing) {
        if (casing.is(NEBlocks.CRAFTING_CASING.get())) {
            return state.is(NEBlocks.CRAFTING_NETWORK_SWITCH.get())
                || state.is(NEBlocks.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get());
        }
        return casing.is(NEBlocks.COMPUTATION_CASING.get())
            && (state.is(NEBlocks.COMPUTATION_NETWORK_SWITCH.get())
                || state.is(NEBlocks.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get()));
    }
    public static void setFormed(net.minecraft.server.level.ServerLevel level, BlockPos pos, boolean formed) {
        if (ECOMultiblockReplacement.isActive(level, pos)) return;
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(NENetworkSwitchBlock.FORMED) && state.getValue(NENetworkSwitchBlock.FORMED) != formed) level.setBlock(pos, state.setValue(NENetworkSwitchBlock.FORMED, formed), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    public static void clearFormed(net.minecraft.server.level.ServerLevel level, BlockPos controllerPos, BlockState state) {
        updateOwnedSwitch(level, controllerPos, switchPosition(controllerPos, state, false), false);
        updateOwnedSwitch(level, controllerPos, switchPosition(controllerPos, state, true), false);
    }
    public static void syncFormed(net.minecraft.server.level.ServerLevel level, BlockPos controllerPos, BlockState state, boolean mirrored) {
        updateOwnedSwitch(level, controllerPos, switchPosition(controllerPos, state, false), !mirrored);
        updateOwnedSwitch(level, controllerPos, switchPosition(controllerPos, state, true), mirrored);
    }

    private static void updateOwnedSwitch(ServerLevel level, BlockPos controllerPos, BlockPos switchPos, boolean formed) {
        if (!level.hasChunkAt(switchPos)) return;
        if (level.getBlockEntity(switchPos) instanceof NEBlockEntity<?, ?> member && member.getCluster() != null
                && !member.getCluster().containsBlockEntity(level.getBlockEntity(controllerPos))) return;
        setFormed(level, switchPos, formed);
    }
}
