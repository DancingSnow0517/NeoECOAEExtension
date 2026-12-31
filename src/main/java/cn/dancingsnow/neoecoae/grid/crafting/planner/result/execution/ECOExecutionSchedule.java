package cn.dancingsnow.neoecoae.grid.crafting.planner.result.execution;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.PlanIdentity;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternSemantics;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ComponentPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.ExecutionProvenance;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialDemand;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialSource;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.SupplyAllocation;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import com.y271727uy.computatio.api.graph.Graphs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.jetbrains.annotations.Nullable;

/** Runtime component phases. The list is explicitly execution (supplier-to-consumer) order. */
public record ECOExecutionSchedule(List<ComponentExecutionPhase> phases, List<PhaseDependency> dependencies) {
    public ECOExecutionSchedule(List<ComponentExecutionPhase> phases) { this(phases, List.of()); }
    public record PhaseDependency(int producerPhase, int consumerPhase) { }
    public record ComponentExecutionPhase(int componentId, Type type, Set<IPatternDetails> patternSet,
            List<IPatternDetails> cycleWitness) {
    }
    public enum Type { DAG, CYCLE, DYNAMIC_CYCLE }

    /** Builds the final physical graph from compiler-normalized semantics. */
    public static SelectedExecutionGraph selectedGraph(Map<IPatternDetails, PatternSemantics> selectedSemantics) {
        return SelectedExecutionGraph.build(selectedSemantics);
    }

    public static ECOExecutionSchedule from(List<ComponentPlanningResult> components, List<Integer> executionOrder) {
        return from(components, executionOrder, null);
    }

    public static ECOExecutionSchedule from(
            List<ComponentPlanningResult> components,
            List<Integer> executionOrder,
            @Nullable Map<IPatternDetails, Long> plannedTasks
    ) {
        return from(components, executionOrder, plannedTasks, null);
    }

    public static ECOExecutionSchedule from(
            List<ComponentPlanningResult> components,
            List<Integer> executionOrder,
            @Nullable Map<IPatternDetails, Long> plannedTasks,
            @Nullable ExecutionProvenance provenance
    ) {
        var selected = new PatternIndex();
        if (plannedTasks == null) {
            for (var component : components) {
                component.executionPatterns().forEach(selected::add);
            }
        } else {
            plannedTasks.forEach((pattern, count) -> {
                if (count != null && count > 0L) {
                    selected.add(pattern);
                }
            });
        }
        return fromSelected(components, executionOrder, selected, provenance);
    }

    /**
     * Builds a runtime schedule from selected work only. Component candidates describe the structural graph,
     * but AE2 stores one aggregate counter per physical pattern; putting a candidate or the same physical
     * pattern into multiple phases can therefore gate real work at a phase whose inputs are not ready yet.
     */
    static ECOExecutionSchedule fromExact(
            List<ComponentPlanningResult> components,
            List<Integer> executionOrder,
            Map<IPatternDetails, PlannerAmount> patternTimes,
            @Nullable ExecutionProvenance provenance
    ) {
        var executableTasks = new PatternIndex();
        patternTimes.forEach((pattern, count) -> {
            if (count != null && count.signum() > 0) {
                executableTasks.add(pattern);
            }
        });
        return fromSelected(components, executionOrder, executableTasks, provenance);
    }

