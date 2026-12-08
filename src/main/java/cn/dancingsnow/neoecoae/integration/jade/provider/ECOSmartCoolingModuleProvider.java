package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Shows the smart cooling module's target temperature in the viewer's chosen unit. */
public enum ECOSmartCoolingModuleProvider implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final String TAG_TARGET = "smartCoolingTarget";

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (accessor.getBlockEntity() instanceof ECOLargeIntegratedWorkingStationInputHatchBlockEntity module
                && module.isSmartCoolingModule()) {
            data.putDouble(TAG_TARGET, module.getTargetTemperature());
        }
    }

    @Override
    public Identifier getUid() {
        return NeoECOAE.id("smart_cooling_module");
    }
    public enum Client implements IBlockComponentProvider {
        INSTANCE;
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.getDouble(TAG_TARGET).isPresent()) return;
            tooltip.add(Component.translatable("jade.neoecoae.smart_cooling.target",
                Component.literal(NEClientConfig.temperatureUnit().format(data.getDoubleOr(TAG_TARGET, 0), 1))
                    .withStyle(ChatFormatting.AQUA)));
        }

        @Override public Identifier getUid() { return ECOSmartCoolingModuleProvider.INSTANCE.getUid(); }
    }
}
