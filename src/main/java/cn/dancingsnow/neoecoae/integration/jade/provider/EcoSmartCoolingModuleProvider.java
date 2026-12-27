package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationSmartCoolingBlockEntity;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * Displays the Smart Cooling Controller's enabled state and target temperature.
 */
public final class EcoSmartCoolingModuleProvider {
    public static final Identifier UID = NeoECOAE.id("smart_cooling_module");
    private static final String TAG_TARGET = "smartCoolingTarget";
    private static final String TAG_ENABLED = "smartCoolingEnabled";

    private EcoSmartCoolingModuleProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof LargeWorkstationSmartCoolingBlockEntity module) {
                data.putDouble(TAG_TARGET, module.targetKelvin());
                data.putBoolean(TAG_ENABLED, module.isEnabled());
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
            if (!data.contains(TAG_TARGET)) {
                return;
            }
            boolean enabled = data.getBooleanOr(TAG_ENABLED, true);
            tooltip.add(Component.translatable(
                "jade.neoecoae.smart_cooling.target",
                Component.literal(JadeTemperatureFormat.format(
                    data.getDoubleOr(TAG_TARGET, WorkstationThermal.MIN_TEMPERATURE)
                )).withStyle(enabled ? ChatFormatting.AQUA : ChatFormatting.GRAY)
            ));
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
