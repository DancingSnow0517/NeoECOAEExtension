package cn.dancingsnow.neoecoae.crafting;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchSnapshot;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchState;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchSummary;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Pure aggregation engine combining CPU-side per-pattern plan accounting with live per-machine
 * {@link EcoMachineProgress} observations into a single pattern-grouped {@link EcoDispatchSnapshot}.
 *
 * <p>Handles all four execution quadrants (single/multi-lane &times; single/multi-parallelism),
 * 1-tick exponential throughput machines, uneven multi-slot makespan ETAs, partial stalls,
 * multi-machine merging (across both shared and separate pattern providers), and display lane
 * capping.</p>
 */
public final class EcoDispatchAggregator {
    public static final int MAX_DISPLAY_LANES = 12;

    /**
     * Live observation from a single executing machine or provider for a pattern.
     *
     * @param machineName             display name of the machine
     * @param pos                     world position of the machine, if known
     * @param machineIcon             item icon representing this machine, if available
     * @param progress                raw per-lane progress report, or {@code null} for black-box
     *                                machines without {@code CRAFTING_PROGRESS}
     * @param estimatedInFlightCrafts CPU-side estimated in-flight craft count assigned to this machine
     * @param totalCapacityHint       known total lane capacity of this machine (even if partially idle)
     */
    public record MachineObservation(
        Component machineName,
        @Nullable GlobalPos pos,
        @Nullable AEItemKey machineIcon,
        @Nullable EcoMachineProgress progress,
        long estimatedInFlightCrafts,
        int totalCapacityHint
    ) {
        public MachineObservation {
            estimatedInFlightCrafts = Math.max(0L, estimatedInFlightCrafts);
            totalCapacityHint = Math.max(0, totalCapacityHint);
        }
    }

    private static final Comparator<EcoProgressLane> LANE_PRIORITY = Comparator.comparingInt(
        lane -> stateSeverity(lane.state())
    );

    private EcoDispatchAggregator() {
    }

