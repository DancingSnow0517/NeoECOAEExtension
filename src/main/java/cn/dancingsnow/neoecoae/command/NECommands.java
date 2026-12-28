package cn.dancingsnow.neoecoae.command;

import cn.dancingsnow.neoecoae.network.ECONetwork;
import cn.dancingsnow.neoecoae.network.ECOWorkstationSettingsS2CPacket;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermalDifficulty;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import org.slf4j.LoggerFactory;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingWorkerBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.storage.ECOStorageSystemBlock;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageDomains;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import cn.dancingsnow.neoecoae.grid.NEMachineLookup;

public final class NECommands {
    public record RecoveryRequest(UUID domainId, boolean force) {}
    private static final Map<UUID, RecoveryRequest> STORAGE_RECOVERY = new HashMap<>();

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
                .then(argument("uuid", UuidArgument.uuid())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        ECOInfiniteStorageDomains.discoverIds(context.getSource().getServer()).stream().map(UUID::toString),
                        builder))
                    .executes(context -> armRecovery(context.getSource(), UuidArgument.getUuid(context, "uuid"), false))
                    .then(argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> executeRecover(context.getSource(), UuidArgument.getUuid(context, "uuid"),
                            BlockPosArgument.getLoadedBlockPos(context, "pos"), false)))
                    .then(literal("force")
                        .executes(context -> armRecovery(context.getSource(), UuidArgument.getUuid(context, "uuid"), true))
                        .then(argument("pos", BlockPosArgument.blockPos())
                            .executes(context -> executeRecover(context.getSource(), UuidArgument.getUuid(context, "uuid"),
                                BlockPosArgument.getLoadedBlockPos(context, "pos"), true))))))
            .then(literal("storage_report").executes(context -> storageReport(context.getSource(), null))
                .then(argument("pos", BlockPosArgument.blockPos())
                    .executes(context -> storageReport(context.getSource(),
                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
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
            ECONetwork.sendToAllPlayers(current);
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

    private static int armRecovery(CommandSourceStack source, UUID domainId, boolean force) throws CommandSyntaxException {
        UUID playerId = source.getPlayerOrException().getUUID();
        STORAGE_RECOVERY.remove(playerId);
        if (!ECOInfiniteStorageDomains.exists(source.getServer(), domainId)) {
            source.sendFailure(Component.translatable("command.neoecoae.storage_recover.not_found", domainId.toString()));
            return 0;
        }
        STORAGE_RECOVERY.put(playerId, new RecoveryRequest(domainId, force));
        source.sendSuccess(() -> Component.translatable(force
            ? "command.neoecoae.storage_force_recover.select_host"
            : "command.neoecoae.storage_recover.select_host"), false);
        return 1;
    }

    private static int executeRecover(CommandSourceStack source, UUID domainId, BlockPos pos, boolean force) {
        if (!(source.getLevel().getBlockEntity(pos) instanceof ECOStorageSystemBlockEntity host)) {
            source.sendFailure(Component.translatable(force
                ? "command.neoecoae.storage_force_recover.invalid_host"
                : "command.neoecoae.storage_recover.invalid_host"));
            return 0;
        }
        return executeRecover(host, new RecoveryRequest(domainId, force),
            message -> source.sendSuccess(() -> message, true), source::sendFailure) ? 1 : 0;
    }

    private static boolean executeRecover(ECOStorageSystemBlockEntity host, RecoveryRequest request,
                                          Consumer<Component> success, Consumer<Component> failure) {
        Component refusal = request.force() ? host.forceRecoverInfiniteDomain(request.domainId(), success)
            : host.recoverInfiniteDomain(request.domainId());
        if (refusal != null) {
            failure.accept(refusal);
            return false;
        }
        if (!request.force()) success.accept(Component.translatable(
            "command.neoecoae.storage_recover.success", request.domainId().toString()));
        return true;
    }

    public static void onStorageRecoverClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        RecoveryRequest request = STORAGE_RECOVERY.get(player.getUUID());
        if (request == null) return;
        if (!player.hasPermissions(2)) {
            STORAGE_RECOVERY.remove(player.getUUID());
            return;
        }
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof ECOStorageSystemBlockEntity host)
                || !ECOStorageSystemBlock.isPlayerCloseEnough(event.getLevel(), event.getPos(), player)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (executeRecover(host, request, player::sendSystemMessage, player::sendSystemMessage)) {
            STORAGE_RECOVERY.remove(player.getUUID());
        }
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
            report.add("cells", cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository
                .session(source.getServer()).cellDiagnostics());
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
        Set<IGrid> affectedGrids = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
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
        Set<NEComputationCluster> clusters = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (IGrid grid : grids) {
            for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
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
