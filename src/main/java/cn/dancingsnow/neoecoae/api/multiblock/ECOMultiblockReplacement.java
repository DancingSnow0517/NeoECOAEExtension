package cn.dancingsnow.neoecoae.api.multiblock;

import appeng.me.cluster.IAEMultiBlock;
import appeng.me.cluster.MBCalculator;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Collection;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Holds one ECO system offline while an addon replaces its real blocks over multiple server ticks. */
@EventBusSubscriber(modid = NeoECOAE.MOD_ID)
public final class ECOMultiblockReplacement {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister<TicketType> TICKETS = DeferredRegister.create(Registries.TICKET_TYPE, NeoECOAE.MOD_ID);
    private static final java.util.function.Supplier<TicketType> TICKET = TICKETS.register("multiblock_replacement",
        () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));

    public static void registerTickets(net.neoforged.bus.api.IEventBus bus) { TICKETS.register(bus); }
    private static final Map<ServerLevel, Reservations> ACTIVE = new ConcurrentHashMap<>();

    private ECOMultiblockReplacement() {}

    /**
     * Begins a server-thread session for an ECO host, reserving its current cluster members automatically.
     * An unformed host is allowed so an addon can resume its own persisted migration after reload.
     */
    public static Session begin(ServerLevel level, BlockPos hostPos, Collection<BlockPos> positions, int timeoutTicks) {
        requireServerThread(level);
        if (timeoutTicks < 1 || timeoutTicks > 1200) {
            throw new IllegalArgumentException("Replacement timeout must be between 1 and 1200 ticks");
        }
        if (!level.getServer().isRunning() || level.getServer().isStopped() || MBCalculator.isModificationInProgress()
            || !level.hasChunkAt(hostPos) || !(level.getBlockEntity(hostPos) instanceof NEBlockEntity<?, ?> entity)
            || entity.isRemoved() || !(entity instanceof MultiBlockBuildController.Host host)
            || host.isBuildInProgress()) {
            throw new IllegalStateException("Replacement requires a loaded, idle ECO host");
        }

        BlockPos anchor = hostPos.immutable();
        Set<BlockPos> footprint = new HashSet<>();
        footprint.add(anchor);
        positions.forEach(pos -> footprint.add(pos.immutable()));
        var cluster = entity.getCluster();
        if (cluster != null) {
            cluster.getBlockEntities().forEachRemaining(member -> footprint.add(member.getBlockPos().immutable()));
        }

        Reservations reservations = ACTIVE.get(level);
        Set<ChunkPos> chunks = new HashSet<>();
        for (BlockPos pos : footprint) {
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)
                || (reservations != null && reservations.byPosition.containsKey(pos))) {
                throw new IllegalStateException("Replacement position unavailable: " + pos);
            }
            var member = level.getBlockEntity(pos);
            if ((!pos.equals(anchor) && member instanceof MultiBlockBuildController.Host)
                || (member instanceof IAEMultiBlock<?> multiblock && multiblock.getCluster() != null
                    && multiblock.getCluster() != cluster)) {
                throw new IllegalStateException("Replacement overlaps another multiblock at " + pos);
            }
            chunks.add(ChunkPos.containing(pos));
        }

        if (reservations == null) {
            reservations = new Reservations();
            ACTIVE.put(level, reservations);
        }
        Session session = new Session(level, anchor, footprint, chunks, level.getGameTime() + timeoutTicks);
        reservations.sessions.add(session);
        for (BlockPos pos : footprint) reservations.byPosition.put(pos, session);
        try {
            for (ChunkPos chunk : chunks) level.getChunkSource().addTicketWithRadius(TICKET.get(), chunk, 0);
            if (cluster != null) cluster.destroy();
            return session;
        } catch (RuntimeException | Error failure) {
            try {
                session.close();
            } catch (RuntimeException | Error cleanup) {
                if (cleanup != failure) failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /** For custom host ticks, calculators and appearance overrides. Always false off the owning server thread. */
    public static boolean isActive(@Nullable Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) return false;
        Reservations reservations = ACTIVE.get(serverLevel);
        return reservations != null && serverLevel.getServer().isSameThread()
            && reservations.byPosition.containsKey(pos);
    }

    private static void requireServerThread(ServerLevel level) {
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Replacement requires the server thread");
    }

    @SubscribeEvent
    private static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            Reservations reservations = ACTIVE.get(level);
            if (reservations == null) continue;
            for (Session session : List.copyOf(reservations.sessions)) {
                if (level.getGameTime() < session.deadline) continue;
                try {
                    session.close();
                } catch (RuntimeException exception) {
                    LOGGER.error("Could not reconcile expired ECO multiblock replacement at {}", session.anchor, exception);
                }
            }
        }
    }

    @SubscribeEvent
    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) discard(level);
    }

    @SubscribeEvent
    private static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) discard(level);
    }

    private static void discard(ServerLevel level) {
        Reservations reservations = ACTIVE.get(level);
        if (reservations != null) {
            for (Session session : List.copyOf(reservations.sessions)) session.release();
        }
    }

    private static final class Reservations {
        private final Map<BlockPos, Session> byPosition = new HashMap<>();
        private final Set<Session> sessions = new HashSet<>();
    }

    public static final class Session implements AutoCloseable {
        private final ServerLevel level;
        private final BlockPos anchor;
        private final Set<BlockPos> footprint;
        private final Set<ChunkPos> chunks;
        private final long deadline;
        private boolean open = true;

        private Session(ServerLevel level, BlockPos anchor, Set<BlockPos> footprint, Set<ChunkPos> chunks, long deadline) {
            this.level = level;
            this.anchor = anchor;
            this.footprint = footprint;
            this.chunks = chunks;
            this.deadline = deadline;
        }

        public boolean isOpen() {
            requireServerThread(level);
            return open;
        }

        /** Writes the exact display state supplied by the caller, with normal block removal/placement callbacks. */
        public boolean replace(BlockPos pos, BlockState expected, BlockState replacement) {
            requireServerThread(level);
            if (!open) throw new IllegalStateException("Replacement session is closed");
            if (!footprint.contains(pos)) throw new IllegalArgumentException("Outside replacement footprint: " + pos);
            if (!level.hasChunkAt(pos) || level.getBlockState(pos) != expected) return false;
            return expected == replacement || level.setBlock(pos, replacement, Block.UPDATE_CLIENTS);
        }

        /** Releases the reservation and reconciles the blocks as they stand. Does not roll back any changes. */
        @Override
        public void close() {
            requireServerThread(level);
            if (!open) return;
            if (MBCalculator.isModificationInProgress()) {
                throw new IllegalStateException("Cannot close a replacement during a multiblock calculation");
            }
            release();
            try {
                if (level.hasChunkAt(anchor) && level.getBlockEntity(anchor) instanceof MultiBlockBuildController.Host host) {
                    host.rebuildAfterBuild();
                    host.buildStateChanged();
                }
            } finally {
                for (BlockPos pos : footprint) {
                    if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof NEBlockEntity<?, ?> member
                        && (member.getCluster() == null || member.getCluster().isDestroyed())) {
                        member.updateCluster(null);
                    }
                }
            }
        }

        private void release() {
            open = false;
            Reservations reservations = ACTIVE.get(level);
            for (BlockPos pos : footprint) reservations.byPosition.remove(pos, this);
            reservations.sessions.remove(this);
            if (reservations.sessions.isEmpty()) ACTIVE.remove(level, reservations);
            // 26.1 tickets are keyed by type, chunk and level, not by host position.
            for (ChunkPos chunk : chunks) {
                if (reservations.sessions.stream().noneMatch(other -> other.chunks.contains(chunk))) {
                    level.getChunkSource().removeTicketWithRadius(TICKET.get(), chunk, 0);
                }
            }
        }
    }
}
