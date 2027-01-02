package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.crafting.UnsuitableCpus;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.computation.ComputationCapabilitySnapshot;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpuLogic;
import cn.dancingsnow.neoecoae.computation.engine.plan.Ae2CraftingPlannerBridge;
import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Integrates formed {@link EcoComputationSystemBlockEntity} hosts and their {@link EcoCraftingCpu}
 * execution threads into AE2's {@link CraftingService} as first-class crafting CPUs.
 */
@Mixin(CraftingService.class)
public abstract class CraftingServiceMixin {
    @Unique
    private static final Comparator<EcoComputationSystemBlockEntity> ECO_FAST_FIRST =
        Comparator.<EcoComputationSystemBlockEntity>comparingInt(EcoComputationSystemBlockEntity::pooledCoProcessors)
            .reversed()
            .thenComparingLong(EcoComputationSystemBlockEntity::pooledAvailableStorage);

    @Shadow
    @Final
    private static ExecutorService CRAFTING_POOL;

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
    public abstract void addLink(CraftingLink link);

    @Unique
    private final Set<EcoComputationSystemBlockEntity> neoecoae$computationHosts = new HashSet<>();

    @Inject(method = "updateCPUClusters", at = @At("TAIL"))
    private void neoecoae$updateComputationHosts(CallbackInfo ci) {
        neoecoae$computationHosts.clear();
        for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            neoecoae$computationHosts.add(host);
            for (EcoCraftingCpu cpu : host.localActiveCpus()) {
                ICraftingLink link = cpu.logic().lastLink();
                if (link instanceof CraftingLink craftingLink) {
                    this.addLink(craftingLink);
                }
            }
        }
    }

    @Inject(method = "addNode", at = @At("TAIL"))
    private void neoecoae$onAddNode(IGridNode gridNode, @Nullable CompoundTag savedData, CallbackInfo ci) {
        if (gridNode.getOwner() instanceof EcoComputationSystemBlockEntity) {
            this.updateList = true;
        }
    }

    @Inject(method = "removeNode", at = @At("TAIL"))
    private void neoecoae$onRemoveNode(IGridNode gridNode, CallbackInfo ci) {
        if (gridNode.getOwner() instanceof EcoComputationSystemBlockEntity) {
            this.updateList = true;
        }
    }

    @Inject(
        method = "onServerEndTick",
        at = @At(
            value = "FIELD",
            target = "Lappeng/me/service/CraftingService;lastProcessedCraftingLogicChangeTick:J",
            opcode = Opcodes.GETFIELD,
            ordinal = 0
        )
    )
    private void neoecoae$tickEcoCpus(CallbackInfo ci) {
        long latest = 0L;
        CraftingService self = (CraftingService) (Object) this;
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            for (EcoCraftingCpu cpu : List.copyOf(host.localActiveCpus())) {
                cpu.logic().tickCraftingLogic(this.energyGrid, self);
                latest = Math.max(latest, cpu.logic().lastModifiedOnTick());
            }
            host.pruneInactiveCpus();
        }
        if (latest > this.lastProcessedCraftingLogicChangeTick) {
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
    private void neoecoae$collectEcoWaitingFor(CallbackInfo ci) {
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            for (EcoCraftingCpu cpu : host.localActiveCpus()) {
                cpu.logic().getAllWaitingFor(this.currentlyCrafting);
            }
        }
    }

    @WrapMethod(method = "insertIntoCpus")
    private long neoecoae$insertIntoEcoCpus(AEKey what, long amount, Actionable type, Operation<Long> original) {
        if (EcoCraftingCpuLogic.isBypassingCpuInterception()) {
            return 0L;
        }
        long inserted = original.call(what, amount, type);
        if (neoecoae$computationHosts.isEmpty() || inserted >= amount) {
            return inserted;
        }
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            for (EcoCraftingCpu cpu : host.localActiveCpus()) {
                inserted += cpu.logic().insert(what, amount - inserted, type);
                if (inserted >= amount) {
                    return inserted;
                }
            }
        }
        return inserted;
    }

    @WrapMethod(method = "getCpus")
    private ImmutableSet<ICraftingCPU> neoecoae$appendEcoCpus(Operation<ImmutableSet<ICraftingCPU>> original) {
        ImmutableSet<ICraftingCPU> base = original.call();
        if (neoecoae$computationHosts.isEmpty()) {
            return base;
        }
        ImmutableSet.Builder<ICraftingCPU> builder = ImmutableSet.builder();
        builder.addAll(base);
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            for (EcoCraftingCpu cpu : host.localActiveCpus()) {
                builder.add(cpu);
            }
            ComputationCapabilitySnapshot cap = host.capabilitySnapshot();
            if (host.isNetworkRepresentative() && cap.activeThreads() < cap.maxThreads()) {
                builder.add(host.placeholderCpu());
            }
        }
        return builder.build();
    }

    @WrapMethod(method = "getRequestedAmount")
    private long neoecoae$addEcoRequestedAmount(AEKey what, Operation<Long> original) {
        long requested = original.call(what);
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            for (EcoCraftingCpu cpu : host.localActiveCpus()) {
                requested += cpu.logic().getWaitingFor(what);
            }
        }
        return requested;
    }

    @Inject(method = "hasCpu", at = @At("HEAD"), cancellable = true)
    private void neoecoae$hasEcoCpu(ICraftingCPU cpu, CallbackInfoReturnable<Boolean> cir) {
        if (!(cpu instanceof EcoCraftingCpu ecoCpu)) {
            return;
        }
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host)) {
                continue;
            }
            for (EcoCraftingCpu active : host.localActiveCpus()) {
                if (active == ecoCpu) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            ComputationCapabilitySnapshot cap = host.capabilitySnapshot();
            if (host.isNetworkRepresentative()
                && cap.activeThreads() < cap.maxThreads()
                && host.placeholderCpu() == ecoCpu) {
                cir.setReturnValue(true);
                return;
            }
        }
    }

    @WrapMethod(method = "beginCraftingCalculation")
    private Future<ICraftingPlan> neoecoae$beginEcoCraftingCalculation(
        Level level,
        ICraftingSimulationRequester simRequester,
        AEKey what,
        long amount,
        CalculationStrategy strategy,
        Operation<Future<ICraftingPlan>> original
    ) {
        if (level == null || simRequester == null || what == null || amount <= 0L) {
            return original.call(level, simRequester, what, amount, strategy);
        }
        EcoComputationSystemBlockEntity plannerHost = neoecoae$findFastPlannerHost();
        if (plannerHost == null) {
            return original.call(level, simRequester, what, amount, strategy);
        }
        Ae2CraftingPlannerBridge.PlanningSnapshot snapshot = Ae2CraftingPlannerBridge.captureSnapshot(
            level,
            this.grid,
            simRequester,
            what,
            amount,
            strategy,
            plannerHost.allowSubstitutions(),
            plannerHost.cyclePlanningEnabled()
        );
        return CRAFTING_POOL.submit(() -> Ae2CraftingPlannerBridge.solve(snapshot));
    }

    @Unique
    private @Nullable EcoComputationSystemBlockEntity neoecoae$findFastPlannerHost() {
        EcoComputationSystemBlockEntity best = null;
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host) || !host.isNetworkRepresentative() || !host.isCpuHostActive()) {
                continue;
            }
            if (!host.fastPlannerEnabled()) {
                continue;
            }
            if (best == null || ECO_FAST_FIRST.compare(host, best) < 0) {
                best = host;
            }
        }
        return best;
    }

    @WrapMethod(method = "submitJob")
    private ICraftingSubmitResult neoecoae$submitToEcoCpu(
        ICraftingPlan job,
        @Nullable ICraftingRequester requestingMachine,
        @Nullable ICraftingCPU target,
        boolean prioritizePower,
        IActionSource src,
        Operation<ICraftingSubmitResult> original
    ) {
        if (job.simulation()) {
            return CraftingSubmitResult.INCOMPLETE_PLAN;
        }
        if (target instanceof EcoCraftingCpu ecoCpu) {
            this.updateList = true;
            return ecoCpu.host().submitJobToHost(this.grid, job, src, requestingMachine);
        }
        if (target != null) {
            return original.call(job, requestingMachine, target, prioritizePower, src);
        }

        // Automatic CPU selection: evaluate eligible ECO Computation Hosts first
        EcoComputationSystemBlockEntity bestHost = neoecoae$findBestEcoHost(job, src);
        if (bestHost != null) {
            this.updateList = true;
            return bestHost.submitJobToHost(this.grid, job, src, requestingMachine);
        }

        // Fall back to AE2 native CPUs
        ICraftingSubmitResult nativeResult = original.call(job, requestingMachine, null, prioritizePower, src);
        if (nativeResult.successful() || neoecoae$computationHosts.isEmpty()) {
            return nativeResult;
        }
        UnsuitableCpus ecoReasons = neoecoae$collectEcoUnsuitable(job, src);
        if (ecoReasons != null && nativeResult.errorDetail() instanceof UnsuitableCpus nativeReasons) {
            return CraftingSubmitResult.noSuitableCpu(new UnsuitableCpus(
                nativeReasons.offline() + ecoReasons.offline(),
                nativeReasons.busy() + ecoReasons.busy(),
                nativeReasons.tooSmall() + ecoReasons.tooSmall(),
                nativeReasons.excluded() + ecoReasons.excluded()
            ));
        }
        if (ecoReasons != null && nativeResult == CraftingSubmitResult.NO_CPU_FOUND) {
            return CraftingSubmitResult.noSuitableCpu(ecoReasons);
        }
        return nativeResult;
    }

    @Unique
    private @Nullable EcoComputationSystemBlockEntity neoecoae$findBestEcoHost(ICraftingPlan job, IActionSource src) {
        List<EcoComputationSystemBlockEntity> candidates = new ArrayList<>();
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host) || !host.isNetworkRepresentative()) {
                continue;
            }
            if (!host.isCpuHostActive()) {
                continue;
            }
            ComputationCapabilitySnapshot cap = host.capabilitySnapshot();
            if (cap.activeThreads() >= cap.maxThreads() || cap.availableBytes() < job.bytes()) {
                continue;
            }
            if (!host.canBeAutoSelectedFor(src)) {
                continue;
            }
            candidates.add(host);
        }
        if (candidates.isEmpty()) {
            return null;
        }
        candidates.sort((a, b) -> {
            boolean prefA = a.isPreferredFor(src);
            boolean prefB = b.isPreferredFor(src);
            if (prefA != prefB) {
                return Boolean.compare(prefB, prefA);
            }
            return ECO_FAST_FIRST.compare(a, b);
        });
        return candidates.getFirst();
    }

    @Unique
    private @Nullable UnsuitableCpus neoecoae$collectEcoUnsuitable(ICraftingPlan job, IActionSource src) {
        int offline = 0;
        int busy = 0;
        int tooSmall = 0;
        int excluded = 0;
        for (EcoComputationSystemBlockEntity host : neoecoae$computationHosts) {
            if (!neoecoae$ownsHost(host) || !host.isNetworkRepresentative()) {
                continue;
            }
            if (!host.isCpuHostActive()) {
                offline++;
                continue;
            }
            ComputationCapabilitySnapshot cap = host.capabilitySnapshot();
            if (cap.activeThreads() >= cap.maxThreads()) {
                busy++;
                continue;
            }
            if (cap.availableBytes() < job.bytes()) {
                tooSmall++;
                continue;
            }
            if (!host.canBeAutoSelectedFor(src)) {
                excluded++;
            }
        }
        if (offline == 0 && busy == 0 && tooSmall == 0 && excluded == 0) {
            return null;
        }
        return new UnsuitableCpus(offline, busy, tooSmall, excluded);
    }

    @Unique
    private boolean neoecoae$ownsHost(EcoComputationSystemBlockEntity host) {
        if (host.isRemoved() || !host.isMultiblockFormed()) {
            return false;
        }
        IGrid hostGrid = host.hostGrid();
        return hostGrid != null && hostGrid.getCraftingService() == (Object) this;
    }
}
