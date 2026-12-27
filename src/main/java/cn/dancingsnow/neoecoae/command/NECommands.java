package cn.dancingsnow.neoecoae.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermalDifficulty;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingWorkerBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.storage.ECOStorageSystemBlock;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageDomains;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import cn.dancingsnow.neoecoae.network.ECOWorkstationSettingsS2CPacket;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;
import cn.dancingsnow.neoecoae.integration.ae2.ECOGridMachineFinder;

public final class NECommands {
    private static final Map<UUID, UUID> STORAGE_RECOVERY = new HashMap<>();

    private NECommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("neoecoae")
            .requires(source -> source.hasPermission(2))
            .then(workstation())
            .then(literal("network_report").executes(context -> {
                context.getSource().sendSuccess(() -> Component.literal(
                    cn.dancingsnow.neoecoae.network.MenuDataTransport.report()), false);
                return 1;
            }))
            .then(literal("export_plan").executes(context -> {
                CraftingPlanExport.arm(context.getSource().getPlayerOrException());
                context.getSource().sendSuccess(() -> Component.literal(
                    "The next crafting calculation you open will be exported with all network patterns."), false);
                return 1;
            }))
            .then(literal("clear_fx_workers").executes(context -> clearFxWorkers(context.getSource())))
            .then(literal("storage_recover")
                .then(net.minecraft.commands.Commands.argument("uuid", UuidArgument.uuid())
                    .executes(context -> {
                        var source = context.getSource();
                        ServerPlayer player = source.getPlayerOrException();
                        UUID domain = UuidArgument.getUuid(context, "uuid");
                        STORAGE_RECOVERY.remove(player.getUUID());
                        if (!ECOInfiniteStorageDomains.exists(source.getServer(), domain)) {
                            source.sendFailure(Component.translatable(
                                "command.neoecoae.storage_recover.not_found", domain.toString()));
                            return 0;
                        }
                        STORAGE_RECOVERY.put(player.getUUID(), domain);
                        source.sendSuccess(() -> Component.translatable(
                            "command.neoecoae.storage_recover.select_host"), false);
                        return 1;
                    })))
            .then(literal("storage_report").executes(context -> storageReport(context.getSource(), null))
                .then(net.minecraft.commands.Commands.argument("pos", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                    .executes(context -> storageReport(context.getSource(),
                        net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> workstation() {
        var temperature = literal("temperature");
        for (var difficulty : LargeWorkstationThermalDifficulty.values()) {
            var mode = literal(difficulty.name().toLowerCase(Locale.ROOT));
            temperature.then(mode.executes(context -> changeWorkstationSettings(
                    context.getSource(), () -> NEConfig.setLargeWorkstationThermalDifficulty(difficulty)
            )));
        }

        var cards = argument("ignore", BoolArgumentType.bool()).executes(context -> {
            boolean ignore = BoolArgumentType.getBool(context, "ignore");
            return changeWorkstationSettings(
                    context.getSource(), () -> NEConfig.setLargeWorkstationIgnoreUpgradeCards(ignore)
            );
        });
        return literal("workstation")
                .executes(context -> showWorkstationSettings(
                        context.getSource(), ECOWorkstationSettingsS2CPacket.current(), false
                ))
                .then(temperature)
                .then(literal("ignore_upgrade_cards").then(cards));
    }

    private static int changeWorkstationSettings(CommandSourceStack source, Runnable update) {
        var before = ECOWorkstationSettingsS2CPacket.current();
        try {
            update.run();
        } catch (RuntimeException failure) {
            LoggerFactory.getLogger(NECommands.class).error("Failed to save workstation settings", failure);
            source.sendFailure(Component.translatable("command.neoecoae.workstation.save_failed"));
            return 0;
        }

        var current = ECOWorkstationSettingsS2CPacket.current();
        boolean changed = !current.equals(before);
        if (changed) {
            PacketDistributor.sendToAllPlayers(current);
        }
        return showWorkstationSettings(source, current, changed);
    }

    private static int showWorkstationSettings(
            CommandSourceStack source, ECOWorkstationSettingsS2CPacket settings, boolean broadcast
    ) {
        source.sendSuccess(() -> Component.translatable(
                "command.neoecoae.workstation.settings",
                settings.difficulty().name(), Boolean.toString(settings.ignoreUpgradeCards())
        ), broadcast);
        return 1;
    }

    public static void onStorageRecoverClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        UUID domain = STORAGE_RECOVERY.get(player.getUUID());
        if (domain == null) return;
        if (!player.hasPermissions(2)) {
            STORAGE_RECOVERY.remove(player.getUUID());
            return;
        }
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof ECOStorageSystemBlockEntity host)
                || !ECOStorageSystemBlock.isPlayerCloseEnough(event.getLevel(), event.getPos(), player)) return;
        // Consume this interaction even on refusal: a held wrench must not dismantle the recovery target.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        Component refusal = host.recoverInfiniteDomain(domain);
        if (refusal != null) {
            player.sendSystemMessage(refusal);
            return;
        }
        STORAGE_RECOVERY.remove(player.getUUID());
        player.sendSystemMessage(Component.translatable("command.neoecoae.storage_recover.success", domain.toString()));
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        STORAGE_RECOVERY.remove(event.getEntity().getUUID());
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        STORAGE_RECOVERY.clear();
    }

    private static int storageReport(net.minecraft.commands.CommandSourceStack source, net.minecraft.core.BlockPos pos) {
        try {
            var report = cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageDomains.diagnosticReport(source.getServer());
            if (pos != null && source.getLevel().getBlockEntity(pos)
                instanceof cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity controller) {
                report.addProperty("controller", pos.toShortString());
                report.addProperty("averageNanos", controller.getPerformanceAverageNanos());
                report.addProperty("p95Nanos", controller.getPerformanceP95Nanos());
                report.addProperty("maxNanos", controller.getPerformanceMaxNanos());
                report.addProperty("details", controller.storageDiagnosticText());
                report.add("controllerFailures", new com.google.gson.Gson().toJsonTree(controller.storageFailures()));
            }
            var directory = source.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("eco-storage-reports");
            java.nio.file.Files.createDirectories(directory);
            var file = directory.resolve("storage-" + UUID.randomUUID() + ".json");
            java.nio.file.Files.writeString(file, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report),
                java.nio.file.StandardOpenOption.CREATE_NEW);
            source.sendSuccess(() -> Component.literal("ECO storage report: " + file.toAbsolutePath()), false);
            return 1;
        } catch (java.io.IOException | RuntimeException e) {
            source.sendFailure(Component.literal("Could not write storage report: " + e));
            return 0;
        }
    }

    private static int clearFxWorkers(net.minecraft.commands.CommandSourceStack source) {
        ReferenceSet<IGrid> affectedGrids = new ReferenceOpenHashSet<>();
        Set<UUID> affectedJobs = new HashSet<>();
        int clearedWorkers = 0;
        int clearedThreads = 0;

        for (ECOCraftingWorkerBlockEntity worker : ECOCraftingJobLifecycle.loadedWorkers(source.getServer())) {
            var result = worker.discardAllCraftingContents();
            if (result.threadCount() <= 0) {
                continue;
            }
            clearedWorkers++;
            clearedThreads += result.threadCount();
            affectedJobs.addAll(result.jobIds());
            IGrid grid = worker.getMainNode().getGrid();
            if (grid != null) {
                affectedGrids.add(grid);
            }
        }

        int cancelledJobs = cancelAffectedJobs(affectedGrids, affectedJobs);
        int finalClearedWorkers = clearedWorkers;
        int finalClearedThreads = clearedThreads;
        int finalCancelledJobs = cancelledJobs;
        source.sendSuccess(() -> Component.literal(
            "Cleared " + finalClearedThreads + " FX worker thread(s) in " + finalClearedWorkers
                + " loaded core(s); cancelled " + finalCancelledJobs + " crafting job(s). No items were dropped."
        ), true);
        return clearedThreads;
    }

    private static int cancelAffectedJobs(Set<IGrid> grids, Set<UUID> affectedJobs) {
        if (affectedJobs.isEmpty()) {
            return 0;
        }
        ReferenceSet<NEComputationCluster> clusters = new ReferenceOpenHashSet<>();
        for (IGrid grid : grids) {
            for (ECOComputationSystemBlockEntity host : ECOGridMachineFinder.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
                if (host.getCluster() != null) {
                    clusters.add(host.getCluster());
                }
            }
        }

        int cancelled = 0;
        for (NEComputationCluster cluster : clusters) {
            for (ECOCraftingCPU cpu : cluster.getActiveCPUs()) {
                for (UUID jobId : affectedJobs) {
                    if (cpu.getLogic().hasCraftingJob(jobId)) {
                        cpu.getLogic().cancel();
                        cancelled++;
                        break;
                    }
                }
            }
        }
        return cancelled;
    }
}
