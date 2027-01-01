package cn.dancingsnow.neoecoae.mixins.ae2.menu;

import appeng.api.config.Actionable;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.ISubMenuHost;
import appeng.core.sync.packets.CraftConfirmPlanPacket;
import appeng.core.sync.packets.GuiDataSyncPacket;
import appeng.core.sync.network.NetworkHandler;
import appeng.menu.guisync.GuiSync;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.me.crafting.CraftingPlanSummary;
import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCraftConfirmMenuMode;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport;
import cn.dancingsnow.neoecoae.integration.gregtech.GTLCraftingReservation;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi;
import cn.dancingsnow.neoecoae.command.CraftingPlanExport;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ECOPlanningService;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningStageLogger;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingServiceDiagnostics;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCycleItemList;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlanningResultRegistry;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ECOPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.PlanningStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlannerDiagnostic;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshotFactory;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.platform.mixin.CraftConfirmPlanningBridge;
import cn.dancingsnow.neoecoae.platform.mixin.RouteCraftingPlanning;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.CraftingPlanSummaryAccessor;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.CraftingPlanSummaryEntryAccessor;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.AEBaseMenuAccessor;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Future;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import cn.dancingsnow.neoecoae.grid.NEMachineLookup;

// Intercept calculation calls from native and addon-merged planning entry points.
@Mixin(value = CraftConfirmMenu.class, priority = 1100, remap = false)
public class CraftConfirmMenuMixin implements ECOCraftConfirmMenuMode, CraftConfirmPlanningBridge {
    @Unique
    private static final Logger NEOECOAE_LOGGER = LoggerFactory.getLogger("neoecoae");

    // Reserve 12000..12019 for this menu's ECO fields. AE2 requires unique IDs across every
    // merged field; keep our diagnostics separate from addons using the common low ID range.
    @Unique
    @GuiSync(12000)
    private boolean neoecoae$showFastPlannerReport;

    @Unique
    @GuiSync(12005)
    private boolean neoecoae$ecoPlannerAvailable;

    @Unique
    @GuiSync(12006)
    private boolean neoecoae$ecoReportReady;

    @Unique
    @GuiSync(12003)
    private boolean neoecoae$cyclePlanningEnabled;

    @Unique
    @GuiSync(12001)
    private long neoecoae$calculationNanos;

    @Unique
    @GuiSync(12004)
    private String neoecoae$theoreticalBytes = "0";

    /** Zero means absent; otherwise this is {@code PlanningStatus.ordinal() + 1}. */
    @Unique
    @GuiSync(12002)
    private int neoecoae$planningStatusCode;

    @Unique
    public ECOCycleItemList neoecoae$cycleItems = ECOCycleItemList.EMPTY;

    @Unique
    public CraftingGraphSnapshot neoecoae$craftingGraph = CraftingGraphSnapshot.EMPTY;

    /** Server-side result paired with the plan whose confirmation page the player actually saw. */
    @Unique
    private @Nullable ECOPlanningResult neoecoae$confirmedPlanningResult;
    @Unique private ECOPlannerOptions neoecoae$originalOptions;
    @Unique @GuiSync(12018) private boolean neoecoae$liteCraftingMode;

    @Override public boolean neoecoae$isLiteCraftingMode() { return neoecoae$liteCraftingMode; }
    @Unique @GuiSync(12007) private boolean neoecoae$bigOrderCpu;
    @Unique @GuiSync(12008) private String neoecoae$planningDiagnostic = "";
    @Unique @GuiSync(12010) private int neoecoae$selectedCpuTier;
    @Unique @GuiSync(12011) private boolean neoecoae$selectedCpuEco;

    @Unique @GuiSync(12009) private long neoecoae$diagnosticsVersion;
    @Unique private long neoecoae$receivedDiagnosticsVersion = -1;
    @Unique private long neoecoae$receivedGraphVersion = -1;
    @Unique private CraftingGraphSnapshot neoecoae$sentGraph;
    @Unique private ECOCycleItemList neoecoae$sentCycles;
    @Unique private boolean neoecoae$graphPending;
    /** 1: material report failed; 2: optional full graph failed after the material report. */
    @Unique @GuiSync(12015) private int neoecoae$reportSyncFailure;
    @Unique private long neoecoae$startButtonAttemptStartedNanos;
    @Unique private @Nullable ECOPlanningService.Request neoecoae$planningRequest;
    @Unique private @Nullable CalculationStrategy neoecoae$externalStrategy;
    @Unique private long neoecoae$externalAmount;
    @Unique private final java.util.Map<Long, ICraftingPlan> neoecoae$displayedPlans = new LinkedHashMap<>();
    @Unique @GuiSync(12012) private int neoecoae$optimizationState;
    @Unique @GuiSync(12013) private boolean neoecoae$exactPlanReady;
    @Unique @GuiSync(12014) private boolean neoecoae$provenInfeasible;
    @Unique @GuiSync(12016) private boolean neoecoae$hasByteEstimate;
    @Unique @GuiSync(12017) private boolean neoecoae$completeByteEstimate;
    @Unique @GuiSync(12019) private String neoecoae$planRejection = "";
    @Unique @GuiSync(12020) private boolean neoecoae$thunderboltGraph;
    @Unique @GuiSync(12021) private boolean neoecoae$allRoutesExceedAe2Bytes;
    @Unique @GuiSync(12022) private String neoecoae$supplyShortfall = "";
    @Unique private ECOPlanningResult neoecoae$supplyRetryPlan;

    @Override public String neoecoae$getSupplyShortfall() { return neoecoae$supplyShortfall; }

    @Override public boolean neoecoae$isThunderboltGraph() { return neoecoae$thunderboltGraph; }
    @Unique private @Nullable ICraftingPlan neoecoae$cpuCheckedPlan;
    @Unique private boolean neoecoae$cpuCheckOwned;
    @Unique private boolean neoecoae$cpuCheckSupportsExternal;

    @Override public int neoecoae$getOptimizationState() { return neoecoae$optimizationState; }
    @Override public boolean neoecoae$exactPlanReady() { return neoecoae$exactPlanReady; }
    @Override public boolean neoecoae$allRoutesExceedAe2Bytes() { return neoecoae$allRoutesExceedAe2Bytes; }
    @Override public boolean neoecoae$provenInfeasible() { return neoecoae$provenInfeasible; }
    @Override public boolean neoecoae$hasByteEstimate() { return neoecoae$hasByteEstimate; }
    @Override public boolean neoecoae$hasCompleteByteEstimate() { return neoecoae$completeByteEstimate; }
    @Override public long neoecoae$getDisplayedPlanRevision() {
        return neoecoae$receivedDiagnosticsVersion;
    }

    @Override public String neoecoae$getPlanRejection() { return neoecoae$planRejection; }

    @Override public boolean neoecoae$lockDisplayedPlan(long revision) {
        if (revision < 0 && !neoecoae$ownsPlan(result)) return true;
        ICraftingPlan displayed = neoecoae$displayedPlans.get(revision);
        if (displayed == null || result == null) {
            neoecoae$rejectPreview("plan_changed");
            return false;
        }
        if (displayed != result) {
            result = displayed;
            neoecoae$applyPlannerDiagnostics(result);
            var grid = getGrid();
            var source = getActionSrc();
            plan = neoecoae$recheckStoredAmounts(grid, source, result, CraftingPlanSummary.fromJob(grid, source, result));
        }
        return true;
    }

    @Unique private void neoecoae$stopOptimization() {
        if (neoecoae$planningRequest != null) neoecoae$planningRequest.cancel(true);
        neoecoae$optimizationState = 0;
    }

    @Inject(method = "clearError", at = @At("HEAD"))
    private void neoecoae$clearPlanRejection(CallbackInfo ci) {
        neoecoae$planRejection = "";
        neoecoae$supplyShortfall = "";
    }

    @Unique private void neoecoae$rejectPreview(String reason) {
        var menu = (CraftConfirmMenu) (Object) this;
        menu.setAutoStart(false);
        neoecoae$planRejection = "gui.neoecoae.craft_error." + reason;
        menu.submitError = new CraftConfirmMenu.SyncableSubmitResult(
            appeng.crafting.execution.CraftingSubmitResult.INCOMPLETE_PLAN);
        if (menu.getPlayer() instanceof ServerPlayer player) {
            var dataSync = ((AEBaseMenuAccessor) menu).neoecoae$getDataSync();
            NetworkHandler.instance().sendTo(new GuiDataSyncPacket(menu.containerId, dataSync::writeFull), player);
        }
    }

    @Inject(method = {"broadcastChanges()V", "m_38946_()V"}, at = @At("HEAD"))
    private void neoecoae$updatePlanningState(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (!(menu.getPlayer() instanceof ServerPlayer player) || neoecoae$planningRequest == null) return;
        if (player.containerMenu != menu || getGrid() == null) {
            neoecoae$stopOptimization();
            return;
        }
        neoecoae$optimizationState = neoecoae$planningRequest.searchState();
        if (job == neoecoae$planningRequest && neoecoae$optimizationState == ECOPlanningService.Request.REJECTED) {
            // AE2 would call job.get(), print the exception and invalidate the menu. Offer a replan instead.
            job = null;
            neoecoae$planningRequest = null;
            neoecoae$rejectPreview("planner_busy");
        }
    }

