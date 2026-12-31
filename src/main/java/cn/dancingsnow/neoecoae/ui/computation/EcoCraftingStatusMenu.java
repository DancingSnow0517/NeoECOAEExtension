package cn.dancingsnow.neoecoae.ui.computation;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.ISubMenuHost;
import appeng.core.localization.GuiText;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.menu.ISubMenu;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.locator.MenuLocators;
import cn.dancingsnow.neoecoae.api.crafting.EcoCraftingProgressApi;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchSnapshot;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchSummary;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpuLogic;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.TaskRuntime;
import cn.dancingsnow.neoecoae.content.NEMenus;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.ClientState;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.CpuEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.DispatchEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.Header;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.LaneEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.Snapshot;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.StatusDelta;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.StatusEntry;
import com.lowdragmc.lowdraglib2.gui.factory.IContainerUIHolder;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * Custom LDLib2-backed crafting status menu extending {@link ModularUIContainerMenu} and
 * implementing AE2's {@link ISubMenu} for seamless terminal return. Supports both ECO virtual CPUs
 * (exposing cycle state, borrowed waiting seeds, and per-machine merged dispatch progress) and
 * vanilla AE2 {@link CraftingCPUCluster}s.
 */
public final class EcoCraftingStatusMenu extends ModularUIContainerMenu implements ISubMenu {
    private static final int LIVE_POLL_INTERVAL_TICKS = 3;
    private static final int IDLE_POLL_INTERVAL_TICKS = 10;

    private static final Comparator<ICraftingCPU> CPU_ORDER = Comparator
        .<ICraftingCPU, Boolean>comparing(ICraftingCPU::isBusy, Comparator.reverseOrder())
        .thenComparing(cpu -> cpu instanceof EcoCraftingCpu, Comparator.reverseOrder())
        .thenComparingLong(ICraftingCPU::getAvailableStorage).reversed()
        .thenComparingInt(ICraftingCPU::getCoProcessors).reversed();

    private final Player player;
    private final MenuHostLocator locator;
    private final @Nullable ISubMenuHost subMenuHost;
    private final @Nullable IActionHost actionHost;
    private final StatusUIHolder holder;

    private final Map<ICraftingCPU, Integer> cpuSerials = new IdentityHashMap<>();
    private final Map<Integer, ICraftingCPU> serialToCpu = new LinkedHashMap<>();
    private final Consumer<AEKey> cpuListener = ignored -> this.dirtySync = true;

    private int nextSerial = 1;
    private @Nullable ICraftingCPU selectedCpu;
    private @Nullable EcoCraftingCpu listenedEcoCpu;
    private boolean drawerOpen = false;
    private boolean dirtySync = true;
    private boolean forceFullStatusReset = true;
    private int tickCounter = 0;
    private @Nullable Header lastSentHeader;
    private int lastSentCpuSerial = Integer.MIN_VALUE;
    private @Nullable List<CpuEntry> lastSentCpus;
    private Map<AEKey, StatusEntry> lastSentEntries = new LinkedHashMap<>();
    private @Nullable List<DispatchEntry> lastSentDispatches;

    private EcoCraftingStatusMenu(
        int containerId,
        Inventory inventory,
        MenuHostLocator locator,
        @Nullable ISubMenuHost subMenuHost,
        @Nullable IActionHost actionHost,
        StatusUIHolder holder
    ) {
        super(NEMenus.CRAFTING_STATUS.get(), containerId, inventory, holder);
        this.player = inventory.player;
        this.locator = locator;
        this.subMenuHost = subMenuHost;
        this.actionHost = actionHost;
        this.holder = holder;
        this.holder.bindMenu(this);
    }

