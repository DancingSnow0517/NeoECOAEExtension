package cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.amount.NEMath;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingDependencyGraph;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingGraphEdge;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingGraphNode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.PatternDependencyEdges;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.component.CycleComponent;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.CondensationGraph;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.CycleStructure;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.SccComponent;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.TarjanSccAnalyzer;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.AcyclicSolveMetrics;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** Selects one actual producer route before numeric solving; the universe never decides cyclicity. */
public final class ActiveRouteSelector {
    private static final long MAX_ROUTE_WORK = 4_000_000L;
    private static final long MIN_ROUTE_WORK = 4_096L;

    public record Selection(
        boolean acyclic,
        Map<AEKey, Integer> choices,
        CondensationGraph condensation,
        List<CycleComponent> cyclicComponents,
        List<CompiledPattern> deferredCyclicCandidates,
        boolean budgetExhausted
    ) {
        public Selection {



        }

        /** Compatibility constructor for callers that do not need budget diagnostics. */
        public Selection(boolean acyclic, Map<AEKey, Integer> choices, CondensationGraph condensation,
                List<CycleComponent> cyclicComponents, List<CompiledPattern> deferredCyclicCandidates) {
            this(acyclic, choices, condensation, cyclicComponents, deferredCyclicCandidates, false);
        }

        public Status status() {
            return budgetExhausted ? Status.BUDGET_EXHAUSTED : acyclic ? Status.ACYCLIC : Status.CYCLIC;
        }

        public enum Status { ACYCLIC, CYCLIC, BUDGET_EXHAUSTED }
    }

    private final TarjanSccAnalyzer tarjan = new TarjanSccAnalyzer();

    public Selection select(CraftingDependencyGraph universe, ECOCancellation cancellation)
            throws InterruptedException {
        return select(universe, true, cancellation);
    }

    /**
     * Selects the active producer route. When cycle avoidance is disabled, the first supported producer of
     * every key is analyzed exactly once; cyclic alternatives are not searched.
     */
    public Selection select(CraftingDependencyGraph universe, boolean avoidCycles,
            ECOCancellation cancellation) throws InterruptedException {
        var choices = initialChoices(universe);
        if (!avoidCycles) {
            return selectWithChoices(universe, choices, cancellation);
        }

        var deferred = new ArrayList<CompiledPattern>();
        var budget = RouteWorkBudget.create(universe);
        var initialActive = activeGraph(universe, choices, cancellation);
        if (!budget.consume(budget.analysisWork())) {
            Analysis exhausted = analyze(initialActive, cancellation);
            return finish(choices, exhausted.sccs(), exhausted.graph(), deferred, true, cancellation);
        }
        Analysis initial = analyze(initialActive, cancellation);
        List<SccComponent> cyclic = cyclicComponents(initial.sccs());
        if (cyclic.isEmpty()) {
            return finish(choices, initial.sccs(), initial.graph(), deferred, false, cancellation);
        }

        Set<List<Integer>> visited = new ObjectOpenHashSet<>();
        visited.add(choiceVector(universe, choices));
        ArrayDeque<SearchFrame> frames = new ArrayDeque<>();
        Analysis current = initial;
        while (true) {
            cancellation.checkpoint();
            cyclic = cyclicComponents(current.sccs());
            if (cyclic.isEmpty()) {
                // Every state that reaches this point has passed a complete Tarjan analysis.
                return finish(choices, current.sccs(), current.graph(), deferred, false, cancellation);
            }

            var branches = candidateBranches(current.graph(), cyclic, choices, universe, budget, cancellation);
            if (branches.budgetExhausted()) {
                return finish(choices, current.sccs(), current.graph(), deferred, true, cancellation);
            }
            if (!branches.changes().isEmpty()) {
                frames.push(new SearchFrame(branches.changes()));
            }
            if (!advanceSearch(frames, choices, deferred, universe, visited)) {
                // All bounded combinations were exhausted. The root state is restored by advanceSearch.
                return finish(choices, initial.sccs(), initial.graph(), deferred, false, cancellation);
            }

            if (!budget.consume(budget.analysisWork())) {
                SearchFrame appliedFrame = frames.peek();
                if (appliedFrame != null && appliedFrame.applied() != null) {
                    undo(appliedFrame.applied(), choices);
                    appliedFrame.applied(null);
                }
                return finish(choices, current.sccs(), current.graph(), deferred, true, cancellation);
            }
            current = analyze(activeGraph(universe, choices, cancellation), cancellation);
        }
    }