    @Inject(method = {"removed(Lnet/minecraft/world/entity/player/Player;)V",
        "m_6877_(Lnet/minecraft/world/entity/player/Player;)V"}, at = @At("HEAD"))
    private void neoecoae$cancelClosedPlanning(net.minecraft.world.entity.player.Player player, CallbackInfo ci) {
        neoecoae$stopOptimization();
        neoecoae$planningRequest = null;
        neoecoae$cpuCheckedPlan = null;
        neoecoae$displayedPlans.clear();
    }

    @Inject(method = "startJob*", at = @At("HEAD"), cancellable = true)
    private void neoecoae$freezeSubmittedPreview(CallbackInfo ci) {
        if (((CraftConfirmMenu) (Object) this).isClientSide()) {
            return;
        }
        // A start packet can arrive in the same tick as the CPU selection.
        if ((result == null && job != null && job == neoecoae$planningRequest)
                || neoecoae$replanThunderboltLoop()) {
            ci.cancel();
            return;
        }
        neoecoae$stopOptimization();
    }

    @Override public boolean neoecoae$diagnosticsReady() {
        return !((CraftConfirmMenu) (Object) this).isClientSide()
            || neoecoae$receivedDiagnosticsVersion == neoecoae$diagnosticsVersion;
    }

    @Override public void neoecoae$setDiagnostics(long version, CraftingGraphSnapshot graph, ECOCycleItemList cycles) {
        if (version < neoecoae$receivedDiagnosticsVersion) return;
        neoecoae$receivedDiagnosticsVersion = version;
        neoecoae$receivedGraphVersion = version;
        neoecoae$craftingGraph = graph;
        neoecoae$cycleItems = cycles;
    }

    @Override public void neoecoae$setMaterialReport(long version, CraftingGraphSnapshot report, ECOCycleItemList cycles) {
        if (version <= neoecoae$receivedDiagnosticsVersion) return;
        neoecoae$receivedDiagnosticsVersion = version;
        neoecoae$craftingGraph = report;
        neoecoae$cycleItems = cycles;
    }

    @Override public boolean neoecoae$graphReady() {
        return !((CraftConfirmMenu) (Object) this).isClientSide()
            || neoecoae$receivedGraphVersion == neoecoae$diagnosticsVersion;
    }

    @Override public int neoecoae$getReportSyncFailure() { return neoecoae$reportSyncFailure; }

    @Inject(method = {"broadcastChanges()V", "m_38946_()V"}, at = @At("TAIL"))
    private void neoecoae$sendDiagnostics(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (!(menu.getPlayer() instanceof ServerPlayer player) || player.containerMenu != menu) return;
        if (result == null && neoecoae$thunderboltGraph) {
            neoecoae$thunderboltGraph = false;
            neoecoae$craftingGraph = CraftingGraphSnapshot.EMPTY;
        }
        if (neoecoae$sentGraph == neoecoae$craftingGraph && neoecoae$sentCycles == neoecoae$cycleItems) {
            if (neoecoae$graphPending && !cn.dancingsnow.neoecoae.network.MenuDataTransport.busy(player,
                    cn.dancingsnow.neoecoae.network.MenuDataTransport.Channel.GRAPH)) {
                neoecoae$sendReport(player, true);
            }
            return;
        }
        neoecoae$diagnosticsVersion++;
        neoecoae$reportSyncFailure = 0;
        if (result != null && !neoecoae$thunderboltGraph) {
            neoecoae$displayedPlans.put(neoecoae$diagnosticsVersion, result);
            while (neoecoae$displayedPlans.size() > 8) {
                var versions = neoecoae$displayedPlans.keySet().iterator();
                versions.next();
                versions.remove();
            }
        }
        // A changed plan invalidates the previous stream, even when its first chunks have already arrived.
        cn.dancingsnow.neoecoae.network.MenuDataTransport.cancel(player,
            cn.dancingsnow.neoecoae.network.MenuDataTransport.Channel.GRAPH);
        // AE2 broadcasts fields before collecting the completed job. Flush that same delta synchronizer
        // now, after the native plan packet and before encoding material pages, instead of waiting a tick.
        var dataSync = ((AEBaseMenuAccessor) menu).neoecoae$getDataSync();
        if (dataSync.hasChanges()) {
            NetworkHandler.instance().sendTo(new GuiDataSyncPacket(menu.containerId, dataSync::writeUpdate), player);
        }
        neoecoae$sendReport(player, false);
        neoecoae$sentGraph = neoecoae$craftingGraph;
        neoecoae$sentCycles = neoecoae$cycleItems;
    }

    @Unique
    private void neoecoae$sendReport(ServerPlayer player, boolean followUp) {
        var graph = neoecoae$craftingGraph;
        boolean completeGraph = followUp || (graph.patterns().isEmpty() && graph.edges().isEmpty() && graph.cycleGroups().isEmpty());
        try {
            cn.dancingsnow.neoecoae.network.CraftingReportStream.send(player,
                neoecoae$diagnosticsVersion, completeGraph, completeGraph ? graph : graph.materialReport(), neoecoae$cycleItems);
            neoecoae$graphPending = !completeGraph;
        } catch (RuntimeException error) {
            neoecoae$graphPending = false;
            neoecoae$reportSyncFailure = followUp ? 2 : 1;
            org.slf4j.LoggerFactory.getLogger("neoecoae").error(
                "[craft-confirm] Failed to encode {} for revision {} (materials={}, patterns={}, edges={}, cycles={})",
                followUp ? "crafting graph" : "material report", neoecoae$diagnosticsVersion,
                graph.nodes().size(), graph.patterns().size(), graph.edges().size(), graph.cycleGroups().size(), error);
        }
    }

    @Override public String neoecoae$getPlanningDiagnostic() {
        return neoecoae$planningDiagnostic == null ? "" : neoecoae$planningDiagnostic;
    }

    @Override public boolean neoecoae$bigOrderCpuAvailable() { return neoecoae$bigOrderCpu; }

    @Override public int neoecoae$getSelectedCpuTier() { return neoecoae$selectedCpuTier; }

    @Override public boolean neoecoae$isSelectedCpuEco() { return neoecoae$selectedCpuEco; }

    @Inject(method = "onCPUSelectionChanged", at = @At("TAIL"))
    private void neoecoae$syncSelectedCpuOwnership(CallbackInfo ci) {
        neoecoae$selectedCpuEco = selectedCpu instanceof cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
    }

    @Inject(method = "broadcastChanges", at = @At(value = "INVOKE",
        target = "Lappeng/menu/AEBaseMenu;broadcastChanges()V"), remap = true)
    private void neoecoae$syncBigOrderCpu(CallbackInfo ci) {
        if (((CraftConfirmMenu) (Object) this).isClientSide()) {
            return;
        }
        neoecoae$replanThunderboltLoop();
        var external = cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.bigOrderAdapter(selectedCpu);
        neoecoae$bigOrderCpu = external == null ? neoecoae$resolveBigOrderCpu() != null
            : external.bigOrderAvailable(getGrid(), selectedCpu);
        neoecoae$selectedCpuTier = neoecoae$reportCpuTier();
    }

    @Unique
    private int neoecoae$reportCpuTier() {
        ICraftingCPU cpu = selectedCpu;
        if (cpu == null) {
            cpu = neoecoae$resolveBigOrderCpu();
        }
        if (!(cpu instanceof cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU eco)) return 0;
        return switch (eco.getTier().getTier()) {
            case 1 -> 4;
            case 2 -> 6;
            case 3 -> 9;
            default -> 0;
        };
    }

    @Unique
    private cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU neoecoae$resolveBigOrderCpu() {
        var grid = getGrid();
        if (grid == null) return null;
        if (selectedCpu instanceof cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU eco) {
            return !eco.isBusy() && eco.isActive() && grid.getCraftingService().getCpus().contains(eco) ? eco : null;
        }
        return grid.getCraftingService().getCpus().stream()
                .filter(cpu -> cpu instanceof cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU)
                .map(cpu -> (cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU) cpu)
                .filter(cpu -> !cpu.isBusy() && cpu.isActive()
                    && cpu.getSelectionMode() != appeng.api.config.CpuSelectionMode.MACHINE_ONLY)
                .findFirst().orElse(null);
    }

