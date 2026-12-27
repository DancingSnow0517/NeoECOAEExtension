package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public final class EcoCraftingSystemProvider {
    public static final Identifier UID = NeoECOAE.id("eco_crafting_system");

    private EcoCraftingSystemProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof EcoCraftingSystemBlockEntity system) {
                CraftingCapabilitySnapshot state = system.capabilitySnapshot();
                data.putBoolean("overclocked", system.isOverclocked());
                data.putBoolean("activeCooling", state.coolantState().activeCooling());
                data.putLong("coolant", state.coolantState().amount());
                data.putInt("coolingMaxOverclock", state.coolantState().maxSupportedOverclock());
                data.putInt("normalSwitchHosts", state.normalSwitchHosts());
                data.putInt("highEnergySwitchHosts", state.highEnergySwitchHosts());
                data.putLong("totalBatchCapacity", state.totalBatchCapacity().finiteValue());
                data.putBoolean("virtualMode", state.virtualMode());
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
            if (data.contains("overclocked")) {
                boolean overclocked = data.getBooleanOr("overclocked", false);
                tooltip.add(Component.translatable(overclocked
                        ? "jade.neoecoae.overclocked"
                        : "jade.neoecoae.overclock_disabled")
                    .withStyle(overclocked ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            }
            if (data.contains("activeCooling")) {
                boolean activeCooling = data.getBooleanOr("activeCooling", false);
                tooltip.add(Component.translatable(activeCooling
                        ? "jade.neoecoae.active_cooling"
                        : "jade.neoecoae.active_cooling_disabled")
                    .withStyle(activeCooling ? ChatFormatting.AQUA : ChatFormatting.GRAY));
            }
            if (data.contains("coolant")) {
                long coolant = data.getLongOr("coolant", 0L);
                tooltip.add(Component.translatable(
                    "jade.neoecoae.coolant",
                    Component.literal(EcoHostFormat.compactAmount(coolant) + " mB").withStyle(ChatFormatting.BLUE)
                ));
            }
            if (data.contains("coolingMaxOverclock")) {
                int coolingMaxOverclock = data.getIntOr("coolingMaxOverclock", -1);
                if (coolingMaxOverclock >= 0) {
                    tooltip.add(Component.translatable("jade.neoecoae.coolant_max_overclock", coolingMaxOverclock));
                } else {
                    tooltip.add(Component.translatable("jade.neoecoae.coolant_max_overclock.none"));
                }
            }
            if (data.contains("normalSwitchHosts")) {
                boolean virtual = data.getBooleanOr("virtualMode", false);
                Component normalSwitches = Component.translatable("jade.neoecoae.normal_switch")
                    .withStyle(ChatFormatting.GREEN);
                Component highEnergySwitches = Component.translatable("jade.neoecoae.high_energy_switch")
                    .withStyle(ChatFormatting.GOLD);
                tooltip.add(Component.translatable(
                    "jade.neoecoae.network_composition",
                    data.getIntOr("normalSwitchHosts", 0),
                    normalSwitches,
                    data.getIntOr("highEnergySwitchHosts", 0),
                    highEnergySwitches
                ));
                Component total = virtual
                    ? Component.literal("∞").withStyle(ChatFormatting.LIGHT_PURPLE)
                    : Component.literal(EcoHostFormat.compactAmount(data.getLongOr("totalBatchCapacity", 0L)))
                        .withStyle(ChatFormatting.LIGHT_PURPLE);
                tooltip.add(Component.translatable("jade.neoecoae.total_crafting_capacity", total));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
