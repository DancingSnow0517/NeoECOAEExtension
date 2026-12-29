package cn.dancingsnow.neoecoae.ui.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.CraftingSubmitErrorCode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.crafting.UnsuitableCpus;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.ISubMenuHost;
import appeng.helpers.ICraftingGridMenu;
import appeng.me.helpers.PlayerSource;
import appeng.menu.ISubMenu;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.crafting.CraftAmountMenu;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.computation.engine.plan.EcoCraftingPlan;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult;
import cn.dancingsnow.neoecoae.content.NEMenus;
import cn.dancingsnow.neoecoae.network.EcoCraftConfirmSyncPayload;
import cn.dancingsnow.neoecoae.network.EcoCraftConfirmSyncPayload.PlanEntry;
import com.lowdragmc.lowdraglib2.gui.factory.IContainerUIHolder;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * Custom LDLib2-backed crafting confirmation menu extending {@link ModularUIContainerMenu} and
 * implementing AE2's {@link ISubMenu} so any AE2 terminal (wired, wireless, or third-party)
 * seamlessly returns via {@link ISubMenuHost#returnToMainMenu(Player, ISubMenu)}.
 */
public final class EcoCraftConfirmMenu extends ModularUIContainerMenu implements ISubMenu {
    private static final Comparator<ICraftingCPU> CPU_ORDER = Comparator
        .<ICraftingCPU, Boolean>comparing(cpu -> cpu instanceof EcoCraftingCpu, Comparator.reverseOrder())
        .thenComparingLong(ICraftingCPU::getAvailableStorage).reversed()
        .thenComparingInt(ICraftingCPU::getCoProcessors).reversed();

    private final Player player;
    private final MenuHostLocator locator;
    private final @Nullable ISubMenuHost host;
    private final ConfirmUIHolder holder;

    private final List<ICraftingCPU> availableCpus = new ArrayList<>();
    private @Nullable ICraftingCPU selectedCpu;
    private boolean autoStart;
    private boolean fromAmountMenu;
    private @Nullable AEKey whatToCraft;
    private int amount;
    private List<ICraftingGridMenu.AutoCraftEntry> remainingQueue = List.of();
    private @Nullable Future<ICraftingPlan> pendingJob;
    private @Nullable ICraftingPlan resolvedPlan;
    private List<PlanEntry> cachedEntries = List.of();
    private Component submitError = Component.empty();
    private boolean validMenu = true;
    private boolean dirtySync = true;
    private @Nullable EcoCraftConfirmSyncPayload lastSentPayload;

    private EcoCraftConfirmMenu(
        int containerId,
        Inventory inventory,
        MenuHostLocator locator,
        @Nullable ISubMenuHost host,
        ConfirmUIHolder holder
    ) {
        super(NEMenus.CRAFT_CONFIRM.get(), containerId, inventory, holder);
        this.player = inventory.player;
        this.locator = locator;
        this.host = host;
        this.holder = holder;
        this.holder.bindMenu(this);
    }

    /**
     * Client-side factory invoked by NeoForge's {@code IMenuTypeExtension} when the server opens
     * {@link NEMenus#CRAFT_CONFIRM}.
     */
    public static EcoCraftConfirmMenu createClient(int containerId, Inventory inventory, RegistryFriendlyByteBuf buf) {
        MenuHostLocator locator = MenuLocators.readFromPacket(buf);
        ISubMenuHost host = locator.locate(inventory.player, ISubMenuHost.class);
        ConfirmUIHolder holder = new ConfirmUIHolder(containerId);
        return new EcoCraftConfirmMenu(containerId, inventory, locator, host, holder);
    }

    /**
     * Returns {@code true} when {@code grid} has at least one active ECO Computation Host with
     * the fast planner enabled (matching {@code CraftingServiceMixin#neoecoae$findFastPlannerHost}).
     */
    public static boolean shouldUseEcoConfirm(@Nullable IGrid grid) {
        if (grid == null) {
            return false;
        }
        for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
            if (host.isRemoved() || !host.isMultiblockFormed()) {
                continue;
            }
            if (host.isNetworkRepresentative() && host.isCpuHostActive() && host.fastPlannerEnabled()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Opens {@link EcoCraftConfirmMenu} for a single item request from {@link CraftAmountMenu}.
     */
    public static boolean openFromAmount(
        ServerPlayer player,
        MenuHostLocator locator,
        ISubMenuHost host,
        AEKey what,
        int amount,
        boolean autoStart
    ) {
        EcoCraftConfirmMenu menu = openMenu(player, locator, host);
        if (menu == null) {
            return false;
        }
        menu.fromAmountMenu = true;
        menu.autoStart = autoStart;
        menu.remainingQueue = List.of();
        menu.planJob(what, amount, CalculationStrategy.REPORT_MISSING_ITEMS);
        menu.broadcastChanges();
        return true;
    }

    /**
     * Opens {@link EcoCraftConfirmMenu} for a queued auto-crafting list (e.g. Shift-clicking missing
     * ingredients in a Crafting Terminal).
     */
    public static boolean openWithCraftingList(
        @Nullable IActionHost actionHost,
        ServerPlayer player,
        @Nullable MenuHostLocator locator,
        List<ICraftingGridMenu.AutoCraftEntry> entries
    ) {
        if (actionHost == null || locator == null || entries.isEmpty()) {
            return false;
        }
        ISubMenuHost subMenuHost = locator.locate(player, ISubMenuHost.class);
        if (subMenuHost == null) {
            return false;
        }
        EcoCraftConfirmMenu menu = openMenu(player, locator, subMenuHost);
        if (menu == null) {
            return false;
        }
        ICraftingGridMenu.AutoCraftEntry first = entries.getFirst();
        List<ICraftingGridMenu.AutoCraftEntry> tail = entries.size() > 1
            ? List.copyOf(entries.subList(1, entries.size()))
            : List.of();
        menu.fromAmountMenu = false;
        menu.autoStart = false;
        menu.remainingQueue = tail;
        menu.planJob(first.what(), Math.max(1, first.slots().size()), CalculationStrategy.CRAFT_LESS);
        menu.broadcastChanges();
        return true;
    }

    private static @Nullable EcoCraftConfirmMenu openMenu(
        ServerPlayer player,
        MenuHostLocator locator,
        ISubMenuHost host
    ) {
        Component title = Component.translatable("gui.neoecoae.craft_confirm.title");
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return title;
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inv, Player menuPlayer) {
                return new EcoCraftConfirmMenu(id, inv, locator, host, new ConfirmUIHolder(id));
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buf) {
                MenuLocators.writeToPacket(buf, locator);
            }
        });
        return player.containerMenu instanceof EcoCraftConfirmMenu menu ? menu : null;
    }

    @Override
    public MenuHostLocator getLocator() {
        return locator;
    }

    @Override
    public ISubMenuHost getHost() {
        return Objects.requireNonNull(host, "SubMenu host is unavailable");
    }

    @Override
    public boolean stillValid(Player player) {
        return validMenu && super.stillValid(player);
    }

    public boolean planJob(AEKey what, int amount, CalculationStrategy strategy) {
        cancelPendingJob();
        this.resolvedPlan = null;
        this.cachedEntries = List.of();
        this.submitError = Component.empty();
        this.whatToCraft = what;
        this.amount = Math.max(1, amount);
        this.dirtySync = true;

        IGrid grid = resolveGrid();
        if (grid == null) {
            this.validMenu = false;
            return false;
        }
        Level level = player.level();
        IActionSource source = actionSource();
        ICraftingSimulationRequester simRequester = () -> source;
        this.pendingJob = grid.getCraftingService().beginCraftingCalculation(
            level, simRequester, what, this.amount, strategy
        );
        return true;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player.level().isClientSide()) {
            return;
        }
        IGrid grid = resolveGrid();
        if (grid == null) {
            validMenu = false;
            return;
        }

        refreshCpus(grid);

        if (pendingJob != null && pendingJob.isDone()) {
            Future<ICraftingPlan> done = pendingJob;
            pendingJob = null;
            try {
                ICraftingPlan plan = done.get();
                if (plan != null) {
                    this.resolvedPlan = plan;
                    this.cachedEntries = buildEntries(plan);
                    this.dirtySync = true;
                    if (autoStart && !plan.simulation()) {
                        startJob();
                        return;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                this.submitError = Component.translatable("gui.neoecoae.craft_confirm.error.cancelled");
                this.dirtySync = true;
            } catch (ExecutionException e) {
                this.submitError = Component.translatable("gui.neoecoae.craft_confirm.error.failed");
                this.dirtySync = true;
            }
        }

        if (player instanceof ServerPlayer serverPlayer) {
            EcoCraftConfirmSyncPayload payload = buildSyncPayload();
            if (dirtySync || !payload.equals(lastSentPayload)) {
                lastSentPayload = payload;
                dirtySync = false;
                PacketDistributor.sendToPlayer(serverPlayer, payload);
            }
        }
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        cancelPendingJob();
    }

    public void applyClientSync(EcoCraftConfirmSyncPayload payload) {
        holder.applyClientSync(payload);
    }

    void cycleSelectedCpu(int delta) {
        if (player.level().isClientSide() || delta == 0) {
            return;
        }
        IGrid grid = resolveGrid();
        if (grid != null) {
            refreshCpus(grid);
        }
        if (availableCpus.isEmpty()) {
            selectedCpu = null;
            dirtySync = true;
            return;
        }
        int totalOptions = availableCpus.size() + 1; // index 0 = auto, 1..N = explicit CPU
        int curIdx = selectedCpu == null ? 0 : availableCpus.indexOf(selectedCpu) + 1;
        if (curIdx < 0) {
            curIdx = 0;
        }
        int nextIdx = Math.floorMod(curIdx + delta, totalOptions);
        selectedCpu = nextIdx == 0 ? null : availableCpus.get(nextIdx - 1);
        submitError = Component.empty();
        dirtySync = true;
    }

    void startJob() {
        if (player.level().isClientSide()) {
            return;
        }
        ICraftingPlan plan = resolvedPlan;
        IGrid grid = resolveGrid();
        if (plan == null || plan.simulation() || grid == null) {
            return;
        }
        refreshCpus(grid);

        boolean needsEcoForBorrowedSeeds = plan instanceof EcoCraftingPlan eco && eco.hasBorrowedSeeds();
        if (needsEcoForBorrowedSeeds) {
            if (selectedCpu != null && !(selectedCpu instanceof EcoCraftingCpu)) {
                submitError = Component.translatable("gui.neoecoae.craft_confirm.error.borrowed_seed_eco_only");
                dirtySync = true;
                return;
            }
            if (selectedCpu == null && availableCpus.stream().noneMatch(EcoCraftingCpu.class::isInstance)) {
                submitError = Component.translatable("gui.neoecoae.craft_confirm.error.borrowed_seed_eco_only");
                dirtySync = true;
                return;
            }
        }

        ICraftingSubmitResult submitResult = grid.getCraftingService().submitJob(
            plan,
            null,
            selectedCpu,
            true,
            actionSource()
        );
        this.autoStart = false;

        if (submitResult.successful()) {
            advanceOrReturn();
            return;
        }
        this.submitError = formatSubmitError(submitResult);
        this.dirtySync = true;
    }

    void goBack() {
        if (player.level().isClientSide()) {
            return;
        }
        cancelPendingJob();
        if (player instanceof ServerPlayer serverPlayer) {
            if (!remainingQueue.isEmpty() && host instanceof IActionHost actionHost) {
                openWithCraftingList(actionHost, serverPlayer, locator, remainingQueue);
                return;
            }
            if (fromAmountMenu && whatToCraft != null) {
                CraftAmountMenu.open(serverPlayer, locator, whatToCraft, amount);
                return;
            }
        }
        if (host != null) {
            host.returnToMainMenu(player, this);
        }
    }

    private void advanceOrReturn() {
        if (player instanceof ServerPlayer serverPlayer
            && !remainingQueue.isEmpty()
            && host instanceof IActionHost actionHost) {
            openWithCraftingList(actionHost, serverPlayer, locator, remainingQueue);
            return;
        }
        if (host != null) {
            host.returnToMainMenu(player, this);
        }
    }

    private void cancelPendingJob() {
        if (pendingJob != null) {
            pendingJob.cancel(true);
            pendingJob = null;
        }
    }

    private void refreshCpus(IGrid grid) {
        List<ICraftingCPU> candidates = new ArrayList<>();
        for (ICraftingCPU cpu : grid.getCraftingService().getCpus()) {
            if (!cpu.isBusy() && cpu.getSelectionMode() != CpuSelectionMode.MACHINE_ONLY) {
                candidates.add(cpu);
            }
        }
        candidates.sort(CPU_ORDER);
        availableCpus.clear();
        availableCpus.addAll(candidates);
        if (selectedCpu != null && !availableCpus.contains(selectedCpu)) {
            selectedCpu = null;
            dirtySync = true;
        }
    }

    private @Nullable IGrid resolveGrid() {
        if (host instanceof IActionHost actionHost) {
            IGridNode node = actionHost.getActionableNode();
            if (node != null) {
                return node.getGrid();
            }
        }
        return null;
    }

    private IActionSource actionSource() {
        if (host instanceof IActionHost actionHost) {
            return new PlayerSource(player, actionHost);
        }
        return new PlayerSource(player);
    }

    private EcoCraftConfirmSyncPayload buildSyncPayload() {
        ICraftingPlan plan = resolvedPlan;
        boolean calculating = pendingJob != null && plan == null;
        boolean hasPlan = plan != null;
        boolean simulation = plan != null && plan.simulation();
        boolean undecided = plan instanceof EcoCraftingPlan eco && eco.status() == PlanResult.Status.UNDECIDED;
        long usedBytes = plan != null ? plan.bytes() : 0L;
        long requestedAmt = plan instanceof EcoCraftingPlan eco
            ? eco.requestedAmount()
            : (plan != null ? plan.finalOutput().amount() : Math.max(0, amount));
        long plannedAmt = plan != null ? plan.finalOutput().amount() : 0L;
        long planningNanos = plan instanceof EcoCraftingPlan eco ? eco.planningTimeNanos() : 0L;
        int cycleTaskCount = plan instanceof EcoCraftingPlan eco ? eco.cycleTaskCount() : 0;
        boolean hasBorrowedSeeds = plan instanceof EcoCraftingPlan eco && eco.hasBorrowedSeeds();

        boolean noCpu = availableCpus.isEmpty();
        boolean autoSel = selectedCpu == null;
        ICraftingCPU displayCpu = selectedCpu != null ? selectedCpu : (noCpu ? null : availableCpus.getFirst());
        boolean displayIsEco = displayCpu instanceof EcoCraftingCpu;
        long cpuBytes = displayCpu != null ? displayCpu.getAvailableStorage() : 0L;
        int cpuCoProcs = displayCpu != null ? displayCpu.getCoProcessors() : 0;
        Component cpuName = resolveCpuDisplayName(displayCpu, autoSel);

        return new EcoCraftConfirmSyncPayload(
            containerId,
            calculating,
            hasPlan,
            simulation,
            undecided,
            usedBytes,
            requestedAmt,
            plannedAmt,
            planningNanos,
            cycleTaskCount,
            hasBorrowedSeeds,
            noCpu,
            autoSel,
            displayIsEco,
            cpuBytes,
            cpuCoProcs,
            cpuName,
            submitError,
            cachedEntries
        );
    }

    private static Component resolveCpuDisplayName(@Nullable ICraftingCPU cpu, boolean autoSelected) {
        if (cpu == null) {
            return Component.translatable("gui.neoecoae.craft_confirm.cpu_none");
        }
        Component base;
        if (cpu instanceof EcoCraftingCpu ecoCpu) {
            int tier = ecoCpu.host().hostTierLevel();
            String tierName = tier >= 3 ? "L9" : (tier >= 2 ? "L6" : "L4");
            base = Component.translatable("gui.neoecoae.craft_confirm.cpu_eco_tier", tierName);
        } else if (cpu.getName() != null) {
            base = cpu.getName();
        } else {
            base = Component.translatable("gui.neoecoae.craft_confirm.cpu_vanilla");
        }
        return autoSelected
            ? Component.translatable("gui.neoecoae.craft_confirm.cpu_auto", base)
            : base;
    }

    private static Component formatSubmitError(ICraftingSubmitResult result) {
        CraftingSubmitErrorCode code = result.errorCode();
        if (code == null) {
            return Component.translatable("gui.neoecoae.craft_confirm.error.failed");
        }
        return switch (code) {
            case INCOMPLETE_PLAN -> Component.translatable("gui.neoecoae.craft_confirm.error.incomplete");
            case NO_CPU_FOUND -> Component.translatable("gui.neoecoae.craft_confirm.error.no_cpu");
            case CPU_BUSY -> Component.translatable("gui.neoecoae.craft_confirm.error.cpu_busy");
            case CPU_OFFLINE -> Component.translatable("gui.neoecoae.craft_confirm.error.cpu_offline");
            case CPU_TOO_SMALL -> Component.translatable("gui.neoecoae.craft_confirm.error.cpu_too_small");
            case MISSING_INGREDIENT -> {
                if (result.errorDetail() instanceof GenericStack missing) {
                    yield Component.translatable(
                        "gui.neoecoae.craft_confirm.error.missing_ingredient",
                        missing.what().getDisplayName()
                    );
                }
                yield Component.translatable("gui.neoecoae.craft_confirm.error.incomplete");
            }
            case NO_SUITABLE_CPU_FOUND -> {
                if (result.errorDetail() instanceof UnsuitableCpus reasons) {
                    if (reasons.tooSmall() > 0) {
                        yield Component.translatable("gui.neoecoae.craft_confirm.error.cpu_too_small");
                    }
                    if (reasons.busy() > 0) {
                        yield Component.translatable("gui.neoecoae.craft_confirm.error.cpu_busy");
                    }
                    if (reasons.offline() > 0) {
                        yield Component.translatable("gui.neoecoae.craft_confirm.error.cpu_offline");
                    }
                }
                yield Component.translatable("gui.neoecoae.craft_confirm.error.no_suitable_cpu");
            }
        };
    }

    /**
     * Converts any {@link ICraftingPlan} (including {@link EcoCraftingPlan}) into sorted
     * {@link PlanEntry} records while strictly conserving {@code stored + borrowed == used}.
     */
    public static List<PlanEntry> buildEntries(ICraftingPlan plan) {
        EcoCraftingPlan eco = plan instanceof EcoCraftingPlan e ? e : null;
        Map<AEKey, Long> borrowedMap = eco != null ? eco.borrowedSeeds() : Map.of();
        Map<AEKey, Long> returnMap = eco != null ? eco.returnableSeeds() : Map.of();
        Map<AEKey, EcoCraftingPlan.CycleRole> cycleRoles = eco != null ? eco.cycleRoles() : Map.of();
        Map<AEKey, Integer> stageByKey = eco != null ? eco.stageByKey() : Map.of();

        Map<AEKey, Long> craftTotals = new LinkedHashMap<>();
        for (Map.Entry<IPatternDetails, Long> entry : plan.patternTimes().entrySet()) {
            long runs = entry.getValue() == null ? 0L : entry.getValue();
            if (runs <= 0L) {
                continue;
            }
            for (GenericStack out : entry.getKey().getOutputs()) {
                if (out != null && out.amount() > 0L) {
                    long total = CompiledExecutionPlan.saturatingMul(out.amount(), runs);
                    craftTotals.merge(out.what(), total, CompiledExecutionPlan::saturatingAdd);
                }
            }
        }

        Set<AEKey> allKeys = new LinkedHashSet<>();
        for (Object2LongMap.Entry<AEKey> e : plan.missingItems()) {
            if (e.getLongValue() > 0L) allKeys.add(e.getKey());
        }
        allKeys.addAll(cycleRoles.keySet());
        allKeys.addAll(borrowedMap.keySet());
        allKeys.addAll(craftTotals.keySet());
        for (Object2LongMap.Entry<AEKey> e : plan.emittedItems()) {
            if (e.getLongValue() > 0L) allKeys.add(e.getKey());
        }
        for (Object2LongMap.Entry<AEKey> e : plan.usedItems()) {
            if (e.getLongValue() > 0L) allKeys.add(e.getKey());
        }
        allKeys.addAll(returnMap.keySet());

        List<PlanEntry> entries = new ArrayList<>(allKeys.size());
        for (AEKey key : allKeys) {
            long totalUsed = Math.max(0L, plan.usedItems().get(key));
            long borrowed = Math.max(0L, borrowedMap.getOrDefault(key, 0L));
            long stored = Math.max(0L, totalUsed - borrowed);
            long craft = Math.max(0L, craftTotals.getOrDefault(key, 0L));
            long emitted = Math.max(0L, plan.emittedItems().get(key));
            long missing = Math.max(0L, plan.missingItems().get(key));
            long returnSeed = Math.max(0L, returnMap.getOrDefault(key, 0L));

            if (stored == 0L && borrowed == 0L && craft == 0L && emitted == 0L && missing == 0L && returnSeed == 0L) {
                continue;
            }

            EcoCraftingPlan.CycleRole role = cycleRoles.get(key);
            byte flags = 0;
            long cycleRuns = 0L;
            int stageOrder = stageByKey.getOrDefault(key, -1);
            if (role != null) {
                flags |= EcoCraftConfirmSyncPayload.FLAG_IN_CYCLE;
                if (role.selfAmplifying()) {
                    flags |= EcoCraftConfirmSyncPayload.FLAG_SELF_AMPLIFYING;
                }
                if (role.isSeed()) {
                    flags |= EcoCraftConfirmSyncPayload.FLAG_CYCLE_SEED;
                }
                cycleRuns = role.cycleRuns();
                stageOrder = role.stageOrder();
            }

            entries.add(new PlanEntry(
                key,
                stored,
                borrowed,
                craft,
                emitted,
                missing,
                returnSeed,
                flags,
                cycleRuns,
                stageOrder
            ));
        }

        entries.sort(EcoCraftConfirmMenu::compareEntry);
        return List.copyOf(entries);
    }

    private static int compareEntry(PlanEntry a, PlanEntry b) {
        int tierA = entrySortTier(a);
        int tierB = entrySortTier(b);
        if (tierA != tierB) {
            return Integer.compare(tierA, tierB);
        }
        long weightA = entrySortWeight(a);
        long weightB = entrySortWeight(b);
        int weightCmp = Long.compare(weightB, weightA);
        if (weightCmp != 0) {
            return weightCmp;
        }
        return a.what().getId().compareTo(b.what().getId());
    }

    private static int entrySortTier(PlanEntry e) {
        if (e.hasMissing()) return 0;
        if (e.inCycle()) return 1;
        if (e.hasBorrowed()) return 2;
        if (e.craftAmount() > 0L || e.emittedAmount() > 0L) return 3;
        return 4;
    }

    private static long entrySortWeight(PlanEntry e) {
        if (e.hasMissing()) return e.missingAmount();
        if (e.inCycle()) return Math.max(e.craftAmount(), e.cycleRuns());
        if (e.hasBorrowed()) return e.borrowedAmount();
        if (e.craftAmount() > 0L || e.emittedAmount() > 0L) return e.craftAmount() + e.emittedAmount();
        return e.storedAmount();
    }

    static final class ConfirmUIHolder implements IContainerUIHolder {
        private final int containerId;
        private @Nullable EcoCraftConfirmMenu menu;
        private @Nullable Consumer<EcoCraftConfirmSyncPayload> clientSink;
        private EcoCraftConfirmSyncPayload latest;

        ConfirmUIHolder(int containerId) {
            this.containerId = containerId;
            this.latest = EcoCraftConfirmSyncPayload.emptyCalculating(containerId);
        }

        void bindMenu(EcoCraftConfirmMenu menu) {
            this.menu = menu;
        }

        void setClientSink(Consumer<EcoCraftConfirmSyncPayload> sink) {
            this.clientSink = sink;
            sink.accept(latest);
        }

        void applyClientSync(EcoCraftConfirmSyncPayload payload) {
            this.latest = payload;
            if (clientSink != null) {
                clientSink.accept(payload);
            }
        }

        void onCycleCpu(int delta) {
            if (menu != null) {
                menu.cycleSelectedCpu(delta);
            }
        }

        void onStart() {
            if (menu != null) {
                menu.startJob();
            }
        }

        void onCancel() {
            if (menu != null) {
                menu.goBack();
            }
        }

        @Override
        public ModularUI createUI(Player player) {
            return EcoCraftConfirmPanel.create(this, player);
        }

        @Override
        public boolean isStillValid(Player player) {
            return menu == null || menu.validMenu;
        }
    }
}
