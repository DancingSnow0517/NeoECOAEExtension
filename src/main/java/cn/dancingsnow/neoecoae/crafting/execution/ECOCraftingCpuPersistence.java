package cn.dancingsnow.neoecoae.crafting.execution;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.crafting.CraftingLink;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.crafting.ECOLegacyAENbt;
import cn.dancingsnow.neoecoae.crafting.execution.worker.ECOCraftingJobLifecycle;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Owns CPU NBT orchestration while preserving the established save keys and migration paths. */
final class ECOCraftingCpuPersistence {
    private final ECOCraftingCPULogic host;

    ECOCraftingCpuPersistence(ECOCraftingCPULogic host) {
        this.host = host;
    }

    void read(CompoundTag data, HolderLookup.Provider registries) {
        host.inventoryReturnForPersistence().read(data);
        cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge.clear(host);
        host.taskSchedulerForPersistence().reset();
        host.jobAttachmentsForPersistence().reset();
        host.outputDeliveryForPersistence().clearPendingFinalOutputs();
        host.energyTransactionForPersistence().readFromNBT(data);
        host.exactInventory().setEnabled(data.getBooleanOr("ecoExactInventory", false));
        ECOLegacyAENbt.readInventory(registries, host.getInventory(), data.getListOrEmpty("inventory"));

        if (!data.contains("job")) {
            host.setJobFromPersistence(null);
            host.bigOrder.clear();
            return;
        }

        var jobData = data.getCompoundOrEmpty("job");
        var restoredJob = new ExecutingCraftingJob(jobData, registries, host::postChange, host);
        if (restoredJob.exactOrder && restoredJob.link.isStandalone())
            restoredJob.link.setNexus(new appeng.crafting.CraftingLinkNexus(restoredJob.link.getCraftingID()));
        host.setJobFromPersistence(restoredJob);
        host.bigOrder.read(data, registries);
        host.outputDeliveryForPersistence().loadPendingFinalOutputs(jobData, registries);
        host.loadJobAttachments(jobData, registries);

        IGrid grid = host.cpu.getGrid();
        if (grid != null) {
            // Publish the recovered link only after the complete job has decoded successfully.
            ((CraftingService) grid.getCraftingService()).addLink(restoredJob.link);
        }

        // Migrate the legacy standalone final-output buffer into the shared CPU inventory once.
        long buffered = jobData.getLongOr("bufferedFinalOutput", 0L);
        if (buffered > 0L && restoredJob.finalOutput != null) {
            host.getInventory().insert(restoredJob.finalOutput.what(), buffered, Actionable.MODULATE);
        }
        if (restoredJob.finalOutput == null) {
            host.finishJob(false);
        }
    }

    void write(CompoundTag data, HolderLookup.Provider registries) {
        host.inventoryReturnForPersistence().write(data);
        host.bigOrder.write(data, registries);
        data.putBoolean("ecoExactInventory", host.exactInventory().isEnabled());
        data.put("inventory", ECOLegacyAENbt.writeInventory(registries, host.getInventory()));
        host.energyTransactionForPersistence().writeToNBT(data);
        var job = host.getJob();
        if (job == null) {
            data.remove("job");
            return;
        }

        ECOCraftingJobLifecycle.retainForRecovery(host.cpu.getLevel(), job.link.getCraftingID());
        CompoundTag jobData = job.writeToNBT(registries);
        try {
            var grid = host.cpu.getGrid();
            job.writeCraftingGraph(jobData, registries, grid == null ? null : grid.getCraftingService());
        } catch (RuntimeException unavailable) {
            appeng.core.AELog.warn("Cannot save ECO crafting graph: %s", unavailable.getMessage());
        }
        host.outputDeliveryForPersistence().writePendingFinalOutputs(jobData, registries);
        host.writeJobAttachments(jobData, registries);
        data.put("job", jobData);
    }
}
