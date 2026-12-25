package cn.dancingsnow.neoecoae.grid.crafting.planner.solve;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ToolUsage;
import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.CraftingToolUse;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningStageLogger;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledInput;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledNetwork;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.CompiledPattern;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.PatternSemantics;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.SpecialPatternAnalysis;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialSource;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.provenance.MaterialDemand;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.route.JointRouteOptimizer;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** Resolves working stock and the producer chain needed only to obtain that stock. */
public final class SpecialPatternResolver {
    private static final int MAX_ORDERED_DEPTH = 256;
    private final CompiledNetwork network;
    private final SolveState state;
    private final Map<AEKey, Integer> choices;
    private final ECOCancellation cancellation;
    private final Map<AEKey, PlannerAmount> resolving = new java.util.LinkedHashMap<>();
    private final Map<AEKey, PlannerAmount> reusableStock = new java.util.LinkedHashMap<>();
    private Set<AEKey> orderedPath;
    private PlannerCounter probeInitialStock;
    private CompiledPattern specialOwner;
    private int specialSlot = -1;

    SpecialPatternResolver(
            CompiledNetwork network,
            SolveState state,
            Map<AEKey, Integer> choices,
            ECOCancellation cancellation) {
        this.network = network;
        this.state = state;
        this.choices = choices;
        this.cancellation = cancellation;
    }

    /** Called only between complete material steps; recursion and owner/slot state have unwound. */
    Map<AEKey, PlannerAmount> copyReservations() {
        return new java.util.LinkedHashMap<>(reusableStock);
    }

    void restoreReservations(Map<AEKey, PlannerAmount> reservations) {
        reusableStock.putAll(reservations);
    }

    boolean resolveOrdered(AEKey key, PlannerAmount requested) throws InterruptedException {
        var trial = forkOrdered(new LinkedHashSet<>());
        trial.state.missing.asMap().clear();
        trial.state.unsupported.clear();
        try {
            trial.resolveOrderedProducers(key, null, requested);
            for (var deficit : state.missing) trial.state.missing.add(deficit.getKey(), deficit.getValue());
            trial.state.unsupported.addAll(state.unsupported);
            commitOrdered(trial);
            return true;
        } catch (UnresolvedOrderedRoute ignored) {
            return false;
        }
    }

    private SpecialPatternResolver forkOrdered(Set<AEKey> path) {
        var trial =
                new SpecialPatternResolver(
                        network, state.forkOrderedTrial(), choices, cancellation);
        trial.orderedPath = path;
        trial.restoreReservations(reusableStock);
        return trial;
    }

    private void commitOrdered(SpecialPatternResolver trial) {
        state.commitOrderedTrial(trial.state);
        reusableStock.clear();
        restoreReservations(trial.reusableStock);
    }

