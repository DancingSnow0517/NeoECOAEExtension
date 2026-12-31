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

    /**
     * Matches vanilla AE2 {@code CraftingStatusEntry.COMPARATOR}:
     * sorts by remaining craft quantity ({@code waitingSeed + active + pending}) descending,
     * then by {@code storedAmount} descending, with a deterministic key-id tie-breaker.
     * Keeping {@code active + pending} summed ensures dispatching a wave from Scheduled to Crafting
     * never causes cards to jump forward and back.
     */
    public static final Comparator<StatusEntry> STATUS_ENTRY_ORDER = Comparator
        .comparingLong((StatusEntry e) -> e.waitingSeedAmount() + e.activeAmount() + e.pendingAmount())
        .reversed()
        .thenComparing(Comparator.comparingLong(StatusEntry::storedAmount).reversed())
        .thenComparing(e -> e.what().getId());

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

    public record DispatchPlanCounts(
        long unitOutputAmount,
        long plannedCrafts,
        long completedCrafts,
        long inFlightCrafts,
        long pendingCrafts
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchPlanCounts> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, DispatchPlanCounts::unitOutputAmount,
            ByteBufCodecs.VAR_LONG, DispatchPlanCounts::plannedCrafts,
            ByteBufCodecs.VAR_LONG, DispatchPlanCounts::completedCrafts,
            ByteBufCodecs.VAR_LONG, DispatchPlanCounts::inFlightCrafts,
            ByteBufCodecs.VAR_LONG, DispatchPlanCounts::pendingCrafts,
            DispatchPlanCounts::new
        );
    }

    public record DispatchRuntimeMeta(long inFlightAmount, long elapsedTicks, int machineCount) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchRuntimeMeta> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, DispatchRuntimeMeta::inFlightAmount,
            ByteBufCodecs.VAR_LONG, DispatchRuntimeMeta::elapsedTicks,
            ByteBufCodecs.VAR_INT, DispatchRuntimeMeta::machineCount,
            DispatchRuntimeMeta::new
        );
    }

    public record MachineRef(Component name, Optional<BlockPos> pos, Optional<AEKey> icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, MachineRef> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, MachineRef::name,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), MachineRef::pos,
            ByteBufCodecs.optional(AEKey.STREAM_CODEC), MachineRef::icon,
            MachineRef::new
        );
    }

    public record LaneCounts(int active, int running, int stalled, int waitingOutput, int totalCapacity) {
        public static final StreamCodec<RegistryFriendlyByteBuf, LaneCounts> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LaneCounts::active,
            ByteBufCodecs.VAR_INT, LaneCounts::running,
            ByteBufCodecs.VAR_INT, LaneCounts::stalled,
            ByteBufCodecs.VAR_INT, LaneCounts::waitingOutput,
            ByteBufCodecs.VAR_INT, LaneCounts::totalCapacity,
            LaneCounts::new
        );
    }

    public record LaneTiming(int quantizedProgress, long activeBatch, long queuedCrafts, int remainingTicks) {
        public static final StreamCodec<RegistryFriendlyByteBuf, LaneTiming> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LaneTiming::quantizedProgress,
            ByteBufCodecs.VAR_LONG, LaneTiming::activeBatch,
            ByteBufCodecs.VAR_LONG, LaneTiming::queuedCrafts,
            ByteBufCodecs.VAR_INT, LaneTiming::remainingTicks,
            LaneTiming::new
        );

        public static int quantize(float progress) {
            if (!Float.isFinite(progress) || progress < 0.0F) {
                return -1;
            }
            return Math.clamp(Math.round(progress * 255.0F), 0, 255);
        }

        public float progress() {
            return quantizedProgress < 0 ? -1.0F : Math.clamp(quantizedProgress / 255.0F, 0.0F, 1.0F);
        }
    }

    public record LaneEntry(
        Component label,
        EcoDispatchState state,
        LaneTiming timing,
        Component detail
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, LaneEntry> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, LaneEntry::label,
            NeoForgeStreamCodecs.enumCodec(EcoDispatchState.class), LaneEntry::state,
            LaneTiming.STREAM_CODEC, LaneEntry::timing,
            ComponentSerialization.TRUSTED_STREAM_CODEC, LaneEntry::detail,
            LaneEntry::new
        );

        public LaneEntry(
            Component label,
            EcoDispatchState state,
            float progress,
            long activeBatch,
            long queuedCrafts,
            int remainingTicks,
            Component detail
        ) {
            this(
                label,
                state,
                new LaneTiming(
                    LaneTiming.quantize(progress),
                    Math.max(1L, activeBatch),
                    queuedCrafts < 0L ? -1L : queuedCrafts,
                    remainingTicks < 0 ? -1 : remainingTicks
                ),
                detail
            );
        }

        public float progress() {
            return timing.progress();
        }

        public boolean hasProgress() {
            return timing.quantizedProgress() >= 0;
        }

        public long activeBatch() {
            return timing.activeBatch();
        }

        public long queuedCrafts() {
            return timing.queuedCrafts();
        }

        public int remainingTicks() {
            return timing.remainingTicks();
        }
    }

    public record DispatchMetrics(
        float liveEquivalentCrafts,
        float throughputPerTick,
        long activeBatchCrafts,
        int estimatedRemainingTicks
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchMetrics> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, DispatchMetrics::liveEquivalentCrafts,
            ByteBufCodecs.FLOAT, DispatchMetrics::throughputPerTick,
            ByteBufCodecs.VAR_LONG, DispatchMetrics::activeBatchCrafts,
            ByteBufCodecs.VAR_INT, DispatchMetrics::estimatedRemainingTicks,
            DispatchMetrics::new
        );
    }

    public record DispatchProgressData(
        EcoDispatchState state,
        DispatchMetrics metrics,
        LaneCounts laneCounts,
        Component statusDetail,
        List<LaneEntry> lanes
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchProgressData> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(EcoDispatchState.class), DispatchProgressData::state,
            DispatchMetrics.STREAM_CODEC, DispatchProgressData::metrics,
            LaneCounts.STREAM_CODEC, DispatchProgressData::laneCounts,
            ComponentSerialization.TRUSTED_STREAM_CODEC, DispatchProgressData::statusDetail,
            LaneEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), DispatchProgressData::lanes,
            DispatchProgressData::new
        );

        public DispatchProgressData {
            lanes = List.copyOf(lanes);
        }
    }

    public record DispatchEntry(
        AEKey primaryOutput,
        DispatchPlanCounts planCounts,
        DispatchRuntimeMeta runtimeMeta,
        MachineRef machine,
        DispatchProgressData progressData
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DispatchEntry> STREAM_CODEC = StreamCodec.composite(
            AEKey.STREAM_CODEC, DispatchEntry::primaryOutput,
            DispatchPlanCounts.STREAM_CODEC, DispatchEntry::planCounts,
            DispatchRuntimeMeta.STREAM_CODEC, DispatchEntry::runtimeMeta,
            MachineRef.STREAM_CODEC, DispatchEntry::machine,
            DispatchProgressData.STREAM_CODEC, DispatchEntry::progressData,
            DispatchEntry::new
        );

        public DispatchEntry(
            AEKey primaryOutput,
            long unitOutputAmount,
            long plannedCrafts,
            long completedCrafts,
            long inFlightCrafts,
            long pendingCrafts,
            long inFlightAmount,
            long elapsedTicks,
            int machineCount,
            Component machineName,
            @Nullable BlockPos machinePos,
            @Nullable AEKey machineIcon,
            EcoDispatchState state,
            float liveEquivalentCrafts,
            float throughputPerTick,
            long activeBatchCrafts,
            int estimatedRemainingTicks,
            int activeLanes,
            int runningLanes,
            int stalledLanes,
            int waitingOutputLanes,
            int totalLaneCapacity,
            Component statusDetail,
            List<LaneEntry> lanes
        ) {
            this(
                primaryOutput,
                new DispatchPlanCounts(
                    Math.max(1L, unitOutputAmount),
                    Math.max(plannedCrafts, Math.max(0L, completedCrafts) + Math.max(0L, inFlightCrafts) + Math.max(0L, pendingCrafts)),
                    Math.max(0L, completedCrafts),
                    Math.max(0L, inFlightCrafts),
                    Math.max(0L, pendingCrafts)
                ),
                new DispatchRuntimeMeta(
                    Math.max(0L, inFlightAmount),
                    Math.max(0L, elapsedTicks),
                    Math.max(0, machineCount)
                ),
                new MachineRef(machineName, Optional.ofNullable(machinePos), Optional.ofNullable(machineIcon)),
                new DispatchProgressData(
                    state,
                    new DispatchMetrics(
                        Float.isFinite(liveEquivalentCrafts) && liveEquivalentCrafts > 0.0F ? liveEquivalentCrafts : 0.0F,
                        Float.isFinite(throughputPerTick) && throughputPerTick > 0.0F ? throughputPerTick : -1.0F,
                        Math.max(0L, activeBatchCrafts),
                        estimatedRemainingTicks < 0 ? -1 : estimatedRemainingTicks
                    ),
                    new LaneCounts(
                        Math.max(0, activeLanes),
                        Math.max(0, runningLanes),
                        Math.max(0, stalledLanes),
                        Math.max(0, waitingOutputLanes),
                        Math.max(0, totalLaneCapacity)
                    ),
                    statusDetail,
                    lanes
                )
            );
        }

        public long unitOutputAmount() {
            return planCounts.unitOutputAmount();
        }

        public long plannedCrafts() {
            return planCounts.plannedCrafts();
        }

        public long completedCrafts() {
            return planCounts.completedCrafts();
        }

        public long inFlightCrafts() {
            return planCounts.inFlightCrafts();
        }

        public long pendingCrafts() {
            return planCounts.pendingCrafts();
        }

        public long inFlightAmount() {
            return runtimeMeta.inFlightAmount();
        }

        public long elapsedTicks() {
            return runtimeMeta.elapsedTicks();
        }

        public int machineCount() {
            return runtimeMeta.machineCount();
        }

        public Component machineName() {
            return machine.name();
        }

        public @Nullable BlockPos machinePos() {
            return machine.pos().orElse(null);
        }

        public @Nullable AEKey machineIcon() {
            return machine.icon().orElse(null);
        }

        public EcoDispatchState state() {
            return progressData.state();
        }

        public float liveEquivalentCrafts() {
            return progressData.metrics().liveEquivalentCrafts();
        }

        public float throughputPerTick() {
            return progressData.metrics().throughputPerTick();
        }

        public long activeBatchCrafts() {
            return progressData.metrics().activeBatchCrafts();
        }

        public int estimatedRemainingTicks() {
            return progressData.metrics().estimatedRemainingTicks();
        }

        public int activeLanes() {
            return progressData.laneCounts().active();
        }

        public int runningLanes() {
            return progressData.laneCounts().running();
        }

        public int stalledLanes() {
            return progressData.laneCounts().stalled();
        }

        public int waitingOutputLanes() {
            return progressData.laneCounts().waitingOutput();
        }

        public int totalLaneCapacity() {
            return progressData.laneCounts().totalCapacity();
        }

        public int issueLanes() {
            return stalledLanes() + waitingOutputLanes();
        }

        public boolean hasPartialIssue() {
            return state() == EcoDispatchState.RUNNING && issueLanes() > 0;
        }

        public Component statusDetail() {
            return progressData.statusDetail();
        }

        public List<LaneEntry> lanes() {
            return progressData.lanes();
        }

        public double effectiveCompletedCrafts() {
            double live = Math.min((double) inFlightCrafts(), liveEquivalentCrafts());
            return Math.min((double) plannedCrafts(), completedCrafts() + Math.max(0.0D, live));
        }

        public float completedRatio() {
            if (plannedCrafts() <= 0L) {
                return -1.0F;
            }
            return (float) Math.clamp(effectiveCompletedCrafts() / (double) plannedCrafts(), 0.0D, 1.0D);
        }

        public float dispatchedRatio() {
            if (plannedCrafts() <= 0L) {
                return 0.0F;
            }
            return (float) Math.clamp((completedCrafts() + inFlightCrafts()) / (double) plannedCrafts(), 0.0D, 1.0D);
        }

        public boolean hasDeterminateCompletedProgress() {
            return plannedCrafts() > 0L && (completedCrafts() > 0L || liveEquivalentCrafts() > 0.0F);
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
