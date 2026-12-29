package cn.dancingsnow.neoecoae.grid.crafting.planner;

import appeng.api.networking.crafting.ICraftingService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.AE2CraftingPlanBridge;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlanningResultRegistry;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledStructureCache;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CraftingNetworkCompiler;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.CondensationGraph;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingGraphBuilder;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.TarjanSccAnalyzer;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.BoundedCycleSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.PlanIdentity;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ECOPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.PlanningStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.CycleSolveStatus;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.AcyclicCraftingSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.ActiveRouteSelector;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.AcyclicRoutePlan;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.ComponentPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.ComponentPlanner.RouteTarget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.proof.ECOPlanMaterialValidator;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.ECOPlanTrace;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace.PlannerDiagnostic;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningBudget;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningStageLogger;

public final class ECOCraftingPlannerService {
    public static final ECOCraftingPlannerService INSTANCE = new ECOCraftingPlannerService();
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOCraftingPlannerService.class);

    private final CraftingNetworkCompiler compiler = new CraftingNetworkCompiler();
    private final CraftingGraphBuilder graphBuilder = new CraftingGraphBuilder();
    private final TarjanSccAnalyzer sccAnalyzer = new TarjanSccAnalyzer();
    private final ComponentPlanner componentPlanner = new ComponentPlanner(
            new AcyclicCraftingSolver(), new BoundedCycleSolver());
    private final AE2CraftingPlanBridge bridge = new AE2CraftingPlanBridge();

    // One speculative job, no backlog. Never queue confirmation work behind unrelated previews.
    private final ScheduledThreadPoolExecutor previewWorker = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "ECO Craft Amount Preview");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private volatile Preview preview;
    private Future<?> previewExpiry;

    private record Preview(Session session, long revision, long generation, Future<CompiledStructureCache.Structure> work) {
        boolean current() {
            return CompiledStructureCache.revision(session.craftingService) == revision
                && AE2PatternIntrospection.reloadGeneration() == generation;
        }

        boolean matches(Session other) {
            return session.craftingService == other.craftingService && session.goal.equals(other.goal)
                && session.cyclePlanningEnabled == other.cyclePlanningEnabled
                && session.ignorePatternSubstitutions == other.ignorePatternSubstitutions
                && session.fuzzyPlanningItemIds.equals(other.fuzzyPlanningItemIds) && current();
        }
    }

    public synchronized void prewarm(ICraftingService service, AEKey goal, ECOPlannerOptions options) {
        if (preview != null && !preview.work.isDone()) return;
        long revision = CompiledStructureCache.revision(service);
        long generation = AE2PatternIntrospection.reloadGeneration();
        if (revision < 0 || CompiledStructureCache.get(service, revision, generation, goal,
                options.cyclePlanningEnabled(), options.ignorePatternSubstitutions(),
                options.fuzzyPlanningItemIds()) != null) return;

        var session = createSession(service, goal, PlannerInventorySnapshot.exact(java.util.Map.of(), Set.of()),
            options, false);
        if (preview != null && preview.matches(session) && preview.session.compiledContractGeneration == generation) return;
        if (previewExpiry != null) previewExpiry.cancel(false);
        previewWorker.setRemoveOnCancelPolicy(true);
        var work = previewWorker.submit(() -> {
            var budget = new ECOPlanningBudget(ECOCancellation.NONE);
            session.ensureCompiled(() -> {
                budget.checkpoint();
                if (CompiledStructureCache.revision(service) != revision
                        || AE2PatternIntrospection.reloadGeneration() != generation) {
                    throw new InterruptedException("Crafting network changed during preview");
                }
            });
            return new CompiledStructureCache.Structure(session.compiled, session.condensation,
                session.liteCraftingMode, session.ordinaryRoute);
        });
        preview = new Preview(session, revision, generation, work);
        // A structure larger than the shared cache limit can still reach the next page.
        previewExpiry = previewWorker.schedule(() -> {
            synchronized (this) {
                if (preview != null && preview.work == work) preview = null;
            }
        }, 30, TimeUnit.SECONDS);
    }

    /**
     * Per-calculation session: structural compilation is reused by all AE2 CRAFT_LESS probes.
     */
    public final class Session {
        private final ICraftingService craftingService;
        private final AEKey goal;
        private final PlannerInventorySnapshot inventorySnapshot;
        private final boolean captureQuantityProof;
        private final boolean cyclePlanningEnabled;
        private final boolean ignorePatternSubstitutions;
        private volatile boolean liteCraftingMode;
        private final Set<ResourceLocation> fuzzyPlanningItemIds;
        private final long planningRequestId = ECOPlanningStageLogger.nextRequestId();
        private ECOPlanningBudget planningBudget;
        private boolean remainingSearch;
        private volatile CompiledNetwork compiled;
        private volatile CondensationGraph condensation;
        private volatile AcyclicRoutePlan ordinaryRoute;
        private volatile ActiveRouteSelector.Selection activeSelection;
        private volatile long compiledContractGeneration = -1L;
        private volatile long compiledProviderRevision = -1L;
        private final Object initializationLock = new Object();

        // Called only on a planning worker, before the order's own search budget starts.
        void awaitPrewarm() throws InterruptedException {
            Preview pending = preview;
            if (pending == null || !pending.matches(this)) return;
            boolean waiting = !pending.work.isDone();
            try {
                var structure = pending.work.get();
                if (!pending.current()) return;
                useStructure(structure, pending.revision, pending.generation);
                if (NEConfig.ecoPlanningStageDebug) LOGGER.info("[ECO-PLANNER] Preview {} goal={} revision={}",
                    waiting ? "joined" : "ready", goal, pending.revision);
            } catch (ExecutionException failed) {
                if (NEConfig.ecoPlanningStageDebug) LOGGER.debug("[ECO-PLANNER] Preview failed", failed.getCause());
            }
        }

        private void useStructure(CompiledStructureCache.Structure structure, long revision, long generation) {
            compiled = structure.network();
            condensation = structure.condensation();
            ordinaryRoute = structure.ordinaryRoute();
            liteCraftingMode = structure.liteCraftingMode();
            compiledProviderRevision = revision;
            compiledContractGeneration = generation;
        }

        private Session(ICraftingService craftingService, AEKey goal, KeyCounter inventory,
                        boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions,
                        Set<ResourceLocation> fuzzyPlanningItemIds) {
            this(craftingService, goal, PlannerInventorySnapshot.of(inventory), cyclePlanningEnabled,
                    ignorePatternSubstitutions, fuzzyPlanningItemIds, false);
        }

        private Session(ICraftingService craftingService, AEKey goal, PlannerInventorySnapshot inventory,
                        boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions,
                        Set<ResourceLocation> fuzzyPlanningItemIds, boolean captureQuantityProof) {
            this.captureQuantityProof = captureQuantityProof;
            this.craftingService = craftingService;
            this.goal = goal;
            this.inventorySnapshot = Objects.requireNonNull(inventory);
            this.cyclePlanningEnabled = cyclePlanningEnabled;
            this.ignorePatternSubstitutions = ignorePatternSubstitutions;
            this.liteCraftingMode = ignorePatternSubstitutions;
            this.fuzzyPlanningItemIds = fuzzyPlanningItemIds == null
                ? Set.of() : Set.copyOf(fuzzyPlanningItemIds);
        }

        public ECOPlanningResult plan(long amount, boolean simulation, ECOCancellation cancellation)
                throws InterruptedException {
            return plan(amount, simulation, cancellation, null);
        }

        /** Retain validated candidates during a short optional search before final confirmation. */
        public ECOPlanningResult plan(long amount, boolean simulation, ECOCancellation cancellation,
                @org.jetbrains.annotations.Nullable java.util.function.Consumer<ECOPlanningResult> onReady)
                throws InterruptedException {
            return plan(amount, simulation, cancellation, onReady, RouteTarget.AE2_OR_EXACT);
        }

        /** External AE2 CPUs and segmented child orders cannot submit an ECO exact plan. */
        public ECOPlanningResult planAe2(long amount, boolean simulation, ECOCancellation cancellation)
                throws InterruptedException {
            return plan(amount, simulation, cancellation, null, RouteTarget.AE2_LONG);
        }

        private ECOPlanningResult plan(long amount, boolean simulation, ECOCancellation cancellation,
                @org.jetbrains.annotations.Nullable java.util.function.Consumer<ECOPlanningResult> onReady, RouteTarget target)
                throws InterruptedException {
            ECOCancellation callerCancellation = cancellation;
            synchronized (initializationLock) {
                if (planningBudget == null) planningBudget = new ECOPlanningBudget(ECOCancellation.NONE);
            }
            ECOPlanningBudget sharedBudget = planningBudget;
            ECOCancellation searchCancellation = () -> { callerCancellation.checkpoint(); sharedBudget.checkpoint(); };
            cancellation = searchCancellation;
            long startedNanos = System.nanoTime();
            ECOPlanningResult[] accepted = {null};
            ECOPlanningResult[] widePreview = {null};
            boolean[] reportedMissing = {false};
            String budgetStage = "structural_initialization";
            try (var ignored = ECOPlanningStageLogger.open(
                    NEConfig.ecoPlanningStageDebug, planningRequestId, goal, amount, simulation)) {
                try {
                    ensureCompiled(cancellation);
                    ComponentPlanner.Outcome solved;
                    long componentStarted = ECOPlanningStageLogger.start();
                    try {
                        if (ordinaryRoute != null) {
                            budgetStage = "ordinary_dag";
                            solved = componentPlanner.planOrdinary(compiled, ordinaryRoute, inventorySnapshot, amount, cancellation);
                        } else if (liteCraftingMode) {
                            solved = componentPlanner.planLite(compiled, condensation, inventorySnapshot, amount,
                                    cyclePlanningEnabled, cancellation, candidate -> {
                                        var ready = buildResult(candidate, amount, simulation, startedNanos, callerCancellation);
                                        if (!ready.executable() && !(simulation && ready.status() == PlanningStatus.SUCCESS))
                                            return false;
                                        if (target == RouteTarget.AE2_LONG && ready.status() != PlanningStatus.SUCCESS) {
                                            // Keep looking for an AE2 route. A verified wide result can still tell
                                            // the segment planner to reduce the batch if the fixed route is blocked.
                                            widePreview[0] = ready;
                                            return false;
                                        }
                                        accepted[0] = ready;
                                        return true;
                                    });
                        } else {
                            if (activeSelection == null) synchronized (initializationLock) {
                                if (activeSelection == null) {
                                    budgetStage = "route_selection";
                                    activeSelection = componentPlanner.selectRoutes(condensation, cyclePlanningEnabled, cancellation);
                                }
                            }
                            budgetStage = "component_planning";
                            boolean improve = !simulation && target == RouteTarget.AE2_OR_EXACT
                                    && callerCancellation.improveCompletedPlans();
                            // Share the session allowance, but start a fresh optimization window for each amount.
                            var routeBudget = new ECOPlanningBudget(searchCancellation);
                            // Failed intermediate CRAFT_LESS probes are never displayed; do not retain their proof DAGs.
                            boolean retainProof = captureQuantityProof && (onReady != null || simulation);
                            solved = componentPlanner.planWithRouteFallback(
                                    compiled, condensation, activeSelection,
                                    inventorySnapshot, amount,
                                    cyclePlanningEnabled, ignorePatternSubstitutions, routeBudget,
                                    candidate -> {
                                        var status = candidate.status();
                                        if (target == RouteTarget.AE2_LONG
                                                && status == PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE) {
                                            return false;
                                        }
                                        ECOCancellation candidateCancellation = accepted[0] == null
                                                ? callerCancellation : routeBudget;
                                        var ready = buildResult(
                                                candidate, amount, simulation, startedNanos, candidateCancellation
                                        );
                                        candidateCancellation.checkpoint();
                                        // A successful preview ends the search without publishing a submittable job.
                                        if (simulation && ready.status() == PlanningStatus.SUCCESS) {
                                            accepted[0] = ready;
                                            return true;
                                        }
                                        if (!ready.executable()) {
                                            if (onReady != null && accepted[0] == null && !reportedMissing[0]
                                                     && candidate.hasMaterialReport()) {
                                                callerCancellation.checkpoint();
                                                attach(ready);
                                                reportedMissing[0] = true;
                                                onReady.accept(ready);
                                                ECOPlanningStageLogger.finish("first_material_report", startedNanos, true,
                                                     ready.status() + ": alternative routes remain unproven");
                                            }
                                            return false;
                                        }
                                        attach(ready);
                                        candidateCancellation.checkpoint();
                                        boolean first = accepted[0] == null;
                                        accepted[0] = ready;
                                        if (first && improve) {
                                            routeBudget.beginOptimization();
                                        }
                                        if (onReady != null) {
                                            onReady.accept(ready);
                                        }
                                        ECOPlanningStageLogger.finish(first ? "first_executable" : "improved_executable",
                                            startedNanos, true, "backend=" + (ready.status() == PlanningStatus.SUCCESS
                                                ? "AE2_LONG" : "ECO_EXACT"));
                                        return true;
                                    },
                                    improve, retainProof, target
                            );
                        }
                    } catch (InterruptedException | RuntimeException e) {
                        ECOPlanningStageLogger.finish("component_planning", componentStarted, false,
                                ECOPlanningStageLogger.exceptionReason(e));
                        throw e;
                    }
                    ECOPlanningStageLogger.finish("component_planning", componentStarted,
                            solved.status() == PlanningStatus.SUCCESS,
                            ECOPlanningStageLogger.resultReason(solved.status(), solved.trace()));
                    var result = accepted[0];
                    if (result == null) {
                        result = widePreview[0] != null && !solved.completeCandidate() ? widePreview[0]
                            : buildResult(solved, amount, simulation, startedNanos, callerCancellation);
                    }
                    if (accepted[0] != null) {
                        // Reuse the validated execution plan; rebuilding it after the window would add another
                        // potentially expensive validation pass. Only finish the search diagnostics and timing.
                        var diagnostics = new HashSet<>(result.trace().diagnostics());
                        for (var diagnostic : solved.trace().diagnostics()) {
                            if (diagnostics.add(diagnostic)) result.trace().addDiagnostic(diagnostic);
                        }
                    }
                    callerCancellation.checkpoint();
                    result.finishCalculation(elapsedSince(startedNanos));
                    attach(result);
                    if (ordinaryRoute != null && onReady != null && (result.executable()
                            || !result.exactMissingItems().isEmpty() && (result.status() == PlanningStatus.MISSING_ITEMS
                                || result.status() == PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE))) {
                        onReady.accept(result);
                    }
                    logTotal(startedNanos, result);
                    return result;
                } catch (InterruptedException e) {
                    if (accepted[0] != null) {
                        accepted[0].finishCalculation(elapsedSince(startedNanos));
                        logTotal(startedNanos, accepted[0]);
                        return accepted[0];
                    }
                    ECOPlanTrace trace = new ECOPlanTrace();
                    trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.CANCELLED,
                            "Crafting candidate calculation was cancelled"));
                    var result = new ECOPlanningResult(PlanningStatus.CANCELLED, bridge.unsupported(goal, amount), trace,
                            List.of(), List.of(),
                            List.of(), elapsedSince(startedNanos));
                    attach(result);
                    logTotal(startedNanos, result);
                    return result;
                } catch (ECOPlanningBudget.Exhausted exhausted) {
                    if (accepted[0] != null) {
                        accepted[0].trace().addDiagnostic(new PlannerDiagnostic(
                            PlannerDiagnostic.Code.ROUTE_OPTIMIZATION_BUDGET,
                            "stage=" + budgetStage + " " + exhausted.getMessage()));
                        accepted[0].finishCalculation(elapsedSince(startedNanos));
                        logTotal(startedNanos, accepted[0]);
                        return accepted[0];
                    }
                    ECOPlanTrace trace = new ECOPlanTrace();
                    trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.PLANNING_BUDGET_EXHAUSTED,
                            "stage=" + budgetStage + " " + exhausted.getMessage()));
                    var result = new ECOPlanningResult(
                            PlanningStatus.PLANNING_BUDGET_EXHAUSTED, bridge.unsupported(goal, amount), trace,
                            List.of(), List.of(), List.of(), elapsedSince(startedNanos)
                    );
                    attach(result);
                    logTotal(startedNanos, result);
                    return result;
                } catch (RuntimeException e) {
                    if (NEConfig.ecoPlanningStageDebug) LOGGER.error("[ECO-PLANNER] calculation failed goal={} amount={} simulation={} "
                                    + "cyclePlanningEnabled={} ignorePatternSubstitutions={} fuzzyItems={}",
                            goal, amount, simulation, cyclePlanningEnabled, ignorePatternSubstitutions,
                            fuzzyPlanningItemIds, e);
                    ECOPlanTrace trace = new ECOPlanTrace();
                    trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.INTERNAL_ERROR,
                            e.getClass().getSimpleName() + ": " + e.getMessage()));
                    var result = new ECOPlanningResult(PlanningStatus.INTERNAL_ERROR, bridge.unsupported(goal, amount), trace,
                            List.of(), List.of(),
                            List.of(), elapsedSince(startedNanos));
                    attach(result);
                    logTotal(startedNanos, result);
                    return result;
                }
            }
        }

        private ECOPlanningResult buildResult(ComponentPlanner.Outcome solved, long amount, boolean simulation,
                long startedNanos, ECOCancellation cancellation) throws InterruptedException {
            // Completed reports can be published after a search slice expires, but never after cancellation/reload.
            cancellation.checkpoint();
            if (compiledContractGeneration != AE2PatternIntrospection.reloadGeneration()) {
                throw new IllegalStateException("PATTERN_CONTRACT_CHANGED_DURING_PLANNING");
            }
            long validationStarted = ECOPlanningStageLogger.start();
            solved = rejectUnclosedSuccess(solved, amount);
            ECOPlanningStageLogger.finish("material_closure_validation", validationStarted, solved.completeCandidate(),
                ECOPlanningStageLogger.resultReason(solved.status(), solved.trace()));
            boolean multiplePaths = compiled.multiplePaths();
            long bridgeStarted = ECOPlanningStageLogger.start();
            var plan = switch (solved.status()) {
                case SUCCESS -> bridge.success(goal, amount, simulation, multiplePaths, solved.state());
                case MISSING_ITEMS, PARTIAL, CYCLE_UNRESOLVED ->
                    bridge.partial(goal, amount, multiplePaths, solved.state());
                default -> bridge.unsupported(goal, amount);
            };
            ECOPlanningStageLogger.finish("ae2_plan_bridge", bridgeStarted, plan != null, solved.status().name());
            long provenanceStarted = ECOPlanningStageLogger.start();
            var provenance = solved.state().executionProvenance();
            ECOPlanningStageLogger.finish("provenance_freeze", provenanceStarted, true, null);
            var state = solved.state();
            var result = ECOPlanningResult.fromExact(solved.status(), plan, solved.trace().copy(), solved.cycles(),
                solved.components(), solved.executionComponentOrder(), elapsedSince(startedNanos), null, provenance,
                state.plannerPatternTimes(), state.usedAmounts(), state.emittedAmounts(), state.missingAmounts());
            result.setToolUsage(state.toolUsage);
            result.setTheoreticalBytes(state.plannerBytes());
            result.setFuzzyPlanningItemIds(fuzzyPlanningItemIds);
            long executionStarted = ECOPlanningStageLogger.start();
            String error = result.status() == PlanningStatus.SUCCESS ? result.executionPlanError()
                : solved.completeCandidate() ? result.exactPlanError() : null;
            ECOPlanningStageLogger.finish("execution_plan_validation", executionStarted, error == null, error);
            if (result.status() == PlanningStatus.SUCCESS && error != null) {
                return rejectExecutionPlanFailure(result, amount, simulation, startedNanos);
            }
            if (error != null) result.trace().addDiagnostic(new PlannerDiagnostic(
                PlannerDiagnostic.Code.EXACT_EXECUTION_INVALID, error));
            return result;
        }

        private void ensureCompiled(ECOCancellation cancellation) throws InterruptedException {
            if (remainingSearch) {
                cancellation.checkpoint();
                return;
            }
            if (compiled != null && (condensation != null || ordinaryRoute != null)
                    && compiledContractGeneration == AE2PatternIntrospection.reloadGeneration()) {
                long reused = ECOPlanningStageLogger.start();
                ECOPlanningStageLogger.finish("structural_initialization", reused, true, "REUSED");
                return;
            }
            synchronized (initializationLock) {
                long contractGeneration = AE2PatternIntrospection.reloadGeneration();
                if (compiledContractGeneration != contractGeneration) {
                    compiled = null;
                    condensation = null;
                    ordinaryRoute = null;
                    activeSelection = null;
                }
                long snapshotRevision = CompiledStructureCache.providerRevision(craftingService);
                long providerRevision = CompiledStructureCache.revision(craftingService);
                var cached = CompiledStructureCache.get(craftingService, providerRevision, contractGeneration, goal,
                        cyclePlanningEnabled, ignorePatternSubstitutions, fuzzyPlanningItemIds);
                if (cached != null) {
                    useStructure(cached, snapshotRevision, contractGeneration);
                    ECOPlanningStageLogger.finish("structural_initialization", ECOPlanningStageLogger.start(),
                            true, "CACHED_PROVIDER_REVISION=" + providerRevision);
                    return;
                }
                if (compiled == null) liteCraftingMode = ignorePatternSubstitutions;
                if (compiled == null) {
                    long stageStarted = ECOPlanningStageLogger.start();
                    try {
                        compiled = compiler.compile(craftingService, goal, cyclePlanningEnabled,
                                liteCraftingMode, fuzzyPlanningItemIds, cancellation);
                        ECOPlanningStageLogger.finish("network_compile", stageStarted, true, null);
                    } catch (InterruptedException | RuntimeException e) {
                        ECOPlanningStageLogger.finish("network_compile", stageStarted, false,
                                ECOPlanningStageLogger.exceptionReason(e));
                        throw e;
                    }
                }
                if (condensation == null && ordinaryRoute == null) {
                    ordinaryRoute = liteCraftingMode || !fuzzyPlanningItemIds.isEmpty() ? null
                        : AcyclicCraftingSolver.ordinaryRoute(compiled, cancellation);
                }
                if (condensation == null && ordinaryRoute == null) {
                    long graphStarted = ECOPlanningStageLogger.start();
                    var graph = graphBuilder.build(compiled, cancellation);
                    ECOPlanningStageLogger.finish("graph_build", graphStarted, true, null);
                    long sccStarted = ECOPlanningStageLogger.start();
                    var sccs = sccAnalyzer.analyze(graph, cancellation);
                    ECOPlanningStageLogger.finish("scc_analysis", sccStarted, true, null);
                    long condensationStarted = ECOPlanningStageLogger.start();
                    condensation = CondensationGraph.build(graph, sccs, cancellation);
                    ECOPlanningStageLogger.finish("condensation_graph", condensationStarted, true, null);
                }
                if (contractGeneration != AE2PatternIntrospection.reloadGeneration()) {
                    compiled = null;
                    condensation = null;
                    ordinaryRoute = null;
                    throw new IllegalStateException("PATTERN_CONTRACT_CHANGED_DURING_COMPILATION");
                }
                compiledProviderRevision = snapshotRevision;
                compiledContractGeneration = contractGeneration;
                CompiledStructureCache.put(craftingService, providerRevision, contractGeneration, goal, cyclePlanningEnabled,
                        ignorePatternSubstitutions, fuzzyPlanningItemIds, new CompiledStructureCache.Structure(compiled, condensation, liteCraftingMode, ordinaryRoute));
            }
        }

        boolean belongsTo(ICraftingService service) {
            return craftingService == service;
        }

        boolean isStructureCurrent() {
            return compiled != null && compiledProviderRevision >= 0
                    && compiledProviderRevision == CompiledStructureCache.revision(craftingService)
                    && compiledContractGeneration == AE2PatternIntrospection.reloadGeneration();
        }

        @org.jetbrains.annotations.Nullable
        CompiledNetwork currentNetwork() {
            return isStructureCurrent() ? compiled : null;
        }

        Session forkRemaining(PlannerInventorySnapshot stock, ECOCancellation cancellation) {
            var network = currentNetwork();
            if (network == null) {
                throw new IllegalStateException("STALE_PLANNING_STRUCTURE");
            }
            var fork = new Session(craftingService, goal, stock, cyclePlanningEnabled,
                    ignorePatternSubstitutions, fuzzyPlanningItemIds, false);
            // The running CPU owns its inputs and may not request fresh emissions.
            fork.compiled = new CompiledNetwork(
                    goal, network.producers(), Set.of(),
                    network.reachablePatternCount(), network.edgeCount(), network.fastProducers(),
                    network.multiplePaths(), network.materialRoute(), network.materialAlternatives()
            );
            fork.condensation = condensation;
            fork.ordinaryRoute = ordinaryRoute;
            fork.liteCraftingMode = liteCraftingMode;
            fork.compiledProviderRevision = compiledProviderRevision;
            fork.compiledContractGeneration = compiledContractGeneration;
            fork.remainingSearch = true;
            fork.planningBudget = new ECOPlanningBudget(
                    cancellation, ECOPlanningImprovements.MAX_WORK, ECOPlanningImprovements.MAX_NANOS, System::nanoTime
            );
            return fork;
        }

        PlannerInventorySnapshot inventorySnapshot() { return inventorySnapshot; }

        private void logTotal(long startedNanos, ECOPlanningResult result) {
            if (NEConfig.ecoPlanningStageDebug) result.trace().diagnostics().stream()
                .filter(d -> d.code() == PlannerDiagnostic.Code.CYCLE_BUDGET_EXHAUSTED
                        || d.code() == PlannerDiagnostic.Code.PLANNING_BUDGET_EXHAUSTED)
                .findFirst().ifPresent(d -> LOGGER.warn(
                    "[ECO-PLANNER] {} request={} goal={} amount={} elapsedMs={} detail={}",
                    d.code(), planningRequestId, goal, result.plan().finalOutput().amount(),
                    elapsedSince(startedNanos) / 1_000_000.0D, d.message()));
            ECOPlanningStageLogger.finish("total", startedNanos, result.status() == PlanningStatus.SUCCESS,
                    ECOPlanningStageLogger.resultReason(result.status(), result.trace()));
        }

        /**
         * A SUCCESS result that claims cycle expectation but has no executable plan must never reach
         * submission: it would publish the illegal combination cycleExpected=true + phaseCount=0. Convert it
         * to an explicit FAILED (INTERNAL_ERROR) result so the runner selects the native fallback instead.
         */
        private ECOPlanningResult rejectExecutionPlanFailure(ECOPlanningResult result, long amount,
                                                             boolean simulation, long startedNanos) {
            String reason = result.executionPlanError();
            ECOPlanTrace trace = result.trace();
            trace.addDiagnostic(new PlannerDiagnostic(PlannerDiagnostic.Code.INTERNAL_ERROR,
                    "EXECUTION_PLAN_FAILED:" + reason));
            var rejected = new ECOPlanningResult(PlanningStatus.INTERNAL_ERROR, bridge.unsupported(
                    result.plan().finalOutput().what(), amount), trace, result.cycles(),
                    result.components(), result.executionComponentOrder(), elapsedSince(startedNanos));
            rejected.setFuzzyPlanningItemIds(result.fuzzyPlanningItemIds());
            attach(rejected);
            return rejected;
        }

        private ComponentPlanner.Outcome rejectUnclosedSuccess(ComponentPlanner.Outcome solved, long amount) {
            if (solved.status() != PlanningStatus.SUCCESS && !solved.completeCandidate()) return solved;
            var issue = ECOPlanMaterialValidator.firstDeficit(solved.state(), goal, amount, compiled,
                liteCraftingMode);
            if (issue == null) return solved;

            String key = issue.key() == null ? "<plan>" : issue.key().toString();
            String message = "Raw AE2 task vector is not materially closed: key=" + key
                    + " required=" + issue.required() + " supplied=" + issue.supplied()
                    + " reason=" + issue.reason();
            var rejectedTrace = solved.trace().copy();
            rejectedTrace.addDiagnostic(new PlannerDiagnostic(
                    PlannerDiagnostic.Code.PLAN_MATERIAL_CLOSURE_INVALID, message));
            // Preserve AE2's normal missing-item contract. The first calculation can therefore render the
            // deficit as a red row and disable Start, while the exact closure diagnostic remains available in
            // the ECO report. Treating this as PARTIAL_UNSUPPORTED would invoke the native fallback, whose
            // virtual/emittable producers can incorrectly make the same material look available.
            var rejectedState = solved.state().copy();
            if (issue.key() != null) rejectedState.markMissing(issue.key(), issue.required().subtract(issue.supplied()));
            return new ComponentPlanner.Outcome(rejectedState.executionAmountIssues().isEmpty()
                    ? PlanningStatus.MISSING_ITEMS : PlanningStatus.PLANNED_BUT_AMOUNT_UNREPRESENTABLE,
                    rejectedState, rejectedTrace,
                    solved.cycles(), solved.components(), solved.executionComponentOrder());
        }

        private void attach(ECOPlanningResult result) {
            result.setLiteCraftingMode(liteCraftingMode);
            if ((Object) result.plan() instanceof ECOCraftingPlanDiagnostics diagnostics) {
                diagnostics.neoecoae$setPlanningResult(result);
            }
            if (remainingSearch) {
                return;
            }
            if (result.plan() != null) {
                ECOPlanningResultRegistry.register(result.plan(), result);
            }
        }

        private long elapsedSince(long startedNanos) {
            long now = System.nanoTime();
            return now >= startedNanos ? now - startedNanos : 0L;
        }
    }

    public Session createSession(ICraftingService service, AEKey goal, KeyCounter inventory) {
        return new Session(service, goal, inventory, false, false, Set.of());
    }

    Session createSession(ICraftingService service, AEKey goal, PlannerInventorySnapshot inventory,
            ECOPlannerOptions options, boolean captureQuantityProof) {
        return new Session(service, goal, inventory, options.cyclePlanningEnabled(), options.ignorePatternSubstitutions(),
            options.fuzzyPlanningItemIds(), captureQuantityProof);
    }

    public Session createSession(ICraftingService service, AEKey goal, PlannerInventorySnapshot inventory,
                                 boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions,
                                 Set<ResourceLocation> fuzzyPlanningItemIds) {
        return new Session(service, goal, inventory, cyclePlanningEnabled, ignorePatternSubstitutions,
                fuzzyPlanningItemIds, false);
    }

    /** @deprecated Planning logs are controlled by the global debug configuration. */
    @Deprecated
    public Session createSession(ICraftingService service, AEKey goal, PlannerInventorySnapshot inventory,
                                 boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions,
                                 Set<ResourceLocation> fuzzyPlanningItemIds, boolean planningLogEnabled) {
        return createSession(service, goal, inventory, cyclePlanningEnabled, ignorePatternSubstitutions,
                fuzzyPlanningItemIds);
    }

    public Session createSession(ICraftingService service, AEKey goal, KeyCounter inventory,
                                 boolean cyclePlanningEnabled) {
        return new Session(service, goal, inventory, cyclePlanningEnabled, false, Set.of());
    }

    public Session createSession(ICraftingService service, AEKey goal, KeyCounter inventory,
                                 boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions) {
        return new Session(service, goal, inventory, cyclePlanningEnabled, ignorePatternSubstitutions, Set.of());
    }

    public Session createSession(ICraftingService service, AEKey goal, KeyCounter inventory,
                                 boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions,
                                 Set<ResourceLocation> fuzzyPlanningItemIds) {
        return new Session(service, goal, inventory, cyclePlanningEnabled, ignorePatternSubstitutions,
                fuzzyPlanningItemIds);
    }

    /** @deprecated Planning logs are controlled by the global debug configuration. */
    @Deprecated
    public Session createSession(ICraftingService service, AEKey goal, KeyCounter inventory,
                                 boolean cyclePlanningEnabled, boolean ignorePatternSubstitutions,
                                 Set<ResourceLocation> fuzzyPlanningItemIds, boolean planningLogEnabled) {
        return new Session(service, goal, inventory, cyclePlanningEnabled, ignorePatternSubstitutions,
                fuzzyPlanningItemIds);
    }

}