    /**
     * Aggregates all observations for a single pattern into a unified {@link EcoDispatchSnapshot}
     * satisfying {@code completedCrafts + inFlightCrafts + pendingCrafts == plannedCrafts}.
     */
    public static EcoDispatchSnapshot aggregatePattern(
        @Nullable AEItemKey patternDef,
        AEKey primaryOutput,
        long unitOutputAmount,
        long plannedCraftsInput,
        long dispatchedCraftsInput,
        long pendingCraftsInput,
        long cpuInFlightAmount,
        long elapsedTicks,
        int extraIdleCapacity,
        List<MachineObservation> observations
    ) {
        long unitOut = Math.max(1L, unitOutputAmount);
        long pending = Math.max(0L, pendingCraftsInput);
        long maxCpuInFlightCrafts = cpuInFlightAmount > 0L ? ceilDiv(cpuInFlightAmount, unitOut) : 0L;

        int activeLanes = 0;
        int runningLanes = 0;
        int stalledLanes = 0;
        int waitingOutputLanes = 0;
        int queuedLanes = 0;
        int totalLaneCapacity = Math.max(0, extraIdleCapacity);

        long activeBatchCrafts = 0L;
        double liveEquivalentCrafts = 0.0D;
        double throughputPerTick = 0.0D;
        boolean anyThroughput = false;
        boolean anyMachineReportedQueue = false;
        long machineReportedTotalCrafts = 0L;
        long localRunningCoveredCrafts = 0L;
        double maxLocalClearTicks = -1.0D;
        int maxCurrentRemainingTicks = -1;

        Component firstIssueDetail = null;
        Component firstGeneralDetail = null;
        GlobalPos diagnosticPos = null;
        GlobalPos firstPos = null;
        AEItemKey diagnosticIcon = null;
        AEItemKey firstIcon = null;

        List<EcoProgressLane> allRawLanes = new ArrayList<>();
        List<EcoProgressLane> machineSummaryLanes = new ArrayList<>(observations.size());
        Set<String> distinctMachineNames = new LinkedHashSet<>();
        Component firstMachineName = null;
        long totalEstInFlightCrafts = 0L;

        for (MachineObservation obs : observations) {
            totalEstInFlightCrafts = saturatingAdd(totalEstInFlightCrafts, obs.estimatedInFlightCrafts());
            if (firstMachineName == null) {
                firstMachineName = obs.machineName();
            }
            distinctMachineNames.add(obs.machineName().getString());
            if (firstPos == null && obs.pos() != null) {
                firstPos = obs.pos();
            }
            if (firstIcon == null && obs.machineIcon() != null) {
                firstIcon = obs.machineIcon();
            }

            EcoMachineProgress mp = obs.progress();
            if (mp == null || mp.isEmpty()) {
                totalLaneCapacity += obs.totalCapacityHint();
                long est = Math.max(1L, obs.estimatedInFlightCrafts());
                machineSummaryLanes.add(EcoProgressLane.unknown(
                    formatMachineLabel(obs.machineName(), obs.pos(), observations.size() > 1),
                    est,
                    null
                ));
                continue;
            }

            int cap = Math.max(mp.totalLaneCapacity(), obs.totalCapacityHint());
            totalLaneCapacity += cap;
            if (mp.detail() != null && firstGeneralDetail == null) {
                firstGeneralDetail = mp.detail();
            }

            int mRunning = 0;
            int mStalled = 0;
            int mWaiting = 0;
            int mQueued = 0;
            long mActiveBatch = 0L;
            long mQueuedSum = mp.sharedQueuedCrafts();
            boolean mHasQueue = mp.sharedQueuedCrafts() > 0L;
            double mWeightedProgSum = 0.0D;
            double mWeightedProgDenom = 0.0D;
            int mMaxRem = -1;
            Component mIssueDetail = null;

            for (EcoProgressLane lane : mp.lanes()) {
                allRawLanes.add(lane);
                activeLanes++;
                activeBatchCrafts = saturatingAdd(activeBatchCrafts, lane.activeBatch());
                mActiveBatch = saturatingAdd(mActiveBatch, lane.activeBatch());

                if (lane.hasQueuedCrafts()) {
                    mHasQueue = true;
                    mQueuedSum = saturatingAdd(mQueuedSum, lane.queuedCrafts());
                }

                switch (lane.state()) {
                    case RUNNING -> {
                        runningLanes++;
                        mRunning++;
                    }
                    case STALLED -> {
                        stalledLanes++;
                        mStalled++;
                        if (diagnosticPos == null && obs.pos() != null) {
                            diagnosticPos = obs.pos();
                        }
                        if (diagnosticIcon == null && obs.machineIcon() != null) {
                            diagnosticIcon = obs.machineIcon();
                        }
                        if (firstIssueDetail == null && lane.detail() != null) {
                            firstIssueDetail = lane.detail();
                        }
                        if (mIssueDetail == null && lane.detail() != null) {
                            mIssueDetail = lane.detail();
                        }
                    }
                    case WAITING_OUTPUT -> {
                        waitingOutputLanes++;
                        mWaiting++;
                        if (diagnosticPos == null && obs.pos() != null) {
                            diagnosticPos = obs.pos();
                        }
                        if (diagnosticIcon == null && obs.machineIcon() != null) {
                            diagnosticIcon = obs.machineIcon();
                        }
                        if (firstIssueDetail == null && lane.detail() != null) {
                            firstIssueDetail = lane.detail();
                        }
                        if (mIssueDetail == null && lane.detail() != null) {
                            mIssueDetail = lane.detail();
                        }
                    }
                    case QUEUED -> {
                        queuedLanes++;
                        mQueued++;
                    }
                    case UNKNOWN -> {
                    }
                }

                if (lane.hasDeterminateProgress()) {
                    double contrib = lane.progress() * (double) lane.activeBatch();
                    liveEquivalentCrafts += contrib;
                    mWeightedProgSum += contrib;
                    mWeightedProgDenom += (double) lane.activeBatch();
                } else if (lane.state() == EcoDispatchState.WAITING_OUTPUT) {
                    liveEquivalentCrafts += (double) lane.activeBatch();
                    mWeightedProgSum += (double) lane.activeBatch();
                    mWeightedProgDenom += (double) lane.activeBatch();
                }

                if (lane.remainingTicks() > maxCurrentRemainingTicks) {
                    maxCurrentRemainingTicks = lane.remainingTicks();
                }
                if (lane.remainingTicks() > mMaxRem) {
                    mMaxRem = lane.remainingTicks();
                }

                if (lane.state() == EcoDispatchState.RUNNING) {
                    float laneTpt = lane.throughputPerTick();
                    if (laneTpt > 0.0F) {
                        anyThroughput = true;
                        throughputPerTick += laneTpt;
                    }
                    long laneLocalCrafts = lane.activeBatch() + Math.max(0L, lane.queuedCrafts());
                    localRunningCoveredCrafts = saturatingAdd(localRunningCoveredCrafts, laneLocalCrafts);

                    double laneCurRem = resolveLaneCurrentRemainingTicks(lane);
                    if (laneCurRem >= 0.0D) {
                        double laneClear = laneCurRem;
                        if (lane.queuedCrafts() > 0L && lane.hasCycleTicks()) {
                            long extraCycles = ceilDiv(lane.queuedCrafts(), Math.max(1L, lane.parallelCapacity()));
                            laneClear += extraCycles * (double) lane.cycleTicks();
                        }
                        if (laneClear > maxLocalClearTicks) {
                            maxLocalClearTicks = laneClear;
                        }
                    }
                }
            }

            if (mHasQueue) {
                anyMachineReportedQueue = true;
                machineReportedTotalCrafts = saturatingAdd(
                    machineReportedTotalCrafts,
                    saturatingAdd(mActiveBatch, mQueuedSum)
                );
            }

            // Build 1 machine-level summary lane used when multiple machines participate.
            EcoDispatchState mState = resolveState(mRunning, mStalled, mWaiting, mQueued);
            float mProg = mWeightedProgDenom > 0.0D
                ? (float) Math.clamp(mWeightedProgSum / mWeightedProgDenom, 0.0D, 1.0D)
                : (mState == EcoDispatchState.WAITING_OUTPUT ? 1.0F : -1.0F);
            Component mLabel = formatMachineLabel(obs.machineName(), obs.pos(), observations.size() > 1);
            Component mDetail = buildMachineSummaryDetail(
                mp.lanes().size(),
                cap,
                mRunning,
                mStalled,
                mWaiting,
                mIssueDetail != null ? mIssueDetail : mp.detail()
            );
            machineSummaryLanes.add(new EcoProgressLane(
                mLabel,
                mState,
                mProg,
                Math.max(1L, mActiveBatch),
                Math.max(1L, mActiveBatch),
                mHasQueue ? mQueuedSum : -1L,
                mMaxRem,
                -1.0F,
                mDetail
            ));
        }

        // Reconcile 3-segment plan accounting: completed + inFlight + pending == planned.
        long inFlightCrafts;
        if (anyMachineReportedQueue) {
            long machineBound = Math.max(activeBatchCrafts, machineReportedTotalCrafts);
            inFlightCrafts = maxCpuInFlightCrafts > 0L ? Math.min(maxCpuInFlightCrafts, machineBound) : machineBound;
        } else if (activeBatchCrafts > 0L) {
            long boundedEst = maxCpuInFlightCrafts > 0L
                ? Math.min(totalEstInFlightCrafts, maxCpuInFlightCrafts)
                : totalEstInFlightCrafts;
            long base = Math.max(activeBatchCrafts, boundedEst);
            inFlightCrafts = maxCpuInFlightCrafts > 0L ? Math.min(maxCpuInFlightCrafts, base) : base;
        } else if (maxCpuInFlightCrafts > 0L) {
            long est = totalEstInFlightCrafts > 0L ? totalEstInFlightCrafts : maxCpuInFlightCrafts;
            inFlightCrafts = Math.max(1L, Math.min(est, maxCpuInFlightCrafts));
        } else {
            inFlightCrafts = Math.max(0L, totalEstInFlightCrafts);
        }

        long dispatched = Math.max(dispatchedCraftsInput, inFlightCrafts);
        long planned = Math.max(plannedCraftsInput, saturatingAdd(dispatched, pending));
        // If planned was larger than dispatched + pending, treat the surplus as already completed.
        long completed = Math.max(0L, planned - pending - inFlightCrafts);
        long clampedInFlightAmount = cpuInFlightAmount > 0L
            ? Math.min(cpuInFlightAmount, saturatingMul(inFlightCrafts, unitOut))
            : saturatingMul(inFlightCrafts, unitOut);

        float clampedLiveEq = (float) Math.clamp(liveEquivalentCrafts, 0.0D, (double) inFlightCrafts);

        // Compute pattern remaining ETA across remaining work (inFlight + pending).
        long totalRemainingWork = saturatingAdd(inFlightCrafts, pending);
        int estimatedRemainingTicks = computeEstimatedRemainingTicks(
            runningLanes,
            anyThroughput,
            throughputPerTick,
            localRunningCoveredCrafts,
            totalRemainingWork,
            maxLocalClearTicks,
            maxCurrentRemainingTicks
        );

        EcoDispatchState overallState = resolveState(runningLanes, stalledLanes, waitingOutputLanes, queuedLanes);
        Component summaryDetail;
        if (overallState == EcoDispatchState.RUNNING && (stalledLanes > 0 || waitingOutputLanes > 0)) {
            summaryDetail = firstIssueDetail != null
                ? firstIssueDetail
                : Component.translatable(
                    "gui.neoecoae.craft_status.dispatch.partial_issue",
                    stalledLanes + waitingOutputLanes
                );
        } else if (overallState == EcoDispatchState.STALLED || overallState == EcoDispatchState.WAITING_OUTPUT) {
            summaryDetail = firstIssueDetail != null ? firstIssueDetail : firstGeneralDetail;
        } else {
            summaryDetail = firstGeneralDetail;
        }

        // Collapse display lanes cleanly:
        // - Single machine -> expand its internal lanes (e.g. 9 factory slots or ECO workers).
        // - Multiple machines -> show 1 summary row per machine (abnormal machines pinned first).
        List<EcoProgressLane> displayLanes = observations.size() <= 1
            ? collapseLanes(allRawLanes)
            : collapseLanes(machineSummaryLanes);

        Component machineSummaryName = buildMachineSummaryName(
            observations.size(),
            distinctMachineNames.size(),
            firstMachineName
        );
        GlobalPos primaryPos = diagnosticPos != null ? diagnosticPos : firstPos;
        AEItemKey primaryIcon = diagnosticIcon != null ? diagnosticIcon : firstIcon;

        EcoDispatchSummary summary = new EcoDispatchSummary(
            overallState,
            clampedLiveEq,
            anyThroughput ? (float) throughputPerTick : -1.0F,
            activeLanes,
            runningLanes,
            stalledLanes,
            waitingOutputLanes,
            totalLaneCapacity,
            activeBatchCrafts,
            estimatedRemainingTicks,
            summaryDetail,
            displayLanes
        );

        return new EcoDispatchSnapshot(
            patternDef,
            primaryOutput,
            unitOut,
            planned,
            completed,
            inFlightCrafts,
            pending,
            clampedInFlightAmount,
            Math.max(0L, elapsedTicks),
            observations.size(),
            machineSummaryName,
            primaryPos,
            primaryIcon,
            summary
        );
    }

