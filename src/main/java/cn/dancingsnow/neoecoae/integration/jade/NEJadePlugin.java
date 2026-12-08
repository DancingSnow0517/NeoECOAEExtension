package cn.dancingsnow.neoecoae.integration.jade;

import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationDrive;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingSystem;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingWorker;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingWorkerBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECODriveBlockEntity;
import cn.dancingsnow.neoecoae.blocks.ECOMachineInterface;
import cn.dancingsnow.neoecoae.blocks.entity.ECOMachineInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.blocks.storage.ECODriveBlock;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOComputationSystemProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOComputationDriveProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOLargeWorkstationCoreProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOLargeWorkstationInputsProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOSmartCoolingModuleProvider;
import cn.dancingsnow.neoecoae.blocks.ECOLargeIntegratedWorkingStationSmartCoolingModule;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOCraftingSystemProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOCraftingWorkerProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECODriveProvider;
import cn.dancingsnow.neoecoae.integration.jade.provider.ECOStorageInterfaceProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

@WailaPlugin
public class NEJadePlugin implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(cn.dancingsnow.neoecoae.integration.jade.provider.ECOStorageSystemProvider.INSTANCE, cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity.class);
        registration.registerBlockDataProvider(ECODriveProvider.INSTANCE, ECODriveBlockEntity.class);
        registration.registerBlockDataProvider(ECOComputationDriveProvider.INSTANCE, ECOComputationDriveBlockEntity.class);
        registration.registerBlockDataProvider(ECOStorageInterfaceProvider.INSTANCE, ECOMachineInterfaceBlockEntity.class);
        registration.registerBlockDataProvider(ECOLargeWorkstationInputsProvider.INSTANCE,
            cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationInterfaceBlockEntity.class);
        registration.registerBlockDataProvider(ECOLargeWorkstationCoreProvider.INSTANCE,
            ECOLargeIntegratedWorkingStationBlockEntity.class);
        registration.registerBlockDataProvider(ECOSmartCoolingModuleProvider.INSTANCE,
            ECOLargeIntegratedWorkingStationInputHatchBlockEntity.class);
        registration.registerBlockDataProvider(
            ECOComputationSystemProvider.INSTANCE, ECOComputationSystemBlockEntity.class);
        registration.registerBlockDataProvider(ECOCraftingWorkerProvider.INSTANCE, ECOCraftingWorkerBlockEntity.class);
        registration.registerBlockDataProvider(ECOCraftingSystemProvider.INSTANCE, ECOCraftingSystemBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(cn.dancingsnow.neoecoae.integration.jade.provider.ECOStorageSystemProvider.Client.INSTANCE, cn.dancingsnow.neoecoae.blocks.storage.ECOStorageSystemBlock.class);
        registration.registerBlockComponent(ECODriveProvider.Client.INSTANCE, ECODriveBlock.class);
        registration.registerBlockComponent(ECOComputationDriveProvider.Client.INSTANCE, ECOComputationDrive.class);
        registration.registerBlockComponent(ECOStorageInterfaceProvider.Client.INSTANCE, ECOMachineInterface.class);
        registration.registerBlockComponent(ECOLargeWorkstationInputsProvider.Client.INSTANCE, ECOMachineInterface.class);
        registration.registerBlockComponent(ECOComputationSystemProvider.Client.INSTANCE, ECOComputationSystem.class);
        registration.registerBlockComponent(ECOCraftingWorkerProvider.Client.INSTANCE, ECOCraftingWorker.class);
        registration.registerBlockComponent(ECOCraftingSystemProvider.Client.INSTANCE, ECOCraftingSystem.class);
        registration.registerBlockComponent(ECOLargeWorkstationCoreProvider.Client.INSTANCE, ECOIntegratedWorkingStation.class);
        registration.registerBlockComponent(ECOSmartCoolingModuleProvider.Client.INSTANCE, ECOLargeIntegratedWorkingStationSmartCoolingModule.class);
    }
}
