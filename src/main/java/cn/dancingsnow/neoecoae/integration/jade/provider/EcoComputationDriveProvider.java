package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.computation.IEcoComputationCellItem;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public final class EcoComputationDriveProvider {
    public static final Identifier UID = NeoECOAE.id("eco_computation_drive");

    private EcoComputationDriveProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof EcoComputationDriveBlockEntity drive)) {
                return;
            }
            ItemStack stack = drive.cellStack();
            IEcoComputationCellItem cell = IEcoComputationCellItem.of(stack);
            if (cell == null) {
                return;
            }
            EcoComputationSystemBlockEntity host = drive.findController();
            boolean tierMismatch = host != null && !host.tier().supportsComponentTier(cell.tier());
            data.putBoolean("tierMismatch", tierMismatch);
            if (!tierMismatch) {
                data.putLong("bytes", cell.computationBytes(stack));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }

    public enum Tooltip implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (data.getBooleanOr("tierMismatch", false)) {
                tooltip.add(Component.translatable("jade.neoecoae.computation_cell_tier_too_high")
                    .withStyle(ChatFormatting.RED));
                return;
            }
            long bytes = data.getLongOr("bytes", 0L);
            if (bytes > 0L) {
                tooltip.add(Component.translatable(
                    "jade.neoecoae.computation_drive.bytes",
                    Component.literal(EcoHostFormat.compactBinaryBytes(bytes)).withStyle(ChatFormatting.LIGHT_PURPLE)
                ));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
