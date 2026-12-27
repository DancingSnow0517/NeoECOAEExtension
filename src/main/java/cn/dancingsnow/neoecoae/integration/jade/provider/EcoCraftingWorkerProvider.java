package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingWorkerBlockEntity;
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

public final class EcoCraftingWorkerProvider {
    public static final Identifier UID = NeoECOAE.id("eco_crafting_worker");

    private EcoCraftingWorkerProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof EcoCraftingWorkerBlockEntity worker)) {
                return;
            }
            EcoCraftingSystemBlockEntity controller = worker.findController();
            if (controller == null || !controller.isMultiblockFormed()) {
                return;
            }
            CraftingCapabilitySnapshot state = controller.capabilitySnapshot();
            data.putLong("max", state.batchPerFx().finiteValue());
            data.putLong("baseCapacity", CraftingCapabilitySnapshot.F9_OVERCLOCKED_BATCH_PER_FX);
            data.putBoolean("infinite", state.batchPerFx().unlimited());
            data.putInt("normalSwitchHosts", state.normalSwitchHosts());
            data.putInt("highEnergySwitchHosts", state.highEnergySwitchHosts());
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
            if (!data.contains("max")) {
                return;
            }
            long max = data.getLongOr("max", 0L);
            boolean infinite = data.getBooleanOr("infinite", false);
            int normalHosts = data.getIntOr("normalSwitchHosts", 0);
            int highEnergyHosts = data.getIntOr("highEnergySwitchHosts", 0);

            Component normalSwitches = Component.translatable("jade.neoecoae.normal_switch")
                .withStyle(ChatFormatting.GREEN);
            Component highEnergySwitches = Component.translatable("jade.neoecoae.high_energy_switch")
                .withStyle(ChatFormatting.GOLD);
            tooltip.add(Component.translatable(
                "jade.neoecoae.network_composition",
                normalHosts,
                normalSwitches,
                highEnergyHosts,
                highEnergySwitches
            ));

            Component batchCapacity = infinite
                ? Component.literal("∞").withStyle(ChatFormatting.LIGHT_PURPLE)
                : Component.literal(EcoHostFormat.compactAmount(max)).withStyle(ChatFormatting.LIGHT_PURPLE);
            tooltip.add(Component.translatable("jade.neoecoae.crafting_capacity", batchCapacity));

            if ((normalHosts > 0 || highEnergyHosts > 0) && accessor.getPlayer().isShiftKeyDown()) {
                long base = data.getLongOr("baseCapacity", CraftingCapabilitySnapshot.F9_OVERCLOCKED_BATCH_PER_FX);
                String terms = normalHosts > 0 && highEnergyHosts > 0
                    ? EcoHostFormat.fullNumber(normalHosts) + " x 2 + " + EcoHostFormat.fullNumber(highEnergyHosts) + " x 8"
                    : normalHosts > 0
                        ? EcoHostFormat.fullNumber(normalHosts) + " x 2"
                        : EcoHostFormat.fullNumber(highEnergyHosts) + " x 8";
                String formula = EcoHostFormat.fullNumber(base) + " x (" + terms + ") = "
                    + (infinite ? "∞" : EcoHostFormat.fullNumber(max));
                tooltip.add(Component.translatable("jade.neoecoae.worker_capacity_formula", formula)
                    .withStyle(ChatFormatting.GRAY));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
