package cn.dancingsnow.neoecoae.integration.jade.provider;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Shows the formed large workstation core's temperature, current recipe, parallel use and power draw. */
public enum ECOLargeWorkstationCoreProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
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
        if (state.getBoolean("temperatureEnabled")) data.putDouble(TAG_TEMPERATURE, state.getDouble("temperature"));
        data.putLong(TAG_PARALLEL_USED, state.getLong("parallelUsed"));
        data.putLong(TAG_PARALLEL_CAPACITY, state.getLong("parallelCapacity"));
        data.putDouble(TAG_ENERGY, state.getDouble("energyUsage"));
        IntegratedWorkingStationRecipe task = host.getTask();
        if (task != null) {
            Component output = task.hasItemOutput() ? task.itemOutput().getHoverName() : task.fluidOutput().getHoverName();
            data.putString(TAG_RECIPE, Component.Serializer.toJson(output, host.getLevel().registryAccess()));
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag data = accessor.getServerData();
        if (!data.getBoolean(TAG_FORMED)) return;

        if (data.contains(TAG_TEMPERATURE, Tag.TAG_DOUBLE)) {
            tooltip.add(Component.translatable(JADE + "temperature",
                value(NEClientConfig.temperatureUnit().format(data.getDouble(TAG_TEMPERATURE), 1))));
        }

        Component recipe = data.contains(TAG_RECIPE)
            ? Component.Serializer.fromJson(data.getString(TAG_RECIPE), accessor.getLevel().registryAccess()) : null;
        tooltip.add(Component.translatable(JADE + "recipe", recipe == null
            ? Component.translatable(JADE + "recipe.none").withStyle(ChatFormatting.GRAY)
            : recipe.copy().withStyle(ChatFormatting.WHITE)));

        tooltip.add(Component.translatable(JADE + "parallel",
            value(DisplayNumbers.grouped(data.getLong(TAG_PARALLEL_USED))),
            value(DisplayNumbers.grouped(data.getLong(TAG_PARALLEL_CAPACITY)))));
        tooltip.add(Component.translatable(JADE + "energy", value(DisplayNumbers.compact(data.getDouble(TAG_ENERGY)) + " AE/t")));
    }

    private static MutableComponent value(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    @Override
    public ResourceLocation getUid() {
        return NeoECOAE.id("large_workstation_core");
    }
}