    private PlannerAmount resolveOrderedProducers(AEKey key, MaterialDemand demand, PlannerAmount requested)
            throws InterruptedException {
        cancellation.checkpoint();
        var producers = network.fastProducersOf(key);
        if (producers.isEmpty()) {
            if (!network.producersOf(key).isEmpty()) throw new UnresolvedOrderedRoute();
            return requested;
        }
        if (orderedPath.size() >= MAX_ORDERED_DEPTH || !orderedPath.add(key)) {
            throw new UnresolvedOrderedRoute();
        }
        try {
            if (producers.size() == 1) {
                CompiledPattern pattern = producers.get(0);
                return fireOrdered(pattern, demand, requested, requested.ceilDiv(pattern.outputPerPattern()))
                    ? PlannerAmount.ZERO : requested;
            }
            if (probeInitialStock != null) throw new UnresolvedOrderedRoute();
            PlannerAmount remaining = requested;
            for (CompiledPattern pattern : producers) {
                if (remaining.isZero()) {
                    break;
                }
                PlannerAmount limit = remaining.ceilDiv(pattern.outputPerPattern());
                PlannerAmount firings = independentFirings(
                        pattern, limit, new LinkedHashSet<>(orderedPath), orderedPath.size()
                );
                if (firings != null) {
                    // The entire ordered resolution is already a trial. Replay through the real ledger
                    // once, and discard that trial if the advertised contract cannot be reproduced.
                    if (firings.signum() > 0) {
                        if (!fireOrdered(pattern, demand, remaining, firings)) {
                            throw new UnresolvedOrderedRoute();
                        }
                        remaining = remaining.subtract(remaining.min(firings.multiply(pattern.outputPerPattern())));
                    }
                    continue;
                }

                var trace = ECOPlanningStageLogger.isEnabled() ? new OrderedTrace(pattern) : null;
                if (canBatchOrdered(pattern, trace)) {
                    var full = probeOrdered(pattern, demand, remaining, limit);
                    if (full != null) {
                        commitOrdered(full);
                        return PlannerAmount.ZERO;
                    }
                    PlannerAmount accepted = PlannerAmount.ZERO;
                    SpecialPatternResolver best = null;
                    for (limit = limit.subtract(PlannerAmount.ONE); accepted.compareTo(limit) < 0;) {
                        PlannerAmount count = accepted.add(limit).add(PlannerAmount.ONE).shiftRight(1);
                        var probe = probeOrdered(pattern, demand, remaining, count);
                        if (probe == null) limit = count.subtract(PlannerAmount.ONE);
                        else {
                            accepted = count;
                            best = probe;
                        }
                    }
                    if (best != null) {
                        commitOrdered(best);
                        remaining = remaining.subtract(accepted.multiply(pattern.outputPerPattern()));
                    }
                } else {
                    var beforeBatch = remaining;
                    remaining = commitStockBackedPrefix(pattern, demand, remaining);
                    if (trace != null && remaining.compareTo(beforeBatch) < 0) trace.report("stock_batch", remaining, state);
                    if (remaining.isZero()) return remaining;
                    boolean outer = orderedPath.size() == 1;
                    if (trace != null && outer) trace.report("enter", remaining, state);
                    try {
                        // All levels charge the same ordered retry slice. On exhaustion the caller
                        // discards this entire walk, including previously committed sibling trials.
                        while (remaining.signum() > 0) {
                            cancellation.checkpoint();
                            var probe = probeOrdered(pattern, demand, remaining, PlannerAmount.ONE, trace);
                            if (probe == null) {
                                break;
                            }
                            long started = trace == null ? 0 : System.nanoTime();
                            commitOrdered(probe);
                            remaining = remaining.subtract(remaining.min(pattern.outputPerPattern()));
                            if (trace != null) {
                                trace.commitNanos += System.nanoTime() - started;
                                trace.rounds++;
                                if (System.nanoTime() - trace.lastReport >= 5_000_000_000L) trace.report("progress", remaining, state);
                            }
                        }
                    } finally {
                        if (trace != null && (outer || System.nanoTime() - trace.started >= 5_000_000_000L)) {
                            trace.report("exit", remaining, state);
                        }
                    }
                }
            }
            return remaining;
        } finally {
            orderedPath.remove(key);
        }
    }

    private static final class OrderedTrace {
        final CompiledPattern producer;
        final long started = System.nanoTime();
        long lastReport = started;
        long rounds, forkNanos, commitNanos;
        String reason;

        OrderedTrace(CompiledPattern producer) { this.producer = producer; }

        void report(String phase, PlannerAmount remaining, SolveState state) {
            ECOPlanningStageLogger.statistics("ordered_single", started, "phase=" + phase + " output=" + producer.producedKey().getId()
                + " compiledId=" + producer.id() + " type=" + producer.details().getClass().getSimpleName() + " reason=" + reason
                + " remaining=" + remaining + " completed=" + rounds + " demandEntries=" + state.provenance.demandCount()
                + " forkMs=" + forkNanos / 1_000_000L + " commitMs=" + commitNanos / 1_000_000L);
            lastReport = System.nanoTime();
        }
    }

    private static boolean rejectBatch(OrderedTrace trace, String reason, CompiledPattern owner, AEKey input) {
        if (trace != null) trace.reason = reason + " owner=" + owner.producedKey().getId() + " ownerCompiledId=" + owner.id()
            + " input=" + input.getId();
        return false;
    }

