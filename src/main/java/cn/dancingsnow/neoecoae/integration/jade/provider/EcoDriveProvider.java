package cn.dancingsnow.neoecoae.integration.jade.provider;

import appeng.core.localization.GuiText;
import appeng.core.localization.Tooltips;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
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

public final class EcoDriveProvider {
    public static final Identifier UID = NeoECOAE.id("eco_drive");

    private EcoDriveProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof EcoDriveBlockEntity drive)) {
                return;
            }
            ItemStack stack = drive.cellStack();
            if (stack.isEmpty() || !(stack.getItem() instanceof IEcoStorageCellItem cellItem)) {
                return;
            }
            EcoStorageSystemBlockEntity host = drive.findController();
            boolean tierMismatch = host != null && !host.tier().supportsComponentTier(cellItem.tier());
            boolean mounted = drive.isMounted() && !tierMismatch;
            data.putBoolean("tierMismatch", tierMismatch);
            data.putBoolean("infiniteResource", cellItem.isInfinite());
            data.putBoolean("mounted", mounted);

            if (!cellItem.isInfinite()) {
                EcoStorageCell cell = host != null && !tierMismatch
                    ? drive.mountedCell(host)
                    : cellItem.openCell(stack, null);
                if (cell != null) {
                    if (!cell.isUnboundedCapacity()) {
                        data.putLong("usedBytes", cell.usedBytes());
                        data.putLong("totalBytes", cell.totalBytes());
                    }
                    data.putLong("storedItemTypes", cell.usedTypes());
                    data.putLong("totalItemTypes", cell.totalTypes());
                    data.putBoolean("infiniteTypeCapacity", cell.totalTypes() <= 0L);
                }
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
                tooltip.add(Component.translatable("jade.neoecoae.storage_matrix_tier_too_high")
                    .withStyle(ChatFormatting.RED));
            }
            if (data.getBooleanOr("infiniteResource", false)) {
                if (data.getBooleanOr("mounted", false)) {
                    tooltip.add(Component.translatable("jade.neoecoae.drive_mounted")
                        .withStyle(ChatFormatting.GREEN));
                }
                return;
            }
            if (data.contains("mounted")) {
                if (data.getBooleanOr("mounted", false)) {
                    tooltip.add(Component.translatable("jade.neoecoae.drive_mounted")
                        .withStyle(ChatFormatting.GREEN));
                } else {
                    tooltip.add(Component.translatable("jade.neoecoae.drive_unmounted")
                        .withStyle(ChatFormatting.RED));
                    return;
                }
            }
            if (data.contains("usedBytes") && data.contains("totalBytes")) {
                tooltip.add(Tooltips.bytesUsed(
                    data.getLongOr("usedBytes", 0L),
                    data.getLongOr("totalBytes", 0L)
                ));
            }
            if (data.contains("storedItemTypes") && data.contains("totalItemTypes")) {
                long storedTypes = data.getLongOr("storedItemTypes", 0L);
                if (data.getBooleanOr("infiniteTypeCapacity", false)) {
                    tooltip.add(Tooltips.of(
                        Tooltips.ofUnformattedNumberWithRatioColor(storedTypes, 0, false),
                        Tooltips.of(" "),
                        Tooltips.of(GuiText.Of),
                        Tooltips.of(" "),
                        Component.literal("∞").withStyle(Tooltips.NUMBER_TEXT),
                        Tooltips.of(" "),
                        Tooltips.of(GuiText.Types)
                    ));
                } else {
                    tooltip.add(Tooltips.typesUsed(storedTypes, data.getLongOr("totalItemTypes", 0L)));
                }
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
