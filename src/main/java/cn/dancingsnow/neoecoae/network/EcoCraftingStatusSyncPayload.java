package cn.dancingsnow.neoecoae.network;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchState;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftingStatusMenu;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

/**
 * S2C incremental synchronization payload for {@link EcoCraftingStatusMenu}, serialized exclusively
 * with declarative {@link StreamCodec#composite} and {@link NeoForgeStreamCodecs#enumCodec}.
 */
public record EcoCraftingStatusSyncPayload(
    int containerId,
    Header header,
    Optional<List<CpuEntry>> cpus,
    StatusDelta statusDelta,
    Optional<List<DispatchEntry>> dispatches
) implements CustomPacketPayload {
    public static final Type<EcoCraftingStatusSyncPayload> TYPE =
        new Type<>(NeoECOAE.id("eco_crafting_status_sync"));

    public static final Comparator<StatusEntry> STATUS_ENTRY_ORDER = Comparator
        .<StatusEntry, Integer>comparing(e -> {
            if (e.hasWaitingSeed()) return 0;
            if (e.hasActive()) return 1;
            if (e.inCycle() && e.hasPending()) return 2;
            if (e.hasPending()) return 3;
            return 4;
        })
        .thenComparing(Comparator.comparingLong((StatusEntry e) ->
            e.waitingSeedAmount() + e.activeAmount() + e.pendingAmount() + e.storedAmount()).reversed());

    public record HeaderFlags(
        boolean selectedIsEco,
        boolean hasJob,
        boolean suspended,
        boolean cantStoreItems,
        boolean canReturnToHost
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, HeaderFlags> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, HeaderFlags::selectedIsEco,
            ByteBufCodecs.BOOL, HeaderFlags::hasJob,
            ByteBufCodecs.BOOL, HeaderFlags::suspended,
            ByteBufCodecs.BOOL, HeaderFlags::cantStoreItems,
            ByteBufCodecs.BOOL, HeaderFlags::canReturnToHost,
            HeaderFlags::new
        );
    }

    public record JobTiming(long totalItems, long remainingItems, long elapsedTimeNanos) {
        public static final StreamCodec<RegistryFriendlyByteBuf, JobTiming> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, JobTiming::totalItems,
            ByteBufCodecs.VAR_LONG, JobTiming::remainingItems,
            ByteBufCodecs.VAR_LONG, JobTiming::elapsedTimeNanos,
            JobTiming::new
        );
    }

    public record CpuMetrics(long storage, int coProcessors) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CpuMetrics> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, CpuMetrics::storage,
            ByteBufCodecs.VAR_INT, CpuMetrics::coProcessors,
            CpuMetrics::new
        );
    }

    public record Header(
        int selectedCpuSerial,
        HeaderFlags flags,
        Optional<GenericStack> finalOutput,
        JobTiming timing,
        CpuMetrics cpuMetrics,
        int activeDispatchCount
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Header> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Header::selectedCpuSerial,
            HeaderFlags.STREAM_CODEC, Header::flags,
            ByteBufCodecs.optional(GenericStack.STREAM_CODEC), Header::finalOutput,
            JobTiming.STREAM_CODEC, Header::timing,
            CpuMetrics.STREAM_CODEC, Header::cpuMetrics,
            ByteBufCodecs.VAR_INT, Header::activeDispatchCount,
            Header::new
        );
    }

    public record CpuFlags(boolean isEco, boolean busy, boolean suspended) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CpuFlags> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CpuFlags::isEco,
            ByteBufCodecs.BOOL, CpuFlags::busy,
            ByteBufCodecs.BOOL, CpuFlags::suspended,
            CpuFlags::new
        );
    }

    public record CpuJobInfo(Optional<GenericStack> currentOutput, long totalItems, long remainingItems) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CpuJobInfo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(GenericStack.STREAM_CODEC), CpuJobInfo::currentOutput,
            ByteBufCodecs.VAR_LONG, CpuJobInfo::totalItems,
            ByteBufCodecs.VAR_LONG, CpuJobInfo::remainingItems,
            CpuJobInfo::new
        );
    }

    public record CpuEntry(
        int serial,
        CpuFlags flags,
        int ecoTierLevel,
        CpuMetrics metrics,
        Component name,
        CpuJobInfo job
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CpuEntry> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CpuEntry::serial,
            CpuFlags.STREAM_CODEC, CpuEntry::flags,
            ByteBufCodecs.VAR_INT, CpuEntry::ecoTierLevel,
            CpuMetrics.STREAM_CODEC, CpuEntry::metrics,
            ComponentSerialization.TRUSTED_STREAM_CODEC, CpuEntry::name,
            CpuJobInfo.STREAM_CODEC, CpuEntry::job,
            CpuEntry::new
        );

        public CpuEntry(
            int serial,
            boolean isEco,
            int ecoTierLevel,
            boolean busy,
            boolean suspended,
            long availableStorage,
            int coProcessors,
            Component name,
            @Nullable GenericStack currentOutput,
            long totalItems,
            long remainingItems
        ) {
            this(
                serial,
                new CpuFlags(isEco, busy, suspended),
                ecoTierLevel,
                new CpuMetrics(Math.max(0L, availableStorage), Math.max(0, coProcessors)),
                name,
                new CpuJobInfo(Optional.ofNullable(currentOutput), Math.max(0L, totalItems), Math.max(0L, remainingItems))
            );
        }

        public boolean isEco() {
            return flags.isEco();
        }

        public boolean busy() {
            return flags.busy();
        }

        public boolean suspended() {
            return flags.suspended();
        }

        public long availableStorage() {
            return metrics.storage();
        }

        public int coProcessors() {
            return metrics.coProcessors();
        }

        public @Nullable GenericStack currentOutput() {
            return job.currentOutput().orElse(null);
        }

        public long totalItems() {
            return job.totalItems();
        }

        public long remainingItems() {
            return job.remainingItems();
        }
    }

    public record StatusAmounts(long stored, long active, long pending, long waitingSeed) {
        public static final StreamCodec<RegistryFriendlyByteBuf, StatusAmounts> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, StatusAmounts::stored,
            ByteBufCodecs.VAR_LONG, StatusAmounts::active,
            ByteBufCodecs.VAR_LONG, StatusAmounts::pending,
            ByteBufCodecs.VAR_LONG, StatusAmounts::waitingSeed,
            StatusAmounts::new
        );
    }

    public record StatusEntry(
        AEKey what,
        StatusAmounts amounts,
        boolean inCycle,
        float dispatchProgress
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, StatusEntry> STREAM_CODEC = StreamCodec.composite(
            AEKey.STREAM_CODEC, StatusEntry::what,
            StatusAmounts.STREAM_CODEC, StatusEntry::amounts,
            ByteBufCodecs.BOOL, StatusEntry::inCycle,
            ByteBufCodecs.FLOAT, StatusEntry::dispatchProgress,
            StatusEntry::new
        );

        public StatusEntry(
            AEKey what,
            long storedAmount,
            long activeAmount,
            long pendingAmount,
            long waitingSeedAmount,
            boolean inCycle,
            float dispatchProgress
        ) {
            this(
                what,
                new StatusAmounts(
                    Math.max(0L, storedAmount),
                    Math.max(0L, activeAmount),
                    Math.max(0L, pendingAmount),
                    Math.max(0L, waitingSeedAmount)
                ),
                inCycle,
                dispatchProgress
            );
        }

        public long storedAmount() {
            return amounts.stored();
        }

        public long activeAmount() {
            return amounts.active();
        }

        public long pendingAmount() {
            return amounts.pending();
        }

        public long waitingSeedAmount() {
            return amounts.waitingSeed();
        }

        public boolean hasWaitingSeed() {
            return amounts.waitingSeed() > 0L;
        }

        public boolean hasActive() {
            return amounts.active() > 0L;
        }

        public boolean hasPending() {
            return amounts.pending() > 0L;
        }

        public boolean hasProgress() {
            return dispatchProgress >= 0.0F;
        }
    }

    public record StatusDelta(
        boolean fullReset,
        List<StatusEntry> changedEntries,
        List<AEKey> removedKeys
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, StatusDelta> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StatusDelta::fullReset,
            StatusEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), StatusDelta::changedEntries,
            AEKey.STREAM_CODEC.apply(ByteBufCodecs.list()), StatusDelta::removedKeys,
            StatusDelta::new
        );

        public StatusDelta {
            changedEntries = List.copyOf(changedEntries);
            removedKeys = List.copyOf(removedKeys);
        }

        public static StatusDelta full(Collection<StatusEntry> entries) {
            return new StatusDelta(true, List.copyOf(entries), List.of());
        }

        public static StatusDelta incremental(List<StatusEntry> changed, List<AEKey> removed) {
            return new StatusDelta(false, changed, removed);
        }

        public boolean isEmpty() {
            return !fullReset && changedEntries.isEmpty() && removedKeys.isEmpty();
        }
    }

    public record DispatchCounts(long unitOutputAmount, long dispatchedCrafts, long inFlightAmount, long elapsedTicks) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchCounts> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, DispatchCounts::unitOutputAmount,
            ByteBufCodecs.VAR_LONG, DispatchCounts::dispatchedCrafts,
            ByteBufCodecs.VAR_LONG, DispatchCounts::inFlightAmount,
            ByteBufCodecs.VAR_LONG, DispatchCounts::elapsedTicks,
            DispatchCounts::new
        );
    }

    public record MachineRef(Component name, Optional<BlockPos> pos) {
        public static final StreamCodec<RegistryFriendlyByteBuf, MachineRef> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, MachineRef::name,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), MachineRef::pos,
            MachineRef::new
        );
    }

    public record DispatchProgressData(
        EcoDispatchState state,
        float progress,
        int activeLanes,
        int remainingTicks,
        Component statusDetail
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchProgressData> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(EcoDispatchState.class), DispatchProgressData::state,
            ByteBufCodecs.FLOAT, DispatchProgressData::progress,
            ByteBufCodecs.VAR_INT, DispatchProgressData::activeLanes,
            ByteBufCodecs.VAR_INT, DispatchProgressData::remainingTicks,
            ComponentSerialization.TRUSTED_STREAM_CODEC, DispatchProgressData::statusDetail,
            DispatchProgressData::new
        );
    }

    public record DispatchEntry(
        AEKey primaryOutput,
        DispatchCounts counts,
        MachineRef machine,
        DispatchProgressData progressData
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchEntry> STREAM_CODEC = StreamCodec.composite(
            AEKey.STREAM_CODEC, DispatchEntry::primaryOutput,
            DispatchCounts.STREAM_CODEC, DispatchEntry::counts,
            MachineRef.STREAM_CODEC, DispatchEntry::machine,
            DispatchProgressData.STREAM_CODEC, DispatchEntry::progressData,
            DispatchEntry::new
        );

        public DispatchEntry(
            AEKey primaryOutput,
            long unitOutputAmount,
            long dispatchedCrafts,
            long inFlightAmount,
            long elapsedTicks,
            Component machineName,
            @Nullable BlockPos machinePos,
            EcoDispatchState state,
            float progress,
            int activeLanes,
            int remainingTicks,
            Component statusDetail
        ) {
            this(
                primaryOutput,
                new DispatchCounts(
                    Math.max(1L, unitOutputAmount),
                    Math.max(0L, dispatchedCrafts),
                    Math.max(0L, inFlightAmount),
                    Math.max(0L, elapsedTicks)
                ),
                new MachineRef(machineName, Optional.ofNullable(machinePos)),
                new DispatchProgressData(state, progress, Math.max(0, activeLanes), remainingTicks, statusDetail)
            );
        }

        public long unitOutputAmount() {
            return counts.unitOutputAmount();
        }

        public long dispatchedCrafts() {
            return counts.dispatchedCrafts();
        }

        public long inFlightAmount() {
            return counts.inFlightAmount();
        }

        public long elapsedTicks() {
            return counts.elapsedTicks();
        }

        public Component machineName() {
            return machine.name();
        }

        public @Nullable BlockPos machinePos() {
            return machine.pos().orElse(null);
        }

        public EcoDispatchState state() {
            return progressData.state();
        }

        public float progress() {
            return progressData.progress();
        }

        public int activeLanes() {
            return progressData.activeLanes();
        }

        public int remainingTicks() {
            return progressData.remainingTicks();
        }

        public Component statusDetail() {
            return progressData.statusDetail();
        }

        public boolean hasProgress() {
            return progressData.progress() >= 0.0F;
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, EcoCraftingStatusSyncPayload> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EcoCraftingStatusSyncPayload::containerId,
            Header.STREAM_CODEC, EcoCraftingStatusSyncPayload::header,
            ByteBufCodecs.optional(CpuEntry.STREAM_CODEC.apply(ByteBufCodecs.list())), EcoCraftingStatusSyncPayload::cpus,
            StatusDelta.STREAM_CODEC, EcoCraftingStatusSyncPayload::statusDelta,
            ByteBufCodecs.optional(DispatchEntry.STREAM_CODEC.apply(ByteBufCodecs.list())), EcoCraftingStatusSyncPayload::dispatches,
            EcoCraftingStatusSyncPayload::new
        );

    public EcoCraftingStatusSyncPayload {
        cpus = cpus.map(List::copyOf);
        dispatches = dispatches.map(List::copyOf);
    }

    public static Header createHeader(
        int selectedCpuSerial,
        boolean selectedIsEco,
        boolean hasJob,
        boolean suspended,
        boolean cantStoreItems,
        boolean canReturnToHost,
        @Nullable GenericStack finalOutput,
        long totalItems,
        long remainingItems,
        long elapsedTimeNanos,
        long cpuStorage,
        int cpuCoProcessors,
        int activeDispatchCount
    ) {
        return new Header(
            selectedCpuSerial,
            new HeaderFlags(selectedIsEco, hasJob, suspended, cantStoreItems, canReturnToHost),
            Optional.ofNullable(finalOutput),
            new JobTiming(Math.max(0L, totalItems), Math.max(0L, remainingItems), Math.max(0L, elapsedTimeNanos)),
            new CpuMetrics(Math.max(0L, cpuStorage), Math.max(0, cpuCoProcessors)),
            Math.max(0, activeDispatchCount)
        );
    }

    public static Header emptyHeader() {
        return createHeader(-1, false, false, false, false, false, null, 0L, 0L, 0L, 0L, 0, 0);
    }

    /**
     * Merged client-side view produced by {@link ClientState#apply(EcoCraftingStatusSyncPayload)}.
     */
    public record Snapshot(
        int containerId,
        Header header,
        List<CpuEntry> cpus,
        List<StatusEntry> entries,
        List<DispatchEntry> dispatches,
        boolean cpusChanged,
        boolean entriesChanged,
        boolean dispatchesChanged
    ) {
        public static Snapshot empty(int containerId) {
            return new Snapshot(
                containerId,
                emptyHeader(),
                List.of(),
                List.of(),
                List.of(),
                true,
                true,
                true
            );
        }

        public int selectedCpuSerial() {
            return header.selectedCpuSerial();
        }

        public boolean selectedIsEco() {
            return header.flags().selectedIsEco();
        }

        public boolean hasJob() {
            return header.flags().hasJob();
        }

        public boolean suspended() {
            return header.flags().suspended();
        }

        public boolean cantStoreItems() {
            return header.flags().cantStoreItems();
        }

        public boolean canReturnToHost() {
            return header.flags().canReturnToHost();
        }

        public @Nullable GenericStack finalOutput() {
            return header.finalOutput().orElse(null);
        }

        public long totalItems() {
            return header.timing().totalItems();
        }

        public long remainingItems() {
            return header.timing().remainingItems();
        }

        public long elapsedTimeNanos() {
            return header.timing().elapsedTimeNanos();
        }

        public long cpuStorage() {
            return header.cpuMetrics().storage();
        }

        public int cpuCoProcessors() {
            return header.cpuMetrics().coProcessors();
        }

        public int activeDispatchCount() {
            return header.activeDispatchCount();
        }
    }

    /**
     * Stateful client-side accumulator merging incremental {@link EcoCraftingStatusSyncPayload}
     * packets without dropping intermediate deltas.
     */
    public static final class ClientState {
        private final int containerId;
        private Header header = emptyHeader();
        private List<CpuEntry> cpus = List.of();
        private final Map<AEKey, StatusEntry> entryMap = new LinkedHashMap<>();
        private List<StatusEntry> sortedEntries = List.of();
        private List<DispatchEntry> dispatches = List.of();
        private boolean hasSynced;

        public ClientState(int containerId) {
            this.containerId = containerId;
        }

        public boolean hasSynced() {
            return hasSynced;
        }

        public Snapshot apply(EcoCraftingStatusSyncPayload payload) {
            this.hasSynced = true;
            this.header = payload.header();

            boolean cpusChanged = payload.cpus().isPresent();
            if (cpusChanged) {
                this.cpus = List.copyOf(payload.cpus().get());
            }

            StatusDelta sd = payload.statusDelta();
            boolean entriesChanged = false;
            if (sd.fullReset()) {
                this.entryMap.clear();
                for (StatusEntry entry : sd.changedEntries()) {
                    this.entryMap.put(entry.what(), entry);
                }
                this.sortedEntries = sortEntries(this.entryMap.values());
                entriesChanged = true;
            } else if (!sd.changedEntries().isEmpty() || !sd.removedKeys().isEmpty()) {
                for (AEKey removed : sd.removedKeys()) {
                    this.entryMap.remove(removed);
                }
                for (StatusEntry changed : sd.changedEntries()) {
                    this.entryMap.put(changed.what(), changed);
                }
                this.sortedEntries = sortEntries(this.entryMap.values());
                entriesChanged = true;
            }

            boolean dispatchesChanged = payload.dispatches().isPresent();
            if (dispatchesChanged) {
                this.dispatches = List.copyOf(payload.dispatches().get());
            }

            return new Snapshot(
                containerId,
                header,
                cpus,
                sortedEntries,
                dispatches,
                cpusChanged,
                entriesChanged,
                dispatchesChanged
            );
        }

        public Snapshot fullSnapshot() {
            return new Snapshot(
                containerId,
                header,
                cpus,
                sortedEntries,
                dispatches,
                true,
                true,
                true
            );
        }

        private static List<StatusEntry> sortEntries(Collection<StatusEntry> values) {
            if (values.isEmpty()) {
                return List.of();
            }
            List<StatusEntry> sorted = new ArrayList<>(values);
            sorted.sort(STATUS_ENTRY_ORDER);
            return List.copyOf(sorted);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(EcoCraftingStatusSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof EcoCraftingStatusMenu menu
                && menu.containerId == payload.containerId) {
                menu.applyClientSync(payload);
            }
        });
    }
}