    /**
     * Exact capacity only for disjoint, single-output consumable trees. Every finite input has one
     * consumer, so sibling order cannot change availability. Count stock and surplus once, then
     * fill the remaining demand in provider order. A shared key or an opaque contract means unknown.
     */
    private @Nullable PlannerAmount independentFirings(
            CompiledPattern pattern,
            PlannerAmount limit,
            Set<AEKey> visited,
            int depth
    ) throws InterruptedException {
        cancellation.checkpoint();
        if (depth > MAX_ORDERED_DEPTH || pattern.outputs().size() != 1
                || !pattern.producedKey().equals(pattern.outputs().get(0).what())
                || !JointRouteOptimizer.ordinaryConsumables(pattern)) {
            return null;
        }
        for (var input : pattern.inputs()) {
            AEKey key = input.key();
            if (network.emittable().contains(key) || state.stored.isUnbounded(key)) {
                continue;
            }
            if (!visited.add(key)) {
                return null;
            }
            PlannerAmount available = state.stored.get(key).add(state.craftedAmount(key));
            PlannerAmount required = input.amountPerPattern().multiply(limit);
            if (available.compareTo(required) >= 0) {
                continue;
            }
            var producers = network.fastProducersOf(key);
            if (producers.isEmpty() && !network.producersOf(key).isEmpty()) {
                return null;
            }
            for (var child : producers) {
                PlannerAmount needed = required.subtract(available).ceilDiv(child.outputPerPattern());
                PlannerAmount count = independentFirings(child, needed, visited, depth + 1);
                if (count == null) {
                    return null;
                }
                available = available.add(count.multiply(child.outputPerPattern()));
                if (available.compareTo(required) >= 0) {
                    break;
                }
            }
            limit = limit.min(available.divide(input.amountPerPattern()));
            if (limit.isZero()) {
                break;
            }
        }
        return limit;
    }

    private boolean canBatchOrdered(CompiledPattern producer, OrderedTrace trace) throws InterruptedException {
        var pending = new ArrayDeque<CompiledPattern>();
        Set<AEKey> visited = new LinkedHashSet<>();
        Set<AEKey> consumed = new LinkedHashSet<>();
        Set<AEKey> byproducts = new LinkedHashSet<>();
        pending.add(producer);
        visited.add(producer.producedKey());
        while (!pending.isEmpty()) {
            cancellation.checkpoint();
            var pattern = pending.removeFirst();
            var semantics = pattern.semantics();
            var requirements = pattern.specialAnalysis().requirements();
            if (!requirements.isEmpty()) return rejectBatch(trace, "special_input", pattern, requirements.get(0).input().key());
            if (!semantics.supported()) return rejectBatch(trace, "unsupported_semantics", pattern, pattern.producedKey());
            if (semantics.executionRestriction() != PatternSemantics.ExecutionRestriction.NONE)
                return rejectBatch(trace, "execution_restriction", pattern, pattern.producedKey());
            for (GenericStack output : pattern.grossOutputs()) {
                if (!output.what().equals(pattern.producedKey())) byproducts.add(output.what());
            }
            for (CompiledInput input : pattern.inputs()) {
                if (input.ignoresComponents()) return rejectBatch(trace, "fuzzy_input", pattern, input.key());
                if (input.remainderKey() != null) return rejectBatch(trace, "remainder", pattern, input.key());
                consumed.add(input.key());
                if (network.emittable().contains(input.key()) || !visited.add(input.key())) continue;
                var producers = network.fastProducersOf(input.key());
                if (producers.size() > 1) return rejectBatch(trace, "multiple_producers", pattern, input.key());
                if (!producers.isEmpty()) pending.add(producers.get(0));
            }
        }
        if (Collections.disjoint(consumed, byproducts)) return true;
        if (trace != null) for (AEKey key : byproducts) if (consumed.contains(key)) return rejectBatch(trace, "consumed_byproduct", producer, key);
        return false;
    }

    private SpecialPatternResolver probeOrdered(CompiledPattern pattern, MaterialDemand demand,
            PlannerAmount requested, PlannerAmount firings) throws InterruptedException {
        return probeOrdered(pattern, demand, requested, firings, null);
    }

    private SpecialPatternResolver probeOrdered(CompiledPattern pattern, MaterialDemand demand,
            PlannerAmount requested, PlannerAmount firings, OrderedTrace trace) throws InterruptedException {
        cancellation.checkpoint();
        long started = trace == null ? 0 : System.nanoTime();
        var trial = forkOrdered(orderedPath);
        if (trace != null) trace.forkNanos += System.nanoTime() - started;
        return trial.fireOrdered(pattern, demand, requested, firings) ? trial : null;
    }

    private PlannerAmount commitStockBackedPrefix(CompiledPattern pattern, MaterialDemand demand,
            PlannerAmount remaining) throws InterruptedException {
        var limit = remaining.ceilDiv(pattern.outputPerPattern());
        var two = PlannerAmount.of(2);
        if (limit.compareTo(two) < 0) return remaining;
        var best = stockBackedTrial(pattern, demand, remaining, two);
        if (best == null) return remaining;
        var accepted = two;
        if (limit.compareTo(two) > 0) {
            var full = stockBackedTrial(pattern, demand, remaining, limit);
            if (full != null) {
                commitOrdered(full);
                return PlannerAmount.ZERO;
            }
            limit = limit.subtract(PlannerAmount.ONE);
            while (accepted.compareTo(limit) < 0) {
                var count = accepted.add(limit).add(PlannerAmount.ONE).shiftRight(1);
                var trial = stockBackedTrial(pattern, demand, remaining, count);
                if (trial == null) limit = count.subtract(PlannerAmount.ONE);
                else {
                    best = trial;
                    accepted = count;
                }
            }
        }
        commitOrdered(best);
        return remaining.subtract(remaining.min(accepted.multiply(pattern.outputPerPattern())));
    }

