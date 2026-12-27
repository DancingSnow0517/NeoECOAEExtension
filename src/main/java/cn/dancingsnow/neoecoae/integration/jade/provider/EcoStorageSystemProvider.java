package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public final class EcoStorageSystemProvider {
    public static final Identifier UID = NeoECOAE.id("eco_storage_system");
    private static final String TAG_DOMAIN = "ecoStorageDomain";

    private EcoStorageSystemProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof EcoStorageSystemBlockEntity host)) {
                return;
            }
            if (host.supportsInfiniteStorage() && host.isInfiniteModeActive()) {
                UUID domainId = host.infiniteDomainId();
                if (domainId != null) {
                    data.putString(TAG_DOMAIN, domainId.toString());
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
            String domain = accessor.getServerData().getStringOr(TAG_DOMAIN, "");
            if (domain.isEmpty()) {
                return;
            }
            tooltip.add(Component.translatable("jade.neoecoae.storage.infinite_enabled")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.literal("UUID: " + domain).withStyle(ChatFormatting.AQUA));
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
