package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public final class EcoComputationSystemProvider {
    public static final Identifier UID = NeoECOAE.id("eco_computation_system");

    private EcoComputationSystemProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof EcoComputationSystemBlockEntity system) {
                data.putBoolean("fastPlannerEnabled", system.fastPlannerEnabled());
                data.putBoolean("cyclePlanningEnabled", system.cyclePlanningEnabled());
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
            if (data.contains("fastPlannerEnabled")) {
                boolean enabled = data.getBooleanOr("fastPlannerEnabled", false);
                tooltip.add(Component.translatable(enabled
                        ? "jade.neoecoae.fast_planner.enabled"
                        : "jade.neoecoae.fast_planner.disabled")
                    .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
            if (data.contains("cyclePlanningEnabled")) {
                boolean enabled = data.getBooleanOr("cyclePlanningEnabled", false);
                tooltip.add(Component.translatable(enabled
                        ? "jade.neoecoae.cycle_planning.enabled"
                        : "jade.neoecoae.cycle_planning.disabled")
                    .withStyle(enabled ? ChatFormatting.AQUA : ChatFormatting.GRAY));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
