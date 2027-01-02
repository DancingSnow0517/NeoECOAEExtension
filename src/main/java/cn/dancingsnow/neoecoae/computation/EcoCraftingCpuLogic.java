package cn.dancingsnow.neoecoae.computation;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.api.crafting.EcoCraftingCapabilities;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchSnapshot;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
import cn.dancingsnow.neoecoae.api.crafting.IEcoBatchCraftingProvider;
import cn.dancingsnow.neoecoae.api.crafting.IEcoCraftingProgressProvider;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.crafting.EcoDispatchAggregator;
import cn.dancingsnow.neoecoae.crafting.EcoDispatchAggregator.MachineObservation;
import cn.dancingsnow.neoecoae.mixins.ae2.PatternProviderLogicAccessor;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan.CompiledTask;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.DispatchPort;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.InventoryPort;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.ProviderHandle;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.TaskRuntime;
import cn.dancingsnow.neoecoae.computation.engine.plan.EcoCraftingPlan;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Lossless AE2 crafting execution adapter for {@link EcoCraftingCpu}, backed by the pure-Java
 * reactive {@link ExecutionEngine} with native {@link IEcoBatchCraftingProvider} batch dispatch,
 * credit-gated seed protection, AE2-compatible normalized ETA progress, and MC 26.4
 * {@link ValueInput}/{@link ValueOutput} persistence.
 */
public final class EcoCraftingCpuLogic {
    private static final int MAX_REMAINING_ACTIONS_CAP = 1_000_000;
    private static final ThreadLocal<Boolean> BYPASS_CPU_INTERCEPT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static boolean isBypassingCpuInterception() {
        return Boolean.TRUE.equals(BYPASS_CPU_INTERCEPT.get());
    }

    private record DispatchKey(AEItemKey patternDef, Object machineKey) {
    }

    private record PatternProviderKey(GlobalPos pos, Set<Direction> targets) {
    }

    private static final class TrackedDispatch {
        final IPatternDetails pattern;
        final AEKey primaryOutput;
        final long unitOutputAmount;
        final WeakReference<ICraftingProvider> providerRef;
        final @Nullable GlobalPos machinePos;
        final Component fallbackName;
        final @Nullable AEItemKey fallbackIcon;
        long firstDispatchedTick;
        long estimatedInFlightOutput;
        long lastDispatchedTick;

        TrackedDispatch(
            IPatternDetails pattern,
            AEKey primaryOutput,
            long unitOutputAmount,
            ICraftingProvider provider,
            @Nullable GlobalPos machinePos,
            Component fallbackName,
            @Nullable AEItemKey fallbackIcon,
            long gameTick,
            long initialCrafts
        ) {
            this.pattern = pattern;
            this.primaryOutput = primaryOutput;
            this.unitOutputAmount = Math.max(1L, unitOutputAmount);
            this.providerRef = new WeakReference<>(provider);
            this.machinePos = machinePos;
            this.fallbackName = fallbackName;
            this.fallbackIcon = fallbackIcon;
            this.firstDispatchedTick = gameTick;
            this.lastDispatchedTick = gameTick;
            this.estimatedInFlightOutput = saturatingMul(initialCrafts, this.unitOutputAmount);
        }
    }

    private static final class PatternLedger {
        long plannedRuns;
        long dispatchedRuns;
        long firstDispatchedTick = -1L;
        long firstDispatchedSeq = Long.MAX_VALUE;

        PatternLedger(long plannedRuns, long dispatchedRuns) {
            this(plannedRuns, dispatchedRuns, Long.MAX_VALUE);
        }

        PatternLedger(long plannedRuns, long dispatchedRuns, long firstDispatchedSeq) {
            this.plannedRuns = Math.max(0L, plannedRuns);
            this.dispatchedRuns = Math.max(0L, dispatchedRuns);
            this.firstDispatchedSeq = firstDispatchedSeq > 0L ? firstDispatchedSeq : Long.MAX_VALUE;
        }
    }

    private sealed interface LiveProbeResult {
        record Active(
            List<MachineObservation> observations,
            int extraIdleCapacity
        ) implements LiveProbeResult {
        }

        enum Idle implements LiveProbeResult {
            INSTANCE
        }

        enum Unsupported implements LiveProbeResult {
            INSTANCE
        }
    }

    private final EcoCraftingCpu cpu;
    private final Set<Consumer<AEKey>> listeners = new HashSet<>();
    private final ListCraftingInventory inventory;
    private final ExecutionEngine<AEKey, IPatternDetails> engine;
    private final InventoryPort<AEKey> inventoryPort;
    private final Map<DispatchKey, TrackedDispatch> trackedDispatches = new LinkedHashMap<>();
    private final Map<AEItemKey, PatternLedger> patternLedgers = new LinkedHashMap<>();
    private final Map<AEItemKey, Long> activePatternOrder = new LinkedHashMap<>();
    private long nextDispatchSeq = 1L;
    private long nextActiveOrderSeq = 1L;

    private @Nullable GenericStack finalOutput;
    private @Nullable CraftingLink link;
    private long deliveredFinalOutput;
    private boolean cantStoreItems;
    private long lastModifiedOnTick;

    public EcoCraftingCpuLogic(EcoCraftingCpu cpu) {
        this.cpu = cpu;
        this.inventory = new ListCraftingInventory(this::postChange);
        this.engine = new ExecutionEngine<>(key -> Math.max(1, key.getAmountPerUnit()));
        this.inventoryPort = new Ae2InventoryPort();
    }

    public boolean hasJob() {
        return engine.isActive() && finalOutput != null;
    }

    public boolean hasOwnedItems() {
        return !inventory.list.isEmpty();
    }

    public @Nullable GenericStack finalJobOutput() {
        return finalOutput;
    }

    public @Nullable CraftingLink lastLink() {
        return link;
    }

    public ListCraftingInventory inventory() {
        return inventory;
    }

    public boolean isSuspended() {
        return engine.isSuspended();
    }

    public void setSuspended(boolean suspended) {
        engine.setSuspended(suspended);
        touchModifiedTick();
    }

    public boolean isCantStoreItems() {
        return cantStoreItems;
    }

    public long startItemCount() {
        return engine.progressTracker().startItemCount();
    }

    public long remainingItemCount() {
        return engine.progressTracker().remainingItemCount();
    }

    public long elapsedTimeNanos() {
        return engine.progressTracker().elapsedTimeNanos();
    }

    public long lastModifiedOnTick() {
        return lastModifiedOnTick;
    }

    public void addListener(Consumer<AEKey> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<AEKey> listener) {
        listeners.remove(listener);
    }

    public long getStored(AEKey what) {
        return inventory.list.get(what);
    }

    public long getWaitingFor(AEKey what) {
        return engine.getInFlight(what);
    }

    public long getPendingOutputs(AEKey what) {
        return engine.getPendingOutput(what);
    }

    public void getAllWaitingFor(Set<AEKey> out) {
        engine.collectInFlightKeys(out);
        for (Map.Entry<AEKey, Long> entry : engine.waitingSeedsView().entrySet()) {
            if (entry.getValue() > 0L) {
                out.add(entry.getKey());
            }
        }
    }

    public void collectAnchoredReturnableSeeds(Map<AEKey, Long> out) {
        if (hasJob()) {
            engine.collectAnchoredReturnableSeeds(out);
        }
    }

    public boolean hasWaitingSeeds() {
        return hasJob() && engine.hasWaitingSeeds();
    }

    public long receiveSeedDirect(AEKey what, long amount) {
        if (!hasJob() || amount <= 0L) {
            return 0L;
        }
        long accepted = engine.onSeedReceived(what, amount, false);
        if (accepted <= 0L) {
            return 0L;
        }
        inventory.insert(what, accepted, Actionable.MODULATE);
        postChange(what);
        touchModifiedTick();
        cpu.markDirty();
        return accepted;
    }

    public Map<AEKey, Long> earlyReturnQuotaView() {
        return engine.earlyReturnQuotaView();
    }

    public Map<AEKey, Long> waitingSeedsView() {
        return engine.waitingSeedsView();
    }

    public List<TaskRuntime<AEKey, IPatternDetails>> runtimesView() {
        return engine.runtimes();
    }

    public Map<AEKey, Long> inFlightView() {
        return engine.inFlightView();
    }

    public Map<AEKey, Long> pendingOutputsView() {
        return engine.pendingOutputsView();
    }

    public long getPlannedOutput(AEKey key) {
        return engine.getPlannedOutput(key);
    }