    private SpecialPatternResolver stockBackedTrial(CompiledPattern pattern, MaterialDemand demand,
            PlannerAmount requested, PlannerAmount firings) throws InterruptedException {
        cancellation.checkpoint();
        var trial = forkOrdered(orderedPath);
        trial.probeInitialStock = state.stored;
        try {
            return trial.fireOrdered(pattern, demand, requested, firings) ? trial : null;
        } catch (UnresolvedOrderedRoute rejected) {
            return null;
        }
    }

    private boolean fireOrdered(CompiledPattern pattern, MaterialDemand demand,
            PlannerAmount requested, PlannerAmount firings) throws InterruptedException {
        if (probeInitialStock != null) {
            if (pattern.specialAnalysis().special() || !pattern.semantics().supported()
                    || pattern.semantics().executionRestriction() != PatternSemantics.ExecutionRestriction.NONE)
                throw new UnresolvedOrderedRoute();
            for (GenericStack output : pattern.grossOutputs()) {
                if (!output.what().equals(pattern.producedKey())) throw new UnresolvedOrderedRoute();
            }
            for (CompiledInput input : pattern.inputs()) {
                if (input.remainderKey() != null || orderedPath.contains(input.key()))
                    throw new UnresolvedOrderedRoute();
            }
        }
        resolve(pattern, firings);
        if (!state.unsupported.isEmpty()) throw new UnresolvedOrderedRoute();
        if (!state.missing.isEmpty()) return false;
        for (int slot = 0; slot < pattern.inputs().size(); slot++) {
            cancellation.checkpoint();
            var input = pattern.inputs().get(slot);
            if (pattern.specialAnalysis().excludesFromCycleGraph(input)) continue;
            PlannerAmount required = SolveWorkspace.inputAmount(input, firings);
            var inputDemand = MaterialDemand.input(pattern.details(), slot, input.key(), required);
            state.provenance.register(inputDemand);
            state.bytes = state.bytes.add(PlannerAmount.stackBytes(required, input.key().getAmountPerByte()));
            resolveInput(pattern, inputDemand, input.source(), input.ignoresComponents());
            if (!state.unsupported.isEmpty()) throw new UnresolvedOrderedRoute();
            if (!state.missing.isEmpty()) return false;
        }
        AEKey key = pattern.producedKey();
        PlannerAmount supplied = requested.min(pattern.outputPerPattern().multiply(firings));
        creditOrdered(pattern, demand, supplied, firings);
        state.selected.putIfAbsent(key, pattern);
        state.orderedProducers.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(pattern);
        return true;
    }

    private void creditOrdered(CompiledPattern pattern, MaterialDemand demand, PlannerAmount supplied, PlannerAmount firings) {
        AEKey key = pattern.producedKey();
        var source = new MaterialSource.PatternOutput(pattern.details(), true);
        if (demand == null) state.provenance.allocatePending(key, key, source, supplied);
        else state.provenance.allocate(demand, key, source, supplied);
        recordFirings(pattern, firings);
        AcyclicCraftingSolver.creditPatternOutputs(state, pattern, key, supplied,
            SolveWorkspace.outputAmounts(pattern, firings));
    }

    private static final class UnresolvedOrderedRoute extends RuntimeException {}

    public static PlannerAmount requiredTools(PlannerAmount uses, int capacityPerTool) {
        if (capacityPerTool <= 0) throw new IllegalArgumentException("capacityPerTool must be positive");
        return uses.ceilDiv(PlannerAmount.of(capacityPerTool));
    }