    private static ECOExecutionSchedule fromSelected(
            List<ComponentPlanningResult> components,
            List<Integer> executionOrder,
            PatternIndex executableTasks,
            @Nullable ExecutionProvenance provenance
    ) {
        var byId = components.stream().collect(
                java.util.stream.Collectors.toMap(ComponentPlanningResult::componentId, c -> c)
        );
        // A pattern used by a solved cycle owns its entire AE2 aggregate counter, including any additional DAG
        // demand for the same physical pattern. Once the concrete witness has run, the cycle phase deliberately
        // permits that aggregate remainder.
        int maxComponentId = components.isEmpty() ? -1 : Integer.MIN_VALUE;
        for (var component : components) {
            maxComponentId = Math.max(maxComponentId, component.componentId());
            if (!ECOExecutionRequirement.componentIsExecutableCycle(component)) {
                continue;
            }
            for (var source : component.executionPatterns()) {
                var executable = executableTasks.executablePattern(source);
                if (executable != null) {
                    executableTasks.byInstance.get(executable).cycleOwned = true;
                }
            }
        }

        var phases = new ArrayList<ComponentExecutionPhase>();
        int syntheticId = maxComponentId + 1;
        for (int id : executionOrder) {
            var c = byId.get(id);
            if (c == null) continue;
            if (c.type() == ComponentPlanningResult.Type.CYCLIC
                    && !ECOExecutionRequirement.componentIsExecutableCycle(c)) continue;
            Type type = ECOExecutionRequirement.componentIsDynamic(c) ? Type.DYNAMIC_CYCLE
                : c.type() == ComponentPlanningResult.Type.CYCLIC ? Type.CYCLE : Type.DAG;
            // Attribution can order a local tool producer and its consumer independently.
            // Solved cycles remain atomic so their witness and seed contracts stay intact.
            boolean splitDag = type == Type.DAG && provenance != null;
            var patterns = new LinkedHashSet<IPatternDetails>();
            for (var source : c.executionPatterns()) {
                var executable = executableTasks.executablePattern(source);
                if (executable == null) {
                    continue;
                }
                var physical = executableTasks.byInstance.get(executable);
                if (physical.assigned || type == Type.DAG && physical.cycleOwned) {
                    continue;
                }
                physical.assigned = true;
                if (!patterns.add(executable)) {
                    continue;
                }
                if (provenance != null || type == Type.CYCLE) {
                    executableTasks.registerPhase(executable, phases.size());
                }
                if (splitDag) {
                    int componentId = patterns.size() == 1 ? id : syntheticId++;
                    phases.add(new ComponentExecutionPhase(componentId, type, Set.of(executable), List.of()));
                }
            }
            if (patterns.isEmpty() || splitDag) {
                continue;
            }

            var witness = new ArrayList<IPatternDetails>();
            if (type == Type.CYCLE && c.cycleResult() != null) {
                Integer phaseIndex = phases.size();
                for (var firing : c.cycleResult().executionWitness()) {
                    var executable = executableTasks.executablePattern(firing.pattern().details());
                    if (executable == null || !phaseIndex.equals(executableTasks.byInstance.get(executable).phase)) {
                        throw new IllegalStateException("Cycle witness contains a pattern absent from the executable plan");
                    }
                    witness.add(executable);
                }
            }
            phases.add(new ComponentExecutionPhase(id, type, patterns, witness));
        }

        int missing = 0;
        for (var pattern : executableTasks.entries) {
            if (executableTasks.byInstance.get(pattern).assigned) {
                continue;
            }
            if (provenance == null) {
                missing++;
            } else {
                executableTasks.registerPhase(pattern, phases.size());
                phases.add(new ComponentExecutionPhase(syntheticId++, Type.DAG, Set.of(pattern), List.of()));
            }
        }
        if (missing > 0) {
            throw new IllegalStateException(
                    "Execution schedule does not cover " + missing + " planned pattern(s)"
            );
        }
        return orderByExecutableDependencies(phases, provenance, executableTasks);
    }

