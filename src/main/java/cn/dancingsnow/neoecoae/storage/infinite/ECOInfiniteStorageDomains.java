package cn.dancingsnow.neoecoae.storage.infinite;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.neoforged.neoforge.common.IOUtilities;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import cn.dancingsnow.neoecoae.NeoECOAE;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server-wide domain engines and controller associations, shared across dimensions. The server thread owns
 * the live maps; immutable snapshots go to ordered IO writers. Chunk unload releases a mount, not a claim.
 */
public final class ECOInfiniteStorageDomains {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOInfiniteStorageDomains.class);
    private static final String DATA_NAME_PREFIX = "neoecoae_infinite_";

    private static final Map<MinecraftServer, Map<UUID, DomainEntry>> ENGINES = new IdentityHashMap<>();

    private static final Map<MinecraftServer, HostClaims> CLAIMS = new IdentityHashMap<>();

    public static HostClaims hostClaims(MinecraftServer server) {
        return CLAIMS.computeIfAbsent(server, key -> HostClaims.open(key.getWorldPath(LevelResource.ROOT).resolve("data")));
    }

    /** One server-thread owner, one ordered writer. A corrupt association index must never look like a new world. */
    public static final class HostClaims {
        private final Path file;
        private final Map<UUID, GlobalPos> locations = new HashMap<>();
        private final Map<GlobalPos, UUID> domains = new HashMap<>();
        private boolean readable = true;
        private volatile Map<UUID, GlobalPos> durable = Map.of();
        private CompletableFuture<Void> checkpoint = CompletableFuture.completedFuture(null);

        private HostClaims(Path file) { this.file = file; }

        static HostClaims open(Path dataDir) {
            Path file = NeoECOAE.id("storage_hosts.dat").resolveAgainst(dataDir);
            Path source = Files.notExists(file) ? dataDir.resolve("neoecoae_storage_hosts.dat") : file;
            var claims = new HostClaims(file);
            if (Files.notExists(source)) return claims;
            try {
                CompoundTag tag = NbtIo.readCompressed(source, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data");
                if (tag.getIntOr("version", 0) != 1 || !(tag.get("hosts") instanceof CompoundTag hosts)) {
                    throw new IllegalStateException("Invalid host index format");
                }
                for (String key : hosts.keySet()) {
                    UUID id = UUID.fromString(key);
                    if (!id.toString().equalsIgnoreCase(key)) throw new IllegalStateException("Invalid storage domain UUID: " + key);
                    GlobalPos pos = GlobalPos.CODEC.parse(NbtOps.INSTANCE, hosts.get(key)).getOrThrow();
                    if (claims.domains.putIfAbsent(pos, id) != null || claims.locations.putIfAbsent(id, pos) != null) {
                        throw new IllegalStateException("Duplicate storage host association: " + key);
                    }
                }
                claims.durable = Map.copyOf(claims.locations);
            } catch (java.io.IOException | RuntimeException invalid) {
                claims.readable = false;
                claims.locations.clear();
                claims.domains.clear();
                LOGGER.error("Cannot load infinite storage host associations {}", source, invalid);
            }
            return claims;
        }

        public UUID domainAt(GlobalPos pos) { return domains.get(pos); }
        public GlobalPos locationOf(UUID id) { return locations.get(id); }
        public boolean readable() { return readable; }
        public boolean ready() { return readable && checkpoint.isDone() && !checkpoint.isCompletedExceptionally(); }
        public boolean readyFor(UUID id) {
            GlobalPos location = locations.get(id);
            return readable && location != null && location.equals(durable.get(id));
        }

        public boolean bind(UUID id, GlobalPos pos, boolean rebind) {
            if (!ready()) return false;
            GlobalPos old = locations.get(id);
            UUID displaced = domains.get(pos);
            if (pos.equals(old)) return true;
            if (!rebind && (old != null || displaced != null)) return false;
            if (old != null) domains.remove(old);
            if (displaced != null) locations.remove(displaced);
            locations.put(id, pos);
            domains.put(pos, id);
            write();
            return true;
        }

        public boolean unbind(UUID id, GlobalPos pos) {
            if (!readable || !pos.equals(locations.get(id))) return false;
            locations.remove(id);
            domains.remove(pos);
            write();
            return true;
        }

        public void retry() { if (readable && checkpoint.isCompletedExceptionally()) write(); }

        private void write() {
            var snapshot = Map.copyOf(locations);
            CompoundTag hosts = new CompoundTag();
            snapshot.forEach((id, pos) -> hosts.put(id.toString(), GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).getOrThrow()));
            CompoundTag data = new CompoundTag();
            data.putInt("version", 1);
            data.put("hosts", hosts);
            CompoundTag root = new CompoundTag();
            root.put("data", data);
            NbtUtils.addCurrentDataVersion(root);
            checkpoint = checkpoint.handleAsync((ignored, previousFailure) -> {
                try {
                    Files.createDirectories(file.getParent());
                    IOUtilities.writeNbtCompressed(root, file);
                    durable = snapshot;
                    return null;
                } catch (java.io.IOException | RuntimeException failure) {
                    LOGGER.error("Cannot checkpoint infinite storage host associations {}", file, failure);
                    throw new java.util.concurrent.CompletionException(failure);
                }
            }, net.minecraft.util.Util.ioPool());
        }

        void close() {
            checkpoint.handle((ignored, failed) -> null).join();
            retry();
            checkpoint.join();
        }
    }

    private ECOInfiniteStorageDomains() {
    }

    /**
     * Mounts one host on a domain. Every successful acquire must be paired with {@link #release}.
     */
    public static ECOInfiniteStorageEngine acquire(ServerLevel level, UUID domainId) {
        MinecraftServer server = level.getServer();
        DomainEntry entry = ENGINES.computeIfAbsent(server, ignored -> new Object2ObjectOpenHashMap<>())
                .computeIfAbsent(domainId, ignored -> new DomainEntry(create(server, domainId)));
        entry.mountCount++;
        return entry.engine;
    }

    /**
     * Releases one host mount. The engine stays cached for the rest of the server session: it is only a view over the
     * level's SavedData, which the vanilla save cycle persists whether or not any host is mounted.
     */
    public static void release(MinecraftServer server, UUID domainId) {
        Map<UUID, DomainEntry> engines = ENGINES.get(server);
        if (engines != null) {
            DomainEntry entry = engines.get(domainId);
            if (entry != null && entry.mountCount > 0) entry.mountCount--;
        }
    }

    /** Checks existing data without creating an empty domain for an unknown UUID. */
    public static boolean exists(MinecraftServer server, UUID domainId) {
        Map<UUID, DomainEntry> engines = ENGINES.get(server);
        if (engines != null && engines.containsKey(domainId)) return true;
        Path directory = server.getWorldPath(LevelResource.ROOT).resolve("data");
        String name = DATA_NAME_PREFIX + domainId;
        return java.nio.file.Files.exists(NeoECOAE.id(name + "_v3.dat").resolveAgainst(directory))
                || java.nio.file.Files.exists(directory.resolve(name + "_v3.dat"))
                || LegacyInfiniteStorageReader.exists(directory.resolve(name + ".dat"));
    }

    public static int mountedHosts(MinecraftServer server, UUID domainId) {
        Map<UUID, DomainEntry> engines = ENGINES.get(server);
        DomainEntry entry = engines == null ? null : engines.get(domainId);
        return entry == null ? 0 : entry.mountCount;
    }

    /** The world has already been saved by vanilla shutdown; only drop the cached views. */
    public static void onServerStopped(MinecraftServer server) {
        var claims = CLAIMS.remove(server);
        try {
            if (claims != null) claims.close();
        } finally {
            ENGINES.remove(server);
        }
    }

    public static com.google.gson.JsonObject diagnosticReport(MinecraftServer server) {
        com.google.gson.JsonObject report = new com.google.gson.JsonObject();
        report.addProperty("generatedAt", java.time.Instant.now().toString());
        com.google.gson.JsonArray domains = new com.google.gson.JsonArray();
        Map<UUID, DomainEntry> engines = ENGINES.get(server);
        if (engines != null) engines.forEach((id, entry) -> {
            ECOInfiniteStorageEngine engine = entry.engine;
            com.google.gson.JsonObject domain = new com.google.gson.JsonObject();
            domain.addProperty("domain", id.toString());
            domain.addProperty("mountedHosts", entry.mountCount);
            domain.addProperty("status", engine.status().name());
            domain.addProperty("canRestore", engine.canExitOrRestore());
            if (engine instanceof SavedDataInfiniteStorageEngine saved) {
                domain.addProperty("persistence", saved.persistenceSummary());
                com.google.gson.JsonArray failures = new com.google.gson.JsonArray();
                saved.failures().forEach(failures::add);
                domain.add("failures", failures);
            }
            domains.add(domain);
        });
        report.add("domains", domains);
        return report;
    }

    private static final class DomainEntry {
        private final ECOInfiniteStorageEngine engine;
        private int mountCount;

        private DomainEntry(ECOInfiniteStorageEngine engine) {
            this.engine = engine;
        }
    }

    private static ECOInfiniteStorageEngine create(MinecraftServer server, UUID domainId) {
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            throw new IllegalStateException("Cannot open ECO infinite storage domain " + domainId + " without a level");
        }
        String legacyName = DATA_NAME_PREFIX + domainId;
        // A separate name keeps every old .dat/.store byte intact. Once v3 exists it is authoritative;
        // never fall back to the stale legacy inventory when the newer file is damaged.
        String dataName = legacyName + "_v3";
        Path dataDir = server.getWorldPath(LevelResource.ROOT).resolve("data");
        // 26.1 port: saved data ids are namespaced, and overworld data moved to dimensions/minecraft/overworld/data.
        // Domains are world-global, so they now live in the server-wide storage: <world>/data/<namespace>/<path>.dat.
        Identifier dataId = NeoECOAE.id(dataName);
        Path dataFile = dataId.withSuffix(".dat").resolveAgainst(dataDir);
        // Where 1.21.1 wrote the v3 snapshot (overworld data = flat <world>/data; vanilla's file fix leaves it there).
        Path previousDataFile = dataDir.resolve(dataName + ".dat");
        Path legacyFile = dataDir.resolve(legacyName + ".dat");
        ECOInfiniteStorageData data = server.getDataStorage().computeIfAbsent(
                ECOInfiniteStorageData.type(dataId, dataFile, server.registryAccess(),
                        () -> importPrevious(overworld, domainId, previousDataFile, legacyFile)));
        data.bindPersistence(dataFile, overworld.registryAccess());
        if (data.status() != ECOInfiniteStorageData.DomainStatus.HEALTHY) {
            LOGGER.warn("ECO domain {} opened with status {}: {}", domainId, data.status(), data.failures());
        }
        return new SavedDataInfiniteStorageEngine(data);
    }

    /**
     * 26.1 port: a v3 snapshot written by 1.21.1 sits at the old flat path. Load it (and its journal) so upgraded
     * worlds keep their inventory; the next save writes it to the namespaced path. The old file is never touched.
     */
    private static ECOInfiniteStorageData importPrevious(ServerLevel overworld, UUID domainId, Path previousDataFile,
                                                         Path legacyFile) {
        if (java.nio.file.Files.notExists(previousDataFile)) return importLegacy(overworld, domainId, legacyFile);
        ECOInfiniteStorageData data;
        try {
            net.minecraft.nbt.CompoundTag root = net.minecraft.nbt.NbtIo.readCompressed(previousDataFile,
                    net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            data = ECOInfiniteStorageData.loadWithJournal(root.getCompoundOrEmpty("data"), overworld.registryAccess(),
                    previousDataFile);
            if (data.canWrite()) data.setDirty();
        } catch (java.io.IOException | RuntimeException e) {
            data = ECOInfiniteStorageData.createNew();
            data.markUnreadable("Cannot read 1.21.1 domain snapshot; original file retained: " + e);
            LOGGER.error("Cannot import ECO domain {} from {}; original file retained", domainId, previousDataFile, e);
        }
        return data;
    }

    private static ECOInfiniteStorageData importLegacy(ServerLevel overworld, UUID domainId, Path legacyFile) {
        ECOInfiniteStorageData data = ECOInfiniteStorageData.createNew();
        try {
            if (!LegacyInfiniteStorageReader.exists(legacyFile)) return data;
            var recovered = LegacyInfiniteStorageReader.readAvailable(legacyFile);
            data = ECOInfiniteStorageData.load(recovered.data(), overworld.registryAccess());
            if (!recovered.failures().isEmpty()) data.markIncompleteLegacy(recovered.failures());
            // Written as v3 on the next world save; the legacy files are never touched.
            if (data.canWrite()) data.setDirty();
        } catch (java.io.IOException | RuntimeException e) {
            data = ECOInfiniteStorageData.createNew();
            data.markUnreadable("Cannot import legacy domain snapshot; original files retained: " + e);
            LOGGER.error("Cannot import ECO domain {}; original files retained", domainId, e);
        }
        return data;
    }

}
