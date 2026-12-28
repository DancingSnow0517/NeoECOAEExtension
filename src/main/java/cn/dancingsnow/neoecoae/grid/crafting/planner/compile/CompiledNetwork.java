package cn.dancingsnow.neoecoae.grid.crafting.planner.compile;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public record CompiledNetwork(
    AEKey goal,
    Map<AEKey, List<CompiledPattern>> producers,
    Set<AEKey> emittable,
    int reachablePatternCount,
    int edgeCount,
    Map<AEKey, List<CompiledPattern>> fastProducers,
    boolean multiplePaths,
    boolean materialRoute,
    Map<AEKey, List<CompiledPattern>> materialAlternatives
) {
    public CompiledNetwork(AEKey goal, Map<AEKey, List<CompiledPattern>> producers,
            Set<AEKey> emittable, int reachablePatternCount, int edgeCount) {
        this(goal, producers, emittable, reachablePatternCount, edgeCount, Map.of(), false, false, Map.of());
    }

    public CompiledNetwork(AEKey goal, Map<AEKey, List<CompiledPattern>> producers,
            Set<AEKey> emittable, int reachablePatternCount, int edgeCount,
            Map<AEKey, List<CompiledPattern>> fastProducers, boolean multiplePaths) {
        this(goal, producers, emittable, reachablePatternCount, edgeCount, fastProducers, multiplePaths, false, Map.of());
    }

    public CompiledNetwork {
        // Tables frozen by an earlier construction are already copied and classified; reuse them as they are.
        if (!(producers instanceof Frozen && fastProducers instanceof Frozen)) {
            Map<AEKey, List<CompiledPattern>> all = new Object2ObjectLinkedOpenHashMap<>(producers.size());
            Map<AEKey, List<CompiledPattern>> fast = new Object2ObjectLinkedOpenHashMap<>(producers.size());
            multiplePaths = false;
            for (var entry : producers.entrySet()) {
                List<CompiledPattern> patterns = List.copyOf(entry.getValue());
                all.put(entry.getKey(), patterns);
                fast.put(entry.getKey(), patterns.stream().filter(CompiledPattern::fastSupported).toList());
                multiplePaths |= patterns.size() > 1;
            }
            producers = new Frozen<>(all);
            fastProducers = new Frozen<>(fast);
        }
        emittable = Set.copyOf(emittable);
        if (materialAlternatives.isEmpty()) {
            materialAlternatives = Map.of();
        } else if (!(materialAlternatives instanceof Frozen)) {
            var optional = new Object2ObjectLinkedOpenHashMap<AEKey, List<CompiledPattern>>(materialAlternatives.size());
            materialAlternatives.forEach((key, views) -> optional.put(key, List.copyOf(views)));
            materialAlternatives = new Frozen<>(optional);
        }
    }

    /**
     * The same immutable producer tables rooted at another goal. Unlike the public constructors this does not copy
     * or re-classify every producer of the network, so per-goal views of one filtered network stay cheap.
     */
    public CompiledNetwork withGoal(AEKey newGoal) {
        if (newGoal.equals(goal)) return this;
        return new CompiledNetwork(newGoal, producers, emittable, reachablePatternCount, edgeCount,
            fastProducers, multiplePaths, materialRoute, materialAlternatives);
    }

    public Set<AEKey> keys() { return producers.keySet(); }
    public List<CompiledPattern> producersOf(AEKey key) { return producers.getOrDefault(key, List.of()); }
    public List<CompiledPattern> fastProducersOf(AEKey key) { return fastProducers.getOrDefault(key, List.of()); }

    /** A cheaper plan may reduce demand, but must not replace preferred supply with a lower tier. */
    public boolean preservesPriorities(
            Function<IPatternDetails, PlannerAmount> previous,
            Map<IPatternDetails, PlannerAmount> replacement
    ) {
        if (!multiplePaths) {
            return true;
        }
        for (var producers : fastProducers.values()) {
            if (producers.size() < 2 || producers.get(0).priority() == producers.get(producers.size() - 1).priority()) {
                continue;
            }
            int index = 0;
            while (index < producers.size()) {
                int priority = producers.get(index).priority();
                var difference = PlannerAmount.ZERO;
                do {
                    var producer = producers.get(index++);
                    var pattern = producer.details();
                    var count = replacement.getOrDefault(pattern, PlannerAmount.ZERO);
                    var delta = count.subtract(previous.apply(pattern));
                    difference = difference.add(delta.multiply(producer.outputPerPattern()));
                } while (index < producers.size() && priority == producers.get(index).priority());
                if (difference.signum() > 0) {
                    break;
                }
                if (difference.signum() < 0) {
                    while (index < producers.size()) {
                        var lower = producers.get(index++).details();
                        if (replacement.getOrDefault(lower, PlannerAmount.ZERO).signum() > 0) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** Read-only producer table owned by a compiled network; its type marks it as already normalized. */
    private static final class Frozen<K, V> extends java.util.AbstractMap<K, V> {
        private final Map<K, V> delegate;

        Frozen(Map<K, V> delegate) { this.delegate = java.util.Collections.unmodifiableMap(delegate); }

        @Override public int size() { return delegate.size(); }
        @Override public boolean isEmpty() { return delegate.isEmpty(); }
        @Override public boolean containsKey(Object key) { return delegate.containsKey(key); }
        @Override public boolean containsValue(Object value) { return delegate.containsValue(value); }
        @Override public V get(Object key) { return delegate.get(key); }
        @Override public V getOrDefault(Object key, V defaultValue) { return delegate.getOrDefault(key, defaultValue); }
        @Override public Set<K> keySet() { return delegate.keySet(); }
        @Override public java.util.Collection<V> values() { return delegate.values(); }
        @Override public Set<Entry<K, V>> entrySet() { return delegate.entrySet(); }
        @Override public void forEach(java.util.function.BiConsumer<? super K, ? super V> action) { delegate.forEach(action); }
        @Override public boolean equals(Object o) { return o == this || delegate.equals(o); }
        @Override public int hashCode() { return delegate.hashCode(); }
    }
}
