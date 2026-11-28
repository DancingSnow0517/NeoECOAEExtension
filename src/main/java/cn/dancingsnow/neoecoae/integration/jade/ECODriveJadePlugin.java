package cn.dancingsnow.neoecoae.integration.jade;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECODriveBlockEntity;
import cn.dancingsnow.neoecoae.blocks.storage.ECODriveBlock;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class ECODriveJadePlugin implements IWailaPlugin, IBlockComponentProvider {
    private static final ResourceLocation ID = NeoECOAE.id("eco_drive");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(this, ECODriveBlock.class);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor.getBlockEntity() instanceof ECODriveBlockEntity drive) {
            var indicator = drive.getDriveIndicator();
            tooltip.add(Component.translatable(indicator.translationKey())
                .withStyle(style -> style.withColor(indicator.color())));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return ID;
    }
}
