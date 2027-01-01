package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import java.util.Collections;
import com.google.common.collect.ArrayListMultimap;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.api.networking.crafting.UnsuitableCpus;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.crafting.IPatternDetails;
import appeng.crafting.CraftingLink;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.me.service.CraftingService;
import appeng.me.service.helpers.NetworkCraftingProviders;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOProviderStateSnapshot;
import cn.dancingsnow.neoecoae.api.me.provider.ECOCraftingProviderRevision;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingServiceDiagnostics;
import cn.dancingsnow.neoecoae.api.me.output.ECOAdvancedAeCraftingOutputRouter;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputRouter;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlanningResultRegistry;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.ECOMachineInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoae.multiblock.network.NEFrequencyAllocator;
import cn.dancingsnow.neoecoae.multiblock.network.NEPlanningModes;
import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.mutable.MutableObject;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import cn.dancingsnow.neoecoae.grid.NEMachineLookup;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi;

@Mixin(value=CraftingService.class, remap = false)
public abstract class CraftingServiceMixin implements ECOCraftingNetworkSettings, ECOCraftingOutputRouter,
        ECOCraftingProviderRevision, ECOCraftingServiceDiagnostics, ECOProviderStateSnapshot.PrioritySource,
        cn.dancingsnow.neoecoae.platform.mixin.CraftingServiceEarlyBridge {
    @Unique
    private static final Logger NEOECOAE_SUBMISSION_LOGGER = LoggerFactory.getLogger("neoecoae.submit");
    @Unique
    private volatile long neoecoae$providerRevision;
    @Unique
    private volatile int neoecoae$providerMutationDepth;

    // AE2 sorts by mounted priority before de-duplicating patterns. Keep one entry per mount
    // so removing the highest provider exposes the next one, including negative priorities.
    @Unique
    private final ArrayListMultimap<IPatternDetails, Integer> neoecoae$patternPriorities =
            ArrayListMultimap.create(16, 1);

    @Override
    public int neoecoae$patternPriority(IPatternDetails pattern) {
        synchronized (neoecoae$patternPriorities) {
            var priorities = neoecoae$patternPriorities.get(pattern);
            return priorities.isEmpty() ? 0 : Collections.max(priorities);
        }
    }


    @Inject(method = "beginCraftingCalculation", at = @At("HEAD"))
    private void neoecoae$publishBulkBeforePlanning(net.minecraft.world.level.Level level,
            appeng.api.networking.crafting.ICraftingSimulationRequester requester, AEKey what, long amount,
            appeng.api.networking.crafting.CalculationStrategy strategy, CallbackInfoReturnable<?> cir) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel) || !serverLevel.getServer().isSameThread()) return;
        if (grid.getService(cn.dancingsnow.neoecoae.api.IECOPatternStorageService.class) instanceof cn.dancingsnow.neoecoae.grid.pattern.PatternCatalog catalog)
            catalog.flushBulkPublications();
    }

    @Override
    public long neoecoae$getProviderRevision() {
        return neoecoae$providerRevision;
    }

    @Override
    public boolean neoecoae$isProviderSnapshotStable() {
        return !updateList && neoecoae$providerMutationDepth == 0;
    }

    @WrapMethod(method = "addNode")
    private void neoecoae$trackNodeAddition(IGridNode gridNode, CompoundTag savedData, Operation<Void> original) {
        var container = (ECOProviderStateSnapshot.Container) (Object) craftingProviders;
        var before = container.neoecoae$nodeState(gridNode);
        neoecoae$providerMutationDepth++;
        boolean completed = false;
        try {
            original.call(gridNode, savedData);
            completed = true;
            neoecoae$finishProviderMutation(before, container.neoecoae$nodeState(gridNode));
        } finally {
            if (!completed) {
                neoecoae$substitutionPatternCount = -1;
                neoecoae$providerRevision++;
            }
            neoecoae$providerMutationDepth--;
        }
    }

    @WrapMethod(method = {"removeNode", "refreshNodeCraftingProvider"})
    private void neoecoae$trackNodeProviderMutation(IGridNode gridNode, Operation<Void> original) {
        var container = (ECOProviderStateSnapshot.Container) (Object) craftingProviders;
        var before = container.neoecoae$nodeState(gridNode);
        neoecoae$providerMutationDepth++;
        boolean completed = false;
        try {
            original.call(gridNode);
            completed = true;
            neoecoae$finishProviderMutation(before, container.neoecoae$nodeState(gridNode));
        } finally {
            if (!completed) {
                neoecoae$substitutionPatternCount = -1;
                neoecoae$providerRevision++;
            }
            neoecoae$providerMutationDepth--;
        }
    }

    @Unique
    private void neoecoae$finishProviderMutation(
            @Nullable ECOProviderStateSnapshot before,
            @Nullable ECOProviderStateSnapshot after) {
        // Equal addon patterns can expose different input alternatives after a refresh.
        if (before != null || after != null) {
            neoecoae$substitutionPatternCount = -1;
        }

        if (!ECOProviderStateSnapshot.equivalent(before, after)) {
            synchronized (neoecoae$patternPriorities) {
                if (before != null) {
                    for (var pattern : before.neoecoae$patterns()) {
                        neoecoae$patternPriorities.remove(pattern, before.neoecoae$priority());
                    }
                }
                if (after != null) {
                    for (var pattern : after.neoecoae$patterns()) {
                        neoecoae$patternPriorities.put(pattern, after.neoecoae$priority());
                    }
                }
                neoecoae$providerRevision++;
            }
        }
    }

    @Unique
    private static final Comparator<NEComputationCluster> NE_FAST_FIRST_COMPARATOR = Comparator.comparingInt(
                    NEComputationCluster::getPooledParallelism)
            .reversed()
            .thenComparingLong(NEComputationCluster::getAvailableStorage);

    @Shadow
    private boolean updateList;

    @Shadow
    @Final
    private IGrid grid;
    @Shadow
    private long lastProcessedCraftingLogicChangeTick;
    @Shadow
    @Final
    private IEnergyService energyGrid;
    @Shadow
    @Final
    private Set<AEKey> currentlyCrafting;
    @Shadow
    @Final
    private NetworkCraftingProviders craftingProviders;

    @Shadow
    public abstract void addLink(CraftingLink link);

    @Shadow
    public abstract ImmutableSet<ICraftingCPU> getCpus();

    @Unique
    private final Set<NEComputationCluster> neoecoae$computationClusters = new HashSet<>();
    @Unique
    private final Map<UUID, ECOCraftingCPU> neoecoae$cpusByJob = new HashMap<>();

    @Override
    public String neoecoae$describeCpuSelection(ICraftingPlan plan, IActionSource source) {
        StringBuilder details = new StringBuilder();
        ImmutableSet<ICraftingCPU> advertised = getCpus();
        details.append("advertisedCpus=").append(advertised.size());
        int index = 0;
        for (ICraftingCPU cpu : advertised) {
            long storage = cpu.getAvailableStorage();
            boolean busy = cpu.isBusy();
            details.append("\n  cpu[").append(index++).append("] type=")
                    .append(cpu.getClass().getName())
                    .append(", name=").append(cpu.getName() == null ? "<unnamed>" : cpu.getName().getString())
                    .append(", storage=").append(storage)
                    .append(", required=").append(plan.bytes())
                    .append(", fits=").append(storage >= plan.bytes())
                    .append(", busy=").append(busy)
                    .append(", coprocessors=").append(cpu.getCoProcessors())
                    .append(", selectionMode=").append(cpu.getSelectionMode())
                    .append(", nativeMenuSelectable=").append(!busy && storage >= plan.bytes())
                    .append(", rejection=").append(busy ? "busy" : storage < plan.bytes() ? "too_small"
                            : cpu.getSelectionMode() == appeng.api.config.CpuSelectionMode.MACHINE_ONLY
                            ? "player_auto_selection_excluded" : "none");
        }

        details.append("\nregisteredEcoClusters=").append(neoecoae$computationClusters.size());
        index = 0;
        for (NEComputationCluster cluster : neoecoae$computationClusters) {
            boolean representative = cluster.isNetworkRepresentative();
            boolean active = cluster.isActive();
            long storage = cluster.getAvailableStorage();
            boolean threadAvailable = cluster.getActiveCPUCount() < cluster.getMaxThreads();
            boolean allowed = cluster.canBeAutoSelectedFor(source);
            String rejection = !representative ? "not_network_representative"
                    : !active ? "offline"
                    : !threadAvailable ? "all_threads_busy"
                    : storage < plan.bytes() ? "too_small"
                    : !allowed ? "selection_mode_excluded"
                    : "none";
            details.append("\n  ecoCluster[").append(index++).append("] representative=")
                    .append(representative)
                    .append(", active=").append(active)
                    .append(", storage=").append(storage)
                    .append(", required=").append(plan.bytes())
                    .append(", activeThreads=").append(cluster.getActiveCPUCount())
                    .append(", maxThreads=").append(cluster.getMaxThreads())
                    .append(", parallelism=").append(cluster.getPooledParallelism())
                    .append(", selectionMode=").append(cluster.getSelectionMode())
                    .append(", sourceAllowed=").append(allowed)
                    .append(", rejection=").append(rejection);
        }
        return details.toString();
    }

    @Unique
    private static final java.util.concurrent.atomic.AtomicLong NEOECOAE_NEXT_NETWORK_ID =
            new java.util.concurrent.atomic.AtomicLong(1L);
    @Unique
    private final long neoecoae$networkId = NEOECOAE_NEXT_NETWORK_ID.getAndIncrement();
    @Unique
    private final NEPlanningModes neoecoae$planningModes = new NEPlanningModes();
    @Unique
    private boolean neoecoae$fastPlannerEnabled = true;
    @Unique
    private boolean neoecoae$fastPlannerInitialized;
    @Unique
    private boolean neoecoae$cyclePlanningEnabled = true;
    @Unique
    private boolean neoecoae$cyclePlanningInitialized;
    @Unique
    private boolean neoecoae$smartDoublingEnabled = true;
    @Unique
    private boolean neoecoae$smartDoublingInitialized;
    @Unique
    private int neoecoae$substitutionPatternCount = -1;

    @Inject(
            method = "onServerEndTick",
            at = @At(
                    value = "FIELD",
                    target = "Lappeng/me/service/CraftingService;lastProcessedCraftingLogicChangeTick:J",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 0
            )
    )
    private void tickClusters1(CallbackInfo ci, @Local(name = "latestChange") long latestChange) {
        long latestChangeLocal = 0L;

        for (NEComputationCluster cluster : this.neoecoae$computationClusters) {
            if (cluster != null) {
                for (ECOCraftingCPU cpu : cluster.getActiveCPUs()) {
                    cpu.getLogic().tickCraftingLogic(this.energyGrid, (CraftingService) (Object) this);
                    latestChangeLocal = Math.max(latestChangeLocal, cpu.getLogic().getLastModifiedOnTick());
                }
                cluster.pruneInactiveCPUs();
            }
        }

        if (latestChangeLocal > latestChange) {
            this.lastProcessedCraftingLogicChangeTick = -1L;
        }

    }

    @Inject(
            method = "onServerEndTick",
            at = @At(
                    value = "FIELD",
                    target = "Lappeng/me/service/CraftingService;interests:Lcom/google/common/collect/Multimap;",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 0
            )
    )
    private void tickClusters2(CallbackInfo ci) {
        for (NEComputationCluster cluster : this.neoecoae$computationClusters) {
            if (cluster != null) {
                for (ECOCraftingCPU cpu : cluster.getActiveCPUs()) {
                    cpu.getLogic().getAllWaitingFor(this.currentlyCrafting);
                }
            }
        }

    }

    @Inject(
            method = {"removeNode"},
            at = {@At("TAIL")}
    )
    private void onRemoveNode(IGridNode gridNode, CallbackInfo ci) {
        if (gridNode.getOwner() instanceof NEBlockEntity<?, ?> blockEntity
                && blockEntity.getCluster() instanceof NEComputationCluster
        ) {
            this.updateList = true;
        }
    }

    @Inject(
            method = {"addNode"},
            at = {@At("TAIL")}
    )
    private void onAddNode(IGridNode gridNode, @Nullable CompoundTag savedData, CallbackInfo ci) {
        var owner = gridNode.getOwner();
        if (owner instanceof NEBlockEntity<?, ?> blockEntity
                && blockEntity.getCluster() instanceof NEComputationCluster
        ) {
            this.updateList = true;
        }

        if (owner instanceof NEPlanningModes.Host host) {
            neoecoae$planningModes.attach(grid, host);
        }
        if (owner instanceof ECOComputationSystemBlockEntity computationHost) {
            neoecoae$initializeOrSyncFastPlanner(
                    computationHost.isLocallyFastCraftingPlannerEnabled(),
                    computationHost::applyNetworkFastCraftingPlannerEnabled);
            neoecoae$initializeOrSyncCyclePlanning(
                    computationHost.isLocallyCyclePlanningEnabled(),
                    computationHost::applyNetworkCyclePlanningEnabled);
            if (!neoecoae$smartDoublingInitialized) {
                neoecoae$smartDoublingEnabled = computationHost.isLocallySmartDoublingEnabled();
                neoecoae$smartDoublingInitialized = true;
            } else {
                computationHost.applyNetworkSmartDoublingEnabled(neoecoae$smartDoublingEnabled);
            }
        }
    }

    @Unique
    private void neoecoae$initializeOrSyncFastPlanner(boolean persistedValue, java.util.function.Consumer<Boolean> apply) {
        if (!neoecoae$fastPlannerInitialized) {
            neoecoae$fastPlannerEnabled = persistedValue;
            neoecoae$fastPlannerInitialized = true;
        } else {
            apply.accept(neoecoae$fastPlannerEnabled);
        }
    }

    @Unique
    private void neoecoae$initializeOrSyncCyclePlanning(boolean persistedValue,
                                                        java.util.function.Consumer<Boolean> apply) {
        if (!neoecoae$cyclePlanningInitialized) {
            neoecoae$cyclePlanningEnabled = persistedValue;
            neoecoae$cyclePlanningInitialized = true;
        } else {
            apply.accept(neoecoae$cyclePlanningEnabled);
        }
    }

    @Override
    public boolean neoecoae$isIgnoringPatternSubstitutions() {
        return neoecoae$isIgnoringPatternSubstitutions(NEFrequencyAllocator.DEFAULT_FREQUENCY);
    }

    @Override
    public void neoecoae$setIgnoringPatternSubstitutions(boolean ignoringPatternSubstitutions) {
        neoecoae$setIgnoringPatternSubstitutions(NEFrequencyAllocator.DEFAULT_FREQUENCY, ignoringPatternSubstitutions);
    }

    @Override
    public boolean neoecoae$isIgnoringPatternSubstitutions(int frequency) {
        return neoecoae$planningModes.lite(frequency);
    }

    @Override
    public void neoecoae$setIgnoringPatternSubstitutions(int frequency, boolean lite) {
        neoecoae$planningModes.edit(frequency, lite);
        neoecoae$planningModes.publish(grid);
    }

    @Override
    public boolean neoecoae$isIgnoringPatternSubstitutionsFor(IActionSource source) {
        var machine = source.machine().orElse(null);
        if (machine instanceof NEPlanningModes.Host host) {
            return neoecoae$planningModes.lite(host.getNetworkFrequency());
        }
        if (machine instanceof NEBlockEntity<?, ?> part) {
            var cluster = part.getCluster();
            if (cluster instanceof NEComputationCluster computation && computation.getController() != null) {
                return neoecoae$planningModes.lite(computation.getController().getNetworkFrequency());
            }
            if (cluster instanceof NECraftingCluster crafting && crafting.getController() != null) {
                return neoecoae$planningModes.lite(crafting.getController().getNetworkFrequency());
            }
        }

        // A terminal has no ECO frequency. Prefer the same eligible pool as automatic CPU selection.
        NEComputationCluster best = null;
        boolean bestBusy = true;
        for (var host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            var cluster = host.getCluster();
            if (cluster == null || !cluster.isNetworkRepresentative() || !neoecoae$acceptsSource(host, cluster, source)) {
                continue;
            }
            boolean busy = cluster.getActiveCPUCount() >= cluster.getMaxThreads();
            if (best == null || (bestBusy && !busy)
                    || (busy == bestBusy && neoecoae$compareClusters(cluster, best, source) < 0)) {
                best = cluster;
                bestBusy = busy;
            }
        }
        return best == null ? neoecoae$isIgnoringPatternSubstitutions()
                : neoecoae$planningModes.lite(neoecoae$clusterFrequency(best));
    }

    @Unique
    private static boolean neoecoae$acceptsSource(
            ECOComputationSystemBlockEntity host,
            NEComputationCluster cluster,
            IActionSource source
    ) {
        return host.isFormed() && host.getMainNode().isOnline()
                && cluster.isActive() && cluster.canBeAutoSelectedFor(source);
    }

    @Unique
    private static int neoecoae$clusterFrequency(NEComputationCluster cluster) {
        var controller = cluster.getController();
        return controller == null ? NEFrequencyAllocator.DEFAULT_FREQUENCY : controller.getNetworkFrequency();
    }

    @Unique
    private static int neoecoae$compareClusters(NEComputationCluster a, NEComputationCluster b, IActionSource source) {
        int preference = Boolean.compare(b.isPreferredFor(source), a.isPreferredFor(source));
        if (preference != 0) {
            return preference;
        }
        int capacity = NE_FAST_FIRST_COMPARATOR.compare(a, b);
        return capacity != 0 ? capacity : Integer.compare(neoecoae$clusterFrequency(a), neoecoae$clusterFrequency(b));
    }

    @Override
    public int neoecoae$getSubstitutionPatternCount() {
        boolean cacheable = neoecoae$providerMutationDepth == 0;
        if (cacheable && neoecoae$substitutionPatternCount >= 0) {
            return neoecoae$substitutionPatternCount;
        }

        Set<IPatternDetails> patterns = new HashSet<>();
        for (AEKey craftable : craftingProviders.getCraftableKeys()) {
            patterns.addAll(craftingProviders.getCraftingFor(craftable));
        }
        int count = (int) Math.min(Integer.MAX_VALUE, patterns.stream()
                .filter(CraftingServiceMixin::neoecoae$hasSubstitutions)
                .count());
        if (cacheable) {
            neoecoae$substitutionPatternCount = count;
        }
        return count;
    }

    @Override
    public boolean neoecoae$isFastPlannerEnabled() {
        return neoecoae$fastPlannerEnabled;
    }

    @Override
    public void neoecoae$setFastPlannerEnabled(boolean enabled) {
        neoecoae$fastPlannerInitialized = true;
        neoecoae$fastPlannerEnabled = enabled;
        for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            host.applyNetworkFastCraftingPlannerEnabled(enabled);
        }
    }

    @Override
    public boolean neoecoae$isCyclePlanningEnabled() {
        return neoecoae$cyclePlanningEnabled;
    }

    @Override
    public boolean neoecoae$isSmartDoublingEnabled() {
        return neoecoae$smartDoublingEnabled;
    }

    @Override
    public void neoecoae$setSmartDoublingEnabled(boolean enabled) {
        neoecoae$smartDoublingInitialized = true;
        neoecoae$smartDoublingEnabled = enabled;
        for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            host.applyNetworkSmartDoublingEnabled(enabled);
        }
    }

    @Override
    public long neoecoae$getNetworkId() {
        return neoecoae$networkId;
    }

    @Override
    public void neoecoae$setCyclePlanningEnabled(boolean enabled) {
        neoecoae$cyclePlanningInitialized = true;
        neoecoae$cyclePlanningEnabled = enabled;
        for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            host.applyNetworkCyclePlanningEnabled(enabled);
        }
    }

    @Override
    public boolean neoecoae$hasComputationHost() {
        for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            if (host.isFormed() && host.getMainNode().isOnline()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean neoecoae$hasComputationHost(IActionSource actionSource) {
        for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            NEComputationCluster cluster = host.getCluster();
            if (cluster != null && neoecoae$acceptsSource(host, cluster, actionSource)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Set<ResourceLocation> neoecoae$getFuzzyPlanningItemIds() {
        Set<ResourceLocation> result = new java.util.LinkedHashSet<>();
        for (ECOMachineInterfaceBlockEntity<?> machineInterface
                : NEMachineLookup.getMachines(grid, ECOMachineInterfaceBlockEntity.class)) {
            if (machineInterface.supportsComputationInterfaceUi() && machineInterface.isTargetOnline()) {
                result.addAll(machineInterface.getFuzzyPlanningItemIds());
            }
        }
        return result;
    }

    @Unique
    private static boolean neoecoae$hasSubstitutions(IPatternDetails pattern) {
        if (pattern instanceof AECraftingPattern craftingPattern
                && (craftingPattern.canSubstitute() || craftingPattern.canSubstituteFluids())) {
            return true;
        }
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            if (input.getPossibleInputs().length > 1) {
                return true;
            }
        }
        return false;
    }

    @Inject(
            method = {"updateCPUClusters"},
            at = {@At("TAIL")}
    )
    private void onUpdateCPUClusters(CallbackInfo ci) {
        this.neoecoae$computationClusters.clear();
        this.neoecoae$cpusByJob.clear();

        for (ECOComputationSystemBlockEntity blockEntity : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            NEComputationCluster cluster = blockEntity.getCluster();
            if (cluster != null && neoecoae$ownsCluster(cluster)) {
                this.neoecoae$computationClusters.add(cluster);
                for (ECOCraftingCPU cpu : cluster.getActiveCPUs()) {
                    UUID jobId = cpu.getLogic().getProcessingJobId();
                    if (jobId != null) this.neoecoae$cpusByJob.put(jobId, cpu);
                    ICraftingLink maybeLink = cpu.getLogic().getLastLink();
                    if (maybeLink != null) {
                        this.addLink((CraftingLink) maybeLink);
                    }
                }
            }
        }

    }

    // Wrap the complete addon insertion chain, including cancellable RETURN callbacks.
    // Shanhai and AdvancedAE can overwrite the body, so its local variables are not stable.
    @WrapMethod(method = "insertIntoCpus", require = 1, allow = 1)
    private long neoecoae$insertIntoCpus(AEKey what, long amount, Actionable type, Operation<Long> original) {
        long inserted = original.call(what, amount, type);
        if (this.neoecoae$computationClusters.isEmpty() || inserted >= amount) return inserted;
        for (NEComputationCluster cluster : this.neoecoae$computationClusters) {
            if (cluster != null) {
                for (var cpu : cluster.getAllocatedCPUs()) {
                    inserted += cpu.getLogic().insert(what, amount - inserted, type);
                    if (inserted >= amount) return inserted;
                }
            }
        }
        return inserted;
    }

    /**
     * Routes an ECO worker's output to the CPU that owns its job. The normal AE2 insertion API is intentionally
     * key-only and can therefore assign a shared intermediate output to the wrong CPU when several jobs wait for
     * the same key.
     */
    @Override
    public long neoecoae$insertIntoCpuForJob(UUID craftingJobId, AEKey what, long amount, Actionable type) {
        if (craftingJobId == null || what == null || amount <= 0L) {
            return 0L;
        }
        var registered = cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.insert(
            getCpus(), craftingJobId, what, java.math.BigInteger.valueOf(amount), type);
        if (registered != null) return registered.longValueExact();
        ECOCraftingCPU owner = neoecoae$findCpuForJob(craftingJobId);
        if (owner != null) return owner.getLogic().insertForJob(craftingJobId, what, amount, type);
        if (this instanceof ECOAdvancedAeCraftingOutputRouter advancedRouter) {
            long advanced = advancedRouter.neoecoae$insertIntoAdvancedAeCpuForJob(craftingJobId, what, amount, type);
            if (advanced > 0) return advanced;
        }
        for (var cpu : getCpus()) {
            long external = cn.dancingsnow.neoecoae.api.me.output.ECOExternalCpuOutputRouter
                    .insert(cpu, craftingJobId, what, amount, type);
            if (external > 0) return external;
        }
        return 0L;
    }

    @Override
    public java.math.BigInteger neoecoae$insertExactIntoCpuForJob(UUID jobId, AEKey key,
            java.math.BigInteger amount, Actionable mode) {
        if (jobId == null || key == null || amount.signum() <= 0) return java.math.BigInteger.ZERO;
        if (amount.bitLength() <= 63)
            return ECOCraftingOutputRouter.super.neoecoae$insertExactIntoCpuForJob(jobId, key, amount, mode);
        var registered = cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.insert(getCpus(), jobId, key, amount, mode);
        if (registered != null) return registered;
        ECOCraftingCPU owner = neoecoae$findCpuForJob(jobId);
        if (owner != null) return owner.getLogic().insertExactForJob(jobId, key, amount, mode);
        for (var cpu : getCpus()) {
            var accepted = cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCraftingAdapter
                    .insertExactCpuOutput(cpu, jobId, key, amount, mode);
            if (accepted.signum() > 0) return accepted;
        }
        return ECOCraftingOutputRouter.super.neoecoae$insertExactIntoCpuForJob(jobId, key, amount, mode);
    }

    @Unique
    @Nullable
    private ECOCraftingCPU neoecoae$findCpuForJob(UUID jobId) {
        ECOCraftingCPU cached = this.neoecoae$cpusByJob.get(jobId);
        if (cached != null) {
            if (cached.getLogic().hasCraftingJob(jobId) && neoecoae$isRegisteredCpu(cached)) return cached;
            this.neoecoae$cpusByJob.remove(jobId);
        }
        for (NEComputationCluster cluster : this.neoecoae$computationClusters) {
            ECOCraftingCPU owner = neoecoae$findCpuForJob(cluster, jobId);
            if (owner != null) return owner;
        }

        // Submission and NBT recovery can precede AE2's next CPU-cache refresh. Do not cache misses.
        Set<NEComputationCluster> visited = new HashSet<>(this.neoecoae$computationClusters);
        for (ECOComputationSystemBlockEntity host : NEMachineLookup.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            NEComputationCluster cluster = host.getCluster();
            if (cluster == null || !visited.add(cluster)) continue;
            ECOCraftingCPU owner = neoecoae$findCpuForJob(cluster, jobId);
            if (owner != null) return owner;
        }
        return null;
    }

    @Unique
    @Nullable
    private ECOCraftingCPU neoecoae$findCpuForJob(@Nullable NEComputationCluster cluster, UUID jobId) {
        if (cluster == null) return null;
        for (ECOCraftingCPU cpu : cluster.getAllocatedCPUs()) {
            if (cpu.getLogic().hasCraftingJob(jobId) && neoecoae$isRegisteredCpu(cpu)) {
                this.neoecoae$cpusByJob.put(jobId, cpu);
                return cpu;
            }
        }
        return null;
    }

    @Unique
    private boolean neoecoae$ownsCluster(NEComputationCluster cluster) {
        if (cluster.isDestroyed()) return false;
        IGridNode node = cluster.getNode();
        return node != null && node.getGrid() == grid;
    }

    @Unique
    private boolean neoecoae$isRegisteredCpu(ECOCraftingCPU cpu) {
        NEComputationCluster cluster = cpu.getCluster();
        return !cluster.isDestroyed() && cluster.isCpuRegistered(cpu) && cpu.getGrid() == grid;
    }

    @Inject(method = "submitJob", at = @At("HEAD"))
    private void neoecoae$traceSubmissionEntry(
            CallbackInfoReturnable<ICraftingSubmitResult> cir,
            @Local(argsOnly = true) ICraftingPlan job,
            @Local(argsOnly = true) ICraftingRequester requestingMachine,
            @Local(argsOnly = true) ICraftingCPU target,
            @Local(argsOnly = true, ordinal = 0) boolean prioritizePower,
            @Local(argsOnly = true) IActionSource src
    ) {
        if (!NEConfig.ecoCraftSubmissionDebug) return;
        NEOECOAE_SUBMISSION_LOGGER.info(
                "[ECO-CRAFT-SUBMIT] stage=entry plan={} target={} requester={} prioritizePower={} player={}",
                neoecoae$describeSubmissionPlan(job), neoecoae$describeSubmissionTarget(target),
                requestingMachine == null ? "<standalone>" : requestingMachine.getClass().getName(),
                prioritizePower, src.player().map(player -> player.getName().getString()).orElse("<machine>"));
    }

    @Inject(method = "submitJob", at = @At("RETURN"))
    private void neoecoae$traceSubmissionReturn(
            CallbackInfoReturnable<ICraftingSubmitResult> cir,
            @Local(argsOnly = true) ICraftingPlan job,
            @Local(argsOnly = true) ICraftingCPU target
    ) {
        if (!NEConfig.ecoCraftSubmissionDebug) return;
        ICraftingSubmitResult result = cir.getReturnValue();
        NEOECOAE_SUBMISSION_LOGGER.info(
                "[ECO-CRAFT-SUBMIT] stage=return plan={} target={} result={}",
                neoecoae$describeSubmissionPlan(job), neoecoae$describeSubmissionTarget(target),
                neoecoae$describeSubmissionResult(result));
    }

    @Unique
    private String neoecoae$describeSubmissionPlan(ICraftingPlan plan) {
        if (plan == null) return "<null>";
        var planningResult = plan instanceof ECOCraftingPlanDiagnostics diagnostics
                ? diagnostics.neoecoae$getPlanningResult() : null;
        String planning = planningResult == null ? "none"
                : planningResult.planningId() + "/" + planningResult.status()
                + "/" + planningResult.executionRequirement();
        return plan.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(plan))
                + "{simulation=" + plan.simulation()
                + ",bytes=" + plan.bytes()
                + ",output=" + plan.finalOutput()
                + ",patterns=" + plan.patternTimes().size()
                + ",diagnostics=" + planning + "}";
    }

    @Unique
    private static String neoecoae$describeSubmissionTarget(ICraftingCPU target) {
        return target == null ? "<automatic>"
                : target.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(target));
    }

    @Unique
    private static String neoecoae$describeSubmissionResult(ICraftingSubmitResult result) {
        return result == null ? "<null>"
                : "{successful=" + result.successful() + ",error=" + result.errorCode()
                + ",detail=" + result.errorDetail() + "}";
    }

    @Unique
    private void neoecoae$traceSubmissionRoute(String route, ICraftingPlan job,
                                                ICraftingSubmitResult result) {
        if (!NEConfig.ecoCraftSubmissionDebug) return;
        NEOECOAE_SUBMISSION_LOGGER.info(
                "[ECO-CRAFT-SUBMIT] stage=eco-route route={} plan={} result={}",
                route, neoecoae$describeSubmissionPlan(job), neoecoae$describeSubmissionResult(result));
    }

    @Override
    @Unique
    public void neoecoae$earlySubmitJob(
            ICraftingPlan job,
            ICraftingRequester requestingMachine,
            ICraftingCPU target,
            boolean prioritizePower,
            IActionSource src,
            CallbackInfoReturnable<ICraftingSubmitResult> cir,
            MutableObject<UnsuitableCpus> unsuitableCpusResult
    ) {
        if (NEConfig.ecoCraftSubmissionDebug) {
            NEOECOAE_SUBMISSION_LOGGER.info(
                    "[ECO-CRAFT-SUBMIT] stage=pre-native-selection plan={} target={} unsuitable={}",
                    neoecoae$describeSubmissionPlan(job), neoecoae$describeSubmissionTarget(target),
                    unsuitableCpusResult.getValue());
        }
        if (job.simulation()) {
            neoecoae$traceSubmissionRoute("eco-hook-simulation-rejection", job,
                    CraftingSubmitResult.INCOMPLETE_PLAN);
            cir.setReturnValue(CraftingSubmitResult.INCOMPLETE_PLAN);
            return;
        }
        // Native-safe ECO plans may use supported external CPUs unchanged. Plans requiring
        // ECO's phased/cycle or exact-order runtime must stay on an ECO CPU.
        boolean ecoOwnedPlan = ECOPlanningResultRegistry.isECOOwnedPlan(job);
        if (ecoOwnedPlan && target != null && !(target instanceof ECOCraftingCPU)
                && !cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport.accepts(target, job)) {
            neoecoae$traceSubmissionRoute("eco-owned-plan-rejected-non-eco-cpu", job,
                    CraftingSubmitResult.NO_CPU_FOUND);
            cir.setReturnValue(CraftingSubmitResult.NO_CPU_FOUND);
            return;
        }
        // CPU selection is independent of which planner produced the standard ICraftingPlan.
        // Execution metadata is validated separately by the CPU when it accepts the job.
        if (target instanceof ECOCraftingCPU ecoCpu) {
            ICraftingSubmitResult result = ecoCpu.getCluster().submitJob(this.grid, job, src, requestingMachine);
            neoecoae$traceSubmissionRoute("explicit-eco-cpu", job, result);
            cir.setReturnValue(result);
            return;
        }
        if (target != null) {
            // An ECO cluster advertises one placeholder CPU while it has a free thread. AE2 may select
            // that placeholder as the target, but it is still an ECO-owned submission and must not fall
            // through to the native AE2 CPU path.
            for (var cluster : this.neoecoae$computationClusters) {
                if (cluster.isNetworkRepresentative() && cluster.getFakeCPU() == target && cluster.isActive()) {
                    ICraftingSubmitResult result = cluster.submitJob(this.grid, job, src, requestingMachine);
                    neoecoae$traceSubmissionRoute("explicit-eco-placeholder", job, result);
                    cir.setReturnValue(result);
                    return;
                }
            }
            if (NEConfig.ecoCraftSubmissionDebug) {
                NEOECOAE_SUBMISSION_LOGGER.info(
                        "[ECO-CRAFT-SUBMIT] stage=eco-route route=explicit-non-eco-fallthrough plan={} target={}",
                        neoecoae$describeSubmissionPlan(job), neoecoae$describeSubmissionTarget(target));
            }
            return;
        }

        if (ThunderboltApi.containsTianshuLoop(job.patternTimes().keySet())) {
            return;
        }

        // Run before AE2's null-candidate return, even when the network contains only ECO CPUs.
        var cluster = neoecoae$findSuitableAdvCraftingCPU(job, src, unsuitableCpusResult);
        if (cluster != null) {
            updateList = true;
            ICraftingSubmitResult result = cluster.submitJob(this.grid, job, src, requestingMachine);
            neoecoae$traceSubmissionRoute("automatic-eco-cluster", job, result);
            cir.setReturnValue(result);
        } else if (ecoOwnedPlan && !cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport.supportsPlan(job)) {
            // Runtime-dependent plans cannot fall through when no eligible ECO CPU exists.
            neoecoae$traceSubmissionRoute("eco-owned-plan-no-eco-cpu", job,
                    CraftingSubmitResult.NO_CPU_FOUND);
            cir.setReturnValue(CraftingSubmitResult.NO_CPU_FOUND);
        } else if (NEConfig.ecoCraftSubmissionDebug) {
            NEOECOAE_SUBMISSION_LOGGER.info(
                    "[ECO-CRAFT-SUBMIT] stage=eco-route route=no-eco-candidate-fallthrough plan={} unsuitable={}",
                    neoecoae$describeSubmissionPlan(job), unsuitableCpusResult.getValue());
        }
        // Fall through to other providers and AE2's normal result when ECO has no candidate.
    }

    @Unique
    private NEComputationCluster neoecoae$findSuitableAdvCraftingCPU(
            ICraftingPlan job,
            IActionSource src,
            MutableObject<UnsuitableCpus> unsuitableCpusResult
    ) {
        var validCpusClusters = new ArrayList<NEComputationCluster>(this.neoecoae$computationClusters.size());
        int offline = 0;
        int busy = 0;
        int tooSmall = 0;
        int excluded = 0;

        for (var cluster : this.neoecoae$computationClusters) {
            // A network group is a single pooled unit: only its representative member is considered
            // as a candidate, since submitJob() on any member routes to the same shared network cluster.
            if (!cluster.isNetworkRepresentative()) {
                continue;
            }
            if (!cluster.isActive()) {
                offline++;
                continue;
            }
            if (cluster.getActiveCPUCount() >= cluster.getMaxThreads()) {
                busy++;
                continue;
            }
            if (cluster.getAvailableStorage() < job.bytes()) {
                tooSmall++;
                continue;
            }
            if (!cluster.canBeAutoSelectedFor(src)) {
                excluded++;
                continue;
            }
            validCpusClusters.add(cluster);
        }

        if (validCpusClusters.isEmpty()) {
            if (offline > 0 || busy > 0 || tooSmall > 0 || excluded > 0) {
                var previous = unsuitableCpusResult.getValue();
                unsuitableCpusResult.setValue(previous == null
                        ? new UnsuitableCpus(offline, busy, tooSmall, excluded)
                        : new UnsuitableCpus(previous.offline() + offline, previous.busy() + busy,
                        previous.tooSmall() + tooSmall, previous.excluded() + excluded));
            }
            return null;
        }

        validCpusClusters.sort((a, b) -> neoecoae$compareClusters(a, b, src));

        return cn.dancingsnow.neoecoae.platform.JdkCompat.first(validCpusClusters);
    }

    @Override
    @Unique
    public void neoecoae$earlyGetCpus(
            CallbackInfoReturnable<ImmutableSet<ICraftingCPU>> cir,
            ImmutableSet.Builder<ICraftingCPU> cpus
    ) {
        for (var cluster : this.neoecoae$computationClusters) {
            if (!neoecoae$ownsCluster(cluster)) continue;
            List<ECOCraftingCPU> ecoCpus = cluster.getActiveCPUs();
            for (var cpu : ecoCpus) {
                cpus.add(cpu);
            }
            // Every member of a network group reports the same pooled numbers via its own fake CPU, so
            // only the representative advertises one to avoid inflating the reported free capacity.
            if (cluster.isNetworkRepresentative() && cluster.getActiveCPUCount() < cluster.getMaxThreads()) {
                cpus.add(cluster.getFakeCPU());
            }
        }
    }

    // Include other CPU addons' return injections, even when they cancel or use the original local value.
    @WrapMethod(method = "getRequestedAmount")
    private long onGetRequestedAmount(AEKey what, Operation<Long> original) {
        long requested = original.call(what);
        for (var cluster : this.neoecoae$computationClusters) {
            for (var cpu : cluster.getActiveCPUs()) {
                requested += cpu.getLogic().getWaitingFor(what);
            }
        }
        return requested;
    }

    @Inject(method = "hasCpu", at = @At("HEAD"), cancellable = true)
    private void onHasCpu(ICraftingCPU cpu, CallbackInfoReturnable<Boolean> cir) {
        for (var cluster : this.neoecoae$computationClusters) {
            if (!neoecoae$ownsCluster(cluster)) continue;
            for (var activeCpu : cluster.getActiveCPUs()) {
                if (activeCpu == cpu) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            // getCpus() also advertises the placeholder CPU of a cluster with a free thread, so hasCpu
            // has to recognise it or that entry can never be selected as a crafting target.
            if (cluster.isNetworkRepresentative()
                    && cluster.getActiveCPUCount() < cluster.getMaxThreads()
                    && cluster.getFakeCPU() == cpu) {
                cir.setReturnValue(true);
                return;
            }
        }
    }
}
