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
import com.y271727uy.computatio.api.amount.PlannerAmount;
import com.y271727uy.computatio.api.graph.Graphs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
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
        var byId = components.stream().collect(
                java.util.stream.Collectors.toMap(ComponentPlanningResult::componentId, c -> c)
        );
        var executableTasks = new PatternIndex();
        patternTimes.forEach((pattern, count) -> {
            if (count != null && count.signum() > 0) {
                executableTasks.add(pattern);
            }
        });

        // A pattern used by a solved cycle owns its entire AE2 aggregate counter, including any additional DAG
        // demand for the same physical pattern. Once the concrete witness has run, the cycle phase deliberately
        // permits that aggregate remainder.
        PatternIndex cycleOwnedPatterns = new PatternIndex();
        for (ComponentPlanningResult component : components) {
            if (component.type() != ComponentPlanningResult.Type.CYCLIC) continue;
            if (!ECOExecutionRequirement.componentIsExecutableCycle(component)) continue;
            for (IPatternDetails source : component.executionPatterns()) {
                IPatternDetails executable = executableTasks.executablePattern(source);
                if (executable != null && !cycleOwnedPatterns.containsPhysicalPattern(executable)) {
                    cycleOwnedPatterns.add(executable);
                }
            }
        }

        var phases = new ArrayList<ComponentExecutionPhase>();
        int syntheticId = components.stream().mapToInt(ComponentPlanningResult::componentId).max().orElse(-1) + 1;
        PatternIndex assignedPatterns = new PatternIndex();
        for (int id : executionOrder) {
            var c = byId.get(id);
            if (c == null) continue;
            if (c.type() == ComponentPlanningResult.Type.CYCLIC
                    && !ECOExecutionRequirement.componentIsExecutableCycle(c)) continue;
            Type type = ECOExecutionRequirement.componentIsDynamic(c) ? Type.DYNAMIC_CYCLE
                : c.type() == ComponentPlanningResult.Type.CYCLIC ? Type.CYCLE : Type.DAG;
            Set<IPatternDetails> patterns = new LinkedHashSet<>();
            for (IPatternDetails source : c.executionPatterns()) {
                IPatternDetails executable = executableTasks.executablePattern(source);
                if (executable == null || assignedPatterns.containsPhysicalPattern(executable)) {
                    continue;
                }
                if (type == Type.DAG && cycleOwnedPatterns.containsPhysicalPattern(executable)) {
                    continue;
                }
                patterns.add(executable);
                assignedPatterns.add(executable);
            }
            if (patterns.isEmpty()) continue;

            // A structural DAG component may also own locally resolved tool/catalyst producers.
            // With exact attribution, each physical task needs its own phase: a dependency between
            // two such tasks is not a self-loop, and an outside task may need to run between them.
            // Keep solved cycles atomic so their witness and seed contracts remain intact.
            if (type == Type.DAG && provenance != null) {
                boolean first = true;
                for (IPatternDetails pattern : patterns) {
                    phases.add(new ComponentExecutionPhase(first ? id : syntheticId++, type,
                        Set.of(pattern), List.of()));
                    first = false;
                }
                continue;
            }

            List<IPatternDetails> witness = new ArrayList<>();
            if (type == Type.CYCLE && c.cycleResult() != null) {
                PatternIndex phasePatterns = PatternIndex.from(patterns);
                for (var firing : c.cycleResult().executionWitness()) {
                    var executable = executableTasks.executablePattern(firing.pattern().details());
                    if (executable == null || !phasePatterns.containsPhysicalPattern(executable)) {
                        throw new IllegalStateException("Cycle witness contains a pattern absent from the executable plan");
                    }
                    witness.add(executable);
                }
            }
            phases.add(new ComponentExecutionPhase(id, type, patterns, witness));
        }

        var unassigned = executableTasks.entries.stream()
                .filter(pattern -> !assignedPatterns.containsPhysicalPattern(pattern))
                .toList();
        if (!unassigned.isEmpty() && provenance == null) {
            throw new IllegalStateException(
                    "Execution schedule does not cover " + unassigned.size() + " planned pattern(s)"
            );
        }
        for (var pattern : unassigned) {
            phases.add(new ComponentExecutionPhase(syntheticId++, Type.DAG, Set.of(pattern), List.of()));
        }
        return orderByExecutableDependencies(phases, provenance);
    }

    /**
     * Numeric planning may switch to an alternate producer after the structural route was selected. Rebuild
     * phase edges from the final physical patterns so dependencies introduced by that alternate cannot remain
     * behind their consumers in the stale component order.
     */
    private static ECOExecutionSchedule orderByExecutableDependencies(
            List<ComponentExecutionPhase> phases,
            @Nullable ExecutionProvenance provenance
    ) {
        List<Set<Integer>> outgoing = new ArrayList<>(phases.size());
        for (int i = 0; i < phases.size(); i++) {
            outgoing.add(new LinkedHashSet<>());
        }
        collectDependencies(phases, provenance, outgoing, null);

        // Kahn with the lowest ready phase index first; outgoing sets hold each dependency once.
        List<Integer> phaseIndices = IntStream.range(0, phases.size()).boxed().toList();
        Graphs.TopologicalOrder<Integer> sorted = Graphs.topologicalSort(phaseIndices, outgoing::get,
            Comparator.naturalOrder());
        List<Integer> orderedIndices = sorted.order();
        List<ComponentExecutionPhase> ordered = new ArrayList<>(phases.size());
        for (int phaseIndex : orderedIndices) ordered.add(phases.get(phaseIndex));
        if (!sorted.acyclic()) {
            // Only failed plans need the material and source text for each edge.
            Map<PhaseDependency, Set<String>> edgeKeys = new LinkedHashMap<>();
            collectDependencies(phases, provenance, outgoing, edgeKeys);
            String cycles = describeResidualCycles(phases, outgoing, edgeKeys, orderedIndices);
            throw new IllegalStateException(
                "Final executable pattern dependencies contain a cycle outside a solved cycle phase: " + cycles);
        }
        int[] remapped = new int[phases.size()];
        for (int i = 0; i < orderedIndices.size(); i++) remapped[orderedIndices.get(i)] = i;
        List<PhaseDependency> dependencies = new ArrayList<>();
        for (int producer = 0; producer < outgoing.size(); producer++) {
            for (int consumer : outgoing.get(producer)) {
                dependencies.add(new PhaseDependency(remapped[producer], remapped[consumer]));
            }
        }
        dependencies.sort(java.util.Comparator.comparingInt(PhaseDependency::consumerPhase)
            .thenComparingInt(PhaseDependency::producerPhase));
        validateScheduleTopology(dependencies);
        return new ECOExecutionSchedule(ordered, dependencies);
    }

    private static void collectDependencies(
            List<ComponentExecutionPhase> phases,
            @Nullable ExecutionProvenance provenance,
            List<Set<Integer>> outgoing,
            @Nullable Map<PhaseDependency, Set<String>> edgeKeys
    ) {
        if (provenance == null) {
            collectLegacyDependencies(phases, outgoing, edgeKeys);
            return;
        }

        var phaseOfPattern = new PatternIndex();
        Map<Integer, Integer> phaseOfComponent = new LinkedHashMap<>();
        for (int index = 0; index < phases.size(); index++) {
            var phase = phases.get(index);
            phaseOfComponent.put(phase.componentId(), index);
            for (var pattern : phase.patternSet()) {
                // Validate every executable pattern even when no allocation refers to it.
                if (edgeKeys == null) {
                    semantic(pattern);
                }
                phaseOfPattern.registerPhase(pattern, index);
            }
        }

        if (edgeKeys == null) {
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
                    ? phaseOfComponent.get(demand.componentId())
                    : phaseOfPattern.matchingPhase(demand.consumer());
            if (consumer == null) {
                // A stock-satisfied cycle has no executable phase.
                if (boundary && (source instanceof MaterialSource.Stock || source instanceof MaterialSource.Emitted)) {
                    continue;
                }
                throw new IllegalStateException("Attributed consumer has no phase: demand=" + demand);
            }

            Integer producer;
            if (source instanceof MaterialSource.PatternOutput output) {
                producer = phaseOfPattern.matchingPhase(output.pattern());
            } else if (source instanceof MaterialSource.CycleOutput output) {
                producer = phaseOfComponent.get(output.componentId());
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
            addDependency(outgoing, edgeKeys, producer, consumer, allocation.material(), allocation);
        }
    }

    /** Without numeric attribution, infer dependencies from real outputs, excluding input remainders. */
    private static void collectLegacyDependencies(
            List<ComponentExecutionPhase> phases,
            List<Set<Integer>> outgoing,
            @Nullable Map<PhaseDependency, Set<String>> edgeKeys
    ) {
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
                        addDependency(outgoing, edgeKeys, producer, consumer, key, null);
                    }
                }
            }
        }
    }

    private static String describeResidualCycles(List<ComponentExecutionPhase> phases, List<Set<Integer>> outgoing,
            Map<PhaseDependency, Set<String>> edgeKeys, List<Integer> orderedIndices) {
        Set<Integer> remaining = new LinkedHashSet<>();
        for (int i = 0; i < phases.size(); i++) if (!orderedIndices.contains(i)) remaining.add(i);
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

    private static void addDependency(
            List<Set<Integer>> outgoing,
            @Nullable Map<PhaseDependency, Set<String>> edgeKeys,
            int producer,
            int consumer,
            AEKey key,
            @Nullable SupplyAllocation allocation
    ) {
        if (producer == consumer) {
            return;
        }
        if (edgeKeys == null) {
            outgoing.get(producer).add(consumer);
        } else {
            String source = allocation == null ? "legacy" : allocation.toString();
            edgeKeys.computeIfAbsent(new PhaseDependency(producer, consumer), ignored -> new LinkedHashSet<>())
                    .add(key + " (" + source + ")");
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

    private static void validateScheduleTopology(List<PhaseDependency> dependencies) {
        for (PhaseDependency dependency : dependencies) {
            if (dependency.producerPhase() < dependency.consumerPhase()) continue;
            throw new IllegalStateException("Executable dependency is not in supplier-to-consumer order: "
                + dependency);
        }
    }

    /**
     * Local physical-pattern index used by schedule construction and ordering. Instance lookup is deliberately
     * separate from identity lookup: AE2 can reconstruct a wrapper instance, while null or unsupported identities
     * must retain the original instance-only matching semantics.
     */
    private static final class PatternIndex {
        private final List<IPatternDetails> entries = new ArrayList<>();
        private final IdentityHashMap<IPatternDetails, IPatternDetails> byInstance = new IdentityHashMap<>();
        private final Map<PlanIdentity.PatternIdentity, IdentityBucket> byIdentity = new LinkedHashMap<>();
        private final IdentityHashMap<IPatternDetails, PlanIdentity.PatternIdentity> identityByInstance =
            new IdentityHashMap<>();
        private final IdentityHashMap<IPatternDetails, Integer> phaseByInstance = new IdentityHashMap<>();
        private final Map<PlanIdentity.PatternIdentity, Integer> phaseByIdentity = new LinkedHashMap<>();
        private final Set<PlanIdentity.PatternIdentity> ambiguousPhaseOwnership = new HashSet<>();

        private static PatternIndex from(Iterable<IPatternDetails> patterns) {
            PatternIndex index = new PatternIndex();
            for (IPatternDetails pattern : patterns) index.add(pattern);
            return index;
        }

        private void add(IPatternDetails pattern) {
            entries.add(pattern);
            if (!byInstance.containsKey(pattern)) byInstance.put(pattern, pattern);
            PlanIdentity.PatternIdentity identity = identityOf(pattern);
            if (identity != null) byIdentity.computeIfAbsent(identity, ignored -> new IdentityBucket()).add(pattern);
        }

        private void registerPhase(IPatternDetails pattern, int phase) {
            phaseByInstance.put(pattern, phase);
            PlanIdentity.PatternIdentity identity = identityOf(pattern);
            if (identity != null) {
                Integer owner = phaseByIdentity.putIfAbsent(identity, phase);
                if (owner != null && owner != phase) ambiguousPhaseOwnership.add(identity);
            }
        }

        private boolean containsPhysicalPattern(IPatternDetails candidate) {
            if (byInstance.containsKey(candidate)) return true;
            return lookupByIdentity(identityOf(candidate)) != null;
        }

        private @Nullable IPatternDetails executablePattern(IPatternDetails source) {
            if (source == null) return null;
            if (byInstance.containsKey(source)) return byInstance.get(source);
            IdentityBucket matches = lookupByIdentity(identityOf(source));
            if (matches != null && matches.count == 1) return matches.first;
            return null;
        }

        private @Nullable Integer matchingPhase(IPatternDetails pattern) {
            if (phaseByInstance.containsKey(pattern)) return phaseByInstance.get(pattern);
            PlanIdentity.PatternIdentity identity = identityOf(pattern);
            if (identity == null) return null;
            if (ambiguousPhaseOwnership.contains(identity)) {
                throw new IllegalStateException("Attributed pattern is owned by multiple phases: " + pattern);
            }
            return phaseByIdentity.get(identity);
        }

        private IdentityBucket lookupByIdentity(PlanIdentity.PatternIdentity identity) {
            return identity == null ? null : byIdentity.get(identity);
        }

        private PlanIdentity.PatternIdentity identityOf(IPatternDetails pattern) {
            if (identityByInstance.containsKey(pattern)) return identityByInstance.get(pattern);
            PlanIdentity.PatternIdentity identity = pattern == null ? null : PlanIdentity.patternIdentityFor(pattern);
            identityByInstance.put(pattern, identity);
            return identity;
        }

        private static final class IdentityBucket {
            private IPatternDetails first;
            private int count;

            private void add(IPatternDetails pattern) {
                if (count++ == 0) first = pattern;
            }
        }
    }
}