    public static EcoCraftingStatusMenu createClient(int containerId, Inventory inventory, RegistryFriendlyByteBuf buf) {
        MenuHostLocator locator = MenuLocators.readFromPacket(buf);
        ISubMenuHost subHost = locator.locate(inventory.player, ISubMenuHost.class);
        IActionHost actHost = locator.locate(inventory.player, IActionHost.class);
        StatusUIHolder holder = new StatusUIHolder(containerId);
        return new EcoCraftingStatusMenu(containerId, inventory, locator, subHost, actHost, holder);
    }

    /**
     * Returns {@code true} when {@code grid} has at least one active ECO Computation Host.
     */
    public static boolean shouldUseEcoStatus(@Nullable IGrid grid) {
        if (grid == null) {
            return false;
        }
        for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
            if (!host.isRemoved() && host.isMultiblockFormed() && host.isCpuHostActive()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Opens {@link EcoCraftingStatusMenu} for a terminal {@link ISubMenuHost} or ECO host block.
     */
    public static boolean open(
        ServerPlayer player,
        MenuHostLocator locator,
        @Nullable ISubMenuHost subMenuHost,
        @Nullable IActionHost actionHost,
        @Nullable ICraftingCPU initialCpu
    ) {
        IActionHost resolvedActionHost = actionHost != null
            ? actionHost
            : (subMenuHost instanceof IActionHost ah ? ah : null);
        MenuProvider provider = new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return GuiText.CraftingStatus.text();
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player p) {
                StatusUIHolder holder = new StatusUIHolder(containerId);
                return new EcoCraftingStatusMenu(containerId, inv, locator, subMenuHost, resolvedActionHost, holder);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buf) {
                MenuLocators.writeToPacket(buf, locator);
            }
        };
        player.openMenu(provider);
        if (player.containerMenu instanceof EcoCraftingStatusMenu menu) {
            if (initialCpu != null) {
                menu.preselectCpu(initialCpu);
            }
            menu.broadcastChanges();
            return true;
        }
        return false;
    }

    private void preselectCpu(ICraftingCPU cpu) {
        this.selectedCpu = cpu;
        attachListener(cpu);
        this.dirtySync = true;
    }

    @Override
    public MenuHostLocator getLocator() {
        return locator;
    }

    @Override
    public ISubMenuHost getHost() {
        return subMenuHost;
    }

    @Override
    public boolean stillValid(Player player) {
        return resolveGrid() != null;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player.level().isClientSide()) {
            return;
        }
        IGrid grid = resolveGrid();
        if (grid == null) {
            return;
        }
        List<ICraftingCPU> orderedCpus = refreshCpuRegistry(grid);
        if (selectedCpu == null || !orderedCpus.contains(selectedCpu)) {
            ICraftingCPU next = pickInitialCpu(orderedCpus);
            if (next != selectedCpu) {
                selectedCpu = next;
                attachListener(next);
                dirtySync = true;
            }
        }