    @Inject(method = "cpuMatches", at = @At("HEAD"), cancellable = true)
    private void neoecoae$includeSegmentCpu(ICraftingCPU cpu, CallbackInfoReturnable<Boolean> cir) {
        if (neoecoae$confirmedPlanningResult != null
                && cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderAdmission.allows(
                    neoecoae$confirmedPlanningResult.status(), true)) {
            if (cpu instanceof cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU eco) {
                cir.setReturnValue(eco.isActive() && !eco.isBusy());
                return;
            }
            var external = cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.bigOrderAdapter(cpu);
            if (external != null) {
                cir.setReturnValue(external.bigOrderAvailable(getGrid(), cpu));
                return;
            }
        }
        if (neoecoae$incompatibleCpu(cpu, result)) cir.setReturnValue(false);
    }

    @Unique
    private boolean neoecoae$incompatibleCpu(@Nullable ICraftingCPU cpu, @Nullable ICraftingPlan plan) {
        if (cpu == null || cpu instanceof cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU
                || plan == null) return false;
        if (neoecoae$cpuCheckedPlan != plan) {
            neoecoae$cpuCheckOwned = ECOPlanningResultRegistry.isECOOwnedPlan(plan);
            neoecoae$cpuCheckSupportsExternal = neoecoae$cpuCheckOwned && ECOExternalCpuSupport.supportsPlan(plan);
            neoecoae$cpuCheckedPlan = plan;
        }
        return neoecoae$cpuCheckOwned && (!neoecoae$cpuCheckSupportsExternal || !ECOExternalCpuSupport.isSupported(cpu))
            && !cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.accepts(cpu, plan);
    }