    private static Map<AEKey, Integer> initialChoices(CraftingDependencyGraph universe) {
        var choices = new Object2IntLinkedOpenHashMap<AEKey>(universe.nodes().size());
        for (var key : universe.nodes().keySet()) {
            choices.put(key, 0);
        }
        return choices;
    }

    /** Build a route for one explicit producer, including a self-loop that cycle avoidance skipped. */
    public Selection selectWithPattern(CraftingDependencyGraph universe, AEKey key, CompiledPattern pattern,
            ECOCancellation cancellation) throws InterruptedException {
        int index = universe.fastProducersOf(key).indexOf(pattern);
        if (index < 0) {
            throw new IllegalArgumentException("Pattern is not a supported producer of " + key);
        }
        var choices = initialChoices(universe);
        choices.put(key, index);
        return selectWithChoices(universe, choices, cancellation);
    }

    public Selection selectWithChoices(
            CraftingDependencyGraph universe,
            Map<AEKey, Integer> choices,
            ECOCancellation cancellation
    ) throws InterruptedException {
        return selectWithChoices(universe, choices, cancellation, null);
    }

    public Selection selectWithChoices(
            CraftingDependencyGraph universe,
            Map<AEKey, Integer> choices,
            ECOCancellation cancellation,
            @Nullable AcyclicSolveMetrics metrics
    ) throws InterruptedException {
        long started = metrics == null ? 0L : System.nanoTime();
        CraftingDependencyGraph active;
        try {
            if (metrics != null) {
                metrics.activeGraphBuilds++;
            }
            active = activeGraph(universe, choices, cancellation);
        } finally {
            if (metrics != null) {
                metrics.activeGraphNanos += System.nanoTime() - started;
            }
        }
        var analysis = analyze(active, cancellation, metrics);
        return finish(choices, analysis.sccs(), analysis.graph(), List.of(), false, cancellation, metrics);
    }

    /**
     * Speculative route only. A chosen secondary producer still consumes its real inputs.
     * Incidental co-products remain available to JointOutputDemandQueue, but are not
     * prerequisites. The caller must validate the firing order or retry the full graph.
     */
    public Selection selectMaterialRoute(CraftingDependencyGraph universe, ECOCancellation cancellation)
            throws InterruptedException {
        return selectMaterialRoute(universe, Map.of(), cancellation);
    }

    public Selection selectMaterialRoute(CraftingDependencyGraph universe, Map<AEKey, Integer> baseline,
            ECOCancellation cancellation) throws InterruptedException {
        var choices = new Object2IntLinkedOpenHashMap<AEKey>(baseline);
        // A primary loop may have an independent source (e.g. electrolysis). Switch only
        // affected views. A switch can expose a different loop upstream. Each pass
        // advances at least one index, so this pass cannot oscillate between producers.
        while (true) {
            Selection selected = materialRoute(universe, choices, cancellation);
            boolean changed = false;
            for (var cycle : selected.cyclicComponents()) {
                var members = Set.copyOf(cycle.members());
                for (var key : cycle.members()) {
                    cancellation.checkpoint();
                    var offered = universe.fastProducersOf(key);
                    for (int i = choices.getInt(key) + 1; i < offered.size(); i++) {
                        if (offered.get(i).inputs().stream().noneMatch(input -> members.contains(input.key()))) {
                            choices.put(key, i);
                            changed = true;
                            break;
                        }
                    }
                }
            }
            if (!changed) return selected;
        }
    }

