package cn.dancingsnow.neoecoae.integration.jade.provider;

import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity.ActiveJob;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity.Telemetry;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * Displays formed Large Integrated Working Station core temperature, current recipe output,
 * parallel load, and overheat status.
 */
public final class EcoLargeWorkstationCoreProvider {
    public static final Identifier UID = NeoECOAE.id("large_workstation_core");
    private static final String TAG_FORMED = "workstationFormed";
    private static final String TAG_TEMPERATURE = "workstationTemperature";
    private static final String TAG_OVERHEATED = "workstationOverheated";
    private static final String TAG_PRIMARY_OUTPUT = "workstationPrimaryOutput";
    private static final String TAG_PARALLEL_USED = "workstationParallelUsed";
    private static final String TAG_PARALLEL_MAX = "workstationParallelMax";
    private static final String JADE = "jade.neoecoae.large_workstation.";

    private EcoLargeWorkstationCoreProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof LargeIntegratedWorkingStationBlockEntity host)
                || !host.isMultiblockFormed()
                || host.getLevel() == null) {
                return;
            }
            Telemetry telemetry = host.snapshotTelemetry();
            data.putBoolean(TAG_FORMED, true);
            if (WorkstationThermal.temperatureEnabled(WorkstationThermal.activeDifficulty())) {
                data.putDouble(TAG_TEMPERATURE, telemetry.temperature());
            }
            data.putBoolean(TAG_OVERHEATED, telemetry.overheated());
            data.putLong(TAG_PARALLEL_USED, telemetry.parallelUsed());
            data.putInt(TAG_PARALLEL_MAX, telemetry.parallelMax());

            if (!telemetry.activeJobs().isEmpty()) {
                ActiveJob firstJob = telemetry.activeJobs().getFirst();
                if (!firstJob.outputs().isEmpty()) {
                    var ops = host.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
                    GenericStack.CODEC.encodeStart(ops, firstJob.outputs().getFirst())
                        .result()
                        .ifPresent(tag -> data.put(TAG_PRIMARY_OUTPUT, tag));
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
            CompoundTag data = accessor.getServerData();
            if (!data.getBooleanOr(TAG_FORMED, false)) {
                return;
            }
            if (data.contains(TAG_TEMPERATURE)) {
                boolean overheated = data.getBooleanOr(TAG_OVERHEATED, false);
                tooltip.add(Component.translatable(
                    JADE + "temperature",
                    Component.literal(JadeTemperatureFormat.format(
                        data.getDoubleOr(TAG_TEMPERATURE, WorkstationThermal.MIN_TEMPERATURE)
                    )).withStyle(overheated ? ChatFormatting.RED : ChatFormatting.WHITE)
                ));
            }

            Component recipeName = null;
            var outputTag = data.get(TAG_PRIMARY_OUTPUT);
            if (outputTag != null && accessor.getLevel() != null) {
                var ops = accessor.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
                GenericStack stack = GenericStack.CODEC.parse(ops, outputTag).result().orElse(null);
                if (stack != null) {
                    recipeName = stack.what().getDisplayName();
                }
            }
            tooltip.add(Component.translatable(
                JADE + "recipe",
                recipeName == null
                    ? Component.translatable(JADE + "recipe.none").withStyle(ChatFormatting.GRAY)
                    : recipeName.copy().withStyle(ChatFormatting.WHITE)
            ));

            tooltip.add(Component.translatable(
                JADE + "parallel",
                value(EcoHostFormat.fullNumber(data.getLongOr(TAG_PARALLEL_USED, 0L))),
                value(EcoHostFormat.fullNumber(data.getIntOr(TAG_PARALLEL_MAX, 0)))
            ));
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }

    private static MutableComponent value(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }
}
