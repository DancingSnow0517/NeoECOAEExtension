package cn.dancingsnow.neoecoae.integration.jade;

import cn.dancingsnow.neoecoae.block.computation.EcoComputationDriveBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationSystemBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingSystemBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingWorkerBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationSmartCoolingBlockEntity;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageInterfaceBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.block.workstation.LargeWorkstationInterfaceBlock;
import cn.dancingsnow.neoecoae.block.workstation.LargeWorkstationSmartCoolingBlock;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoComputationDriveProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoComputationSystemProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoCraftingSystemProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoCraftingWorkerProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoDriveProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoLargeWorkstationCoreProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoLargeWorkstationInterfaceProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoSmartCoolingModuleProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoStorageInterfaceProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.EcoStorageSystemProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Optional Jade HUD integration for ECO Storage, Crafting, Computation, and Large Workstation subsystems.
 */
@WailaPlugin
public final class NEJadePlugin implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(EcoStorageSystemProvider.Data.INSTANCE, EcoStorageSystemBlockEntity.class);
        registration.registerBlockDataProvider(EcoDriveProvider.Data.INSTANCE, EcoDriveBlockEntity.class);
        registration.registerBlockDataProvider(EcoStorageInterfaceProvider.Data.INSTANCE, EcoStorageInterfaceBlockEntity.class);
        registration.registerBlockDataProvider(EcoCraftingSystemProvider.Data.INSTANCE, EcoCraftingSystemBlockEntity.class);
        registration.registerBlockDataProvider(EcoCraftingWorkerProvider.Data.INSTANCE, EcoCraftingWorkerBlockEntity.class);
        registration.registerBlockDataProvider(EcoComputationSystemProvider.Data.INSTANCE, EcoComputationSystemBlockEntity.class);
        registration.registerBlockDataProvider(EcoComputationDriveProvider.Data.INSTANCE, EcoComputationDriveBlockEntity.class);
        registration.registerBlockDataProvider(
            EcoLargeWorkstationCoreProvider.Data.INSTANCE,
            LargeIntegratedWorkingStationBlockEntity.class
        );
        registration.registerBlockDataProvider(
            EcoLargeWorkstationInterfaceProvider.Data.INSTANCE,
            LargeWorkstationInterfaceBlockEntity.class
        );
        registration.registerBlockDataProvider(
            EcoSmartCoolingModuleProvider.Data.INSTANCE,
            LargeWorkstationSmartCoolingBlockEntity.class
        );
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(EcoStorageSystemProvider.Tooltip.INSTANCE, EcoStorageSystemBlock.class);
        registration.registerBlockComponent(EcoDriveProvider.Tooltip.INSTANCE, EcoDriveBlock.class);
        registration.registerBlockComponent(EcoStorageInterfaceProvider.Tooltip.INSTANCE, EcoStorageInterfaceBlock.class);
        registration.registerBlockComponent(EcoCraftingSystemProvider.Tooltip.INSTANCE, EcoCraftingSystemBlock.class);
        registration.registerBlockComponent(EcoCraftingWorkerProvider.Tooltip.INSTANCE, EcoCraftingWorkerBlock.class);
        registration.registerBlockComponent(EcoComputationSystemProvider.Tooltip.INSTANCE, EcoComputationSystemBlock.class);
        registration.registerBlockComponent(EcoComputationDriveProvider.Tooltip.INSTANCE, EcoComputationDriveBlock.class);
        registration.registerBlockComponent(EcoLargeWorkstationCoreProvider.Tooltip.INSTANCE, IntegratedWorkingStationBlock.class);
        registration.registerBlockComponent(
            EcoLargeWorkstationInterfaceProvider.Tooltip.INSTANCE,
            LargeWorkstationInterfaceBlock.class
        );
        registration.registerBlockComponent(
            EcoSmartCoolingModuleProvider.Tooltip.INSTANCE,
            LargeWorkstationSmartCoolingBlock.class
        );
    }
}
