package cn.dancingsnow.neoecoae.crafting.execution.worker;

import cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingWorkerBlockEntity;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/** Server-thread-owned job decisions and indexes, shared across dimensions without opening chunk storage. */
public final class ECOCraftingJobLifecycle {
    private static final Map<MinecraftServer, ECOCraftingJobLifecycle> SERVERS = new ConcurrentHashMap<>();

    private final ECOCraftingJobDecisions decisions;
    private final Set<UUID> jobsWithoutRecoveryReferences = new HashSet<>();
    private final Map<UUID, TransientDecision> transientDecisions = new HashMap<>();
    private final Set<ECOCraftingWorkerBlockEntity> loadedWorkers = new HashSet<>();
    private final Map<UUID, Set<ECOCraftingWorkerBlockEntity>> loadedWorkersByJob = new HashMap<>();

    private ECOCraftingJobLifecycle(ECOCraftingJobDecisions decisions) {
        this.decisions = decisions;
    }

    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        var root = server.getWorldPath(LevelResource.ROOT);
        var directory = root.resolve("data");
        try {
            SERVERS.put(server, new ECOCraftingJobLifecycle(new ECOCraftingJobDecisions(directory,
                net.minecraft.world.level.dimension.DimensionType.getStorageFolder(Level.OVERWORLD, root)
                    .resolve("data/neoecoae/crafting_job_lifecycle.dat"))));
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Cannot load ECO crafting terminal decisions from " + directory, failure);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        var lifecycle = SERVERS.remove(event.getServer());
        if (lifecycle != null) {
            lifecycle.retainUnclearedOwners();
            lifecycle.decisions.close();
        }
    }

    public static void onLevelSave(LevelEvent.Save event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var lifecycle = require(level.getServer());
            lifecycle.retainUnclearedOwners();
            lifecycle.decisions.checkpoint();
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        var lifecycle = require(event.getServer());
        lifecycle.retainUnclearedOwners();
        lifecycle.transientDecisions.clear();
    }

    private void retainUnclearedOwners() {
        transientDecisions.forEach((jobId, decision) -> {
            if (decision.ownerStillAttached().getAsBoolean()) decisions.finish(jobId, decision.completed());
        });
    }

    private static ECOCraftingJobLifecycle require(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("ECO crafting lifecycle requires the server thread");
        var lifecycle = SERVERS.get(server);
        if (lifecycle == null) throw new IllegalStateException("ECO crafting lifecycle was not initialized");
        return lifecycle;
    }

    private static @Nullable ECOCraftingJobLifecycle get(@Nullable Level level) {
        return level instanceof ServerLevel serverLevel ? require(serverLevel.getServer()) : null;
    }

    public static boolean isTerminated(@Nullable Level level, @Nullable UUID jobId) {
        if (jobId == null) return false;
        var data = get(level);
        return data != null && (data.decisions.contains(jobId) || data.transientDecisions.containsKey(jobId));
    }

    /** Only actual new submissions can be proven not to have older recovery references. */
    public static void startNewJob(@Nullable Level level, UUID jobId) {
        var data = get(level);
        if (data != null && !data.decisions.contains(jobId) && !data.transientDecisions.containsKey(jobId)) {
            data.jobsWithoutRecoveryReferences.add(jobId);
        }
    }

    /** Durable references may remain in unloaded chunks or items even after the last loaded worker clears. */
    public static void retainForRecovery(@Nullable Level level, @Nullable UUID jobId) {
        if (jobId == null) return;
        var data = get(level);
        if (data != null) data.retain(jobId);
    }

    private void retain(UUID jobId) {
        jobsWithoutRecoveryReferences.remove(jobId);
        var outcome = transientDecisions.remove(jobId);
        if (outcome != null) decisions.finish(jobId, outcome.completed());
    }

    public static void trackLoadedWorker(ServerLevel level, ECOCraftingWorkerBlockEntity worker, boolean loaded) {
        var workers = require(level.getServer()).loadedWorkers;
        if (loaded) workers.add(worker);
        else workers.remove(worker);
    }

