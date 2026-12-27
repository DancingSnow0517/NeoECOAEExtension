package cn.dancingsnow.neoecoae.integration.ldlib2;

import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.api.component.AutoExportSides;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.util.StorageFilterSlots;
import cn.dancingsnow.neoecoae.util.WorkstationThermal;
import com.lowdragmc.lowdraglib2.plugin.ILDLibPlugin;
import com.lowdragmc.lowdraglib2.plugin.LDLibPlugin;
import com.lowdragmc.lowdraglib2.syncdata.AccessorRegistries;
import com.lowdragmc.lowdraglib2.syncdata.accessor.direct.CustomDirectAccessor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * LDLib2 plugin registering NeoECOAE, NeoForge Transfer, and AE2 custom syncdata accessors during
 * {@link ILDLibPlugin#onLoad()}.
 */
@LDLibPlugin
public final class NeoECOAELDLibPlugin implements ILDLibPlugin {
    private static final AtomicBoolean ACCESSORS_REGISTERED = new AtomicBoolean(false);

    @Override
    public void onLoad() {
        registerSyncAccessors();
    }

    public static void registerSyncAccessors() {
        if (!ACCESSORS_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(ExactAmount.class)
            .codec(ExactAmount.CODEC)
            .streamCodec(ExactAmount.STREAM_CODEC)
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(AutoExportSides.class)
            .codec(AutoExportSides.CODEC)
            .streamCodec(AutoExportSides.STREAM_CODEC)
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(FluidResource.class)
            .codec(FluidResource.OPTIONAL_CODEC)
            .streamCodec(FluidResource.STREAM_CODEC)
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(GenericStack.class)
            .codec(GenericStack.CODEC)
            .streamCodec(GenericStack.STREAM_CODEC)
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(WorkstationThermal.ThermalState.class)
            .codec(WorkstationThermal.ThermalState.CODEC)
            .streamCodec(ByteBufCodecs.fromCodecWithRegistries(WorkstationThermal.ThermalState.CODEC))
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(LargeIntegratedWorkingStationBlockEntity.ActiveJob.class)
            .codec(LargeIntegratedWorkingStationBlockEntity.ActiveJob.CODEC)
            .streamCodec(ByteBufCodecs.fromCodecWithRegistries(LargeIntegratedWorkingStationBlockEntity.ActiveJob.CODEC))
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(LargeIntegratedWorkingStationBlockEntity.Telemetry.class)
            .codec(LargeIntegratedWorkingStationBlockEntity.Telemetry.CODEC)
            .streamCodec(ByteBufCodecs.fromCodecWithRegistries(LargeIntegratedWorkingStationBlockEntity.Telemetry.CODEC))
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(StorageFilterSlots.class)
            .codec(StorageFilterSlots.CODEC)
            .streamCodec(StorageFilterSlots.STREAM_CODEC)
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(EcoStorageSystemBlockEntity.HostSnapshot.class)
            .codec(EcoStorageSystemBlockEntity.HostSnapshot.CODEC)
            .streamCodec(ByteBufCodecs.fromCodecWithRegistries(EcoStorageSystemBlockEntity.HostSnapshot.CODEC))
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(EcoCraftingSystemBlockEntity.HostSnapshot.class)
            .codec(EcoCraftingSystemBlockEntity.HostSnapshot.CODEC)
            .streamCodec(ByteBufCodecs.fromCodecWithRegistries(EcoCraftingSystemBlockEntity.HostSnapshot.CODEC))
            .copyMark(Function.identity())
            .build());

        AccessorRegistries.registerAccessor(CustomDirectAccessor.builder(EcoComputationSystemBlockEntity.HostSnapshot.class)
            .codec(EcoComputationSystemBlockEntity.HostSnapshot.CODEC)
            .streamCodec(ByteBufCodecs.fromCodecWithRegistries(EcoComputationSystemBlockEntity.HostSnapshot.CODEC))
            .copyMark(Function.identity())
            .build());
    }
}