    @Override public void neoecoae$startBigOrder(boolean forced, boolean deferSupply) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (menu.isClientSide()) return;
        menu.clearError();
        neoecoae$stopOptimization();
        if (result == null || neoecoae$originalOptions == null) {
            neoecoae$rejectBigOrder(result == null ? "NO_PLAN" : "NO_PLANNER_OPTIONS",
                appeng.crafting.execution.CraftingSubmitResult.INCOMPLETE_PLAN);
            return;
        }
        var exact = neoecoae$resolveOwnedPlanningResult(result);
        if (exact == null || exact != neoecoae$confirmedPlanningResult) {
            neoecoae$rejectBigOrder(exact == null ? "NO_EXACT_RESULT" : "CONFIRMED_RESULT_CHANGED",
                appeng.crafting.execution.CraftingSubmitResult.INCOMPLETE_PLAN);
            return;
        }
        // Exact orders bypass GTL's redirect of AE2's submitJob, including its reservation scope.
        GTLCraftingReservation.withOwner(menu, result, getGrid(),
                () -> neoecoae$submitBigOrder(menu, exact, forced, deferSupply));
    }

    @Unique
    private void neoecoae$submitBigOrder(
            CraftConfirmMenu menu,
            ECOPlanningResult exact,
            boolean forced,
            boolean deferSupply
    ) {
        var external = cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.bigOrderAdapter(selectedCpu);
        if (deferSupply && (!forced || exact != neoecoae$supplyRetryPlan || external != null)) {
            neoecoae$rejectPreview("plan_changed");
            return;
        }
        neoecoae$supplyRetryPlan = null;
        if (external != null) {
            var submission = external.submit(new cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.BigOrderContext(
                getGrid(), selectedCpu, result, exact, neoecoae$originalOptions, forced, getActionSrc()));
            if (!submission.result().successful()) {
                neoecoae$planningDiagnostic = submission.diagnostic();
                neoecoae$rejectBigOrder(submission.diagnostic(), submission.result());
            } else {
                menu.setAutoStart(false);
                result = null;
                neoecoae$confirmedPlanningResult = null;
                neoecoae$planningDiagnostic = "";
                menu.getHost().returnToMainMenu(menu.getPlayer(), menu);
            }
            return;
        }
        boolean waitingForMaterials = cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderAdmission
            .waitsForMaterials(exact, forced);
        if (!waitingForMaterials
                && !cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderAdmission.allows(exact, forced)) {
            if (NEConfig.ecoCraftSubmissionDebug) NEOECOAE_LOGGER.warn(
                "[big-order-submit] Admission denied: container={}, status={}, forced={}, hasPlan={}, components={}, missingNodes={}",
                menu.containerId, exact.status(), forced, exact.plan() != null,
                exact.components().stream().filter(component -> component.status()
                        != cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult.Status.PLANNED
                    && component.status()
                        != cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult.Status.NOT_REQUIRED)
                    .map(component -> component.componentId() + ":" + component.status()).toList(),
                exact.trace().nodes().stream().filter(node -> node.exactMissing().signum() > 0).count());
            neoecoae$rejectBigOrder("ADMISSION_DENIED", appeng.crafting.execution.CraftingSubmitResult.INCOMPLETE_PLAN);
            return;
        }
        var cpu = neoecoae$resolveBigOrderCpu();
        var grid = getGrid();
        if (cpu == null || grid == null) {
            neoecoae$rejectBigOrder(grid == null ? "NO_GRID" : "NO_ELIGIBLE_ECO_CPU",
                grid == null ? appeng.crafting.execution.CraftingSubmitResult.CPU_OFFLINE
                    : appeng.crafting.execution.CraftingSubmitResult.NO_CPU_FOUND);
            return;
        }
        if (!forced) {
            var inventory = cn.dancingsnow.neoecoae.grid.crafting.planner.ECOPlannerInventory.capture(grid);
            for (var entry : exact.exactUsedItems().entrySet()) {
                var key = entry.getKey();
                var required = entry.getValue();
                // Validate the full order; the exact ledger owns deferred inputs beyond long.
                var stored = inventory.amountOf(key);
                var missing = cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderAdmission.shortfall(
                    required, stored, inventory.isUnbounded(key), amount ->
                        grid.getStorageService().getInventory().extract(key, amount,
                            Actionable.SIMULATE, getActionSrc()));
                if (missing.signum() > 0) {
                    if (NEConfig.ecoCraftSubmissionDebug) NEOECOAE_LOGGER.warn("[big-order-submit] Inventory check failed: container={}, key={}, required={}, stored={}, shortfall={}, unbounded={}",
                        menu.containerId, key, required, stored, missing, inventory.isUnbounded(key));
                    neoecoae$supplyRetryPlan = exact;
                    neoecoae$supplyShortfall = missing.toString();
                    neoecoae$rejectBigOrder("MISSING_INGREDIENT",
                        appeng.crafting.execution.CraftingSubmitResult.missingIngredient(
                            new appeng.api.stacks.GenericStack(key, missing.longValueSaturated())));
                    return;
                }
            }
        }
        final ICraftingSubmitResult submitted;
        try {
            NEOECOAE_LOGGER.info("[big-order-submit] Submitting to CPU: container={}, output={}, forced={}, deferSupply={}, waitingForMaterials={}, cpu={}",
                menu.containerId, result.finalOutput(), forced, deferSupply, waitingForMaterials, neoecoae$describeCpu(cpu));
            if (waitingForMaterials) {
                // A missing cycle has no executable schedule. Publish a persistent parent and let
                // its planner create complete children after stock (including startup seeds) arrives.
                var request = cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderRequest
                    .fromPlanningResult(exact, true, neoecoae$originalOptions);
                submitted = request.submit(carrier ->
                    cpu.getCluster().submitJob(grid, carrier, getActionSrc(), null));
            } else {
                var admission = deferSupply
                    ? cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.ECOExactCraftingPlan.withDeferredSupply(exact)
                    : forced
                    ? new cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.ECOExactCraftingPlan(exact, true)
                    : exact.exactPlan();
                if (admission == null) throw new IllegalArgumentException(exact.exactPlanError());
                submitted = cpu.getCluster().submitJob(grid, admission, getActionSrc(), null);
            }
        } catch (RuntimeException invalid) {
            if (NEConfig.ecoCraftSubmissionDebug) NEOECOAE_LOGGER.warn("[big-order-submit] Exact order rejected", invalid);
            neoecoae$rejectBigOrder("EXACT_ORDER_INVALID",
                appeng.crafting.execution.CraftingSubmitResult.INCOMPLETE_PLAN);
            return;
        }
        menu.setAutoStart(false);
        if (submitted.successful()) {
            NEOECOAE_LOGGER.info("[big-order-submit] Accepted: container={}, output={}", menu.containerId, result.finalOutput());
            result = null;
            neoecoae$confirmedPlanningResult = null;
            menu.getHost().returnToMainMenu(menu.getPlayer(), menu);
        } else {
            if (!forced && submitted.errorCode() == appeng.api.networking.crafting.CraftingSubmitErrorCode.MISSING_INGREDIENT
                    && submitted.errorDetail() instanceof appeng.api.stacks.GenericStack missing) {
                neoecoae$supplyRetryPlan = exact;
                neoecoae$supplyShortfall = Long.toString(missing.amount());
            }
            neoecoae$rejectBigOrder("CPU_SUBMISSION_FAILED", submitted);
        }
    }

    @Unique
    private void neoecoae$rejectBigOrder(String reason, ICraftingSubmitResult failure) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (cn.dancingsnow.neoecoae.api.me.ECOExternalCrafting.bigOrderAdapter(selectedCpu) != null) {
            neoecoae$planningDiagnostic = reason;
        }
        menu.setAutoStart(false);
        menu.submitError = new CraftConfirmMenu.SyncableSubmitResult(failure);
        if (NEConfig.ecoCraftSubmissionDebug) NEOECOAE_LOGGER.warn(
            "[big-order-submit] Rejected: reason={}, container={}, output={}, status={}, selectedCpu={}, error={}, detail={}",
            reason, menu.containerId, result == null ? null : result.finalOutput(), neoecoae$getPlanningStatus(),
            neoecoae$describeCpu(selectedCpu), failure.errorCode(), failure.errorDetail());
    }

    @Unique
    private String neoecoae$lastStartDiagnostic;
    @Unique private long neoecoae$nextStartDiagnosticTick;

    @Shadow
    private ICraftingPlan result;

    @Shadow
    private Future<ICraftingPlan> job;

    @Shadow
    private CraftingPlanSummary plan;

    @Shadow
    private @Nullable ICraftingCPU selectedCpu;

    @Shadow
    public boolean noCPU;

    @Shadow
    private IGrid getGrid() {
        throw new AssertionError();
    }

    @Shadow
    private IActionSource getActionSrc() {
        throw new AssertionError();
    }


    @Inject(method = "<init>", at = @At("RETURN"))
    private void captureFastPlannerMode(int id, Inventory inventory, ISubMenuHost host, CallbackInfo ci) {
        if (inventory.player.level().isClientSide() || !(host instanceof IActionHost actionHost)) {
            return;
        }
        var node = actionHost.getActionableNode();
        ECOCraftingNetworkSettings settings = ECOCraftingNetworkSettings.of(node == null ? null : node.getGrid());
        neoecoae$ecoPlannerAvailable = settings != null
            && settings.neoecoae$isFastPlannerEnabled()
            && settings.neoecoae$hasComputationHost(getActionSrc());
        neoecoae$showFastPlannerReport = false;
        neoecoae$ecoReportReady = false;
        neoecoae$cyclePlanningEnabled = settings != null && settings.neoecoae$isCyclePlanningEnabled();
    }

    @Inject(method = "planJob", at = @At("HEAD"), require = 1)
    private void neoecoae$resetNativePlannerDiagnostics(CallbackInfoReturnable<Boolean> cir) {
        resetPlannerDiagnostics();
    }

    @Inject(
            method = {
                    "appliedenhancements$planLong",
                    "appliedenhancements$planRequested",
                    "appliedenhancements$planExact"
            },
            at = @At("HEAD"),
            require = 0
    )
    private void neoecoae$resetExtendedPlannerDiagnostics(CallbackInfoReturnable<Boolean> cir) {
        resetPlannerDiagnostics();
    }

    @Unique
    private void resetPlannerDiagnostics() {
        neoecoae$externalStrategy = null;
        neoecoae$supplyRetryPlan = null;
        neoecoae$supplyShortfall = "";
        neoecoae$thunderboltGraph = false;
        neoecoae$stopOptimization();
        neoecoae$planningRequest = null;
        neoecoae$cpuCheckedPlan = null;
        neoecoae$displayedPlans.clear();
        neoecoae$exactPlanReady = false;
        neoecoae$provenInfeasible = false;
        neoecoae$allRoutesExceedAe2Bytes = false;
        neoecoae$planningDiagnostic = "";
        neoecoae$showFastPlannerReport = false;
        neoecoae$ecoReportReady = false;
        neoecoae$calculationNanos = 0;
        neoecoae$theoreticalBytes = "0";
        neoecoae$hasByteEstimate = false;
        neoecoae$completeByteEstimate = false;
        neoecoae$planningStatusCode = 0;
        neoecoae$cycleItems = ECOCycleItemList.EMPTY;
        neoecoae$craftingGraph = CraftingGraphSnapshot.EMPTY;
        neoecoae$confirmedPlanningResult = null;
        neoecoae$originalOptions = null;
        neoecoae$liteCraftingMode = false;
        neoecoae$lastStartDiagnostic = null;
        neoecoae$nextStartDiagnosticTick = 0;
    }

    @RouteCraftingPlanning(at = @At(value = "INVOKE",
        target = "Lappeng/api/networking/crafting/ICraftingService;beginCraftingCalculation(Lnet/minecraft/world/level/Level;Lappeng/api/networking/crafting/ICraftingSimulationRequester;Lappeng/api/stacks/AEKey;JLappeng/api/networking/crafting/CalculationStrategy;)Ljava/util/concurrent/Future;"))
    private Future<ICraftingPlan> neoecoae$routeInterfacePlanning(ICraftingService service, Level level,
            ICraftingSimulationRequester requester, AEKey what, long amount, CalculationStrategy strategy) {
        return CraftConfirmPlanningBridge.routePlanningRequest(service, level, requester, what, amount, strategy, this);
    }

    @RouteCraftingPlanning(require = 0, at = @At(value = "INVOKE",
        target = "Lappeng/me/service/CraftingService;beginCraftingCalculation(Lnet/minecraft/world/level/Level;Lappeng/api/networking/crafting/ICraftingSimulationRequester;Lappeng/api/stacks/AEKey;JLappeng/api/networking/crafting/CalculationStrategy;)Ljava/util/concurrent/Future;"))
    private Future<ICraftingPlan> neoecoae$routeConcretePlanning(CraftingService service, Level level,
            ICraftingSimulationRequester requester, AEKey what, long amount, CalculationStrategy strategy) {
        return CraftConfirmPlanningBridge.routePlanningRequest(service, level, requester, what, amount, strategy, this);
    }

    /**
     * Routes an enabled ECO confirmation request to its own planner. Passing only a requester marker through
     * the normal service lets another planner consume the request before ECO ever creates a result or report.
     * Disabled requests retain the original service path.
     */
    @Override
    @Unique
    public Future<ICraftingPlan> neoecoae$routeEcoPlanningRequest(
            ICraftingService service,
            Level level,
            ICraftingSimulationRequester requester,
            AEKey what,
            long amount,
            CalculationStrategy strategy) {
        resetPlannerDiagnostics();
        ECOCraftingNetworkSettings settings = service instanceof ECOCraftingNetworkSettings ecoSettings
            ? ecoSettings
            : null;
        boolean fastPlannerEnabled = settings != null && settings.neoecoae$isFastPlannerEnabled();
        boolean hasComputationHost = settings != null
            && settings.neoecoae$hasComputationHost(requester.getActionSource());
        boolean useEco = fastPlannerEnabled && hasComputationHost;
        neoecoae$ecoPlannerAvailable = useEco;
        String routeReason = settings == null
            ? "CRAFTING_SERVICE_HAS_NO_ECO_SETTINGS"
            : !fastPlannerEnabled
                ? (hasComputationHost ? "FAST_PLANNER_DISABLED" : "FAST_PLANNER_DISABLED_AND_NO_ELIGIBLE_HOST")
                : !hasComputationHost
                    ? (settings.neoecoae$hasComputationHost()
                        ? "NO_HOST_ACCEPTS_REQUEST_SOURCE" : "NO_FORMED_ONLINE_COMPUTATION_HOST")
                    : "ELIGIBLE";
        ECOPlanningStageLogger.logRoute(NEConfig.ecoPlanningStageDebug,
            useEco ? "ECO_FAST" : "AE2_NATIVE", routeReason, what, amount);
        if (NEConfig.ecoCraftSubmissionDebug) {
            neoecoae$logEcoScreenRouting(settings, fastPlannerEnabled, hasComputationHost, useEco, what, amount);
        }
        if (useEco) {
            return neoecoae$beginEcoPlan(level, getGrid(), requester.getActionSource(), what, amount, strategy, settings);
        }
        neoecoae$externalStrategy = strategy;
        neoecoae$externalAmount = amount;
        return service.beginCraftingCalculation(level, requester, what, amount, strategy);
    }

    @Unique
    private boolean neoecoae$replanThunderboltLoop() {
        if (!(selectedCpu instanceof ECOCraftingCPU) || neoecoae$externalStrategy == null
                || !ThunderboltApi.isLoopPlan(result)) {
            return false;
        }
        var grid = getGrid();
        if (grid == null) {
            return false;
        }

        // Only the original CPU owns the loop's private seeds. Rebuild the request against current grid stock.
        var menu = (CraftConfirmMenu) (Object) this;
        var what = result.finalOutput().what();
        var strategy = neoecoae$externalStrategy;
        menu.setAutoStart(false);
        menu.clearError();
        resetPlannerDiagnostics();
        result = null;
        plan = null;
        neoecoae$ecoPlannerAvailable = true;
        job = neoecoae$beginEcoPlan(
                menu.getLevel(), grid, getActionSrc(),
                what, neoecoae$externalAmount, strategy, ECOCraftingNetworkSettings.of(grid)
        );
        return true;
    }

    @Unique
    private Future<ICraftingPlan> neoecoae$beginEcoPlan(
            Level level,
            IGrid grid,
            IActionSource source,
            AEKey what,
            long amount,
            CalculationStrategy strategy,
            @Nullable ECOCraftingNetworkSettings settings
    ) {
        // Explicit CPU selection is available on a replan. Ordinary previews precede CPU selection.
        var controller = selectedCpu instanceof ECOCraftingCPU eco ? eco.getCluster().getController() : null;
        neoecoae$originalOptions = settings != null && controller != null && controller.getMainNode().getGrid() == grid
                ? ECOPlannerOptions.forFrequency(settings, controller.getNetworkFrequency())
                : ECOPlannerOptions.from(settings, source);
        neoecoae$liteCraftingMode = neoecoae$originalOptions.ignorePatternSubstitutions();
        var menu = (CraftConfirmMenu) (Object) this;
        boolean export = menu.getPlayer() instanceof ServerPlayer player && CraftingPlanExport.isArmed(player);
        neoecoae$planningRequest = ECOPlanningService.begin(
                level, grid, source, what, amount, strategy, neoecoae$originalOptions, export
        );
        return neoecoae$planningRequest;
    }

    @Inject(
        method = {"broadcastChanges()V", "m_38946_()V"},
        at = @At(
            value = "INVOKE",
            target = "Lappeng/menu/me/crafting/CraftingPlanSummary;fromJob("
                + "Lappeng/api/networking/IGrid;"
                + "Lappeng/api/networking/security/IActionSource;"
                + "Lappeng/api/networking/crafting/ICraftingPlan;"
                + ")Lappeng/menu/me/crafting/CraftingPlanSummary;"
        )
    )
    private void capturePlannerDiagnostics(CallbackInfo ci) {
        neoecoae$thunderboltGraph = false;
        if (neoecoae$ownsPlan(result)) {
            if (neoecoae$planningRequest != null) {
                neoecoae$optimizationState = neoecoae$planningRequest.searchState();
            }
            neoecoae$applyPlannerDiagnostics(result);
            neoecoae$showFastPlannerReport = true;
            neoecoae$ecoReportReady = true;
            if (NEConfig.ecoCraftSubmissionDebug) {
                NEOECOAE_LOGGER.info(
                    "[ECO-CRAFT-SUBMIT] ECO report ready; client may switch to the ECO screen: output={}, "
                        + "resultType={}",
                    result.finalOutput(), result.getClass().getName());
            }
        } else {
            // A service wrapper may have accepted the marked request and returned its own plan. Clear any report
            // state left by an earlier calculation on this menu; ownership follows the result, not eligibility.
            neoecoae$showFastPlannerReport = false;
            neoecoae$ecoReportReady = false;
            neoecoae$confirmedPlanningResult = null;
            neoecoae$cycleItems = ECOCycleItemList.EMPTY;
            neoecoae$craftingGraph = CraftingGraphSnapshot.EMPTY;
            if (result != null && net.minecraftforge.fml.ModList.get().isLoaded("thunderbolt")) {
                try {
                    var grid = getGrid();
                    neoecoae$craftingGraph = cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltCraftingGraph
                        .snapshot(result, job, grid == null ? null : grid.getCraftingService());
                    neoecoae$thunderboltGraph = neoecoae$craftingGraph.rootNodeId() >= 0;
                } catch (RuntimeException | LinkageError failure) {
                    NEOECOAE_LOGGER.warn("Could not display the Thunderbolt crafting graph; keeping the native report", failure);
                }
            }
            if (NEConfig.ecoCraftSubmissionDebug && neoecoae$ecoPlannerAvailable) {
                NEOECOAE_LOGGER.warn(
                    "[ECO-CRAFT-SUBMIT] ECO screen unavailable: reason=ECO_ROUTED_RESULT_HAS_NO_DIAGNOSTICS, "
                        + "resultType={}, output={}",
                    result == null ? "<null>" : result.getClass().getName(),
                    result == null ? "<null>" : result.finalOutput());
            }
        }
    }

    @Unique
    private void neoecoae$logEcoScreenRouting(
            @Nullable ECOCraftingNetworkSettings settings,
            boolean fastPlannerEnabled,
            boolean hasComputationHost,
            boolean useEco,
            AEKey what,
            long amount) {
        String player = getActionSrc().player()
            .map(value -> value.getGameProfile().getName())
            .orElse("<machine>");
        if (settings == null) {
            NEOECOAE_LOGGER.warn(
                "[ECO-CRAFT-SUBMIT] ECO screen unavailable: reason=CRAFTING_SERVICE_HAS_NO_ECO_SETTINGS, "
                    + "player={}, output={}, amount={}, serviceType={}",
                player, what, amount, getGrid().getCraftingService().getClass().getName());
            return;
        }

        if (!useEco) {
            var hosts = NEMachineLookup.getMachines(getGrid(), ECOComputationSystemBlockEntity.class);
            long formedHosts = hosts.stream().filter(ECOComputationSystemBlockEntity::isFormed).count();
            long onlineHosts = hosts.stream().filter(host -> host.getMainNode().isOnline()).count();
            long eligibleHosts = hosts.stream()
                .filter(host -> host.isFormed() && host.getMainNode().isOnline())
                .filter(host -> host.getCluster() != null
                    && host.getCluster().canBeAutoSelectedFor(getActionSrc()))
                .count();
            String reason = !fastPlannerEnabled
                ? (hasComputationHost ? "FAST_PLANNER_DISABLED" : "FAST_PLANNER_DISABLED_AND_NO_ELIGIBLE_HOST")
                : settings.neoecoae$hasComputationHost()
                    ? "NO_HOST_ACCEPTS_REQUEST_SOURCE" : "NO_FORMED_ONLINE_COMPUTATION_HOST";
            NEOECOAE_LOGGER.warn(
                "[ECO-CRAFT-SUBMIT] ECO screen unavailable: reason={}, player={}, output={}, amount={}, "
                    + "fastPlannerEnabled={}, computationHosts(total/formed/online/eligible)={}/{}/{}/{}",
                reason, player, what, amount, fastPlannerEnabled, hosts.size(), formedHosts, onlineHosts,
                eligibleHosts);
            return;
        }

        NEOECOAE_LOGGER.info(
            "[ECO-CRAFT-SUBMIT] ECO planner selected; waiting for an ECO-owned result: player={}, output={}, "
                + "amount={}",
            player, what, amount);
    }

    @Unique
    private boolean neoecoae$ownsPlan(@Nullable ICraftingPlan plan) {
        return neoecoae$resolveOwnedPlanningResult(plan) != null;
    }

    /**
     * Restores metadata at the menu boundary if another integration copied the plan or the mixed-in field was lost.
     * Exact-object registration proves provenance for every ECO diagnostic status. Structural recovery is allowed
     * only after this menu itself routed the request directly to ECO, and still requires the complete plan identity.
     */
    @Unique
    private @Nullable ECOPlanningResult neoecoae$resolveOwnedPlanningResult(@Nullable ICraftingPlan plan) {
        if (plan == null) return null;
        ECOPlanningResult planningResult = plan instanceof ECOCraftingPlanDiagnostics diagnostics
            ? diagnostics.neoecoae$getPlanningResult()
            : null;
        String recoverySource = null;
        if (planningResult == null) {
            planningResult = ECOPlanningResultRegistry.findExact(plan);
            if (planningResult != null) recoverySource = "exact-object";
        }
        if (planningResult == null && neoecoae$ecoPlannerAvailable) {
            planningResult = ECOPlanningResultRegistry.find(plan);
            if (planningResult != null) recoverySource = "strict-plan-identity";
        }
        if (planningResult != null && plan instanceof ECOCraftingPlanDiagnostics diagnostics) {
            diagnostics.neoecoae$setPlanningResult(planningResult);
        }
        if (recoverySource != null && NEConfig.ecoCraftSubmissionDebug) {
            NEOECOAE_LOGGER.info(
                "[ECO-CRAFT-SUBMIT] Restored ECO planning diagnostics at menu boundary: source={}, "
                    + "resultType={}, output={}",
                recoverySource, plan.getClass().getName(), plan.finalOutput());
        }
        return planningResult;
    }

    @Unique
    private void neoecoae$applyPlannerDiagnostics(@Nullable ICraftingPlan diagnosticPlan) {
        neoecoae$planningDiagnostic = "";
        neoecoae$calculationNanos = 0;
        neoecoae$theoreticalBytes = "0";
        neoecoae$hasByteEstimate = false;
        neoecoae$completeByteEstimate = false;
        neoecoae$planningStatusCode = 0;
        neoecoae$exactPlanReady = false;
        neoecoae$provenInfeasible = false;
        neoecoae$allRoutesExceedAe2Bytes = false;
        neoecoae$cycleItems = ECOCycleItemList.EMPTY;
        neoecoae$craftingGraph = CraftingGraphSnapshot.EMPTY;
        ECOPlanningResult planningResult = neoecoae$resolveOwnedPlanningResult(diagnosticPlan);
        if (planningResult != null) {
            neoecoae$liteCraftingMode = planningResult.liteCraftingMode();
            neoecoae$confirmedPlanningResult = planningResult;
            neoecoae$calculationNanos = planningResult.calculationNanos();
            neoecoae$theoreticalBytes = planningResult.theoreticalBytes().toString();
            neoecoae$planningStatusCode = planningResult.status().ordinal() + 1;
            neoecoae$exactPlanReady = planningResult.exactPlan() != null;
            neoecoae$provenInfeasible = planningResult.provenInfeasible();
            neoecoae$allRoutesExceedAe2Bytes = planningResult.trace().diagnostics().stream().anyMatch(diagnostic ->
                diagnostic.code() == PlannerDiagnostic.Code.ALL_ROUTES_EXCEED_AE2_BYTES);
            var diagnostics = planningResult.trace().diagnostics().stream();
            if (neoecoae$allRoutesExceedAe2Bytes) diagnostics = diagnostics.sorted(java.util.Comparator.comparing(
                diagnostic -> diagnostic.code() != PlannerDiagnostic.Code.ALL_ROUTES_EXCEED_AE2_BYTES));
            String diagnosticText = diagnostics.map(diagnostic -> diagnostic.code() + ": " + diagnostic.message())
                .collect(java.util.stream.Collectors.joining("\n"));
            if (planningResult.shouldUseNativeFallback() && NEConfig.ecoCraftSubmissionDebug) {
                NEOECOAE_LOGGER.warn("[ECO-CRAFT-SUBMIT] ECO diagnostic: status={}, output={}, diagnostics={}",
                    planningResult.status(), diagnosticPlan.finalOutput(), diagnosticText);
            }
            neoecoae$planningDiagnostic = diagnosticText.length() > 4096 ? diagnosticText.substring(0, 4096) : diagnosticText;
            var grid = getGrid();
            CraftingGraphSnapshot snapshot = CraftingGraphSnapshotFactory.create(planningResult,
                grid == null ? null : grid.getCraftingService());
            neoecoae$craftingGraph = snapshot;
            neoecoae$hasByteEstimate = snapshot.hasMaterialDetails();
            neoecoae$completeByteEstimate = snapshot.hasCompleteByteEstimate();
            LinkedHashMap<AEKey, ECOCycleItemList.Entry> cycleItems = new LinkedHashMap<>();
            for (var cycle : snapshot.cycleGroups()) {
                java.util.Map<AEKey, Long> seedParallelism = planningResult.components().stream()
                    .filter(component -> component.componentId() == cycle.componentId() && component.cycleResult() != null
                        && component.status() == cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult.Status.PLANNED)
                    .findFirst().map(component -> component.cycleResult().seedParallelism(component.cycleResult().requiredSeed()))
                    .orElse(java.util.Map.of());
                LinkedHashSet<AEKey> keys = new LinkedHashSet<>();
                cycle.exactSingleNetOutputs().forEach(value -> keys.add(value.key()));
                cycle.exactTotalNetOutputs().forEach(value -> keys.add(value.key()));
                cycle.availableAmounts().forEach(value -> keys.add(value.key()));
                cycle.externalInputs().forEach(value -> keys.add(value.key()));
                cycle.requiredOutputs().forEach(value -> keys.add(value.key()));
                for (int memberId : cycle.memberNodeIds()) {
                    snapshot.nodes().stream().filter(node -> node.nodeId() == memberId).findFirst().ifPresent(node ->
                        keys.add(node.key()));
                }
                snapshot.patterns().stream().filter(pattern -> pattern.componentId() == cycle.componentId()
                        && pattern.firingCount() > 0L)
                    .flatMap(pattern -> java.util.stream.Stream.concat(pattern.inputs().stream(),
                        pattern.outputs().stream()))
                    .map(CraftingGraphSnapshot.Relationship::materialNodeId)
                    .forEach(materialId -> snapshot.nodes().stream()
                        .filter(node -> node.nodeId() == materialId).findFirst().ifPresent(node -> keys.add(node.key())));
                // A legacy/partially populated diagnostic may not have net-output entries yet. The member list
                // still needs a selectable row so every unresolved SCC remains openable from the report.
                planningResult.components().stream()
                    .filter(component -> component.componentId() == cycle.componentId())
                    .forEach(component -> keys.addAll(component.externalMissingItems().keySet()));
                for (AEKey key : keys) {
                    // MaterialNode is built from the final executable plan. PatternNode firing counts are only
                    // structural cycle metadata and can legitimately be zero for a populated plan.
                    CraftingGraphSnapshot.MaterialNode material = neoecoae$materialFor(snapshot, key);
                    var entry = new ECOCycleItemList.Entry(key,
                        material == null ? java.math.BigInteger.ZERO : material.consumedBigInteger(),
                        material == null ? java.math.BigInteger.ZERO : material.producedBigInteger(),
                        neoecoae$exactAmountFor(cycle.exactSingleNetOutputs(), key),
                        neoecoae$exactAmountFor(cycle.exactTotalNetOutputs(), key),
                        material == null ? java.math.BigInteger.ZERO : material.missingBigInteger(),
                        cycle.executionCountKnowledge(),
                        cycle.solveStatus(), cycle.componentId(), seedParallelism.getOrDefault(key, -1L));
                    // An unresolved structural cycle has no authoritative total. Do not project
                    // the ordinary plan's consumed/produced fields into the cycle list: doing so
                    // makes an unused cycle look as if it consumed a real amount and falls back
                    // to the misleading "quantity unknown" row. Keep concrete startup shortages,
                    // which remain actionable even when the cycle itself was not solved.
                    if (entry.totalNetOutputKnown() || entry.exactMissing().signum() > 0) {
                        cycleItems.putIfAbsent(key, entry);
                    }
                }
                // A cycle can be unresolved before it produces any output. Keep its required startup seeds in
                // the left-hand list so the report remains actionable instead of showing an empty plan.
                for (var seed : cycle.requiredSeed()) {
                    CraftingGraphSnapshot.MaterialNode material = neoecoae$materialFor(snapshot, seed.key());
                    var entry = new ECOCycleItemList.Entry(seed.key(),
                        material == null ? java.math.BigInteger.ZERO : material.consumedBigInteger(),
                        material == null ? java.math.BigInteger.ZERO : material.producedBigInteger(),
                        java.math.BigInteger.ZERO, java.math.BigInteger.ZERO,
                        material == null ? java.math.BigInteger.ZERO : material.missingBigInteger(),
                        cycle.executionCountKnowledge(), cycle.solveStatus(), cycle.componentId(),
                        seedParallelism.getOrDefault(seed.key(), -1L));
                    if (entry.totalNetOutputKnown() || entry.exactMissing().signum() > 0) {
                        cycleItems.putIfAbsent(seed.key(), entry);
                    }
                }
            }
            neoecoae$cycleItems = new ECOCycleItemList(new java.util.ArrayList<>(cycleItems.values()));
        }
    }

    @WrapOperation(
        method = {"broadcastChanges()V", "m_38946_()V"},
        at = @At(
            value = "INVOKE",
            target = "Lappeng/menu/me/crafting/CraftingPlanSummary;fromJob("
                + "Lappeng/api/networking/IGrid;"
                + "Lappeng/api/networking/security/IActionSource;"
                + "Lappeng/api/networking/crafting/ICraftingPlan;"
                + ")Lappeng/menu/me/crafting/CraftingPlanSummary;"
        )
    )
    private CraftingPlanSummary neoecoae$recheckCraftingPlanSummary(
            IGrid grid,
            IActionSource source,
            ICraftingPlan job,
            Operation<CraftingPlanSummary> original) {
        CraftingPlanSummary summary = original.call(grid, source, job);
        if (((CraftConfirmMenu) (Object) this).getPlayer() instanceof ServerPlayer player
                && CraftingPlanExport.isArmed(player)) {
            // Resolve diagnostics only for an armed export so ordinary confirmations keep their exact behavior.
            var stock = neoecoae$planningRequest == null ? null : neoecoae$planningRequest.inventoryFor(job);
            var owned = neoecoae$resolveOwnedPlanningResult(job);
            CraftingPlanExport.onPlanReady(player, grid, job, owned != null && owned.plan() == job ? owned : null,
                stock == null ? null : neoecoae$originalOptions, stock);
        }
        // Only an ECO plan may be re-described with AE2 stored/missing semantics. A foreign plan keeps the summary
        // its own planner published, so this wrap operation is order-independent against other projection mixins.
        return neoecoae$ownsPlan(job) ? neoecoae$recheckStoredAmounts(grid, source, job, summary) : summary;
    }

    /**
     * Recheck both complete and simulated ECO plans against the current network inventory. Keep the
     * plan's simulation flag unchanged: this refresh only describes
     * current availability and must not permanently disable Start when ingredients arrive later.
     */
    @Unique
    private CraftingPlanSummary neoecoae$recheckStoredAmounts(
            IGrid grid,
            IActionSource source,
            ICraftingPlan checkedPlan,
            CraftingPlanSummary summary
    ) {
        // The ordinary submitJob acquires GTL's owner context later, after this simulation.
        var menu = (CraftConfirmMenu) (Object) this;
        GTLCraftingReservation.withOwner(menu, checkedPlan, grid,
                () -> neoecoae$refreshStoredAmounts(grid, source, summary));
        return summary;
    }

    @Unique
    private static void neoecoae$refreshStoredAmounts(
            IGrid grid, IActionSource source, CraftingPlanSummary summary
    ) {
        var storage = grid.getStorageService().getInventory();
        var entries = new ArrayList<CraftingPlanSummaryEntry>(summary.getEntries().size());

        for (var entry : summary.getEntries()) {
            var key = entry.getWhat();
            long required = entry.getStoredAmount() + entry.getMissingAmount();
            long storedAmount = required;
            long missingAmount = 0L;

            if (required > 0L) {
                storedAmount = storage.extract(key, required, Actionable.SIMULATE, source);
                missingAmount = Math.max(0L, required - storedAmount);
            }

            var quantities = (CraftingPlanSummaryEntryAccessor) (Object) entry;
            quantities.neoecoae$setMissingAmount(missingAmount);
            quantities.neoecoae$setStoredAmount(storedAmount);
            entries.add(entry);
        }

        Collections.sort(entries);
        ((CraftingPlanSummaryAccessor) (Object) summary).neoecoae$setEntries(entries);
    }

    @Inject(method = {"broadcastChanges()V", "m_38946_()V"}, at = @At("TAIL"))
    private void logDisabledStartButton(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (menu.isClientSide() || result == null
                || !neoecoae$ecoPlannerAvailable && !NEConfig.ecoCraftSubmissionDebug) {
            return;
        }
        long tick = menu.getLevel().getGameTime();
        if (tick < neoecoae$nextStartDiagnosticTick) return;
        neoecoae$nextStartDiagnosticTick = tick + 20;
        PlanningStatus status = neoecoae$getPlanningStatus();
        boolean unrepresentable = status == PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE;
        if (unrepresentable && neoecoae$bigOrderCpu
                || !noCPU && !result.simulation() && !unrepresentable) {
            if (neoecoae$lastStartDiagnostic != null) {
                NEOECOAE_LOGGER.info("[ECO-CRAFT-SUBMIT] Server start gate cleared: container={}", menu.containerId);
                neoecoae$lastStartDiagnostic = null;
            }
            return;
        }

        IGrid grid = getGrid();
        String cpuDetails = grid != null
            && grid.getCraftingService() instanceof ECOCraftingServiceDiagnostics diagnostics
            ? diagnostics.neoecoae$describeCpuSelection(result, getActionSrc())
            : "crafting service diagnostics unavailable";
        String reason = unrepresentable ? "NO_ELIGIBLE_ECO_CPU"
            : noCPU ? "NO_MATCHING_CPU" : "SIMULATION_REQUIRES_FORCE";
        String diagnostic = reason + ":" + status + ":" + result.bytes() + ":" + result.simulation()
            + ":" + neoecoae$describeCpu(selectedCpu) + ":" + cpuDetails;
        if (diagnostic.equals(neoecoae$lastStartDiagnostic)) return;
        neoecoae$lastStartDiagnostic = diagnostic;
        NEOECOAE_LOGGER.warn(
            "[ECO-CRAFT-SUBMIT] Start disabled: reason={}, container={}, player={}, output={}, amount={}, bytes={}, simulation={}, noCPU={}, "
                + "planningStatus={}, selectedCpu={}\n{}",
            reason, menu.containerId,
            getActionSrc().player().map(player -> player.getGameProfile().getName()).orElse("<machine>"),
            result.finalOutput().what(), result.finalOutput().amount(), result.bytes(), result.simulation(), noCPU,
            status, neoecoae$describeCpu(selectedCpu), cpuDetails);
    }

    @Unique
    private static String neoecoae$describeCpu(@Nullable ICraftingCPU cpu) {
        if (cpu == null) return "<automatic>";
        return cpu.getClass().getName() + "{name="
            + (cpu.getName() == null ? "<unnamed>" : cpu.getName().getString())
            + ", storage=" + cpu.getAvailableStorage()
            + ", busy=" + cpu.isBusy()
            + ", coprocessors=" + cpu.getCoProcessors()
            + ", selectionMode=" + cpu.getSelectionMode() + "}";
    }

    /**
     * Close the confirmation-page TOCTOU window as far as possible by refreshing immediately before submission. If
     * ingredients disappeared since the page was opened, retain the menu and send the refreshed red rows instead of
     * submitting a plan that is already known to fail with MISSING_INGREDIENT.
     *
     * <p>Only a plan ECO produced may be rechecked here. Another planner can describe its stored/missing split with
     * different semantics, so re-extracting it from storage can report phantom shortages and reject submission.</p>
     *
     * <p>The wildcard includes Cosmolite's boolean overload; a bare method name selects only its no-argument delegate.</p>
     */
    @Inject(
        method = "startJob*",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/menu/me/crafting/CraftConfirmMenu;getGrid()Lappeng/api/networking/IGrid;"
        ),
        cancellable = true
    )
    private void neoecoae$refreshMissingIngredientsBeforeStart(CallbackInfo ci) {
        if (!neoecoae$ownsPlan(result) || result.simulation()
                || cn.dancingsnow.neoecoae.integration.extendedaeplus.EAEPForcedCrafting.isForced(result)
                || ((Object) this instanceof cn.dancingsnow.neoecoae.api.me.menu.ECOForceCraftStartSync force
                    && force.neoecoae$isForceCraftStartActive())) {
            return;
        }

        IGrid grid = getGrid();
        IActionSource source = getActionSrc();
        CraftingPlanSummary current = plan != null
            ? plan
            : CraftingPlanSummary.fromJob(grid, source, result);
        var refreshed = neoecoae$recheckStoredAmounts(grid, source, result, current);
        plan = refreshed;
        var missing = refreshed.getEntries().stream().filter(entry -> entry.getMissingAmount() > 0L)
            .findFirst().orElse(null);
        if (missing == null) {
            return;
        }

        var menu = (CraftConfirmMenu) (Object) this;
        // The ECO cycle table and graph retain the planning snapshot. Sending only a refreshed AE2
        // summary leaves those views unchanged and makes a cancelled submission look like a dead button.
        menu.setAutoStart(false);
        menu.submitError = new CraftConfirmMenu.SyncableSubmitResult(
            appeng.crafting.execution.CraftingSubmitResult.missingIngredient(
                new appeng.api.stacks.GenericStack(missing.getWhat(), missing.getMissingAmount())));
        if (NEConfig.ecoCraftSubmissionDebug) NEOECOAE_LOGGER.warn(
            "[craft-submit] Rejected: reason=INVENTORY_RECHECK, container={}, key={}, missing={}",
            menu.containerId, missing.getWhat(), missing.getMissingAmount());
        if (menu.getPlayer() instanceof ServerPlayer player) {
            appeng.core.sync.network.NetworkHandler.instance().sendTo(new CraftConfirmPlanPacket(refreshed), player);
        }
        ci.cancel();
    }

    /**
     * Bind only the synchronous submission represented by this confirmation menu to its complete ECO plan,
     * execution schedule and independent cycle expectation. The latter remains true when schedule propagation
     * fails, allowing the executor to stop instead of silently treating a solved cycle as a vanilla DAG.
     */
    @Group(name = "neoecoae$confirmedSubmission", min = 1, max = 1)
    @WrapOperation(
        method = "startJob",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/api/networking/crafting/ICraftingService;submitJob("
                + "Lappeng/api/networking/crafting/ICraftingPlan;"
                + "Lappeng/api/networking/crafting/ICraftingRequester;"
                + "Lappeng/api/networking/crafting/ICraftingCPU;"
                + "ZLappeng/api/networking/security/IActionSource;"
                + ")Lappeng/api/networking/crafting/ICraftingSubmitResult;"
        ),
        require = 0
    )
    private ICraftingSubmitResult submitConfirmedCyclePlan(
            ICraftingService service,
            ICraftingPlan submittedPlan,
            @Nullable ICraftingRequester requestingMachine,
            @Nullable ICraftingCPU target,
            boolean prioritizePower,
            IActionSource source,
            Operation<ICraftingSubmitResult> original) {
        return neoecoae$submitConfirmedPlan(service, submittedPlan, target, source,
            effectiveTarget -> original.call(service, submittedPlan, requestingMachine, effectiveTarget, prioritizePower, source));
    }

    @Group(name = "neoecoae$confirmedSubmission", min = 1, max = 1)
    @WrapOperation(
        method = "startJob(Z)V",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/api/networking/crafting/ICraftingService;submitJob("
                + "Lappeng/api/networking/crafting/ICraftingPlan;"
                + "Lappeng/api/networking/crafting/ICraftingRequester;"
                + "Lappeng/api/networking/crafting/ICraftingCPU;"
                + "ZLappeng/api/networking/security/IActionSource;Z"
                + ")Lappeng/api/networking/crafting/ICraftingSubmitResult;"
        ),
        require = 0
    )
    private ICraftingSubmitResult submitConfirmedFollowingCyclePlan(
            ICraftingService service,
            ICraftingPlan submittedPlan,
            @Nullable ICraftingRequester requestingMachine,
            @Nullable ICraftingCPU target,
            boolean prioritizePower,
            IActionSource source,
            boolean isFollowing,
            Operation<ICraftingSubmitResult> original) {
        return neoecoae$submitConfirmedPlan(service, submittedPlan, target, source,
            effectiveTarget -> original.call(service, submittedPlan, requestingMachine, effectiveTarget, prioritizePower, source, isFollowing));
    }

    @Unique
    private ICraftingSubmitResult neoecoae$submitConfirmedPlan(
            ICraftingService service, ICraftingPlan submittedPlan, @Nullable ICraftingCPU target,
            IActionSource source, Function<ICraftingCPU, ICraftingSubmitResult> submission) {
        long startedNanos = System.nanoTime();
        if (NEConfig.ecoCraftSubmissionDebug) {
            ECOPlanningResult attached = submittedPlan instanceof ECOCraftingPlanDiagnostics diagnostics
                    ? diagnostics.neoecoae$getPlanningResult() : null;
            NEOECOAE_LOGGER.info(
                    "[ECO-CRAFT-SUBMIT] stage=menu-dispatch container={} plan={}@{} simulation={} bytes={} "
                            + "output={} diagnostics={} target={}",
                    ((CraftConfirmMenu) (Object) this).containerId,
                    submittedPlan.getClass().getName(),
                    Integer.toHexString(System.identityHashCode(submittedPlan)),
                    submittedPlan.simulation(), submittedPlan.bytes(), submittedPlan.finalOutput(),
                    attached == null ? "none"
                            : attached.planningId() + "/" + attached.status() + "/"
                            + attached.executionRequirement(),
                    target == null ? "<automatic>"
                            : target.getClass().getName() + "@"
                            + Integer.toHexString(System.identityHashCode(target)));
        }
        ECOPlanningResult planningResult = result instanceof ECOCraftingPlanDiagnostics diagnostics
            ? diagnostics.neoecoae$getPlanningResult()
            : null;
        if (planningResult == null) planningResult = neoecoae$confirmedPlanningResult;
        if (planningResult == null) planningResult = ECOPlanningResultRegistry.find(result);
        ECOPlanningResult boundResult = planningResult;
        ICraftingPlan compatibilityPlan = boundResult != null && boundResult.plan() != null
                && cn.dancingsnow.neoecoae.integration.extendedaeplus.EAEPForcedCrafting.isForced(submittedPlan)
            ? boundResult.plan() : submittedPlan;
        ICraftingCPU effectiveTarget = neoecoae$incompatibleCpu(target, compatibilityPlan) ? null : target;
        ICraftingSubmitResult submitResult = ECOPlanningResultRegistry.withSubmissionAlias(submittedPlan, boundResult,
            () -> submission.apply(effectiveTarget));
        if (NEConfig.ecoCraftSubmissionDebug) {
            NEOECOAE_LOGGER.info(
                "[ECO-CRAFT-SUBMIT] stage=service-submit-return elapsedMs={} successful={} error={} detail={} output={} amount={} target={}",
                Math.max(0L, System.nanoTime() - startedNanos) / 1_000_000.0D,
                submitResult.successful(), submitResult.errorCode(), submitResult.errorDetail(),
                submittedPlan.finalOutput().what(), submittedPlan.finalOutput().amount(), neoecoae$describeCpu(target));
        }
        if (!submitResult.successful() && NEConfig.ecoCraftSubmissionDebug) {
            String cpuDetails = service instanceof ECOCraftingServiceDiagnostics diagnostics
                ? diagnostics.neoecoae$describeCpuSelection(submittedPlan, source)
                : "crafting service diagnostics unavailable";
            NEOECOAE_LOGGER.warn(
                "[ECO-CRAFT-SUBMIT] Submission failed: output={}, amount={}, bytes={}, target={}, error={}, detail={}\n{}",
                submittedPlan.finalOutput().what(), submittedPlan.finalOutput().amount(), submittedPlan.bytes(),
                neoecoae$describeCpu(target), submitResult.errorCode(), submitResult.errorDetail(), cpuDetails);
        }
        return submitResult;
    }

    @Inject(method = "startJob*", at = @At("HEAD"))
    private void neoecoae$logStartButtonClick(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (menu.isClientSide() || !NEConfig.ecoCraftSubmissionDebug || result == null) return;
        neoecoae$startButtonAttemptStartedNanos = System.nanoTime();
        NEOECOAE_LOGGER.info(
            "[ECO-CRAFT-SUBMIT] stage=start-button container={} player={} output={} amount={} bytes={} simulation={} noCPU={} selectedCpu={}",
            menu.containerId,
            getActionSrc().player().map(player -> player.getGameProfile().getName()).orElse("<machine>"),
            result.finalOutput().what(), result.finalOutput().amount(), result.bytes(), result.simulation(), noCPU,
            neoecoae$describeCpu(selectedCpu));
    }

    @Inject(method = "startJob*", at = @At("RETURN"))
    private void neoecoae$logStartButtonReturn(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        long startedNanos = neoecoae$startButtonAttemptStartedNanos;
        neoecoae$startButtonAttemptStartedNanos = 0L;
        if (menu.isClientSide() || !NEConfig.ecoCraftSubmissionDebug || startedNanos == 0L) return;
        NEOECOAE_LOGGER.info(
            "[ECO-CRAFT-SUBMIT] stage=start-button-return container={} elapsedMs={} error={}",
            menu.containerId, Math.max(0L, System.nanoTime() - startedNanos) / 1_000_000.0D,
            String.valueOf(menu.submitError));
    }

    @Unique
    private static long neoecoae$amountFor(List<CraftingGraphSnapshot.KeyAmount> values, AEKey key) {
        return values.stream().filter(value -> value.key().equals(key)).mapToLong(
            CraftingGraphSnapshot.KeyAmount::amount).findFirst().orElse(0L);
    }

    @Unique
    private static boolean neoecoae$hasAmountFor(List<CraftingGraphSnapshot.KeyAmount> values, AEKey key) {
        return values.stream().anyMatch(value -> value.key().equals(key));
    }

    @Unique
    private static java.math.BigInteger neoecoae$exactAmountFor(
            List<cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.ExactKeyAmount> values, AEKey key) {
        return values.stream().filter(value -> value.key().equals(key)).map(value -> value.amount().value())
            .findFirst().orElse(java.math.BigInteger.ZERO);
    }

    @Unique
    private static @Nullable CraftingGraphSnapshot.MaterialNode neoecoae$materialFor(
            CraftingGraphSnapshot snapshot, AEKey key) {
        return snapshot.nodes().stream().filter(node -> node.key().equals(key)).findFirst().orElse(null);
    }

    @Override
    public boolean neoecoae$isEcoPlannerAvailable() {
        return neoecoae$ecoPlannerAvailable;
    }

    @Override
    public boolean neoecoae$isEcoReportReady() {
        return neoecoae$ecoReportReady;
    }

    @Override
    public boolean neoecoae$shouldShowFastPlannerReport() {
        return neoecoae$ecoReportReady && neoecoae$showFastPlannerReport;
    }

    @Override
    public boolean neoecoae$isCyclePlanningEnabled() {
        return neoecoae$cyclePlanningEnabled;
    }

    @Override
    public long neoecoae$getCalculationNanos() {
        return neoecoae$calculationNanos;
    }

    @Override
    public BigInteger neoecoae$getTheoreticalBytes() {
        try {
            return new BigInteger(neoecoae$theoreticalBytes);
        } catch (NumberFormatException ignored) {
            return BigInteger.ZERO;
        }
    }

    @Override
    public @Nullable PlanningStatus neoecoae$getPlanningStatus() {
        int ordinal = neoecoae$planningStatusCode - 1;
        PlanningStatus[] values = PlanningStatus.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }

    @Override
    public List<ECOCycleItemList.Entry> neoecoae$getCycleItems() {
        return ((CraftConfirmMenu) (Object) this).isClientSide()
                && neoecoae$receivedDiagnosticsVersion != neoecoae$diagnosticsVersion
            ? List.of() : neoecoae$cycleItems.items();
    }

    @Override
    public CraftingGraphSnapshot neoecoae$getCraftingGraphSnapshot() {
        return ((CraftConfirmMenu) (Object) this).isClientSide()
                && neoecoae$receivedDiagnosticsVersion != neoecoae$diagnosticsVersion
            ? CraftingGraphSnapshot.EMPTY : neoecoae$craftingGraph;
    }
}