        tickCounter++;
        boolean wasBusy = lastSentHeader != null && lastSentHeader.flags().hasJob();
        boolean isBusy = selectedCpu != null && selectedCpu.isBusy();
        boolean stateEdge = wasBusy != isBusy;
        boolean periodicRefresh = isBusy
            ? (tickCounter % LIVE_POLL_INTERVAL_TICKS == 0)
            : (tickCounter % IDLE_POLL_INTERVAL_TICKS == 0);
        if ((dirtySync || stateEdge || periodicRefresh) && player instanceof ServerPlayer serverPlayer) {
            EcoCraftingStatusSyncPayload delta = buildIncrementalSyncPayload(orderedCpus);
            dirtySync = false;
            if (delta != null) {
                PacketDistributor.sendToPlayer(serverPlayer, delta);
            }
        }
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        detachListener();
    }

    public void applyClientSync(EcoCraftingStatusSyncPayload payload) {
        holder.applyClientSync(payload);
    }

    void selectCpu(int serial) {
        if (player.level().isClientSide()) {
            return;
        }
        IGrid grid = resolveGrid();
        if (grid != null) {
            refreshCpuRegistry(grid);
        }
        ICraftingCPU next = serialToCpu.get(serial);
        if (next != null && next != selectedCpu) {
            selectedCpu = next;
            attachListener(next);
            forceFullStatusReset = true;
            dirtySync = true;
        }
    }

    void toggleSuspend() {
        if (player.level().isClientSide() || selectedCpu == null) {
            return;
        }
        if (selectedCpu instanceof EcoCraftingCpu ecoCpu) {
            EcoCraftingCpuLogic logic = ecoCpu.logic();
            logic.setSuspended(!logic.isSuspended());
            dirtySync = true;
        } else if (selectedCpu instanceof CraftingCPUCluster cluster) {
            cluster.craftingLogic.setJobSuspended(!cluster.craftingLogic.isJobSuspended());
            dirtySync = true;
        }
    }

    void cancelJob() {
        if (player.level().isClientSide() || selectedCpu == null) {
            return;
        }
        selectedCpu.cancelJob();
        dirtySync = true;
    }

    void setDrawerOpen(boolean open) {
        if (player.level().isClientSide()) {
            return;
        }
        if (this.drawerOpen != open) {
            this.drawerOpen = open;
            this.dirtySync = true;
        }
    }

    void returnToHost() {
        if (player.level().isClientSide()) {
            return;
        }
        if (subMenuHost != null) {
            subMenuHost.returnToMainMenu(player, this);
        } else if (player instanceof ServerPlayer sp) {
            sp.closeContainer();
        }
    }

    private void attachListener(@Nullable ICraftingCPU cpu) {
        detachListener();
        if (cpu instanceof EcoCraftingCpu ecoCpu) {
            ecoCpu.logic().addListener(cpuListener);
            listenedEcoCpu = ecoCpu;
        }
    }

    private void detachListener() {
        if (listenedEcoCpu != null) {
            listenedEcoCpu.logic().removeListener(cpuListener);
            listenedEcoCpu = null;
        }
    }

    private @Nullable IGrid resolveGrid() {
        if (actionHost != null) {
            IGridNode node = actionHost.getActionableNode();
            if (node != null) {
                return node.getGrid();
            }
        }
        return null;
    }

    private List<ICraftingCPU> refreshCpuRegistry(IGrid grid) {
        List<ICraftingCPU> ordered = new ArrayList<>();
        for (ICraftingCPU cpu : grid.getCraftingService().getCpus()) {
            ordered.add(cpu);
        }
        ordered.sort(CPU_ORDER);

        Set<ICraftingCPU> alive = new HashSet<>(ordered);
        cpuSerials.keySet().retainAll(alive);
        serialToCpu.clear();
        for (ICraftingCPU cpu : ordered) {
            int serial = cpuSerials.computeIfAbsent(cpu, ignored -> nextSerial++);
            serialToCpu.put(serial, cpu);
        }
        return ordered;
    }

    private static @Nullable ICraftingCPU pickInitialCpu(List<ICraftingCPU> ordered) {
        for (ICraftingCPU cpu : ordered) {
            if (cpu.isBusy()) {
                return cpu;
            }
        }
        return ordered.isEmpty() ? null : ordered.getFirst();
    }

    private @Nullable EcoCraftingStatusSyncPayload buildIncrementalSyncPayload(List<ICraftingCPU> orderedCpus) {
        List<CpuEntry> currentCpus = new ArrayList<>(orderedCpus.size());
        for (ICraftingCPU cpu : orderedCpus) {
            int serial = cpuSerials.getOrDefault(cpu, -1);
            boolean isEco = cpu instanceof EcoCraftingCpu;
            int tier = isEco ? ((EcoCraftingCpu) cpu).host().hostTierLevel() : 0;
            boolean busy = cpu.isBusy();
            boolean suspended = isCpuSuspended(cpu);
            CraftingJobStatus job = cpu.getJobStatus();
            GenericStack output = job != null ? job.crafting() : null;
            long total = job != null ? job.totalItems() : 0L;
            long remaining = job != null ? Math.max(0L, total - job.progress()) : 0L;
            currentCpus.add(new CpuEntry(
                serial,
                isEco,
                tier,
                busy,
                suspended,
                cpu.getAvailableStorage(),
                cpu.getCoProcessors(),
                resolveCpuName(cpu, serial),
                output,
                total,
                remaining
            ));
        }
        List<CpuEntry> immutableCpus = List.copyOf(currentCpus);

        Header currentHeader;
        Map<AEKey, StatusEntry> currentEntries;
        List<DispatchEntry> currentDispatches;

        ICraftingCPU sel = selectedCpu;
        if (sel == null) {
            currentHeader = EcoCraftingStatusSyncPayload.createHeader(
                -1,
                false,
                false,
                false,
                false,
                subMenuHost != null,
                null,
                0L,
                0L,
                0L,
                0L,
                0,
                0
            );
            currentEntries = Map.of();
            currentDispatches = List.of();
        } else {
            int selSerial = cpuSerials.getOrDefault(sel, -1);
            boolean selEco = sel instanceof EcoCraftingCpu;
            boolean suspended = isCpuSuspended(sel);
            boolean cantStore = isCpuCantStore(sel);
            CraftingJobStatus status = sel.getJobStatus();
            boolean hasJob = sel.isBusy() && status != null;
            GenericStack finalOutput = status != null ? status.crafting() : null;
            long totalItems = status != null ? status.totalItems() : 0L;
            long remainingItems = status != null ? Math.max(0L, totalItems - status.progress()) : 0L;
            long elapsedNanos = status != null ? status.elapsedTimeNanos() : 0L;

            List<EcoDispatchSnapshot> activeDispatches = hasJob
                ? EcoCraftingProgressApi.getActiveDispatches(sel)
                : List.of();
            Map<AEKey, Double> liveOutputByKey = aggregateLiveOutputByKey(activeDispatches);
            Map<AEKey, Float> fallbackProgress = aggregateFallbackProgressByOutput(activeDispatches);
            currentEntries = buildStatusEntryMap(sel, liveOutputByKey, fallbackProgress);
            currentDispatches = drawerOpen ? toDispatchEntries(activeDispatches) : List.of();
            currentHeader = EcoCraftingStatusSyncPayload.createHeader(
                selSerial,
                selEco,
                hasJob,
                suspended,
                cantStore,
                subMenuHost != null,
                finalOutput,
                totalItems,
                remainingItems,
                elapsedNanos,
                sel.getAvailableStorage(),
                sel.getCoProcessors(),
                activeDispatches.size()
            );
        }

        boolean fullReset = forceFullStatusReset
            || lastSentHeader == null
            || currentHeader.selectedCpuSerial() != lastSentCpuSerial;

        StatusDelta statusDelta;
        if (fullReset) {
            statusDelta = StatusDelta.full(currentEntries.values());
        } else {
            List<StatusEntry> changed = new ArrayList<>();
            for (StatusEntry entry : currentEntries.values()) {
                if (!entry.equals(lastSentEntries.get(entry.what()))) {
                    changed.add(entry);
                }
            }
            List<AEKey> removed = new ArrayList<>();
            for (AEKey prevKey : lastSentEntries.keySet()) {
                if (!currentEntries.containsKey(prevKey)) {
                    removed.add(prevKey);
                }
            }
            statusDelta = StatusDelta.incremental(changed, removed);
        }

        Optional<List<CpuEntry>> cpusDelta = (fullReset || !immutableCpus.equals(lastSentCpus))
            ? Optional.of(immutableCpus)
            : Optional.empty();
        Optional<List<DispatchEntry>> dispatchesDelta = (fullReset || !currentDispatches.equals(lastSentDispatches))
            ? Optional.of(currentDispatches)
            : Optional.empty();
        boolean headerChanged = fullReset || !currentHeader.equals(lastSentHeader);

        if (!headerChanged && cpusDelta.isEmpty() && statusDelta.isEmpty() && dispatchesDelta.isEmpty()) {
            return null;
        }

        lastSentHeader = currentHeader;
        lastSentCpuSerial = currentHeader.selectedCpuSerial();
        lastSentCpus = immutableCpus;
        lastSentEntries = currentEntries;
        lastSentDispatches = currentDispatches;
        forceFullStatusReset = false;

        return new EcoCraftingStatusSyncPayload(
            containerId,
            currentHeader,
            cpusDelta,
            statusDelta,
            dispatchesDelta
        );
    }

    private static Map<AEKey, Double> aggregateLiveOutputByKey(List<EcoDispatchSnapshot> dispatches) {
        if (dispatches.isEmpty()) {
            return Map.of();
        }
        Map<AEKey, Double> result = new LinkedHashMap<>();
        for (EcoDispatchSnapshot snap : dispatches) {
            float liveCrafts = snap.summary().liveEquivalentCrafts();
            if (liveCrafts > 0.0F) {
                double liveAmount = liveCrafts * (double) snap.unitOutputAmount();
                result.merge(snap.primaryOutput(), liveAmount, Double::sum);
            }
        }
        return result;
    }

    private static Map<AEKey, Float> aggregateFallbackProgressByOutput(List<EcoDispatchSnapshot> dispatches) {
        if (dispatches.isEmpty()) {
            return Map.of();
        }
        Map<AEKey, Double> completedSum = new LinkedHashMap<>();
        Map<AEKey, Long> plannedSum = new LinkedHashMap<>();
        for (EcoDispatchSnapshot snap : dispatches) {
            if (snap.plannedCrafts() <= 0L) {
                continue;
            }
            if (snap.completedCrafts() <= 0L && snap.summary().liveEquivalentCrafts() <= 0.0F) {
                continue;
            }
            completedSum.merge(snap.primaryOutput(), snap.effectiveCompletedCrafts(), Double::sum);
            plannedSum.merge(snap.primaryOutput(), snap.plannedCrafts(), Long::sum);
        }
        if (completedSum.isEmpty()) {
            return Map.of();
        }
        Map<AEKey, Float> result = new LinkedHashMap<>(completedSum.size());
        for (Map.Entry<AEKey, Double> e : completedSum.entrySet()) {
            long total = plannedSum.getOrDefault(e.getKey(), 0L);
            if (total > 0L) {
                result.put(e.getKey(), (float) Math.clamp(e.getValue() / (double) total, 0.0D, 1.0D));
            }
        }
        return result;
    }

    private static Map<AEKey, StatusEntry> buildStatusEntryMap(
        ICraftingCPU cpu,
        Map<AEKey, Double> liveOutputByKey,
        Map<AEKey, Float> fallbackProgress
    ) {
        if (cpu instanceof EcoCraftingCpu ecoCpu) {
            return buildEcoStatusEntryMap(ecoCpu.logic(), liveOutputByKey);
        }
        if (cpu instanceof CraftingCPUCluster cluster) {
            return buildVanillaStatusEntryMap(cluster, fallbackProgress);
        }
        return Map.of();
    }

    private static Map<AEKey, StatusEntry> buildEcoStatusEntryMap(
        EcoCraftingCpuLogic logic,
        Map<AEKey, Double> liveOutputByKey
    ) {
        KeyCounter all = new KeyCounter();
        logic.getAllItems(all);
        Map<AEKey, Long> waitingSeeds = logic.waitingSeedsView();

        Set<AEKey> cycleKeys = new HashSet<>();
        for (TaskRuntime<AEKey, ?> rt : logic.runtimesView()) {
            if (rt.task().inCycle() && (rt.remainingRuns() > 0L || rt.dispatchedRuns() > 0L)) {
                cycleKeys.addAll(rt.task().unitOutputs().keySet());
                cycleKeys.addAll(rt.task().cycleSeedKeys());
            }
        }

        Set<AEKey> keys = new LinkedHashSet<>();
        for (Object2LongMap.Entry<AEKey> e : all) {
            keys.add(e.getKey());
        }
        for (Map.Entry<AEKey, Long> e : waitingSeeds.entrySet()) {
            if (e.getValue() > 0L) {
                keys.add(e.getKey());
            }
        }
        if (keys.isEmpty()) {
            return Map.of();
        }

        Map<AEKey, StatusEntry> entries = new LinkedHashMap<>(keys.size());
        for (AEKey key : keys) {
            long stored = Math.max(0L, logic.getStored(key));
            long active = Math.max(0L, logic.getWaitingFor(key));
            long pending = Math.max(0L, logic.getPendingOutputs(key));
            long waitingSeed = Math.max(0L, waitingSeeds.getOrDefault(key, 0L));
            if (stored == 0L && active == 0L && pending == 0L && waitingSeed == 0L) {
                continue;
            }
            boolean inCycle = cycleKeys.contains(key);
            float prog = -1.0F;
            if (active > 0L) {
                long planned = Math.max(logic.getPlannedOutput(key), active + pending);
                long completed = Math.max(0L, planned - active - pending);
                double liveFrac = Math.min((double) active, liveOutputByKey.getOrDefault(key, 0.0D));
                if (planned > 0L && (completed > 0L || liveFrac > 0.0D)) {
                    prog = (float) Math.clamp((completed + liveFrac) / (double) planned, 0.0D, 1.0D);
                }
            }
            entries.put(key, new StatusEntry(key, stored, active, pending, waitingSeed, inCycle, prog));
        }
        return entries;
    }

    private static Map<AEKey, StatusEntry> buildVanillaStatusEntryMap(
        CraftingCPUCluster cluster,
        Map<AEKey, Float> keyProgress
    ) {
        KeyCounter all = new KeyCounter();
        cluster.craftingLogic.getAllItems(all);
        if (all.isEmpty()) {
            return Map.of();
        }
        Map<AEKey, StatusEntry> entries = new LinkedHashMap<>(all.size());
        for (Object2LongMap.Entry<AEKey> e : all) {
            AEKey key = e.getKey();
            long stored = Math.max(0L, cluster.craftingLogic.getStored(key));
            long active = Math.max(0L, cluster.craftingLogic.getWaitingFor(key));
            long pending = Math.max(0L, cluster.craftingLogic.getPendingOutputs(key));
            if (stored == 0L && active == 0L && pending == 0L) {
                continue;
            }
            float prog = active > 0L ? keyProgress.getOrDefault(key, -1.0F) : -1.0F;
            entries.put(key, new StatusEntry(key, stored, active, pending, 0L, false, prog));
        }
        return entries;
    }

    private static List<DispatchEntry> toDispatchEntries(List<EcoDispatchSnapshot> snapshots) {
        if (snapshots.isEmpty()) {
            return List.of();
        }
        List<DispatchEntry> list = new ArrayList<>(snapshots.size());
        for (EcoDispatchSnapshot s : snapshots) {
            EcoDispatchSummary sum = s.summary();
            List<LaneEntry> laneEntries = new ArrayList<>(sum.lanes().size());
            for (EcoProgressLane lane : sum.lanes()) {
                laneEntries.add(new LaneEntry(
                    lane.label() != null ? lane.label() : Component.empty(),
                    lane.state(),
                    lane.progress(),
                    lane.activeBatch(),
                    lane.queuedCrafts(),
                    lane.remainingTicks(),
                    lane.detail() != null ? lane.detail() : Component.empty()
                ));
            }
            list.add(new DispatchEntry(
                s.primaryOutput(),
                s.unitOutputAmount(),
                s.plannedCrafts(),
                s.completedCrafts(),
                s.inFlightCrafts(),
                s.pendingCrafts(),
                s.inFlightAmount(),
                s.elapsedTicks(),
                s.machineCount(),
                s.machineSummaryName(),
                s.primaryMachinePos() != null ? s.primaryMachinePos().pos() : null,
                s.primaryMachineIcon(),
                sum.state(),
                sum.liveEquivalentCrafts(),
                sum.throughputPerTick(),
                sum.activeBatchCrafts(),
                sum.estimatedRemainingTicks(),
                sum.activeLanes(),
                sum.runningLanes(),
                sum.stalledLanes(),
                sum.waitingOutputLanes(),
                sum.totalLaneCapacity(),
                sum.detail() != null ? sum.detail() : Component.empty(),
                laneEntries
            ));
        }
        list.sort(Comparator.comparingInt(d -> switch (d.state()) {
            case STALLED -> 0;
            case WAITING_OUTPUT -> 1;
            case RUNNING -> d.hasPartialIssue() ? 2 : 4;
            case QUEUED -> 3;
            case UNKNOWN -> 5;
        }));
        return List.copyOf(list);
    }

    private static boolean isCpuSuspended(ICraftingCPU cpu) {
        if (cpu instanceof EcoCraftingCpu ecoCpu) {
            return ecoCpu.logic().isSuspended();
        }
        if (cpu instanceof CraftingCPUCluster cluster) {
            return cluster.craftingLogic.isJobSuspended();
        }
        return false;
    }

    private static boolean isCpuCantStore(ICraftingCPU cpu) {
        if (cpu instanceof EcoCraftingCpu ecoCpu) {
            return ecoCpu.logic().isCantStoreItems();
        }
        if (cpu instanceof CraftingCPUCluster cluster) {
            return cluster.craftingLogic.isCantStoreItems();
        }
        return false;
    }

    private static Component resolveCpuName(ICraftingCPU cpu, int serial) {
        if (cpu instanceof EcoCraftingCpu ecoCpu) {
            int tier = ecoCpu.host().hostTierLevel();
            String tierName = tier >= 3 ? "L9" : (tier >= 2 ? "L6" : "L4");
            return Component.translatable("gui.neoecoae.craft_confirm.cpu_eco_tier", tierName);
        }
        if (cpu.getName() != null) {
            return cpu.getName();
        }
        return Component.translatable("gui.neoecoae.craft_status.cpu_numbered", serial);
    }

    public static final class StatusUIHolder implements IContainerUIHolder {
        private final int containerId;
        private final ClientState clientState;
        private @Nullable EcoCraftingStatusMenu menu;
        private @Nullable Consumer<Snapshot> syncListener;

        StatusUIHolder(int containerId) {
            this.containerId = containerId;
            this.clientState = new ClientState(containerId);
        }

        void bindMenu(EcoCraftingStatusMenu menu) {
            this.menu = menu;
        }

        public int containerId() {
            return containerId;
        }

        public void setSyncListener(Consumer<Snapshot> listener) {
            this.syncListener = listener;
            if (clientState.hasSynced()) {
                listener.accept(clientState.fullSnapshot());
            }
        }

        void applyClientSync(EcoCraftingStatusSyncPayload payload) {
            Snapshot snapshot = clientState.apply(payload);
            if (syncListener != null) {
                syncListener.accept(snapshot);
            }
        }

        public void onSelectCpu(int serial) {
            if (menu != null) {
                menu.selectCpu(serial);
            }
        }

        public void onToggleSuspend() {
            if (menu != null) {
                menu.toggleSuspend();
            }
        }

        public void onCancelJob() {
            if (menu != null) {
                menu.cancelJob();
            }
        }

        public void onSetDrawerOpen(boolean open) {
            if (menu != null) {
                menu.setDrawerOpen(open);
            }
        }

        public void onReturnToHost() {
            if (menu != null) {
                menu.returnToHost();
            }
        }

        @Override
        public ModularUI createUI(Player player) {
            return EcoCraftingStatusPanel.create(this, player);
        }

        @Override
        public boolean isStillValid(Player player) {
            return menu == null || menu.stillValid(player);
        }
    }
}