    /**
     * Numeric planning may switch to an alternate producer after the structural route was selected. Rebuild
     * phase edges from the final physical patterns so dependencies introduced by that alternate cannot remain
     * behind their consumers in the stale component order.
     */
    private static ECOExecutionSchedule orderByExecutableDependencies(
            List<ComponentExecutionPhase> phases,
            @Nullable ExecutionProvenance provenance,
            PatternIndex patterns
    ) {
        var edges = new PhaseEdges(phases.size());
        collectDependencies(phases, provenance, patterns, edges);

        // With only forward edges, the lowest ready index is always the next original phase.
        int[] remapped = null;
        var ordered = phases;
        if (edges.needsReordering) {
            var phaseIndices = IntStream.range(0, phases.size()).boxed().toList();
            var sorted = Graphs.topologicalSort(phaseIndices, edges.outgoing::get, Comparator.naturalOrder());
            if (!sorted.acyclic()) {
                // Only failed plans need the material and source text for each edge.
                edges.edgeKeys = new LinkedHashMap<>();
                collectDependencies(phases, provenance, patterns, edges);
                String cycles = describeResidualCycles(phases, edges.outgoing, edges.edgeKeys, sorted.remaining());
                throw new IllegalStateException(
                        "Final executable pattern dependencies contain a cycle outside a solved cycle phase: " + cycles
                );
            }

            ordered = new ArrayList<>(phases.size());
            remapped = new int[phases.size()];
            for (int phaseIndex : sorted.order()) {
                remapped[phaseIndex] = ordered.size();
                ordered.add(phases.get(phaseIndex));
            }
        }

        var dependencies = new ArrayList<PhaseDependency>();
        for (int producer = 0; producer < phases.size(); producer++) {
            for (int consumer : edges.outgoing.get(producer)) {
                var edge = remapped == null ? new PhaseDependency(producer, consumer)
                        : new PhaseDependency(remapped[producer], remapped[consumer]);
                if (edge.producerPhase() >= edge.consumerPhase()) {
                    throw new IllegalStateException(
                            "Executable dependency is not in supplier-to-consumer order: " + edge
                    );
                }
                dependencies.add(edge);
            }
        }
        dependencies.sort(Comparator.comparingInt(PhaseDependency::consumerPhase)
                .thenComparingInt(PhaseDependency::producerPhase));
        return new ECOExecutionSchedule(ordered, dependencies);
    }

    private static void collectDependencies(
            List<ComponentExecutionPhase> phases,
            @Nullable ExecutionProvenance provenance,
            PatternIndex patterns,
            PhaseEdges edges
    ) {
        if (provenance == null) {
            collectLegacyDependencies(phases, edges);
            return;
        }

        if (edges.edgeKeys == null) {
            for (int index = 0; index < phases.size(); index++) {
                var phase = phases.get(index);
                patterns.phaseByComponent.put(phase.componentId(), index);
                for (var pattern : phase.patternSet()) {
                    // Validate every executable pattern even when no allocation refers to it.
                    semantic(pattern);
                }
            }
            provenance.requireComplete();
        }
        for (var allocation : provenance.allocations()) {
            var demand = provenance.demands().get(allocation.demandId());
            if (demand.kind() == MaterialDemand.Kind.GOAL) {
                continue;
            }
            var source = allocation.source();
            boolean boundary = demand.kind() == MaterialDemand.Kind.CYCLE_BOUNDARY;
            Integer consumer = boundary
                    ? patterns.phaseByComponent.get(demand.componentId())
                    : patterns.matchingPhase(demand.consumer());
            if (consumer == null) {
                // A stock-satisfied cycle has no executable phase.
                if (boundary && (source instanceof MaterialSource.Stock || source instanceof MaterialSource.Emitted)) {
                    continue;
                }
                throw new IllegalStateException("Attributed consumer has no phase: demand=" + demand);
            }

            Integer producer;
            if (source instanceof MaterialSource.PatternOutput output) {
                producer = patterns.matchingPhase(output.pattern());
            } else if (source instanceof MaterialSource.CycleOutput output) {
                producer = patterns.phaseByComponent.get(output.componentId());
            } else {
                continue;
            }
            if (producer == null) {
                throw new IllegalStateException("Attributed supplier has no phase: demand=" + demand
                        + " allocation=" + allocation);
            }
            if (producer.equals(consumer) && phases.get(consumer).type() == Type.DAG) {
                throw new IllegalStateException("Unresolved selected task self-cycle: demand=" + demand
                        + " allocation=" + allocation);
            }
            edges.add(producer, consumer, allocation.material(), allocation);
        }
    }