    public List<EcoDispatchSnapshot> queryActiveDispatches() {
        if (!hasJob()) {
            activePatternOrder.clear();
            return List.of();
        }
        Level level = cpu.level();
        long nowTick = level != null ? level.getGameTime() : 0L;
        recoverUncoveredInFlightDispatches(level, nowTick);
        if (trackedDispatches.isEmpty()) {
            activePatternOrder.clear();
            return List.of();
        }

        // Precompute remaining (not-yet-dispatched) runs per pattern from live runtimes.
        Map<AEItemKey, Long> pendingByPattern = new LinkedHashMap<>();
        for (TaskRuntime<AEKey, IPatternDetails> rt : engine.runtimes()) {
            long rem = rt.remainingRuns();
            if (rem > 0L) {
                AEItemKey def = rt.task().process().getDefinition();
                pendingByPattern.merge(def, rem, CompiledExecutionPlan::saturatingAdd);
            }
        }

        record PatternBucket(
            AEItemKey patternDef,
            AEKey primaryOutput,
            long unitOutputAmount,
            List<MachineObservation> observations,
            int[] extraIdleCapacity,
            long[] earliestTick
        ) {
        }

        Map<AEItemKey, PatternBucket> buckets = new LinkedHashMap<>();
        Iterator<Map.Entry<DispatchKey, TrackedDispatch>> it = trackedDispatches.entrySet().iterator();
        while (it.hasNext()) {
            TrackedDispatch td = it.next().getValue();
            long cpuInFlight = engine.getInFlight(td.primaryOutput);
            if (cpuInFlight <= 0L) {
                td.estimatedInFlightOutput = 0L;
            } else if (td.estimatedInFlightOutput > cpuInFlight) {
                td.estimatedInFlightOutput = cpuInFlight;
            }

            long estCrafts = td.estimatedInFlightOutput > 0L
                ? ceilDiv(td.estimatedInFlightOutput, td.unitOutputAmount)
                : 0L;

            LiveProbeResult probe = probeDispatchLive(td, level, cpuInFlight, estCrafts, nowTick);
            List<MachineObservation> obsList;
            int idleCap = 0;
            if (probe instanceof LiveProbeResult.Active active) {
                obsList = active.observations();
                idleCap = active.extraIdleCapacity();
            } else if (probe instanceof LiveProbeResult.Idle) {
                // Machine explicitly exposes CRAFTING_PROGRESS and confirmed it is idle on this pattern.
                it.remove();
                continue;
            } else {
                // Machine does not expose CRAFTING_PROGRESS: keep only while in-flight output remains.
                if (cpuInFlight <= 0L || td.estimatedInFlightOutput <= 0L) {
                    it.remove();
                    continue;
                }
                obsList = List.of(new MachineObservation(
                    td.fallbackName,
                    td.machinePos,
                    td.fallbackIcon,
                    null,
                    Math.max(1L, estCrafts),
                    0
                ));
            }

            AEItemKey patternDef = td.pattern.getDefinition();
            PatternBucket bucket = buckets.computeIfAbsent(patternDef, def -> new PatternBucket(
                def,
                td.primaryOutput,
                td.unitOutputAmount,
                new ArrayList<>(),
                new int[] { 0 },
                new long[] { td.firstDispatchedTick }
            ));
            bucket.observations().addAll(obsList);
            bucket.extraIdleCapacity()[0] += idleCap;
            if (td.firstDispatchedTick < bucket.earliestTick()[0]) {
                bucket.earliestTick()[0] = td.firstDispatchedTick;
            }
        }

        if (buckets.isEmpty()) {
            activePatternOrder.clear();
            return List.of();
        }

        // Maintain active-list join order: patterns that stay continuously active keep their
        // positions, while patterns newly entering (or re-entering after finishing) append to the
        // end so transient bursts never push long-running machines up and down.
        activePatternOrder.keySet().retainAll(buckets.keySet());
        List<PatternBucket> newlyActive = null;
        for (PatternBucket bucket : buckets.values()) {
            if (!activePatternOrder.containsKey(bucket.patternDef())) {
                if (newlyActive == null) {
                    newlyActive = new ArrayList<>();
                }
                newlyActive.add(bucket);
            }
        }
        if (newlyActive != null) {
            if (newlyActive.size() > 1) {
                newlyActive.sort(Comparator
                    .comparingLong((PatternBucket b) -> {
                        PatternLedger ledger = patternLedgers.get(b.patternDef());
                        return ledger != null ? ledger.firstDispatchedSeq : Long.MAX_VALUE;
                    })
                    .thenComparingLong(b -> b.earliestTick()[0])
                    .thenComparing(b -> b.primaryOutput().getId()));
            }
            for (PatternBucket bucket : newlyActive) {
                activePatternOrder.put(bucket.patternDef(), nextActiveOrderSeq++);
            }
        }

        List<PatternBucket> orderedBuckets = new ArrayList<>(buckets.values());
        orderedBuckets.sort(Comparator.comparingLong(b -> activePatternOrder.getOrDefault(b.patternDef(), Long.MAX_VALUE)));

        List<EcoDispatchSnapshot> results = new ArrayList<>(orderedBuckets.size());
        for (PatternBucket bucket : orderedBuckets) {
            PatternLedger ledger = patternLedgers.get(bucket.patternDef());
            long pendingRuns = pendingByPattern.getOrDefault(bucket.patternDef(), 0L);
            long plannedRuns = ledger != null ? ledger.plannedRuns : 0L;
            long dispatchedRuns = ledger != null ? ledger.dispatchedRuns : 0L;
            long firstTick = ledger != null && ledger.firstDispatchedTick >= 0L
                ? Math.min(ledger.firstDispatchedTick, bucket.earliestTick()[0])
                : bucket.earliestTick()[0];
            long cpuInFlight = engine.getInFlight(bucket.primaryOutput());
            long elapsed = Math.max(0L, nowTick - firstTick);

            results.add(EcoDispatchAggregator.aggregatePattern(
                bucket.patternDef(),
                bucket.primaryOutput(),
                bucket.unitOutputAmount(),
                plannedRuns,
                dispatchedRuns,
                pendingRuns,
                cpuInFlight,
                elapsed,
                bucket.extraIdleCapacity()[0],
                bucket.observations()
            ));
        }
        return List.copyOf(results);
    }

    private LiveProbeResult probeDispatchLive(
        TrackedDispatch td,
        @Nullable Level level,
        long cpuInFlight,
        long estCrafts,
        long nowTick
    ) {
        ICraftingProvider provider = td.providerRef.get();
        if (provider instanceof IEcoCraftingProgressProvider direct) {
            EcoMachineProgress p = direct.queryPatternProgress(td.pattern);
            int cap = Math.max(1, direct.laneCapacity());
            AEItemKey icon = resolveProviderIcon(direct, provider instanceof BlockEntity be ? be : null, td.fallbackIcon);
            if (p != null && !p.isEmpty()) {
                Component name = direct.craftingMachineName();
                return new LiveProbeResult.Active(
                    List.of(new MachineObservation(
                        name != null ? name : td.fallbackName,
                        td.machinePos,
                        icon,
                        p,
                        estCrafts,
                        cap
                    )),
                    0
                );
            }
            if (cpuInFlight > 0L && nowTick <= td.lastDispatchedTick) {
                return new LiveProbeResult.Active(
                    List.of(new MachineObservation(
                        td.fallbackName,
                        td.machinePos,
                        icon,
                        EcoMachineProgress.single(EcoProgressLane.queued(null, 1L, Math.max(0L, estCrafts - 1L), null)),
                        estCrafts,
                        cap
                    )),
                    0
                );
            }
            return LiveProbeResult.Idle.INSTANCE;
        }
        if (provider instanceof PatternProviderLogic ppl) {
            return probePatternProviderAdjacent(ppl, td, cpuInFlight, estCrafts, nowTick);
        }
        if (td.machinePos != null && level instanceof ServerLevel serverLevel
            && serverLevel.dimension().equals(td.machinePos.dimension())
            && serverLevel.isLoaded(td.machinePos.pos())) {
            IEcoCraftingProgressProvider cap = serverLevel.getCapability(
                EcoCraftingCapabilities.CRAFTING_PROGRESS,
                td.machinePos.pos(),
                null
            );
            if (cap != null) {
                EcoMachineProgress p = cap.queryPatternProgress(td.pattern);
                int capacity = Math.max(1, cap.laneCapacity());
                AEItemKey icon = resolveProviderIcon(cap, serverLevel.getBlockEntity(td.machinePos.pos()), td.fallbackIcon);
                if (p != null && !p.isEmpty()) {
                    Component name = cap.craftingMachineName();
                    return new LiveProbeResult.Active(
                        List.of(new MachineObservation(
                            name != null ? name : td.fallbackName,
                            td.machinePos,
                            icon,
                            p,
                            estCrafts,
                            capacity
                        )),
                        0
                    );
                }
                if (cpuInFlight > 0L && nowTick <= td.lastDispatchedTick) {
                    return new LiveProbeResult.Active(
                        List.of(new MachineObservation(
                            td.fallbackName,
                            td.machinePos,
                            icon,
                            EcoMachineProgress.single(EcoProgressLane.queued(null, 1L, Math.max(0L, estCrafts - 1L), null)),
                            estCrafts,
                            capacity
                        )),
                        0
                    );
                }
                return LiveProbeResult.Idle.INSTANCE;
            }
        }
        return LiveProbeResult.Unsupported.INSTANCE;
    }

