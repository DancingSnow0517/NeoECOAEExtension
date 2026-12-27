package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageMode;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageInterfaceBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public final class EcoStorageInterfaceProvider {
    public static final Identifier UID = NeoECOAE.id("eco_storage_interface");

    private EcoStorageInterfaceProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof EcoStorageInterfaceBlockEntity iface
                && iface.controllerPos() != null) {
                data.putInt("storageMode", iface.storageMode().ordinal());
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
            if (!data.contains("storageMode")) {
                return;
            }
            EcoStorageMode[] modes = EcoStorageMode.values();
            EcoStorageMode mode = modes[Math.clamp(data.getIntOr("storageMode", 0), 0, modes.length - 1)];
            if (mode == EcoStorageMode.INPUT) {
                tooltip.add(Component.translatable("jade.neoecoae.storage_interface.input")
                    .withStyle(ChatFormatting.BLUE));
            } else if (mode == EcoStorageMode.OUTPUT) {
                tooltip.add(Component.translatable("jade.neoecoae.storage_interface.output")
                    .withStyle(ChatFormatting.GOLD));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