    /** Without numeric attribution, infer dependencies from real outputs, excluding input remainders. */
    private static void collectLegacyDependencies(List<ComponentExecutionPhase> phases, PhaseEdges edges) {
        Map<AEKey, Set<Integer>> producers = new LinkedHashMap<>();
        Map<AEKey, Set<Integer>> primaryProducers = new LinkedHashMap<>();
        for (int index = 0; index < phases.size(); index++) {
            for (var pattern : phases.get(index).patternSet()) {
                for (var output : semantic(pattern).producedOutputs()) {
                    if (output != null && output.what() != null && output.amount() > 0L) {
                        producers.computeIfAbsent(output.what(), ignored -> new LinkedHashSet<>()).add(index);
                    }
                }
                var primary = primaryOutput(pattern);
                if (primary != null && primary.what() != null && primary.amount() > 0L) {
                    primaryProducers.computeIfAbsent(primary.what(), ignored -> new LinkedHashSet<>()).add(index);
                }
            }
        }
        for (int consumer = 0; consumer < phases.size(); consumer++) {
            for (var pattern : phases.get(consumer).patternSet()) {
                for (var input : semantic(pattern).consumedInputs()) {
                    var key = input.key();
                    var sources = primaryProducers.getOrDefault(key, producers.getOrDefault(key, Set.of()));
                    for (int producer : sources) {
                        edges.add(producer, consumer, key, null);
                    }
                }
            }
        }
    }

    private static String describeResidualCycles(List<ComponentExecutionPhase> phases, List<Set<Integer>> outgoing,
            Map<PhaseDependency, Set<String>> edgeKeys, List<Integer> residual) {
        var remaining = new LinkedHashSet<>(residual);
        List<List<Integer>> cycles = Graphs.stronglyConnectedComponents(remaining,
                node -> outgoing.get(node).stream().filter(remaining::contains).toList()).stream()
            .filter(scc -> scc.size() > 1).toList();
        StringBuilder text = new StringBuilder("remainingPhases=").append(remaining.size())
            .append(" cyclicGroups=").append(cycles.size());
        for (int group = 0; group < cycles.size(); group++) {
            List<Integer> members = new ArrayList<>(cycles.get(group));
            members.sort(null);
            text.append("; cycle#").append(group).append(" phases=[");
            for (int i = 0; i < members.size(); i++) {
                ComponentExecutionPhase phase = phases.get(members.get(i));
                if (i > 0) text.append(", ");
                text.append('p').append(members.get(i)).append('(').append(phase.type())
                    .append(" component=").append(phase.componentId())
                    .append(" patterns=").append(phase.patternSet()).append(')');
            }
            text.append("] edges=[");
            boolean first = true;
            for (int producer : members) {
                for (int consumer : outgoing.get(producer)) {
                    if (!members.contains(consumer)) continue;
                    if (!first) text.append(", ");
                    first = false;
                    text.append('p').append(producer).append("->p").append(consumer).append(" via ")
                        .append(edgeKeys.getOrDefault(new PhaseDependency(producer, consumer), Set.of()));
                }
            }
            text.append(']');
        }
        return text.toString();
    }

    private static final class PhaseEdges {
        private final List<Set<Integer>> outgoing;
        private boolean needsReordering;
        private @Nullable Map<PhaseDependency, Set<String>> edgeKeys;

        private PhaseEdges(int phases) {
            outgoing = new ArrayList<>(Collections.nCopies(phases, Set.of()));
        }