    private LiveProbeResult probePatternProviderAdjacent(
        PatternProviderLogic ppl,
        TrackedDispatch td,
        long cpuInFlight,
        long estCrafts,
        long nowTick
    ) {
        PatternProviderLogicHost host = ((PatternProviderLogicAccessor) ppl).neoecoae$getHost();
        BlockEntity hostBe = host.getBlockEntity();
        if (hostBe == null || !(hostBe.getLevel() instanceof ServerLevel serverLevel)) {
            return LiveProbeResult.Unsupported.INSTANCE;
        }
        BlockPos origin = hostBe.getBlockPos();
        boolean anyCapable = false;
        int idleCapacity = 0;
        AEItemKey firstCapableIcon = null;
        List<MachineObservation> activeObservations = new ArrayList<>();

        for (Direction dir : host.getTargets()) {
            BlockPos targetPos = origin.relative(dir);
            if (!serverLevel.isLoaded(targetPos)) {
                continue;
            }
            IEcoCraftingProgressProvider cap = serverLevel.getCapability(
                EcoCraftingCapabilities.CRAFTING_PROGRESS,
                targetPos,
                dir.getOpposite()
            );
            if (cap == null) {
                continue;
            }
            anyCapable = true;
            AEItemKey targetIcon = resolveProviderIcon(
                cap,
                serverLevel.getBlockEntity(targetPos),
                blockIconKey(serverLevel.getBlockState(targetPos).getBlock().asItem())
            );
            if (firstCapableIcon == null && targetIcon != null) {
                firstCapableIcon = targetIcon;
            }
            int machineCap = Math.max(1, cap.laneCapacity());
            EcoMachineProgress p = cap.queryPatternProgress(td.pattern);
            if (p == null || p.isEmpty()) {
                idleCapacity += machineCap;
                continue;
            }
            Component capName = cap.craftingMachineName();
            Component machineName = capName != null
                ? capName
                : serverLevel.getBlockState(targetPos).getBlock().getName();
            GlobalPos targetGlobalPos = GlobalPos.of(serverLevel.dimension(), targetPos);
            activeObservations.add(new MachineObservation(
                machineName,
                targetGlobalPos,
                targetIcon,
                p,
                0L,
                machineCap
            ));
        }

        if (!activeObservations.isEmpty()) {
            // Distribute provider-level estimated crafts onto the first observation as fallback when
            // machines do not report exact internal queue counts.
            if (estCrafts > 0L) {
                MachineObservation first = activeObservations.getFirst();
                activeObservations.set(0, new MachineObservation(
                    first.machineName(),
                    first.pos(),
                    first.machineIcon(),
                    first.progress(),
                    estCrafts,
                    first.totalCapacityHint()
                ));
            }
            return new LiveProbeResult.Active(List.copyOf(activeObservations), idleCapacity);
        }

        if (anyCapable) {
            AEItemKey fallbackIcon = firstCapableIcon != null ? firstCapableIcon : td.fallbackIcon;
            if (cpuInFlight > 0L && ppl.isBusy()) {
                if (nowTick - td.lastDispatchedTick >= 40L) {
                    return new LiveProbeResult.Active(
                        List.of(new MachineObservation(
                            td.fallbackName,
                            td.machinePos,
                            fallbackIcon,
                            EcoMachineProgress.single(EcoProgressLane.stalled(
                                null,
                                -1.0F,
                                1L,
                                Math.max(0L, estCrafts - 1L),
                                Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_blocked")
                            )),
                            estCrafts,
                            idleCapacity
                        )),
                        0
                    );
                }
                return new LiveProbeResult.Active(
                    List.of(new MachineObservation(
                        td.fallbackName,
                        td.machinePos,
                        fallbackIcon,
                        EcoMachineProgress.single(EcoProgressLane.queued(null, 1L, Math.max(0L, estCrafts - 1L), null)),
                        estCrafts,
                        idleCapacity
                    )),
                    0
                );
            }
            if (cpuInFlight > 0L && nowTick <= td.lastDispatchedTick) {
                return new LiveProbeResult.Active(
                    List.of(new MachineObservation(
                        td.fallbackName,
                        td.machinePos,
                        fallbackIcon,
                        EcoMachineProgress.single(EcoProgressLane.queued(null, 1L, Math.max(0L, estCrafts - 1L), null)),
                        estCrafts,
                        idleCapacity
                    )),
                    0
                );
            }
            return LiveProbeResult.Idle.INSTANCE;
        }
        return LiveProbeResult.Unsupported.INSTANCE;
    }

    private static @Nullable AEItemKey resolveProviderIcon(
        IEcoCraftingProgressProvider provider,
        @Nullable BlockEntity be,
        @Nullable AEItemKey fallback
    ) {
        ItemStack custom = provider.craftingMachineIcon();
        if (custom != null && !custom.isEmpty()) {
            AEItemKey key = AEItemKey.of(custom);
            if (key != null) {
                return key;
            }
        }
        if (be != null) {
            AEItemKey key = blockIconKey(be.getBlockState().getBlock().asItem());
            if (key != null) {
                return key;
            }
        }
        return fallback;
    }

    private static @Nullable AEItemKey blockIconKey(net.minecraft.world.item.Item item) {
        return item != net.minecraft.world.item.Items.AIR ? AEItemKey.of(item) : null;
    }

    private void recoverUncoveredInFlightDispatches(@Nullable Level level, long nowTick) {
        Map<AEKey, Long> inFlightMap = engine.inFlightView();
        if (inFlightMap.isEmpty()) {
            return;
        }
        IGrid grid = cpu.grid();
        if (grid == null) {
            return;
        }
        Set<AEKey> covered = null;
        if (!trackedDispatches.isEmpty()) {
            covered = new HashSet<>(trackedDispatches.size());
            for (TrackedDispatch td : trackedDispatches.values()) {
                covered.add(td.primaryOutput);
            }
        }
        Set<AEKey> uncovered = null;
        for (Map.Entry<AEKey, Long> e : inFlightMap.entrySet()) {
            if (e.getValue() > 0L && (covered == null || !covered.contains(e.getKey()))) {
                if (uncovered == null) {
                    uncovered = new HashSet<>();
                }
                uncovered.add(e.getKey());
            }
        }
        if (uncovered == null) {
            return;
        }
        if (!(grid.getCraftingService() instanceof CraftingService craftingService)) {
            return;
        }
        for (TaskRuntime<AEKey, IPatternDetails> rt : engine.runtimes()) {
            if (rt.dispatchedRuns() <= 0L) {
                continue;
            }
            IPatternDetails pattern = rt.task().process();
            GenericStack primary = pattern.getPrimaryOutput();
            if (primary == null || !uncovered.contains(primary.what())) {
                continue;
            }
            long cpuInFlight = engine.getInFlight(primary.what());
            if (cpuInFlight <= 0L) {
                continue;
            }
            for (ICraftingProvider provider : craftingService.getProviders(pattern)) {
                TrackedDispatch probeTd = new TrackedDispatch(
                    pattern,
                    primary.what(),
                    primary.amount(),
                    provider,
                    null,
                    Component.empty(),
                    null,
                    nowTick,
                    1L
                );
                if (probeDispatchLive(probeTd, level, cpuInFlight, 1L, nowTick) instanceof LiveProbeResult.Active) {
                    recordDispatch(provider, pattern, 1L);
                }
            }
        }
    }