    public static List<ECOCraftingWorkerBlockEntity> loadedWorkers(MinecraftServer server) {
        return List.copyOf(require(server).loadedWorkers);
    }

    public static void trackWorker(Level level, UUID jobId, ECOCraftingWorkerBlockEntity worker, boolean holding) {
        var data = get(level);
        if (data == null) return;
        if (holding) {
            data.retain(jobId);
            data.loadedWorkersByJob.computeIfAbsent(jobId, ignored -> new HashSet<>()).add(worker);
        } else {
            var workers = data.loadedWorkersByJob.get(jobId);
            if (workers != null && workers.remove(worker) && workers.isEmpty()) data.loadedWorkersByJob.remove(jobId);
        }
    }

    public static List<ECOCraftingWorkerBlockEntity> loadedWorkersForJob(@Nullable Level level, UUID jobId) {
        var data = get(level);
        var workers = data == null ? null : data.loadedWorkersByJob.get(jobId);
        return workers == null ? List.of() : List.copyOf(workers);
    }

    /** Explicit cancellation or termination of work already holding recoverable state. */
    public static void finish(@Nullable Level level, @Nullable UUID jobId, boolean completed) {
        publish(level, jobId, completed, null);
    }

    /** Owner hook; only a proven reference-free job can avoid a durable decision. */
    public static void finishOwner(@Nullable Level level, @Nullable UUID jobId, boolean completed,
            BooleanSupplier ownerStillAttached) {
        publish(level, jobId, completed, ownerStillAttached);
    }

    private static void publish(@Nullable Level level, @Nullable UUID jobId, boolean completed,
            @Nullable BooleanSupplier ownerStillAttached) {
        if (jobId == null) return;
        var data = get(level);
        if (data == null) return;
        if (data.transientDecisions.containsKey(jobId)) {
            if (ownerStillAttached == null) data.retain(jobId);
            return;
        }
        if (data.jobsWithoutRecoveryReferences.remove(jobId) && ownerStillAttached != null) {
            data.transientDecisions.put(jobId, new TransientDecision(completed, ownerStillAttached));
        } else if (!data.decisions.finish(jobId, completed)) {
            return;
        }
        if (!completed) ECOExternalCrafting.jobCanceled(level, jobId);
        var workers = data.loadedWorkersByJob.get(jobId);
        if (workers == null) return;
        for (var worker : List.copyOf(workers)) {
            if (completed) worker.releaseCompletedJobOutputs(jobId);
            else worker.recoverTerminatedJob(jobId);
        }
    }

    /**
     * Terminates a job owned by an external AE2 CPU and wakes every loaded ECO worker that still holds its
     * batch. External CPUs clear their own inventory during cancellation, so the worker must learn about the
     * terminal decision before that inventory is gone; otherwise a completed fast-path batch can remain owned by
     * an F host until the orphan timeout.
     */
    public static void cancelAndRecover(@Nullable Level level, @Nullable UUID jobId) {
        finish(level, jobId, false);
    }

    /** Works without decoding a plan, so even a quarantined CPU can terminate its worker ownership. */
    public static void cancelPersistedJob(@Nullable Level level, CompoundTag cpuData) {
        CompoundTag link = cpuData.getCompoundOrEmpty("job").getCompoundOrEmpty("link");
        link.read("craftId", net.minecraft.core.UUIDUtil.CODEC).ifPresent(id -> finish(level, id, false));
    }

    /** Restoring a snapshot cannot revoke a terminal decision, including an untyped legacy cancellation. */
    public static void resumePersistedJob(@Nullable Level level, CompoundTag cpuData) {
        CompoundTag link = cpuData.getCompoundOrEmpty("job").getCompoundOrEmpty("link");
        var jobId = link.read("craftId", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        if (jobId == null) return;
        if (level instanceof ServerLevel && !isTerminated(level, jobId)) {
            ECOExternalCrafting.jobRestored(level, jobId);
        }
    }

    private record TransientDecision(boolean completed, BooleanSupplier ownerStillAttached) {}
}