        private void add(int producer, int consumer, AEKey key, @Nullable SupplyAllocation allocation) {
            if (producer == consumer) {
                return;
            }
            if (edgeKeys != null) {
                String source = allocation == null ? "legacy" : allocation.toString();
                edgeKeys.computeIfAbsent(new PhaseDependency(producer, consumer), ignored -> new LinkedHashSet<>())
                        .add(key + " (" + source + ")");
                return;
            }

            needsReordering |= producer > consumer;
            var consumers = outgoing.get(producer);
            if (consumers.isEmpty()) {
                consumers = new LinkedHashSet<>();
                outgoing.set(producer, consumers);
            }
            consumers.add(consumer);
        }
    }

    private static PatternSemantics semantic(IPatternDetails pattern) {
        PatternSemantics semantics = ECOPhaseScheduler.semantic(pattern);
        if (!semantics.supported()
                || semantics.executionRestriction() != PatternSemantics.ExecutionRestriction.NONE
                || semantics.matchingMode() == PatternSemantics.MatchingMode.FUZZY
                || semantics.matchingMode() == PatternSemantics.MatchingMode.UNKNOWN) {
            throw new IllegalStateException("Unsupported execution pattern semantics: "
                + semantics.unsupportedReason() + " restriction=" + semantics.executionRestriction());
        }
        return semantics;
    }

    private static @Nullable GenericStack primaryOutput(IPatternDetails pattern) {
        try {
            return pattern.getPrimaryOutput();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * Positive instances share ownership by physical identity. Keep the original entries in encounter order:
     * unassigned instances must each get a phase so duplicate ownership cannot silently disappear.
     */
    private static final class PatternIndex {
        private final List<IPatternDetails> entries = new ArrayList<>();
        private final IdentityHashMap<IPatternDetails, PhysicalPattern> byInstance = new IdentityHashMap<>();
        private final Map<PlanIdentity.PatternIdentity, PhysicalPattern> byIdentity = new HashMap<>();
        private final IdentityHashMap<IPatternDetails, PhysicalPattern> aliases = new IdentityHashMap<>(0);
        private final IdentityHashMap<IPatternDetails, Integer> phaseByInstance = new IdentityHashMap<>(0);
        private final Map<Integer, Integer> phaseByComponent = new HashMap<>();

        private void add(IPatternDetails pattern) {
            entries.add(pattern);
            var identity = pattern == null ? null : PlanIdentity.patternIdentityFor(pattern);
            var physical = identity == null ? new PhysicalPattern()
                    : byIdentity.computeIfAbsent(identity, ignored -> new PhysicalPattern());
            if (++physical.instances == 1) {
                physical.first = pattern;
            }
            byInstance.put(pattern, physical);
        }

        private @Nullable PhysicalPattern lookup(IPatternDetails pattern) {
            var exact = byInstance.get(pattern);
            if (exact != null || pattern == null) {
                return exact;
            }
            return aliases.computeIfAbsent(pattern, source -> byIdentity.get(PlanIdentity.patternIdentityFor(source)));
        }

        private @Nullable IPatternDetails executablePattern(IPatternDetails source) {
            if (source == null || byInstance.containsKey(source)) {
                return source;
            }
            var physical = lookup(source);
            return physical != null && physical.instances == 1 ? physical.first : null;
        }

        private void registerPhase(IPatternDetails pattern, int phase) {
            var physical = byInstance.get(pattern);
            if (physical.instances > 1) {
                phaseByInstance.put(pattern, phase);
            }
            physical.phase = physical.phase == null || physical.phase == phase ? phase : -1;
        }

        private @Nullable Integer matchingPhase(IPatternDetails pattern) {
            var exact = phaseByInstance.get(pattern);
            if (exact != null) {
                return exact;
            }
            var physical = lookup(pattern);
            if (physical == null || physical.phase == null) {
                return null;
            }
            if (physical.phase < 0) {
                throw new IllegalStateException("Attributed pattern is owned by multiple phases: " + pattern);
            }
            return physical.phase;
        }
    }

    private static final class PhysicalPattern {
        private IPatternDetails first;
        private int instances;
        private boolean cycleOwned;
        private boolean assigned;
        private @Nullable Integer phase;
    }
}
