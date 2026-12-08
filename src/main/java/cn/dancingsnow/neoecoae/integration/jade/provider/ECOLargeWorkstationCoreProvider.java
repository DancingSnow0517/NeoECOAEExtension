package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Shows the formed large workstation core's temperature, current recipe, parallel use and power draw. */
public enum ECOLargeWorkstationCoreProvider implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final String TAG_FORMED = "workstationFormed";
    private static final String TAG_TEMPERATURE = "workstationTemperature";
    private static final String TAG_RECIPE = "workstationRecipe";
    private static final String TAG_PARALLEL_USED = "workstationParallelUsed";
    private static final String TAG_PARALLEL_CAPACITY = "workstationParallelCapacity";
    private static final String TAG_ENERGY = "workstationEnergy";
    private static final String JADE = "jade.neoecoae.large_workstation.";

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof ECOLargeIntegratedWorkingStationBlockEntity host)
                || !host.isFormed() || host.getLevel() == null) {
            return;
        }
        CompoundTag state = host.getUiStatus();
        data.putBoolean(TAG_FORMED, true);
        if (state.getBooleanOr("temperatureEnabled", false)) data.putDouble(TAG_TEMPERATURE, state.getDoubleOr("temperature", 0.0));
        data.putLong(TAG_PARALLEL_USED, state.getLongOr("parallelUsed", 0L));
        data.putLong(TAG_PARALLEL_CAPACITY, state.getLongOr("parallelCapacity", 0L));
        data.putDouble(TAG_ENERGY, state.getDoubleOr("energyUsage", 0.0));
        IntegratedWorkingStationRecipe task = host.getTask();
        if (task != null) {
            Component output = task.hasItemOutput() ? task.itemOutput().getHoverName() : task.fluidOutput().getHoverName();
            data.store(TAG_RECIPE, net.minecraft.network.chat.ComponentSerialization.CODEC, host.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), output);
        }
    }

    @Override
    public Identifier getUid() {
        return NeoECOAE.id("large_workstation_core");
    }
    public enum Client implements IBlockComponentProvider {
        INSTANCE;
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.getBooleanOr(TAG_FORMED, false)) return;

            if (data.getDouble(TAG_TEMPERATURE).isPresent()) {
                tooltip.add(Component.translatable(JADE + "temperature",
                    value(NEClientConfig.temperatureUnit().format(data.getDoubleOr(TAG_TEMPERATURE, 0), 1))));
            }

            Component recipe = data.read(TAG_RECIPE, net.minecraft.network.chat.ComponentSerialization.CODEC, accessor.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE)).orElse(null);
            tooltip.add(Component.translatable(JADE + "recipe", recipe == null
                ? Component.translatable(JADE + "recipe.none").withStyle(ChatFormatting.GRAY)
                : recipe.copy().withStyle(ChatFormatting.WHITE)));

            tooltip.add(Component.translatable(JADE + "parallel",
                value(DisplayNumbers.grouped(data.getLongOr(TAG_PARALLEL_USED, 0))),
                value(DisplayNumbers.grouped(data.getLongOr(TAG_PARALLEL_CAPACITY, 0)))));
            tooltip.add(Component.translatable(JADE + "energy", value(DisplayNumbers.compact(data.getDoubleOr(TAG_ENERGY, 0)) + " AE/t")));
        }

        private static MutableComponent value(String text) {
            return Component.literal(text).withStyle(ChatFormatting.WHITE);
        }

        @Override public Identifier getUid() { return ECOLargeWorkstationCoreProvider.INSTANCE.getUid(); }
    }
}