    private static double resolveLaneCurrentRemainingTicks(EcoProgressLane lane) {
        if (lane.remainingTicks() >= 0) {
            return lane.remainingTicks();
        }
        if (lane.hasDeterminateProgress() && lane.hasCycleTicks()) {
            return Math.ceil((1.0D - lane.progress()) * lane.cycleTicks());
        }
        if (lane.hasCycleTicks()) {
            return lane.cycleTicks();
        }
        return -1.0D;
    }

    private static int computeEstimatedRemainingTicks(
        int runningLanes,
        boolean anyThroughput,
        double throughputPerTick,
        long localRunningCoveredCrafts,
        long totalRemainingWork,
        double maxLocalClearTicks,
        int maxCurrentRemainingTicks
    ) {
        if (runningLanes <= 0 || totalRemainingWork <= 0L) {
            return -1;
        }
        if (anyThroughput && throughputPerTick > 1e-6D) {
            double base = maxLocalClearTicks >= 0.0D ? maxLocalClearTicks : 0.0D;
            long extra = Math.max(0L, totalRemainingWork - localRunningCoveredCrafts);
            double total = base + (extra > 0L ? Math.ceil(extra / throughputPerTick) : 0.0D);
            if (!Double.isFinite(total) || total < 0.0D) {
                return -1;
            }
            return total >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.ceil(total);
        }
        if (maxLocalClearTicks >= 0.0D) {
            return maxLocalClearTicks >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.ceil(maxLocalClearTicks);
        }
        return maxCurrentRemainingTicks;
    }