    private void onCraftOutputReturned(AEKey what, long returnedAmount) {
        if (returnedAmount <= 0L || trackedDispatches.isEmpty()) {
            return;
        }
        long remaining = returnedAmount;
        for (TrackedDispatch td : trackedDispatches.values()) {
            if (remaining <= 0L) {
                break;
            }
            if (!td.primaryOutput.equals(what) || td.estimatedInFlightOutput <= 0L) {
                continue;
            }
            long take = Math.min(td.estimatedInFlightOutput, remaining);
            td.estimatedInFlightOutput -= take;
            remaining -= take;
        }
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

    private static long ceilDiv(long num, long den) {
        if (num <= 0L || den <= 0L) {
            return 0L;
        }
        return (num - 1L) / den + 1L;
    }

    private void recordDispatch(ICraftingProvider provider, IPatternDetails pattern, long acceptedCrafts) {
        if (acceptedCrafts <= 0L) {
            return;
        }
        GenericStack primary = pattern.getPrimaryOutput();
        if (primary == null || primary.amount() <= 0L) {
            return;
        }
        Level level = cpu.level();
        long gameTick = level != null ? level.getGameTime() : 0L;

        Object machineKey = null;
        GlobalPos machinePos = null;
        Component machineName = null;
        AEItemKey machineIcon = null;

        if (provider instanceof IEcoCraftingProgressProvider direct) {
            machineKey = direct.craftingMachineKey();
            machineName = direct.craftingMachineName();
            ItemStack custom = direct.craftingMachineIcon();
            if (custom != null && !custom.isEmpty()) {
                machineIcon = AEItemKey.of(custom);
            }
        }
        if (provider instanceof BlockEntity be) {
            if (be.getLevel() != null) {
                machinePos = GlobalPos.of(be.getLevel().dimension(), be.getBlockPos());
            }
            if (machineName == null) {
                machineName = be.getBlockState().getBlock().getName();
            }
            if (machineIcon == null) {
                machineIcon = blockIconKey(be.getBlockState().getBlock().asItem());
            }
        } else if (provider instanceof PatternProviderLogic ppl) {
            PatternProviderLogicHost host = ((PatternProviderLogicAccessor) ppl).neoecoae$getHost();
            BlockEntity hostBe = host.getBlockEntity();
            if (hostBe != null && hostBe.getLevel() != null) {
                machinePos = GlobalPos.of(hostBe.getLevel().dimension(), hostBe.getBlockPos());
                machineKey = new PatternProviderKey(machinePos, Set.copyOf(host.getTargets()));
            }
            var group = ppl.getTerminalGroup();
            if (group != null) {
                machineName = group.name();
                if (group.icon() != null) {
                    machineIcon = group.icon();
                }
            } else if (hostBe != null) {
                machineName = hostBe.getBlockState().getBlock().getName();
            }
            if (machineIcon == null && hostBe != null) {
                machineIcon = blockIconKey(hostBe.getBlockState().getBlock().asItem());
            }
        }

        if (machineKey == null) {
            machineKey = machinePos != null ? machinePos : System.identityHashCode(provider);
        }
        if (machineName == null) {
            machineName = Component.translatable("gui.neoecoae.craft_status.dispatch.unknown_machine");
        }

        AEItemKey patternDef = pattern.getDefinition();
        PatternLedger ledger = patternLedgers.computeIfAbsent(patternDef, k -> new PatternLedger(0L, 0L));
        ledger.dispatchedRuns = CompiledExecutionPlan.saturatingAdd(ledger.dispatchedRuns, acceptedCrafts);
        if (ledger.plannedRuns < ledger.dispatchedRuns) {
            ledger.plannedRuns = ledger.dispatchedRuns;
        }
        if (ledger.firstDispatchedTick < 0L) {
            ledger.firstDispatchedTick = gameTick;
        }
        if (ledger.firstDispatchedSeq == Long.MAX_VALUE) {
            ledger.firstDispatchedSeq = nextDispatchSeq++;
        }

        DispatchKey key = new DispatchKey(patternDef, machineKey);
        TrackedDispatch existing = trackedDispatches.get(key);
        if (existing != null) {
            if (existing.estimatedInFlightOutput <= 0L) {
                existing.firstDispatchedTick = gameTick;
            }
            existing.estimatedInFlightOutput = CompiledExecutionPlan.saturatingAdd(
                existing.estimatedInFlightOutput,
                saturatingMul(acceptedCrafts, existing.unitOutputAmount)
            );
            existing.lastDispatchedTick = gameTick;
        } else {
            trackedDispatches.put(key, new TrackedDispatch(
                pattern,
                primary.what(),
                primary.amount(),
                provider,
                machinePos,
                machineName,
                machineIcon,
                gameTick,
                acceptedCrafts
            ));
        }
    }

    public void getAllItems(KeyCounter out) {
        out.addAll(inventory.list);
        for (Map.Entry<AEKey, Long> e : engine.inFlightView().entrySet()) {
            if (e.getValue() > 0L) {
                out.add(e.getKey(), e.getValue());
            }
        }
        for (Map.Entry<AEKey, Long> e : engine.pendingOutputsView().entrySet()) {
            if (e.getValue() > 0L) {
                out.add(e.getKey(), e.getValue());
            }
        }
    }

    public void collectOwnedItems(KeyCounter out) {
        out.addAll(inventory.list);
    }

    /**
     * Atomically extracts initial materials from network storage and starts executing {@code plan}.
     * On any failure, all extracted items are returned without loss.
     */
    public ICraftingSubmitResult trySubmitJob(
        IGrid grid,
        ICraftingPlan plan,
        IActionSource src,
        @Nullable ICraftingRequester requester
    ) {
        if (hasJob() || hasOwnedItems()) {
            return CraftingSubmitResult.CPU_BUSY;
        }
        if (!cpu.isActive()) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        if (plan.simulation()) {
            return CraftingSubmitResult.INCOMPLETE_PLAN;
        }
        if (cpu.getAvailableStorage() < plan.bytes()) {
            return CraftingSubmitResult.CPU_TOO_SMALL;
        }

        CompiledExecutionPlan<AEKey, IPatternDetails> compiled =
            (plan instanceof EcoCraftingPlan ecoPlan && ecoPlan.executionPlan() != null)
                ? ecoPlan.executionPlan()
                : compileLegacyPlan(plan);

        Map<AEKey, Long> initialWaitingSeeds = new LinkedHashMap<>();
        GenericStack missing = extractInitialItemsWithSeedDeferral(plan, compiled, grid, src, initialWaitingSeeds);
        if (missing != null) {
            storeItems();
            return CraftingSubmitResult.missingIngredient(missing);
        }

        UUID craftId = UUID.randomUUID();
        boolean standalone = requester == null;
        CraftingLink cpuLink = new CraftingLink(craftId, standalone, cpu);
        this.link = cpuLink;
        this.finalOutput = plan.finalOutput();
        this.deliveredFinalOutput = 0L;
        this.cantStoreItems = false;
        this.trackedDispatches.clear();
        this.patternLedgers.clear();
        this.activePatternOrder.clear();
        this.nextDispatchSeq = 1L;
        this.nextActiveOrderSeq = 1L;
        for (CompiledTask<AEKey, IPatternDetails> task : compiled.tasks()) {
            AEItemKey def = task.process().getDefinition();
            PatternLedger ledger = this.patternLedgers.computeIfAbsent(def, k -> new PatternLedger(0L, 0L));
            ledger.plannedRuns = CompiledExecutionPlan.saturatingAdd(ledger.plannedRuns, task.totalRuns());
        }

        engine.start(compiled, inventoryPort, System.nanoTime(), initialWaitingSeeds);

        CraftingService craftingService = (CraftingService) grid.getCraftingService();
        craftingService.addLink(cpuLink);

        CraftingLink requesterLink = new CraftingLink(craftId, standalone, requester);
        if (!standalone) {
            craftingService.addLink(requesterLink);
        }

        touchModifiedTick();
        cpu.markDirty();
        return CraftingSubmitResult.successful(requesterLink);
    }

    /**
     * Advances active crafting execution each AE2 server end tick.
     */
    public void tickCraftingLogic(IEnergyService energyService, CraftingService craftingService) {
        if (!cpu.isActive()) {
            return;
        }
        cantStoreItems = false;

        if (!hasJob()) {
            storeItems();
            if (!hasOwnedItems()) {
                cpu.deactivate();
            }
            return;
        }

        if (link != null && link.isCanceled()) {
            cancel();
            return;
        }

        pullWaitingSeedsFromStorage();
        releaseEarlySeeds();

        Level level = cpu.level();
        long gameTick = level != null ? level.getGameTime() : 0L;
        int maxActions = Math.min(MAX_REMAINING_ACTIONS_CAP, Math.max(1, 1 + cpu.getCoProcessors()));
        Ae2DispatchPort dispatchPort = new Ae2DispatchPort(craftingService, energyService, level);
        long dispatched = engine.tick(
            gameTick,
            System.nanoTime(),
            maxActions,
            inventoryPort,
            dispatchPort
        );
        if (dispatched > 0L) {
            touchModifiedTick();
            cpu.markDirty();
        }

        releaseEarlySeeds();
        flushFinalOutputs(dispatchPort);
        tryFinishJob();
    }

    /**
     * Compatibility entry point for direct unit/integration driving.
     */
    public int executeCrafting(int maxActions, CraftingService craftingService, IEnergyService energyService) {
        if (!hasJob() || maxActions <= 0) {
            return 0;
        }
        Level level = cpu.level();
        long gameTick = level != null ? level.getGameTime() : 0L;
        long dispatched = engine.tick(
            gameTick,
            System.nanoTime(),
            maxActions,
            inventoryPort,
            new Ae2DispatchPort(craftingService, energyService, level)
        );
        if (dispatched > 0L) {
            touchModifiedTick();
            cpu.markDirty();
        }
        return (int) Math.min(Integer.MAX_VALUE, dispatched);
    }

    /**
     * Intercepts newly inserted ME items that this CPU is actively waiting for (either in-flight
     * craft outputs or deferred borrowed seeds returned after a lender canceled mid-craft).
     */
    public long insert(AEKey what, long amount, Actionable mode) {
        if (!hasJob() || amount <= 0L) {
            return 0L;
        }
        boolean simulate = mode == Actionable.SIMULATE;
        long craftAccept = engine.onItemReturned(what, amount, simulate);
        long rem = amount - craftAccept;
        long seedAccept = rem > 0L ? engine.onSeedReceived(what, rem, simulate) : 0L;
        long totalAccept = craftAccept + seedAccept;
        if (totalAccept <= 0L || simulate) {
            return totalAccept;
        }
        if (craftAccept > 0L) {
            onCraftOutputReturned(what, craftAccept);
        }

        long toInventory = craftAccept;
        if (craftAccept > 0L
            && finalOutput != null
            && finalOutput.what().equals(what)
            && !engine.hasRemainingTasks()
            && link != null
            && !link.isStandalone()) {
            long remainingForRequester = Math.max(0L, finalOutput.amount() - deliveredFinalOutput);
            long forRequester = Math.min(craftAccept, remainingForRequester);
            if (forRequester > 0L) {
                long delivered = link.insert(what, forRequester, Actionable.MODULATE);
                deliveredFinalOutput = CompiledExecutionPlan.saturatingAdd(deliveredFinalOutput, delivered);
                toInventory -= delivered;
            }
        }
        toInventory += seedAccept;
        if (toInventory > 0L) {
            inventory.insert(what, toInventory, Actionable.MODULATE);
        }

        postChange(what);
        touchModifiedTick();
        cpu.markDirty();
        releaseEarlySeeds();
        tryFinishJob();
        return totalAccept;
    }

    private void flushFinalOutputs(DispatchPort<AEKey, IPatternDetails> dispatchPort) {
        if (!hasJob() || finalOutput == null) {
            return;
        }
        AEKey finalKey = finalOutput.what();
        long stored = inventory.list.get(finalKey);
        if (stored <= 0L) {
            return;
        }
        long releasable = engine.computeReleasableFinalOutput(finalKey, inventoryPort, dispatchPort);
        long reservedEarlySeed = engine.earlyReturnQuotaView().getOrDefault(finalKey, 0L);
        long canFlush = Math.min(releasable, Math.max(0L, stored - reservedEarlySeed));
        if (canFlush <= 0L) {
            return;
        }

        long deliveredTotal = 0L;
        long remaining = canFlush;

        if (link != null && !link.isStandalone()) {
            long remainingForRequester = Math.max(0L, finalOutput.amount() - deliveredFinalOutput);
            long forRequester = Math.min(remaining, remainingForRequester);
            if (forRequester > 0L) {
                long accepted = link.insert(finalKey, forRequester, Actionable.MODULATE);
                if (accepted > 0L) {
                    deliveredFinalOutput = CompiledExecutionPlan.saturatingAdd(deliveredFinalOutput, accepted);
                    deliveredTotal += accepted;
                    remaining -= accepted;
                }
            }
        }

        boolean storageBlocked = false;
        if (remaining > 0L) {
            IGrid grid = cpu.grid();
            if (grid != null) {
                long handedOff = handoffToWaitingCpus(grid, finalKey, remaining);
                if (handedOff > 0L) {
                    deliveredTotal += handedOff;
                    remaining -= handedOff;
                }
                if (remaining > 0L) {
                    MEStorage storage = grid.getStorageService().getInventory();
                    IActionSource src = cpu.actionSource();
                    long inserted = insertDirectlyIntoStorage(storage, finalKey, remaining, src);
                    if (inserted > 0L) {
                        deliveredTotal += inserted;
                        remaining -= inserted;
                    }
                    if (remaining > 0L) {
                        storageBlocked = true;
                    }
                }
            }
        }

        if (deliveredTotal > 0L) {
            inventory.extract(finalKey, deliveredTotal, Actionable.MODULATE);
            postChange(finalKey);
            touchModifiedTick();
            cpu.markDirty();
        }
        if (storageBlocked) {
            cantStoreItems = true;
        }
    }

    private long insertDirectlyIntoStorage(MEStorage storage, AEKey key, long amount, IActionSource src) {
        if (amount <= 0L) {
            return 0L;
        }
        boolean prev = isBypassingCpuInterception();
        BYPASS_CPU_INTERCEPT.set(Boolean.TRUE);
        try {
            return storage.insert(key, amount, Actionable.MODULATE, src);
        } finally {
            BYPASS_CPU_INTERCEPT.set(prev);
        }
    }

    private void tryFinishJob() {
        if (!hasJob() || !engine.isJobComplete()) {
            return;
        }
        if (finalOutput != null && link != null && !link.isStandalone()) {
            long storedFinal = inventory.list.get(finalOutput.what());
            long remainingForRequester = Math.max(0L, finalOutput.amount() - deliveredFinalOutput);
            long toDeliver = Math.min(storedFinal, remainingForRequester);
            if (toDeliver > 0L) {
                long extracted = inventory.extract(finalOutput.what(), toDeliver, Actionable.MODULATE);
                if (extracted > 0L) {
                    long accepted = link.insert(finalOutput.what(), extracted, Actionable.MODULATE);
                    deliveredFinalOutput = CompiledExecutionPlan.saturatingAdd(deliveredFinalOutput, accepted);
                    long leftover = extracted - accepted;
                    if (leftover > 0L) {
                        inventory.insert(finalOutput.what(), leftover, Actionable.MODULATE);
                    }
                }
            }
        }
        finishJob(true);
    }

    public void cancel() {
        if (link != null) {
            link.cancel();
        }
        finishJob(false);
    }

    private void finishJob(boolean markDone) {
        if (markDone && link != null) {
            link.markDone();
        }
        Set<AEKey> toNotify = engine.finishAndReset();
        trackedDispatches.clear();
        patternLedgers.clear();
        activePatternOrder.clear();
        nextDispatchSeq = 1L;
        nextActiveOrderSeq = 1L;
        finalOutput = null;
        deliveredFinalOutput = 0L;

        for (AEKey key : toNotify) {
            postChange(key);
        }

        storeItems();
        touchModifiedTick();
        cpu.markDirty();
        if (!hasOwnedItems()) {
            cpu.deactivate();
        }
    }

    /**
     * Returns all items held in {@link #inventory} back to ME network storage without loss.
     */
    public void storeItems() {
        IGrid grid = cpu.grid();
        if (grid == null || inventory.list.isEmpty()) {
            return;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource src = cpu.actionSource();
        List<Map.Entry<AEKey, Long>> snapshot = new ArrayList<>();
        for (Object2LongMap.Entry<AEKey> entry : inventory.list) {
            if (entry.getLongValue() > 0L) {
                snapshot.add(Map.entry(entry.getKey(), entry.getLongValue()));
            }
        }
        boolean blocked = false;
        for (Map.Entry<AEKey, Long> entry : snapshot) {
            AEKey key = entry.getKey();
            long held = entry.getValue();
            long handedOff = handoffToWaitingCpus(grid, key, held);
            if (handedOff > 0L) {
                inventory.extract(key, handedOff, Actionable.MODULATE);
                postChange(key);
                held -= handedOff;
            }
            if (held <= 0L) {
                continue;
            }
            long inserted = insertDirectlyIntoStorage(storage, key, held, src);
            if (inserted > 0L) {
                inventory.extract(key, inserted, Actionable.MODULATE);
                postChange(key);
            }
            if (inserted < held) {
                blocked = true;
            }
        }
        cantStoreItems = blocked;
        if (!snapshot.isEmpty()) {
            touchModifiedTick();
            cpu.markDirty();
        }
    }

    private @Nullable GenericStack extractInitialItemsWithSeedDeferral(
        ICraftingPlan plan,
        CompiledExecutionPlan<AEKey, IPatternDetails> compiled,
        IGrid grid,
        IActionSource src,
        Map<AEKey, Long> waitingSeedsOut
    ) {
        MEStorage storage = grid.getStorageService().getInventory();
        Map<AEKey, Long> returnable = compiled.returnableSeeds();
        Map<AEKey, Long> gridAnchored = returnable.isEmpty() ? Map.of() : collectGridLoanableSeeds(grid);

        for (Object2LongMap.Entry<AEKey> entry : plan.usedItems()) {
            AEKey what = entry.getKey();
            long needed = entry.getLongValue();
            if (needed <= 0L) {
                continue;
            }
            long extracted = storage.extract(what, needed, Actionable.MODULATE, src);
            if (extracted > 0L) {
                inventory.insert(what, extracted, Actionable.MODULATE);
            }
            long shortfall = needed - extracted;
            if (shortfall > 0L) {
                long allowedDefer = Math.min(
                    returnable.getOrDefault(what, 0L),
                    gridAnchored.getOrDefault(what, 0L)
                );
                if (shortfall <= allowedDefer) {
                    waitingSeedsOut.merge(what, shortfall, CompiledExecutionPlan::saturatingAdd);
                } else {
                    return new GenericStack(what, shortfall);
                }
            }
        }
        return null;
    }

    private Map<AEKey, Long> collectGridLoanableSeeds(IGrid grid) {
        Map<AEKey, Long> anchored = new LinkedHashMap<>();
        for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
            if (host.isRemoved() || !host.isMultiblockFormed()) {
                continue;
            }
            for (EcoCraftingCpu other : host.localActiveCpus()) {
                if (other != this.cpu) {
                    other.logic().collectAnchoredReturnableSeeds(anchored);
                }
            }
        }
        return anchored;
    }

    private void pullWaitingSeedsFromStorage() {
        if (!engine.hasWaitingSeeds()) {
            return;
        }
        IGrid grid = cpu.grid();
        if (grid == null) {
            return;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource src = cpu.actionSource();
        List<Map.Entry<AEKey, Long>> snapshot = new ArrayList<>(engine.waitingSeedsView().entrySet());
        for (Map.Entry<AEKey, Long> entry : snapshot) {
            AEKey key = entry.getKey();
            long need = entry.getValue();
            if (need <= 0L) {
                continue;
            }
            long extracted = storage.extract(key, need, Actionable.MODULATE, src);
            if (extracted > 0L) {
                long accepted = engine.onSeedReceived(key, extracted, false);
                if (accepted > 0L) {
                    inventory.insert(key, accepted, Actionable.MODULATE);
                    postChange(key);
                    touchModifiedTick();
                    cpu.markDirty();
                }
                long excess = extracted - accepted;
                if (excess > 0L) {
                    storage.insert(key, excess, Actionable.MODULATE, src);
                }
            }
        }
    }

    private void releaseEarlySeeds() {
        if (!hasJob() || !engine.hasEarlyReturnQuota()) {
            return;
        }
        Map<AEKey, Long> releasable = engine.computeReleasableSeeds(inventoryPort);
        if (releasable.isEmpty()) {
            return;
        }
        IGrid grid = cpu.grid();
        if (grid == null) {
            return;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource src = cpu.actionSource();

        for (Map.Entry<AEKey, Long> entry : releasable.entrySet()) {
            AEKey key = entry.getKey();
            long toRelease = Math.min(entry.getValue(), inventory.list.get(key));
            if (toRelease <= 0L) {
                continue;
            }
            long delivered = handoffToWaitingCpus(grid, key, toRelease);
            long rem = toRelease - delivered;
            if (rem > 0L) {
                delivered += insertDirectlyIntoStorage(storage, key, rem, src);
            }
            if (delivered > 0L) {
                inventory.extract(key, delivered, Actionable.MODULATE);
                engine.recordEarlySeedReleased(key, delivered);
                postChange(key);
                touchModifiedTick();
                cpu.markDirty();
            }
        }
    }

    private long handoffToWaitingCpus(IGrid grid, AEKey key, long available) {
        if (available <= 0L) {
            return 0L;
        }
        long remaining = available;
        for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
            if (host.isRemoved() || !host.isMultiblockFormed()) {
                continue;
            }
            for (EcoCraftingCpu other : host.localActiveCpus()) {
                if (other == this.cpu || !other.logic().hasWaitingSeeds()) {
                    continue;
                }
                long accepted = other.logic().receiveSeedDirect(key, remaining);
                remaining -= accepted;
                if (remaining <= 0L) {
                    return available;
                }
            }
        }
        return available - remaining;
    }

    public void save(ValueOutput out) {
        out.putBoolean("jobActive", engine.isActive());
        out.putBoolean("suspended", engine.isSuspended());
        out.putLong("elapsedNanos", engine.progressTracker().elapsedTimeNanos());
        saveUnitWork(out.childrenList("startedWork"), engine.progressTracker().startedWorkSnapshot());
        saveUnitWork(out.childrenList("completedWork"), engine.progressTracker().completedWorkSnapshot());

        if (finalOutput != null) {
            out.store("finalOutput", GenericStack.CODEC, finalOutput);
        }
        if (deliveredFinalOutput > 0L) {
            out.putLong("deliveredFinalOutput", deliveredFinalOutput);
        }
        if (link != null) {
            link.writeToNBT(out.child("link"));
        }
        inventory.serialize(out.childrenList("inventory"));
        saveKeyMap(out.childrenList("waitingFor"), engine.inFlightView());
        saveKeyMap(out.childrenList("pendingOutputs"), engine.pendingOutputsView());
        saveKeyMap(out.childrenList("plannedOutputs"), engine.plannedOutputsView());
        saveKeyMap(out.childrenList("earlyReturnQuota"), engine.earlyReturnQuotaView());
        saveKeyMap(out.childrenList("waitingSeeds"), engine.waitingSeedsView());

        ValueOutput.ValueOutputList ledgerList = out.childrenList("patternLedgers");
        for (Map.Entry<AEItemKey, PatternLedger> e : patternLedgers.entrySet()) {
            ValueOutput item = ledgerList.addChild();
            item.store("pattern", AEItemKey.CODEC, e.getKey());
            item.putLong("planned", e.getValue().plannedRuns);
            item.putLong("dispatched", e.getValue().dispatchedRuns);
            if (e.getValue().firstDispatchedSeq != Long.MAX_VALUE) {
                item.putLong("dispatchSeq", e.getValue().firstDispatchedSeq);
            }
        }

        ValueOutput.ValueOutputList taskList = out.childrenList("tasks");
        for (TaskRuntime<AEKey, IPatternDetails> rt : engine.runtimes()) {
            if (rt.remainingRuns() <= 0L) {
                continue;
            }
            CompiledTask<AEKey, IPatternDetails> task = rt.task();
            ValueOutput item = taskList.addChild();
            item.putInt("id", task.id());
            item.putInt("stage", task.stageOrder());
            item.putBoolean("dynamic", rt.isDynamicLegacy());
            item.putBoolean("selfAmp", task.selfAmplifying());
            item.putBoolean("inCycle", task.inCycle());
            item.store("pattern", AEItemKey.CODEC, task.process().getDefinition());
            item.putLong("count", rt.remainingRuns());
            item.putLong("dispatched", rt.dispatchedRuns());
            if (!rt.isDynamicLegacy()) {
                ValueOutput.ValueOutputList slotsOut = item.childrenList("unitInputs");
                for (Map<AEKey, Long> slot : task.unitInputs()) {
                    saveKeyMap(slotsOut.addChild().childrenList("entries"), slot);
                }
            }
            if (!task.cycleSeedKeys().isEmpty()) {
                ValueOutput.ValueOutputList seedsOut = item.childrenList("cycleSeeds");
                for (AEKey seedKey : task.cycleSeedKeys()) {
                    seedsOut.addChild().store("key", AEKey.CODEC, seedKey);
                }
            }
            saveKeyMap(item.childrenList("unitOutputs"), task.unitOutputs());
        }
    }

    public void load(ValueInput in) {
        inventory.clear();
        trackedDispatches.clear();
        patternLedgers.clear();
        activePatternOrder.clear();
        nextDispatchSeq = 1L;
        nextActiveOrderSeq = 1L;

        boolean jobActive = in.getBooleanOr("jobActive", false);
        boolean suspended = in.getBooleanOr("suspended", false);
        long elapsedNanos = in.getLongOr("elapsedNanos", 0L);
        finalOutput = in.read("finalOutput", GenericStack.CODEC).orElse(null);
        deliveredFinalOutput = Math.max(0L, in.getLongOr("deliveredFinalOutput", 0L));

        in.child("link").ifPresent(linkIn -> this.link = new CraftingLink(linkIn, cpu));
        in.childrenList("inventory").ifPresent(inventory::deserialize);

        Map<AEKey, Long> inFlight = new LinkedHashMap<>();
        in.childrenList("waitingFor").ifPresent(list -> loadKeyMap(list, inFlight));

        Map<AEKey, Long> pending = new LinkedHashMap<>();
        in.childrenList("pendingOutputs").ifPresent(list -> loadKeyMap(list, pending));

        Map<AEKey, Long> persistedPlanned = new LinkedHashMap<>();
        in.childrenList("plannedOutputs").ifPresent(list -> loadKeyMap(list, persistedPlanned));

        in.childrenList("patternLedgers").ifPresent(list -> {
            for (ValueInput child : list) {
                AEItemKey def = child.read("pattern", AEItemKey.CODEC).orElse(null);
                if (def != null) {
                    long planned = child.getLongOr("planned", 0L);
                    long dispatched = child.getLongOr("dispatched", 0L);
                    long seq = child.getLongOr("dispatchSeq", Long.MAX_VALUE);
                    if (seq > 0L && seq != Long.MAX_VALUE && seq >= nextDispatchSeq) {
                        nextDispatchSeq = seq + 1L;
                    }
                    patternLedgers.put(def, new PatternLedger(planned, dispatched, seq));
                }
            }
        });

        Map<AEKey, Long> earlyReturn = new LinkedHashMap<>();
        in.childrenList("earlyReturnQuota").ifPresent(list -> loadKeyMap(list, earlyReturn));

        Map<AEKey, Long> waitingSeeds = new LinkedHashMap<>();
        in.childrenList("waitingSeeds").ifPresent(list -> loadKeyMap(list, waitingSeeds));

        Map<Integer, Long> startedWork = new LinkedHashMap<>();
        in.childrenList("startedWork").ifPresent(list -> loadUnitWork(list, startedWork));
        Map<Integer, Long> completedWork = new LinkedHashMap<>();
        in.childrenList("completedWork").ifPresent(list -> loadUnitWork(list, completedWork));

        // Backward compatibility with legacy saves storing scalar startItems / remainingItems.
        if (startedWork.isEmpty()) {
            long legacyStart = in.getLongOr("startItems", 0L);
            long legacyRemaining = in.getLongOr("remainingItems", 0L);
            if (legacyStart > 0L) {
                startedWork.put(1, legacyStart);
                completedWork.put(1, Math.max(0L, legacyStart - legacyRemaining));
            }
        }

        List<TaskRuntime<AEKey, IPatternDetails>> restoredTasks = new ArrayList<>();
        Level level = cpu.level();
        in.childrenList("tasks").ifPresent(list -> {
            if (level == null) {
                return;
            }
            int fallbackId = 0;
            for (ValueInput child : list) {
                AEItemKey def = child.read("pattern", AEItemKey.CODEC).orElse(null);
                long remaining = child.getLongOr("count", 0L);
                if (def == null || remaining <= 0L) {
                    continue;
                }
                IPatternDetails decoded = PatternDetailsHelper.decodePattern(def.toStack(1), level);
                if (decoded == null) {
                    continue;
                }
                int id = child.getIntOr("id", fallbackId++);
                int stage = child.getIntOr("stage", 0);
                boolean dynamic = child.getBooleanOr("dynamic", true);
                boolean selfAmp = child.getBooleanOr("selfAmp", false);
                boolean inCycle = child.getBooleanOr("inCycle", selfAmp);
                long dispatched = child.getLongOr("dispatched", 0L);

                List<Map<AEKey, Long>> unitInputs = new ArrayList<>();
                Map<AEKey, Long> totalUnitInputs = new LinkedHashMap<>();
                if (!dynamic) {
                    child.childrenList("unitInputs").ifPresent(slotsIn -> {
                        for (ValueInput slotIn : slotsIn) {
                            Map<AEKey, Long> slotMap = new LinkedHashMap<>();
                            slotIn.childrenList("entries").ifPresent(entries -> loadKeyMap(entries, slotMap));
                            unitInputs.add(Map.copyOf(slotMap));
                            slotMap.forEach((k, v) -> totalUnitInputs.merge(k, v, CompiledExecutionPlan::saturatingAdd));
                        }
                    });
                }

                Set<AEKey> cycleSeeds = new HashSet<>();
                child.childrenList("cycleSeeds").ifPresent(seedsIn -> {
                    for (ValueInput seedIn : seedsIn) {
                        seedIn.read("key", AEKey.CODEC).ifPresent(cycleSeeds::add);
                    }
                });

                Map<AEKey, Long> unitOutputs = new LinkedHashMap<>();
                child.childrenList("unitOutputs").ifPresent(outIn -> loadKeyMap(outIn, unitOutputs));
                if (unitOutputs.isEmpty()) {
                    for (GenericStack out : decoded.getOutputs()) {
                        if (out != null && out.amount() > 0L) {
                            unitOutputs.merge(out.what(), out.amount(), CompiledExecutionPlan::saturatingAdd);
                        }
                    }
                }

                CompiledTask<AEKey, IPatternDetails> task = new CompiledTask<>(
                    id,
                    stage,
                    decoded,
                    CompiledExecutionPlan.saturatingAdd(remaining, dispatched),
                    unitInputs,
                    totalUnitInputs,
                    unitOutputs,
                    selfAmp,
                    dynamic,
                    inCycle,
                    cycleSeeds
                );
                restoredTasks.add(new TaskRuntime<>(task, remaining, dispatched, dynamic));
            }
        });

        engine.restore(
            jobActive,
            suspended,
            restoredTasks,
            inFlight,
            pending,
            earlyReturn,
            waitingSeeds,
            elapsedNanos,
            startedWork,
            completedWork,
            System.nanoTime()
        );
        engine.restorePlannedOutputs(persistedPlanned);
        for (TaskRuntime<AEKey, IPatternDetails> rt : restoredTasks) {
            AEItemKey def = rt.task().process().getDefinition();
            PatternLedger ledger = patternLedgers.computeIfAbsent(def, k -> new PatternLedger(0L, 0L));
            long taskTotal = CompiledExecutionPlan.saturatingAdd(rt.remainingRuns(), rt.dispatchedRuns());
            ledger.plannedRuns = Math.max(ledger.plannedRuns, taskTotal);
            ledger.dispatchedRuns = Math.max(ledger.dispatchedRuns, rt.dispatchedRuns());
        }
    }

    private static CompiledExecutionPlan<AEKey, IPatternDetails> compileLegacyPlan(ICraftingPlan plan) {
        List<CompiledTask<AEKey, IPatternDetails>> tasks = new ArrayList<>();
        int nextId = 0;
        for (Map.Entry<IPatternDetails, Long> entry : plan.patternTimes().entrySet()) {
            long count = entry.getValue() == null ? 0L : entry.getValue();
            if (count <= 0L) {
                continue;
            }
            IPatternDetails pattern = entry.getKey();
            Map<AEKey, Long> unitOutputs = new LinkedHashMap<>();
            for (GenericStack out : pattern.getOutputs()) {
                if (out != null && out.amount() > 0L) {
                    unitOutputs.merge(out.what(), out.amount(), CompiledExecutionPlan::saturatingAdd);
                }
            }
            tasks.add(new CompiledTask<>(
                nextId++,
                0,
                pattern,
                count,
                List.of(),
                Map.of(),
                unitOutputs,
                false,
                true
            ));
        }
        Map<AEKey, Long> emitted = new LinkedHashMap<>();
        for (Object2LongMap.Entry<AEKey> e : plan.emittedItems()) {
            if (e.getLongValue() > 0L) {
                emitted.put(e.getKey(), e.getLongValue());
            }
        }
        return new CompiledExecutionPlan<>(
            plan.finalOutput().what(),
            plan.finalOutput().amount(),
            tasks,
            emitted
        );
    }

    private static void saveKeyMap(ValueOutput.ValueOutputList list, Map<AEKey, Long> map) {
        for (Map.Entry<AEKey, Long> entry : map.entrySet()) {
            if (entry.getValue() > 0L) {
                ValueOutput child = list.addChild();
                child.store("key", AEKey.CODEC, entry.getKey());
                child.putLong("amount", entry.getValue());
            }
        }
    }

    private static void loadKeyMap(ValueInput.ValueInputList list, Map<AEKey, Long> map) {
        for (ValueInput child : list) {
            AEKey key = child.read("key", AEKey.CODEC).orElse(null);
            long amount = child.getLongOr("amount", 0L);
            if (key != null && amount > 0L) {
                map.merge(key, amount, CompiledExecutionPlan::saturatingAdd);
            }
        }
    }

    private static void saveUnitWork(ValueOutput.ValueOutputList list, Map<Integer, Long> map) {
        for (Map.Entry<Integer, Long> entry : map.entrySet()) {
            if (entry.getValue() > 0L) {
                ValueOutput child = list.addChild();
                child.putInt("unit", entry.getKey());
                child.putLong("amount", entry.getValue());
            }
        }
    }

    private static void loadUnitWork(ValueInput.ValueInputList list, Map<Integer, Long> map) {
        for (ValueInput child : list) {
            int unit = child.getIntOr("unit", 0);
            long amount = child.getLongOr("amount", 0L);
            if (unit > 0 && amount > 0L) {
                map.merge(unit, amount, CompiledExecutionPlan::saturatingAdd);
            }
        }
    }

    private void postChange(AEKey key) {
        for (Consumer<AEKey> listener : listeners) {
            listener.accept(key);
        }
    }

    private void touchModifiedTick() {
        Level level = cpu.level();
        if (level != null) {
            lastModifiedOnTick = level.getGameTime();
        }
    }

    private final class Ae2InventoryPort implements InventoryPort<AEKey> {
        @Override
        public long getStored(AEKey key) {
            return inventory.list.get(key);
        }

        @Override
        public long extractStored(AEKey key, long amount) {
            return inventory.extract(key, amount, Actionable.MODULATE);
        }

        @Override
        public long insertStored(AEKey key, long amount) {
            inventory.insert(key, amount, Actionable.MODULATE);
            return amount;
        }

        @Override
        public void onKeyChanged(AEKey key) {
            postChange(key);
        }
    }

    private final class Ae2DispatchPort implements DispatchPort<AEKey, IPatternDetails> {
        private final CraftingService craftingService;
        private final IEnergyService energyService;
        private final @Nullable Level level;

        private Ae2DispatchPort(
            CraftingService craftingService,
            IEnergyService energyService,
            @Nullable Level level
        ) {
            this.craftingService = craftingService;
            this.energyService = energyService;
            this.level = level;
        }

        @Override
        public List<ProviderHandle<AEKey, IPatternDetails>> providersFor(IPatternDetails pattern) {
            List<ProviderHandle<AEKey, IPatternDetails>> handles = new ArrayList<>();
            for (ICraftingProvider provider : craftingService.getProviders(pattern)) {
                handles.add(new Ae2ProviderHandle(provider, energyService));
            }
            return handles;
        }

        @Override
        public boolean dispatchDynamicSingle(
            IPatternDetails pattern,
            ProviderHandle<AEKey, IPatternDetails> handle,
            Map<AEKey, Long> outExpected
        ) {
            if (level == null || !(handle instanceof Ae2ProviderHandle ae2Handle)) {
                return false;
            }
            KeyCounter expectedOutputs = new KeyCounter();
            KeyCounter expectedContainers = new KeyCounter();
            KeyCounter[] inputs = CraftingCpuHelper.extractPatternInputs(
                pattern, inventory, level, expectedOutputs, expectedContainers
            );
            if (inputs == null) {
                return false;
            }
            double power = CraftingCpuHelper.calculatePatternPower(inputs);
            double available = energyService.extractAEPower(power, Actionable.SIMULATE, PowerMultiplier.CONFIG);
            if (available + 0.01D < power) {
                CraftingCpuHelper.reinjectPatternInputs(inventory, inputs);
                return false;
            }
            if (!ae2Handle.provider.pushPattern(pattern, inputs)) {
                CraftingCpuHelper.reinjectPatternInputs(inventory, inputs);
                return false;
            }
            energyService.extractAEPower(power, Actionable.MODULATE, PowerMultiplier.CONFIG);
            recordDispatch(ae2Handle.provider, pattern, 1L);
            for (Object2LongMap.Entry<AEKey> out : expectedOutputs) {
                outExpected.merge(out.getKey(), out.getLongValue(), CompiledExecutionPlan::saturatingAdd);
            }
            for (Object2LongMap.Entry<AEKey> cont : expectedContainers) {
                outExpected.merge(cont.getKey(), cont.getLongValue(), CompiledExecutionPlan::saturatingAdd);
            }
            return true;
        }
    }

    private final class Ae2ProviderHandle implements ProviderHandle<AEKey, IPatternDetails> {
        private final ICraftingProvider provider;
        private final IEnergyService energyService;

        private Ae2ProviderHandle(ICraftingProvider provider, IEnergyService energyService) {
            this.provider = provider;
            this.energyService = energyService;
        }

        @Override
        public Object identity() {
            return provider;
        }

        @Override
        public int priority() {
            return provider.getPatternPriority();
        }

        @Override
        public boolean isBusy() {
            return provider.isBusy();
        }

        @Override
        public boolean supportsBatch() {
            return provider instanceof IEcoBatchCraftingProvider;
        }

        @Override
        public long maxBatchSize(IPatternDetails pattern) {
            if (provider instanceof IEcoBatchCraftingProvider batch) {
                return Math.max(0L, batch.maxBatchSize(pattern));
            }
            return provider.isBusy() ? 0L : 1L;
        }

        @Override
        public long totalParallelCapacity(IPatternDetails pattern) {
            if (provider instanceof IEcoBatchCraftingProvider batch) {
                return Math.max(0L, batch.totalParallelCapacity(pattern));
            }
            return 1L;
        }

        @Override
        public long pushBatch(IPatternDetails pattern, List<Map<AEKey, Long>> unitInputs, long maxBatchCount) {
            if (maxBatchCount <= 0L) {
                return 0L;
            }
            KeyCounter[] counters = toKeyCounters(unitInputs);
            double unitPower = CraftingCpuHelper.calculatePatternPower(counters);

            long affordable = maxBatchCount;
            if (unitPower > 0.0D) {
                double requestedPower = unitPower * maxBatchCount;
                double simPower = energyService.extractAEPower(requestedPower, Actionable.SIMULATE, PowerMultiplier.CONFIG);
                if (simPower + 0.01D < unitPower) {
                    return 0L;
                }
                affordable = Math.min(maxBatchCount, (long) Math.floor((simPower + 0.01D) / unitPower));
                if (affordable <= 0L) {
                    return 0L;
                }
            }

            long accepted;
            if (provider instanceof IEcoBatchCraftingProvider batchProvider) {
                accepted = Math.min(affordable, Math.max(0L,
                    batchProvider.pushPatternBatch(pattern, counters, affordable)));
            } else {
                accepted = provider.pushPattern(pattern, counters) ? 1L : 0L;
            }

            if (accepted > 0L) {
                if (unitPower > 0.0D) {
                    energyService.extractAEPower(unitPower * accepted, Actionable.MODULATE, PowerMultiplier.CONFIG);
                }
                recordDispatch(provider, pattern, accepted);
            }
            return accepted;
        }

        private static KeyCounter[] toKeyCounters(List<Map<AEKey, Long>> unitInputs) {
            KeyCounter[] result = new KeyCounter[unitInputs.size()];
            for (int i = 0; i < unitInputs.size(); i++) {
                KeyCounter kc = new KeyCounter();
                for (Map.Entry<AEKey, Long> e : unitInputs.get(i).entrySet()) {
                    if (e.getValue() > 0L) {
                        kc.add(e.getKey(), e.getValue());
                    }
                }
                result[i] = kc;
            }
            return result;
        }
    }
}
