package cn.dancingsnow.neoecoae.integration.jade;

import cn.dancingsnow.neoecoae.api.capability.ECOFeature;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.blocks.ECOLargeIntegratedWorkingStationSmartCoolingModule;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOLargeWorkstationCoreProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOSmartCoolingModuleProvider;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECODriveBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.storage.ECOStorageSystemBlock;
import cn.dancingsnow.neoecoae.blocks.storage.ECODriveBlock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class ECODriveJadePlugin implements IWailaPlugin, IBlockComponentProvider {
    private static final ResourceLocation ID = NeoECOAE.id("eco_drive");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ECOLargeWorkstationCoreProvider.INSTANCE, ECOIntegratedWorkingStation.class);
        registration.registerBlockComponent(ECOSmartCoolingModuleProvider.INSTANCE, ECOLargeIntegratedWorkingStationSmartCoolingModule.class);
        registration.registerBlockComponent(this, ECODriveBlock.class);
        registration.registerBlockComponent(HostStatus.INSTANCE, ECOStorageSystemBlock.class);
    }

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ECOLargeWorkstationCoreProvider.INSTANCE, ECOLargeIntegratedWorkingStationBlockEntity.class);
        registration.registerBlockDataProvider(ECOSmartCoolingModuleProvider.INSTANCE, ECOLargeIntegratedWorkingStationInputHatchBlockEntity.class);
        registration.registerBlockDataProvider(HostStatus.INSTANCE, ECOStorageSystemBlockEntity.class);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor.getBlockEntity() instanceof ECODriveBlockEntity drive) {
            var indicator = drive.getDriveIndicator();
            tooltip.add(Component.translatable(indicator.translationKey())
                .withStyle(style -> style.withColor(indicator.color())));
            if (drive.isIndependentStorage()) tooltip.add(Component.translatable("jade.neoecoae.drive_status.independent"));
            var extraction = drive.getCellExtractionBlockReasonText();
            if (extraction != null) tooltip.add(extraction);
        }
    }

    @Override
    public ResourceLocation getUid() {
        return ID;
    }

    private enum HostStatus implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return NeoECOAE.id("eco_storage_system"); }

        @Override
        public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof ECOStorageSystemBlockEntity host) || !host.getTier().supportsFeature(ECOFeature.INFINITE_STORAGE_HOST)) {
                return;
            }
            var data = new CompoundTag();
            data.putInt("qualified", host.getQualifiedInfiniteDisks());
            data.putInt("required", host.getRequiredInfiniteDisks());
            data.putInt("components", host.getInfiniteComponentCount());
            data.putBoolean("active", host.isFormedInfiniteMode());
            data.putBoolean("paused", !host.isInfiniteMode() && host.getInfiniteComponentCount() > 0 && !host.getInfiniteDomainText().isEmpty());
            data.putBoolean("pending", host.isMigratingToInfinite() || host.hasPendingInfiniteMigration());
            data.putInt("progress", host.getInfiniteMigrationProgressPercent());
            var failure = host.getInfiniteMigrationBlockText();
            if (failure != null) data.putString("failure", Component.Serializer.toJson(failure));
            tag.put("neoecoaeInfiniteStatus", data);
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!accessor.getServerData().contains("neoecoaeInfiniteStatus")) return;
            var data = accessor.getServerData().getCompound("neoecoaeInfiniteStatus");
            tooltip.add(Component.translatable("jade.neoecoae.infinite.requirements", data.getInt("qualified"),
                data.getInt("required"), data.getInt("components"), ECOStorageSystemBlockEntity.INFINITE_COMPONENT_REQUIRED));
            if (data.getBoolean("active")) tooltip.add(Component.translatable("jade.neoecoae.storage.infinite_enabled"));
            if (data.getBoolean("paused")) tooltip.add(Component.translatable("jade.neoecoae.infinite.paused"));
            if (data.getBoolean("pending")) tooltip.add(Component.translatable("gui.neoecoae.storage.ui.migration_progress", data.getInt("progress")));
            if (data.contains("failure")) {
                var reason = Component.Serializer.fromJson(data.getString("failure"));
                if (reason != null) tooltip.add(Component.translatable("gui.neoecoae.storage.ui.migration_blocked", reason));
            }
        }
    }
}