    private static EcoDispatchState resolveState(int running, int stalled, int waiting, int queued) {
        if (running > 0) {
            return EcoDispatchState.RUNNING;
        }
        if (stalled > 0) {
            return EcoDispatchState.STALLED;
        }
        if (waiting > 0) {
            return EcoDispatchState.WAITING_OUTPUT;
        }
        if (queued > 0) {
            return EcoDispatchState.QUEUED;
        }
        return EcoDispatchState.UNKNOWN;
    }

    private static int stateSeverity(EcoDispatchState state) {
        return switch (state) {
            case STALLED -> 0;
            case WAITING_OUTPUT -> 1;
            case QUEUED -> 2;
            case RUNNING -> 3;
            case UNKNOWN -> 4;
        };
    }

    private static List<EcoProgressLane> collapseLanes(List<EcoProgressLane> source) {
        if (source.isEmpty()) {
            return List.of();
        }
        List<EcoProgressLane> ordered = new ArrayList<>(source);
        // Pin abnormal lanes (STALLED / WAITING_OUTPUT) first while preserving relative order among peers.
        ordered.sort(LANE_PRIORITY);
        if (ordered.size() <= MAX_DISPLAY_LANES) {
            return List.copyOf(ordered);
        }
        int keep = MAX_DISPLAY_LANES - 1;
        List<EcoProgressLane> result = new ArrayList<>(MAX_DISPLAY_LANES);
        for (int i = 0; i < keep; i++) {
            result.add(ordered.get(i));
        }

        int hiddenCount = ordered.size() - keep;
        int hRunning = 0;
        int hStalled = 0;
        int hWaiting = 0;
        int hQueued = 0;
        long hBatch = 0L;
        long hQueuedCrafts = 0L;
        boolean hHasQueue = false;
        double hProgSum = 0.0D;
        double hProgDenom = 0.0D;

        for (int i = keep; i < ordered.size(); i++) {
            EcoProgressLane l = ordered.get(i);
            hBatch = saturatingAdd(hBatch, l.activeBatch());
            if (l.hasQueuedCrafts()) {
                hHasQueue = true;
                hQueuedCrafts = saturatingAdd(hQueuedCrafts, l.queuedCrafts());
            }
            switch (l.state()) {
                case RUNNING -> hRunning++;
                case STALLED -> hStalled++;
                case WAITING_OUTPUT -> hWaiting++;
                case QUEUED -> hQueued++;
                case UNKNOWN -> {
                }
            }
            if (l.hasDeterminateProgress()) {
                hProgSum += l.progress() * (double) l.activeBatch();
                hProgDenom += (double) l.activeBatch();
            }
        }
        EcoDispatchState tailState = resolveState(hRunning, hStalled, hWaiting, hQueued);
        float tailProg = hProgDenom > 0.0D ? (float) Math.clamp(hProgSum / hProgDenom, 0.0D, 1.0D) : -1.0F;
        result.add(new EcoProgressLane(
            Component.translatable("gui.neoecoae.craft_status.dispatch.more_lanes", hiddenCount),
            tailState,
            tailProg,
            Math.max(1L, hBatch),
            Math.max(1L, hBatch),
            hHasQueue ? hQueuedCrafts : -1L,
            -1,
            -1.0F,
            null
        ));
        return List.copyOf(result);
    }