    void resolve(CompiledPattern pattern, PlannerAmount times) throws InterruptedException {
        Map<AEKey, PlannerAmount> simultaneous = new java.util.LinkedHashMap<>();
        var returned = new PlannerCounter();
        var missingReturns = new PlannerCounter();
        for (var requirement : pattern.specialAnalysis().requirements()) {
            cancellation.checkpoint();
            CompiledPattern previousOwner = specialOwner;
            int previousSlot = specialSlot;
            specialOwner = pattern;
            specialSlot = pattern.inputs().indexOf(requirement.input());
            try {
                if (consumeStoredExactReusableAlternative(
                        pattern, requirement, simultaneous, times)) {
                    continue;
                }
                if (requirement.type() == SpecialPatternAnalysis.Type.DURABILITY) {
                    resolveDurability(
                            pattern,
                            new DurabilityChoice(
                                    requirement.input().key(),
                                    requirement.input().amountPerPattern()),
                            times,
                            returned,
                            missingReturns);
                } else if (requirement.type() == SpecialPatternAnalysis.Type.REUSABLE) {
                    DurabilityChoice fallback = findDurabilityAlternative(requirement.input());
                    if (fallback != null) {
                        resolveDurability(pattern, fallback, times, returned, missingReturns);
                    } else {
                        AEKey key = requirement.input().key();
                        PlannerAmount needed = simultaneous.merge(key, requirement.input().amountPerPattern(), PlannerAmount::add);
                        PlannerAmount reserved = reusableStock.getOrDefault(key, PlannerAmount.ZERO);
                        var extra = needed.subtract(reserved).max(PlannerAmount.ZERO);
                        var missingBefore = state.missing.get(key);
                        if (extra.signum() > 0) {
                            resolveSpecialKey(
                                    pattern, key, extra, requirement.input().ignoresComponents());
                            reusableStock.put(key, needed);
                        }
                        var missing =
                                state.missing
                                        .get(key)
                                        .subtract(missingBefore)
                                        .max(PlannerAmount.ZERO)
                                        .min(extra);
                        state.missingWorkingTools.add(key, missing);
                        recordReusableUsage(
                                key,
                                extra.subtract(missing),
                                needed,
                                requirement.input().amountPerPattern(),
                                times);
                    }
                } else {
                    PlannerAmount count = requirement.type() == SpecialPatternAnalysis.Type.CONTAINER
                        ? requirement.input().amountPerPattern().multiply(times)
                        : requirement.input().amountPerPattern();
                    resolveSpecialKey(pattern, requirement.input().key(), count,
                        requirement.input().ignoresComponents());
                }
            } finally {
                specialOwner = previousOwner;
                specialSlot = previousSlot;
            }
        }
        for (var e : returned) state.returnedTools.add(e.getKey(), e.getValue());
        for (var e : missingReturns) state.missingToolReturns.add(e.getKey(), e.getValue());
    }

    private void resolveDurability(
            CompiledPattern owner,
            DurabilityChoice choice,
            PlannerAmount times,
            PlannerCounter returned,
            PlannerCounter missingReturns)
            throws InterruptedException {
        var slot = owner.inputs().get(specialSlot).source();
        var template = CraftingToolUse.acquisitionKey(slot, (AEItemKey) choice.key());
        var uses = choice.amountPerPattern().multiply(times);
        var toolItem = template.getItem();
        for (var pool : List.of(state.returnedTools, state.stored, state.missingToolReturns)) {
            var keys = pool.keysSnapshot();
            // Match the executor: finish more worn tools before starting new ones.
            keys.removeIf(k -> !(k instanceof AEItemKey i) || i.getItem() != toolItem);
            keys.sort(
                    java.util.Comparator.comparingInt(
                                    (AEKey k) -> ((AEItemKey) k).toStack(1).getDamageValue())
                            .reversed());
            for (var k : keys) {
                if (uses.isZero()) break;
                if (!(k instanceof AEItemKey key) || !CraftingToolUse.matchesMember(template, key)) continue;
                var span =
                        CraftingToolUse.trace(
                                slot,
                                template,
                                key,
                                times.min(uses).longValueSaturated(),
                                cancellation);
                long limit = span.uses();
                if (limit <= 0) continue;
                var count = pool.available(k, uses.ceilDiv(PlannerAmount.of(limit)));
                var assigned = uses.min(count.multiply(limit));
                if (assigned.isZero()) continue;
                pool.remove(k, count);
                if (pool == state.stored) {
                    state.used.add(k, count);
                    state.provenance.allocate(
                            inputDemand(owner, template, count),
                            k,
                            MaterialSource.Stock.INSTANCE,
                            count);
                }
                var family = CraftingToolUse.family(key);
                state.toolUsage.merge(
                        family,
                        new ToolUsage(
                                pool == state.stored ? count : PlannerAmount.ZERO,
                                assigned,
                                pool == state.missingToolReturns ? assigned : PlannerAmount.ZERO),
                        ToolUsage::plus);
                retainAfterUse(
                        pool == state.missingToolReturns ? missingReturns : returned,
                        slot,
                        template,
                        key,
                        span,
                        assigned);
                uses = uses.subtract(assigned);
            }
        }
        if (uses.isZero()) return;
        var span =
                CraftingToolUse.trace(
                        slot,
                        template,
                        template,
                        times.min(uses).longValueSaturated(),
                        cancellation);
        long limit = span.uses();
        if (limit <= 0) {
            state.unsupported.add(template);
            return;
        }
        var needed = uses.ceilDiv(PlannerAmount.of(limit));
        var before = state.missing.get(template);
        resolveSpecialKey(owner, template, needed, false);
        var missing =
                state.missing.get(template).subtract(before).max(PlannerAmount.ZERO).min(needed);
        var uncovered =
                uses.subtract(needed.subtract(missing).multiply(limit)).max(PlannerAmount.ZERO);
        state.toolUsage.merge(
                CraftingToolUse.family(template),
                new ToolUsage(needed.subtract(missing), uses, uncovered),
                ToolUsage::plus);
        // A missing physical tool may be reported once, but never count its future uses as
        // supplied.
        var backed = uses.subtract(uncovered);
        retainAfterUse(returned, slot, template, template, span, backed);
        retainAfterUse(missingReturns, slot, template, template, span, uncovered);
    }

