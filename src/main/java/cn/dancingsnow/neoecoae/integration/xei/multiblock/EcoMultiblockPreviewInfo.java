package cn.dancingsnow.neoecoae.integration.xei.multiblock;

import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationDriveBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoEnergyCellBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.crafting.CraftingCapabilitySnapshot;
import cn.dancingsnow.neoecoae.multiblock.world.RequiredMaterial;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import cn.dancingsnow.neoecoae.util.WorkstationOverclock;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/**
 * Computes the three summary telemetry rows for an ECO multiblock XEI preview without creating block entities.
 */
final class EcoMultiblockPreviewInfo {
    static final String PREFIX = "gui.neoecoae.multiblock.preview.info.";

    private EcoMultiblockPreviewInfo() {
    }

    record Row(Component label, Component value, Component help) {
    }

    static List<Row> rows(Block controller, List<RequiredMaterial> materials) {
        long parallel = 0L;
        long threads = 0L;
        long compDrives = 0L;
        long workers = 0L;
        long ft = 0L;
        long storageDrives = 0L;
        long energyCells = 0L;
        EcoTierSpec computationTier = null;
        EcoTierSpec craftingTier = null;

        for (RequiredMaterial mat : materials) {
            if (!(mat.item() instanceof BlockItem blockItem)) {
                continue;
            }
            Block block = blockItem.getBlock();
            long count = mat.count();
            if (block instanceof EcoComputationParallelCoreBlock core) {
                parallel = CraftingCapabilitySnapshot.saturatingAdd(
                    parallel,
                    CraftingCapabilitySnapshot.saturatingMultiply(count, core.tier().cpuAccelerators())
                );
                computationTier = core.tier();
            } else if (block instanceof EcoComputationThreadingCoreBlock core) {
                threads = CraftingCapabilitySnapshot.saturatingAdd(
                    threads,
                    CraftingCapabilitySnapshot.saturatingMultiply(count, core.tier().cpuThreads())
                );
            } else if (block instanceof EcoComputationDriveBlock) {
                compDrives += count;
            } else if (block instanceof EcoCraftingParallelCoreBlock core) {
                craftingTier = core.tier();
                ft = CraftingCapabilitySnapshot.saturatingAdd(
                    ft,
                    CraftingCapabilitySnapshot.saturatingMultiply(
                        count,
                        (long) core.tier().crafterParallel() + core.tier().overclockedCrafterParallel()
                    )
                );
            } else if (block instanceof EcoCraftingWorkerBlock) {
                workers += count;
            } else if (block instanceof EcoDriveBlock) {
                storageDrives += count;
            } else if (block instanceof EcoEnergyCellBlock) {
                energyCells += count;
            }
        }

        if (computationTier != null) {
            long bytes = CraftingCapabilitySnapshot.saturatingMultiply(compDrives, computationTier.cpuTotalBytes());
            return List.of(
                row("parallel", EcoHostFormat.compactAmount(Math.min(Integer.MAX_VALUE, parallel)), "computation_help"),
                row("memory", EcoHostFormat.compactBinaryBytes(bytes), "memory_help"),
                row("threads", EcoHostFormat.compactAmount(threads), "computation_help")
            );
        }

        if (craftingTier != null) {
            CraftingCapabilitySnapshot capacity = CraftingCapabilitySnapshot.calculate(new CraftingCapabilitySnapshot.Input(
                (int) Math.min(Integer.MAX_VALUE, workers),
                0,
                0,
                0,
                CraftingCapabilitySnapshot.saturatingMultiply(
                    CraftingCapabilitySnapshot.BASE_BATCH_PER_FX,
                    craftingTier.overclockedQueueMultiplier()
                ),
                ft,
                0,
                true,
                true,
                craftingTier.overclockedPowerMultiplier(),
                false,
                new CraftingCapabilitySnapshot.CoolantState(true, 0L, 0L, CraftingCapabilitySnapshot.MAX_OVERCLOCK)
            ));
            long total = capacity.totalBatchCapacity().finiteValue();
            int ticks = CraftingCapabilitySnapshot.recipeTimeTicks(capacity.executionOverclock());
            double itemsPerTick = total / (double) Math.max(1, ticks);
            String speed = formatRate(itemsPerTick) + "/t";
            return List.of(
                row("speed", speed, "speed_help"),
                new Row(
                    Component.translatable(PREFIX + "batch"),
                    Component.literal(EcoHostFormat.compactAmount(total)),
                    Component.translatable(
                        PREFIX + "batch_help",
                        EcoHostFormat.compactAmount(capacity.batchPerFx().finiteValue()),
                        EcoHostFormat.compactAmount(workers)
                    )
                ),
                row("workers", EcoHostFormat.compactAmount(workers), "speed_help")
            );
        }

        if (controller instanceof EcoStorageSystemBlock storageHost) {
            long power = CraftingCapabilitySnapshot.saturatingMultiply(
                energyCells,
                storageHost.tier().powerStorageSize()
            );
            return List.of(
                row("slots", EcoHostFormat.compactAmount(storageDrives), "storage_help"),
                row("energy", EcoHostFormat.compactAmount(power) + " AE", "energy_help"),
                row("capacity", Component.translatable(PREFIX + "by_cells"), "storage_help")
            );
        }

        if (controller instanceof IntegratedWorkingStationBlock) {
            return List.of(
                row("parallel", EcoHostFormat.compactAmount(WorkstationOverclock.BASE_PARALLELISM), "workstation_help"),
                row("max_parallel", EcoHostFormat.compactAmount(WorkstationOverclock.TIER_9.maxParallelism()), "workstation_help"),
                row("structure", "3×2×2", "scope")
            );
        }

        long totalBlocks = materials.stream().mapToLong(RequiredMaterial::count).sum();
        return List.of(
            row("blocks", EcoHostFormat.compactAmount(totalBlocks), "scope"),
            row("materials", EcoHostFormat.compactAmount(materials.size()), "scope")
        );
    }

    private static Row row(String labelKey, String value, String helpKey) {
        return row(labelKey, Component.literal(value), helpKey);
    }

    private static Row row(String labelKey, Component value, String helpKey) {
        return new Row(
            Component.translatable(PREFIX + labelKey),
            value,
            Component.translatable(PREFIX + helpKey)
        );
    }

    private static String formatRate(double value) {
        if (value >= 1_000.0D) {
            return EcoHostFormat.compactAmount(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