    private static Component formatMachineLabel(Component name, @Nullable GlobalPos pos, boolean includePos) {
        if (!includePos || pos == null) {
            return name;
        }
        var p = pos.pos();
        return Component.empty()
            .append(name)
            .append(Component.literal(" (" + p.getX() + "," + p.getY() + "," + p.getZ() + ")"));
    }

    private static @Nullable Component buildMachineSummaryDetail(
        int active,
        int capacity,
        int running,
        int stalled,
        int waiting,
        @Nullable Component issueOrDetail
    ) {
        if (stalled > 0 || waiting > 0) {
            if (running > 0 && capacity > 1) {
                return issueOrDetail != null
                    ? Component.literal(running + "/" + capacity + " · ").append(issueOrDetail)
                    : Component.translatable("gui.neoecoae.craft_status.dispatch.partial_issue", stalled + waiting);
            }
            return issueOrDetail;
        }
        if (capacity > 1) {
            return Component.literal(active + "/" + capacity);
        }
        return issueOrDetail;
    }

    private static Component buildMachineSummaryName(
        int machineCount,
        int distinctNameCount,
        @Nullable Component firstName
    ) {
        Component fallback = firstName != null
            ? firstName
            : Component.translatable("gui.neoecoae.craft_status.dispatch.unknown_machine");
        if (machineCount <= 1 || distinctNameCount <= 1) {
            return fallback;
        }
        return Component.translatable("gui.neoecoae.craft_status.dispatch.mixed_machines", machineCount);
    }

    private static long ceilDiv(long num, long den) {
        if (num <= 0L || den <= 0L) {
            return 0L;
        }
        return (num - 1L) / den + 1L;
    }

    private static long saturatingAdd(long a, long b) {
        if (b <= 0L) {
            return Math.max(0L, a);
        }
        if (a >= Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }

    private static long saturatingMul(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}