    private void retainAfterUse(
            PlannerCounter pool,
            IPatternDetails.IInput slot,
            AEItemKey sample,
            AEItemKey key,
            CraftingToolUse.Span span,
            PlannerAmount assigned)
            throws InterruptedException {
        var split = assigned.divideAndRemainder(PlannerAmount.of(span.uses()));
        if (split[0].signum() > 0 && span.remainder() != null) pool.add(span.remainder(), split[0]);
        if (split[1].signum() > 0) {
            var partial =
                    CraftingToolUse.trace(
                            slot, sample, key, split[1].longValueExact(), cancellation);
            if (partial.remainder() != null) pool.add(partial.remainder(), 1L);
        }
    }

    /** Prefer any accepted ingredient that the recipe returns byte-for-byte unchanged. */
    private boolean consumeStoredExactReusableAlternative(
            CompiledPattern owner,
            SpecialPatternAnalysis.Requirement requirement,
            Map<AEKey, PlannerAmount> simultaneous,
            PlannerAmount times) {
        CompiledInput input = requirement.input();
        IPatternDetails.IInput source = input.source();
        if (source == null) return false;
        try {
            GenericStack[] possibleInputs = source.getPossibleInputs();
            int limit = possibleInputs.length;
            for (int i = 0; i < limit; i++) {
                var possible = possibleInputs[i];
                if (possible == null || possible.what() == null || possible.amount() <= 0L) continue;
                AEKey returned = source.getRemainingKey(possible.what());
                if (returned == null || !returned.equals(possible.what())) continue;
                if (!possible.what().equals(input.key()) && !source.isValid(possible.what(), null)) continue;
                PlannerAmount needed = PlannerAmount.of(possible.amount()).multiply(source.getMultiplier());
                if (needed.signum() <= 0) continue;
                needed = needed.add(simultaneous.getOrDefault(possible.what(), PlannerAmount.ZERO));
                PlannerAmount reserved = reusableStock.getOrDefault(possible.what(), PlannerAmount.ZERO);
                PlannerAmount additional = needed.subtract(reserved).max(PlannerAmount.ZERO);
                if (availableStored(possible.what(), input.ignoresComponents(), additional,
                        owner.details(), source).compareTo(additional) < 0) continue;
                if (additional.signum() > 0) {
                    MaterialDemand demand = inputDemand(owner, input.key(), additional);
                    consumeStored(possible.what(), additional, input.ignoresComponents(), demand, source);
                }
                reusableStock.put(possible.what(), reserved.max(needed));
                recordReusableUsage(
                        possible.what(),
                        additional,
                        needed,
                        PlannerAmount.of(possible.amount()).multiply(source.getMultiplier()),
                        times);
                simultaneous.put(possible.what(), needed);
                return true;
            }
        } catch (RuntimeException ignored) {
            // Keep the compiled requirement as the conservative fallback.
        }
        return false;
    }

    private void recordReusableUsage(
            AEKey key,
            PlannerAmount extra,
            PlannerAmount simultaneous,
            PlannerAmount slot,
            PlannerAmount times) {
        var held =
                reusableStock
                        .getOrDefault(key, PlannerAmount.ZERO)
                        .subtract(state.missingWorkingTools.get(key));
        var uncovered = simultaneous.subtract(held).max(PlannerAmount.ZERO).min(slot);
        state.toolUsage.merge(
                CraftingToolUse.family(key),
                new ToolUsage(extra, slot.multiply(times), uncovered.multiply(times)),
                ToolUsage::plus);
    }