    /** Reclassify only dependencies reached from the goal. Feedback edges may originate
     * at a returned key, so check the selected view of the pattern, not the edge source. */
    private Selection materialRoute(CraftingDependencyGraph universe, Map<AEKey, Integer> choices,
            ECOCancellation cancellation) throws InterruptedException {
        Map<AEKey, CraftingGraphNode> nodes = new Object2ObjectLinkedOpenHashMap<>();
        List<CraftingGraphEdge> edges = new ArrayList<>();
        var pending = new ArrayDeque<AEKey>();
        pending.add(universe.goal());
        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            var key = pending.removeFirst();
            if (nodes.containsKey(key)) continue;
            var selected = selectedView(universe, choices, key);
            nodes.put(key, selectedNode(key, selected));
            for (var edge : universe.outgoing(key)) {
                if (CycleStructure.kind(edge) == CycleStructure.EdgeKind.ORDERING) continue;
                var owner = edge.pattern().producedKey();
                if (edge.pattern() != (key.equals(owner) ? selected : selectedView(universe, choices, owner))) continue;
                edges.add(edge);
                pending.addLast(edge.requiredInput());
            }
        }
        var graph = new CraftingDependencyGraph(universe.goal(), nodes, edges);
        return finish(choices, tarjan.analyze(graph, cancellation), graph, List.of(), false, cancellation);
    }

    private static @Nullable CompiledPattern selectedView(
            CraftingDependencyGraph universe,
            Map<AEKey, Integer> choices,
            AEKey key
    ) {
        var candidates = universe.fastProducersOf(key);
        int index = choices.getOrDefault(key, 0);
        return index >= 0 && index < candidates.size() ? candidates.get(index) : null;
    }

    /**
     * Tarjan over the active route, without byproduct-ordering edges that close no material loop.
     *
     * <p>{@link cn.dancingsnow.neoecoae.grid.crafting.planner.graph.PatternDependencyEdges} links every byproduct to its
     * pattern's primary output so a byproduct consumer is scheduled after the pattern. Byproducts that cross-link
     * chains (A's pattern also yields B, B's pattern also yields A) therefore close rings that move no material.
     * Such a ring needs no seed and no cycle solver: the DAG pass still credits byproducts through its joint-output
     * demand queue and rejects a credit that would form a real supplier cycle. An ordering edge whose byproduct is
     * made from inputs inside the same material core is kept, so real feedback (a byproduct converted back into
     * its own pattern's input, seeds, catalysts, returned containers) still forms its cycle component.
     */
    private Analysis analyze(CraftingDependencyGraph active, ECOCancellation cancellation) throws InterruptedException {
        return analyze(active, cancellation, null);
    }

    private Analysis analyze(CraftingDependencyGraph active, ECOCancellation cancellation, AcyclicSolveMetrics metrics)
            throws InterruptedException {
        List<SccComponent> sccs = analyzeSccs(active, cancellation, metrics);
        Set<CraftingGraphEdge> dropped = new ObjectOpenHashSet<>();
        for (SccComponent scc : sccs) {
            cancellation.checkpoint();
            if (scc.cyclic()) dropped.addAll(CycleStructure.redundantOrderingEdges(scc.members(), scc.internalEdges()));
        }
        if (dropped.isEmpty()) return new Analysis(active, sccs, sccs);
        List<CraftingGraphEdge> kept = new ArrayList<>(active.edges().size() - dropped.size());
        for (CraftingGraphEdge edge : active.edges()) if (!dropped.contains(edge)) kept.add(edge);
        long started = metrics == null ? 0L : System.nanoTime();
        CraftingDependencyGraph pruned;
        try {
            if (metrics != null) metrics.prunedGraphBuilds++;
            pruned = new CraftingDependencyGraph(active.goal(), active.nodes(), kept);
        } finally {
            if (metrics != null) metrics.prunedGraphNanos += System.nanoTime() - started;
        }
        return new Analysis(pruned, analyzeSccs(pruned, cancellation, metrics), sccs);
    }

    private List<SccComponent> analyzeSccs(CraftingDependencyGraph graph, ECOCancellation cancellation,
            AcyclicSolveMetrics metrics) throws InterruptedException {
        long started = metrics == null ? 0L : System.nanoTime();
        try {
            if (metrics != null) metrics.sccPasses++;
            return tarjan.analyze(graph, cancellation);
        } finally {
            if (metrics != null) metrics.sccNanos += System.nanoTime() - started;
        }
    }

    private static Selection finish(Map<AEKey, Integer> choices,
            List<SccComponent> sccs, CraftingDependencyGraph active, List<CompiledPattern> deferred,
            boolean budgetExhausted, ECOCancellation cancellation) throws InterruptedException {
        return finish(choices, sccs, active, deferred, budgetExhausted, cancellation, null);
    }

    private static Selection finish(Map<AEKey, Integer> choices,
            List<SccComponent> sccs, CraftingDependencyGraph active, List<CompiledPattern> deferred,
            boolean budgetExhausted, ECOCancellation cancellation, AcyclicSolveMetrics metrics) throws InterruptedException {
        long started = metrics == null ? 0L : System.nanoTime();
        CondensationGraph condensation;
        try {
            if (metrics != null) metrics.condensationBuilds++;
            condensation = CondensationGraph.build(active, sccs, cancellation);
        } finally {
            if (metrics != null) metrics.condensationNanos += System.nanoTime() - started;
        }
        List<CycleComponent> cycles = condensation.cycles();
        return new Selection(cycles.isEmpty() && !budgetExhausted, choices, condensation,
            cycles, deferred, budgetExhausted);
    }

    private static List<SccComponent> cyclicComponents(List<SccComponent> sccs) {
        return sccs.stream().filter(SccComponent::cyclic).toList();
    }

    private static CandidateBranches candidateBranches(CraftingDependencyGraph active,
            List<SccComponent> cyclic, Map<AEKey, Integer> choices,
            CraftingDependencyGraph universe, RouteWorkBudget budget,
            ECOCancellation cancellation) throws InterruptedException {
        List<ChoiceChange> hopeful = new ArrayList<>();
        List<ChoiceChange> definiteCycle = new ArrayList<>();
        for (SccComponent scc : cyclic) {
            cancellation.checkpoint();
            for (AEKey member : scc.members()) {
                var candidates = universe.fastProducersOf(member);
                int current = choices.getOrDefault(member, 0);
                for (int candidateIndex = 0; candidateIndex < candidates.size(); candidateIndex++) {
                    if (candidateIndex == current) continue;
                    CompiledPattern candidate = candidates.get(candidateIndex);
                    Precheck precheck = definitelyCyclic(active, member, candidates.get(current), candidate,
                        budget, cancellation);
                    if (precheck.budgetExhausted()) return new CandidateBranches(List.of(), true);
                    ChoiceChange change = new ChoiceChange(member, current, candidateIndex);
                    if (precheck.definitelyCyclic()) definiteCycle.add(change);
                    else hopeful.add(change);
                }
            }
        }
        // A candidate that does not close a currently reachable path is tried first. Definite-cycle candidates
        // remain in the list so a later change in another member can make their old path disappear; this preserves
        // complete bounded combination search instead of turning the precheck into an unsafe pruning rule.
        hopeful.addAll(definiteCycle);
        return new CandidateBranches(hopeful, false);
    }

    private static Precheck definitelyCyclic(CraftingDependencyGraph active, AEKey member,
            CompiledPattern current, CompiledPattern candidate, RouteWorkBudget budget,
            ECOCancellation cancellation) throws InterruptedException {
        for (var edge : PatternDependencyEdges.of(
                member, candidate, key -> key.equals(member) ? List.of(candidate) : active.fastProducersOf(key)
        )) {
            cancellation.checkpoint();
            if (!budget.consume(1L)) return new Precheck(false, true);
            if (edge.producer().equals(edge.requiredInput())) return new Precheck(true, false);
            if (canReach(active, edge.requiredInput(), edge.producer(), current, budget, cancellation)) {
                return new Precheck(true, false);
            }
        }
        return new Precheck(false, false);
    }

    private static boolean canReach(CraftingDependencyGraph graph, AEKey start, AEKey goal,
            CompiledPattern removedPattern, RouteWorkBudget budget, ECOCancellation cancellation)
            throws InterruptedException {
        if (start.equals(goal)) return true;
        ArrayDeque<AEKey> queue = new ArrayDeque<>();
        Set<AEKey> seen = new ObjectOpenHashSet<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            cancellation.checkpoint();
            AEKey node = queue.removeFirst();
            for (CraftingGraphEdge edge : graph.outgoing(node)) {
                if (edge.pattern() == removedPattern) continue;
                if (!budget.consume(1L)) return false;
                AEKey target = edge.requiredInput();
                if (target.equals(goal)) return true;
                if (seen.add(target)) queue.addLast(target);
            }
        }
        return false;
    }

    private static boolean advanceSearch(ArrayDeque<SearchFrame> frames, Map<AEKey, Integer> choices,
            List<CompiledPattern> deferred,
            CraftingDependencyGraph universe, Set<List<Integer>> visited) {
        while (!frames.isEmpty()) {
            SearchFrame frame = frames.peek();
            if (frame.applied() != null) {
                undo(frame.applied(), choices);
                frame.applied(null);
            }
            while (frame.next() < frame.changes().size()) {
                ChoiceChange change = frame.changes().get(frame.next());
                frame.next(frame.next() + 1);
                apply(change, choices, universe, deferred);
                frame.applied(change);
                if (visited.add(choiceVector(universe, choices))) return true;
                undo(change, choices);
                frame.applied(null);
            }
            frames.pop();
        }
        return false;
    }

    private static void apply(ChoiceChange change, Map<AEKey, Integer> choices,
            CraftingDependencyGraph universe, List<CompiledPattern> deferred) {
        choices.put(change.key(), change.nextChoice());
        var candidates = universe.fastProducersOf(change.key());
        if (change.previousChoice() >= 0 && change.previousChoice() < candidates.size()) {
            deferred.add(candidates.get(change.previousChoice()));
        }
    }

    private static void undo(ChoiceChange change, Map<AEKey, Integer> choices) {
        choices.put(change.key(), change.previousChoice());
    }

    private static List<Integer> choiceVector(CraftingDependencyGraph universe, Map<AEKey, Integer> choices) {
        List<Integer> vector = new ArrayList<>(universe.nodes().size());
        for (AEKey key : universe.nodes().keySet()) vector.add(choices.getOrDefault(key, 0));
        return vector;
    }

    private static CraftingGraphNode selectedNode(AEKey key, @Nullable CompiledPattern selected) {
        return new CraftingGraphNode(key, selected == null ? List.of() : List.of(selected));
    }

    /** Active routes clamp an oversized choice to the last producer. Material trials require an exact index. */
    private static @Nullable CompiledPattern activePattern(
            CraftingDependencyGraph universe,
            Map<AEKey, Integer> choices,
            AEKey key
    ) {
        var candidates = universe.fastProducersOf(key);
        int index = Math.min(choices.getOrDefault(key, 0), candidates.size() - 1);
        return index < 0 ? null : candidates.get(index);
    }

    private static List<CraftingGraphEdge> patternEdges(CraftingGraphNode node, Map<AEKey, CraftingGraphNode> nodes) {
        if (node.candidatePatterns().isEmpty()) {
            return List.of();
        }
        return PatternDependencyEdges.of(node.key(), node.candidatePatterns().get(0), output -> {
            var view = nodes.get(output);
            return view == null ? List.of() : view.candidatePatterns();
        });
    }

    private static CraftingDependencyGraph activeGraph(
            CraftingDependencyGraph universe,
            Map<AEKey, Integer> choices,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var nodes = new Object2ObjectLinkedOpenHashMap<AEKey, CraftingGraphNode>(universe.nodes().size());
        for (var key : universe.nodes().keySet()) {
            cancellation.checkpoint();
            var selected = activePattern(universe, choices, key);
            nodes.put(key, selectedNode(key, selected));
        }
        return assembleGraph(universe.goal(), nodes, null, cancellation);
    }

    /** Read rows in node order, even when a retry refreshed sibling views in a different order. */
    private static CraftingDependencyGraph assembleGraph(
            AEKey goal,
            Map<AEKey, CraftingGraphNode> nodes,
            @Nullable Map<AEKey, List<CraftingGraphEdge>> cachedRows,
            ECOCancellation cancellation
    ) throws InterruptedException {
        var edges = new ArrayList<CraftingGraphEdge>();
        for (var node : nodes.values()) {
            cancellation.checkpoint();
            edges.addAll(cachedRows == null ? patternEdges(node, nodes) : cachedRows.get(node.key()));
        }
        for (var edge : edges) {
            nodes.computeIfAbsent(edge.producer(), key -> selectedNode(key, null));
            nodes.computeIfAbsent(edge.requiredInput(), key -> selectedNode(key, null));
        }
        return new CraftingDependencyGraph(goal, nodes, edges);
    }

    /**
     * A solve-local cache of the numeric retry's cycle guard, never an externally published Selection.
     * Rows are indexed by producer view, not edge source: secondary-output edges can start at another key.
     */
    public static final class RetryCheck {
        private final CraftingDependencyGraph universe;
        private final Set<IPatternDetails> deferred;
        private final AcyclicSolveMetrics metrics;
        private final ActiveRouteSelector selector = new ActiveRouteSelector();
        private final Map<AEKey, CraftingGraphNode> nodes = new Object2ObjectLinkedOpenHashMap<>();
        private final Map<AEKey, List<CraftingGraphEdge>> rows = new Object2ObjectLinkedOpenHashMap<>();
        private final Map<IPatternDetails, Set<AEKey>> views = new HashMap<>();
        private final Object2IntOpenHashMap<AEKey> componentByKey = new Object2IntOpenHashMap<>();
        private final Set<AEKey> cyclicKeys = new ObjectOpenHashSet<>();
        private boolean analyzed;
        private boolean ordered;
        private boolean requiresCycle;

        public RetryCheck(CraftingDependencyGraph universe, Set<IPatternDetails> deferred,
                AcyclicSolveMetrics metrics, ECOCancellation cancellation) throws InterruptedException {
            this.universe = universe;
            this.deferred = deferred;
            this.metrics = metrics;
            componentByKey.defaultReturnValue(-1);
            for (AEKey key : universe.nodes().keySet()) {
                cancellation.checkpoint();
                for (var pattern : universe.fastProducersOf(key)) {
                    views.computeIfAbsent(pattern.details(), ignored -> new ObjectOpenHashSet<>()).add(key);
                }
            }
        }

        public boolean requiresCycle(Map<AEKey, Integer> choices, ECOCancellation cancellation) throws InterruptedException {
            try {
                return check(choices, cancellation);
            } catch (InterruptedException | RuntimeException failure) {
                // A checkpoint may interrupt a partially updated row set or SCC analysis.
                analyzed = false;
                nodes.clear();
                rows.clear();
                throw failure;
            }
        }

        private boolean check(Map<AEKey, Integer> choices, ECOCancellation cancellation) throws InterruptedException {
            long started = metrics == null ? 0L : System.nanoTime();
            CraftingDependencyGraph active;
            try {
                Set<AEKey> affected = new ObjectOpenHashSet<>();
                for (var key : universe.nodes().keySet()) {
                    cancellation.checkpoint();
                    var selected = activePattern(universe, choices, key);
                    var oldNode = nodes.get(key);
                    var previous = oldNode == null || oldNode.candidatePatterns().isEmpty()
                            ? null : oldNode.candidatePatterns().get(0);
                    if (oldNode == null || previous != selected) {
                        nodes.put(key, selectedNode(key, selected));
                        affected.add(key);
                        // Changing a physical pattern's offered primary view changes its siblings' anchors too.
                        if (previous != null) {
                            affected.addAll(views.get(previous.details()));
                        }
                        if (selected != null) {
                            affected.addAll(views.get(selected.details()));
                        }
                    }
                }
                boolean reusable = analyzed && ordered;
                for (AEKey key : affected) {
                    cancellation.checkpoint();
                    if (cyclicKeys.contains(key)) reusable = false;
                    List<CraftingGraphEdge> previous = rows.getOrDefault(key, List.of());
                    // Preserve every internal edge of the RAW SCCs, including ordering edges later pruned.
                    // Pruned SCCs alone cannot certify that an old ordering ring stays non-material.
                    if (reusable) for (CraftingGraphEdge edge : previous) {
                        if (componentByKey.getInt(edge.producer()) == componentByKey.getInt(edge.requiredInput())) {
                            reusable = false;
                            break;
                        }
                    }
                    var next = patternEdges(nodes.get(key), nodes);
                    if (reusable) for (CraftingGraphEdge edge : next) {
                        if (!followsOrder(edge)) {
                            reusable = false;
                            break;
                        }
                    }
                    rows.put(key, next);
                }
                if (metrics != null) {
                    metrics.edgeRowsReused += universe.nodes().size() - affected.size();
                    metrics.edgeRowsRebuilt += affected.size();
                }
                if (analyzed && (affected.isEmpty() || reusable)) {
                    if (metrics != null) metrics.graphCacheHits++;
                    return requiresCycle;
                }
                if (metrics != null) {
                    if (analyzed) metrics.graphInvalidations++;
                    metrics.activeGraphBuilds++;
                }
                // Supplementary edge endpoints belong to the snapshot, not the cached producer rows.
                var activeNodes = new Object2ObjectLinkedOpenHashMap<>(nodes);
                active = assembleGraph(universe.goal(), activeNodes, rows, cancellation);
            } finally {
                if (metrics != null) metrics.activeGraphNanos += System.nanoTime() - started;
            }
            Analysis analysis = selector.analyze(active, cancellation, metrics);
            Selection selection = finish(choices, analysis.sccs(), analysis.graph(), List.of(), false, cancellation, metrics);
            requiresCycle = selection.cyclicComponents().stream()
                .filter(cycle -> cycle.patterns().stream().anyMatch(pattern -> pattern.outputs().stream()
                    .anyMatch(output -> !output.what().equals(pattern.producedKey()))))
                .flatMap(cycle -> cycle.patterns().stream())
                .anyMatch(pattern -> !deferred.contains(pattern.details()));
            componentByKey.clear();
            cyclicKeys.clear();
            for (SccComponent scc : analysis.rawSccs()) {
                cancellation.checkpoint();
                for (AEKey key : scc.members()) componentByKey.put(key, scc.componentId());
                if (scc.cyclic()) cyclicKeys.addAll(scc.members());
            }
            // Tarjan currently numbers SCCs in reverse topological order. Verify that property before reuse.
            ordered = true;
            for (CraftingGraphEdge edge : active.edges()) {
                cancellation.checkpoint();
                if (componentByKey.getInt(edge.producer()) != componentByKey.getInt(edge.requiredInput())
                        && !followsOrder(edge)) ordered = false;
            }
            analyzed = true;
            return requiresCycle;
        }

        private boolean followsOrder(CraftingGraphEdge edge) {
            int from = componentByKey.getInt(edge.producer());
            int to = componentByKey.getInt(edge.requiredInput());
            return to >= 0 && from > to;
        }
    }

    private record Analysis(CraftingDependencyGraph graph, List<SccComponent> sccs, List<SccComponent> rawSccs) { }
    private record CandidateBranches(List<ChoiceChange> changes, boolean budgetExhausted) { }
    private record Precheck(boolean definitelyCyclic, boolean budgetExhausted) { }
    private record ChoiceChange(AEKey key, int previousChoice, int nextChoice) { }

    private static final class SearchFrame {
        private final List<ChoiceChange> changes;
        private int next;
        private ChoiceChange applied;

        private SearchFrame(List<ChoiceChange> changes) {
            this.changes = changes;
        }

        private List<ChoiceChange> changes() { return changes; }
        private int next() { return next; }
        private void next(int value) { next = value; }
        private ChoiceChange applied() { return applied; }
        private void applied(ChoiceChange value) { applied = value; }
    }

    private static final class RouteWorkBudget {
        private final long limit;
        private final long analysisWork;
        private long used;

        private RouteWorkBudget(long limit, long analysisWork) {
            this.limit = limit;
            this.analysisWork = analysisWork;
        }

        private static RouteWorkBudget create(CraftingDependencyGraph universe) {
            long structuralWork = NEMath.saturatingAdd(universe.nodes().size(), universe.edges().size());
            long analysisWork = Math.max(1L, NEMath.saturatingMultiply(structuralWork, 2L));
            long candidateCount = 0L;
            for (var key : universe.nodes().keySet()) {
                candidateCount = NEMath.saturatingAdd(candidateCount, universe.fastProducersOf(key).size());
            }
            long requested = NEMath.saturatingAdd(
                    NEMath.saturatingMultiply(analysisWork, 8L),
                    NEMath.saturatingMultiply(candidateCount, 4L)
            );
            long limit = Math.max(analysisWork, Math.min(MAX_ROUTE_WORK,
                Math.max(MIN_ROUTE_WORK, requested)));
            return new RouteWorkBudget(limit, analysisWork);
        }

        private long analysisWork() { return analysisWork; }

        private boolean consume(long amount) {
            if (amount <= 0L) return true;
            if (used > limit - amount) return false;
            used += amount;
            return true;
        }
    }
}