    private DurabilityChoice findDurabilityAlternative(CompiledInput input) {
        IPatternDetails.IInput source = input.source();
        if (source == null) return null;
        try {
            GenericStack[] possibleInputs = source.getPossibleInputs();
            int limit = possibleInputs.length;
            for (int i = 0; i < limit; i++) {
                var possible = possibleInputs[i];
                if (!(possible.what() instanceof AEItemKey candidateKey) || possible.amount() <= 0L) continue;
                AEKey returnedKey = source.getRemainingKey(candidateKey);
                if (!(returnedKey instanceof AEItemKey returned)) continue;
                if (CraftingToolUse.wear(candidateKey, returned) <= 0) continue;
                for (var pool : List.of(state.returnedTools, state.stored, state.missingToolReturns)) {
                    for (var key : pool.keysSnapshot()) {
                        if (key instanceof AEItemKey actual && CraftingToolUse.matchesMember(candidateKey, actual)
                                && CraftingToolUse.acceptsWear(source, candidateKey, actual)) {
                            return new DurabilityChoice(candidateKey, PlannerAmount.of(possible.amount()).multiply(source.getMultiplier()));
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }

    private record DurabilityChoice(AEKey key, PlannerAmount amountPerPattern) {}

    private void resolveSpecialKey(CompiledPattern owner, AEKey key, PlannerAmount requested,
            boolean ignoreComponents)
            throws InterruptedException {
        if (requested.signum() <= 0) return;
        MaterialDemand demand = inputDemand(owner, key, requested);
        resolveInput(owner, demand, owner.inputs().get(demand.inputSlot()).source(), ignoreComponents);
    }

    private void resolveInput(CompiledPattern owner, MaterialDemand demand, IPatternDetails.IInput matchingInput,
            boolean ignoreComponents) throws InterruptedException {
        AEKey key = demand.key();
        PlannerAmount requested = demand.amount();
        state.demand.merge(key, requested, PlannerAmount::add);
        state.demandProducers.put(key, owner.details());
        state.parents.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(owner.producedKey());

        PlannerAmount stored = consumeStored(key, requested, ignoreComponents, demand, matchingInput);
        requested = requested.subtract(stored);
        PlannerAmount crafted = requested.min(state.craftedAmount(key));
        if (crafted.signum() > 0) {
            state.consumeCrafted(demand, key, crafted);
            requested = requested.subtract(crafted);
        }
        if (requested.isZero()) return;
        if (network.emittable().contains(key)) {
            state.emitted.add(key, requested);
            state.provenance.allocate(demand, key, MaterialSource.Emitted.INSTANCE, requested);
            return;
        }
        if (orderedPath != null) {
            PlannerAmount remaining = resolveOrderedProducers(key, demand, requested);
            if (remaining.signum() > 0) state.missing.add(key, remaining);
            return;
        }
        PlannerAmount pending = resolving.get(key);
        if (pending != null) {
            // A non-growing conversion loop (for example block <-> dust while making a tool)
            // cannot supply its own outstanding ingredient. The fully expanded batch needs this
            // concrete quantity from outside. Keep it as a simulated material deficit, rather than
            // misclassifying supported recipes as an unsupported pattern contract.
            if (requested.compareTo(pending) >= 0 && resolving.keySet().stream().allMatch(member -> {
                CompiledPattern pattern = selectedPattern(member);
                return pattern != null && pattern.semantics().cycleSafeForStaticPlanning();
            })) state.missing.add(key, requested);
            else state.unsupported.add(key);
            return;
        }
        resolving.put(key, requested);
        try {
            CompiledPattern producer = selectedPattern(key);
            if (producer == null) {
                if (network.producersOf(key).isEmpty()) state.missing.add(key, requested);
                else state.unsupported.add(key);
                return;
            }
            state.selected.put(key, producer);
            state.provenance.allocate(demand, key, new MaterialSource.PatternOutput(producer.details(), true), requested);
            PlannerAmount times = requested.ceilDiv(producer.outputPerPattern());
            recordFirings(producer, times);
            for (var output : producer.outputs()) {
                PlannerAmount produced = PlannerAmount.of(output.amount()).multiply(times);
                if (output.what().equals(key)) produced = produced.subtract(requested);
                if (produced.signum() > 0) state.creditCrafted(output.what(), producer.details(), produced);
            }
            resolve(producer, times);
            for (CompiledInput input : producer.inputs()) {
                if (producer.specialAnalysis().excludesFromCycleGraph(input)) continue;
                resolveSpecialKey(producer, input.key(), input.amountPerPattern().multiply(times),
                    input.ignoresComponents());
            }
        } finally {
            resolving.remove(key);
        }
    }

    private void recordFirings(CompiledPattern pattern, PlannerAmount times) {
        state.patternTimes.merge(pattern.details(), times, PlannerAmount::add);
        state.bytes = state.bytes.add(times);
    }

    private MaterialDemand inputDemand(CompiledPattern owner, AEKey key, PlannerAmount amount) {
        int slot = -1;
        for (int i = 0; i < owner.inputs().size(); i++) {
            CompiledInput input = owner.inputs().get(i);
            if (input.key().equals(key)) { slot = i; break; }
        }
        // A transformed durability alternative still belongs to its original requirement's slot.
        if (slot < 0 && owner == specialOwner) slot = specialSlot;
        if (slot < 0) throw new IllegalStateException("Special input has no consumer slot: " + key);
        MaterialDemand demand = MaterialDemand.input(owner.details(), slot, key, amount);
        state.provenance.register(demand);
        return demand;
    }

    private CompiledPattern selectedPattern(AEKey key) {
        List<CompiledPattern> candidates = network.fastProducersOf(key);
        if (candidates.isEmpty()) return null;
        int choice = Math.max(0, choices.getOrDefault(key, 0));
        return candidates.get(Math.min(choice, candidates.size() - 1));
    }

    private PlannerAmount availableStored(AEKey key, boolean ignoreComponents, PlannerAmount requested,
            IPatternDetails consumer, IPatternDetails.IInput input) {
        if (!ignoreComponents || !(key instanceof AEItemKey wanted)) return state.stored.available(key, requested);
        PlannerAmount available = PlannerAmount.ZERO;
        for (var entry : state.stored.asMap().entrySet()) {
            if (entry.getKey() instanceof AEItemKey candidate && candidate.getItem() == wanted.getItem()) {
                if (!cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOProcessingComponentMatching
                        .isValid(consumer, input, key, entry.getKey(), null)) continue;
                if (state.stored.isUnbounded(entry.getKey())) return requested;
                available = available.add(entry.getValue());
            }
        }
        return available;
    }

    private PlannerAmount consumeStored(AEKey key, PlannerAmount requested, boolean ignoreComponents,
            MaterialDemand demand, IPatternDetails.IInput input) {
        if (requested.signum() <= 0) return PlannerAmount.ZERO;
        if (!ignoreComponents || !(key instanceof AEItemKey wanted)) {
            PlannerAmount exact = state.stored.available(key, requested);
            if (exact.signum() > 0) consumeExact(demand, key, exact);
            return exact;
        }
        if (probeInitialStock != null) {
            if (state.stored.available(key, requested).compareTo(requested) < 0) throw new UnresolvedOrderedRoute();
            for (AEKey initial : probeInitialStock.asMap().keySet()) {
                if (!key.equals(initial) && initial instanceof AEItemKey item && item.getItem() == wanted.getItem())
                    throw new UnresolvedOrderedRoute();
            }
            if (!cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOProcessingComponentMatching
                    .isValid(demand.consumer(), input, key, key, null)) throw new UnresolvedOrderedRoute();
            consumeExact(demand, key, requested);
            return requested;
        }
        PlannerAmount remaining = requested;
        PlannerAmount consumed = PlannerAmount.ZERO;
        for (AEKey storedKey : state.stored.keysSnapshot()) {
            if (remaining.isZero()) break;
            if (!(storedKey instanceof AEItemKey candidate) || candidate.getItem() != wanted.getItem()) continue;
            if (!cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOProcessingComponentMatching
                    .isValid(demand.consumer(), input, key, storedKey, null)) continue;
            PlannerAmount take = state.stored.available(storedKey, remaining);
            if (take.signum() <= 0) continue;
            consumeExact(demand, storedKey, take);
            consumed = consumed.add(take);
            remaining = remaining.subtract(take);
        }
        return consumed;
    }

    private void consumeExact(MaterialDemand demand, AEKey key, PlannerAmount amount) {
        state.stored.remove(key, amount);
        state.used.add(key, amount);
        state.provenance.allocate(demand, key, MaterialSource.Stock.INSTANCE, amount);
    }
}
