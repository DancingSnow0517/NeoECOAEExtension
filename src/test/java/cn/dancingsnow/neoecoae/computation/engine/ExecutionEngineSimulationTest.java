package cn.dancingsnow.neoecoae.computation.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.DispatchPort;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.InventoryPort;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.ProviderHandle;
import cn.dancingsnow.neoecoae.computation.engine.exec.NormalizedProgressTracker;
import cn.dancingsnow.neoecoae.computation.engine.plan.ComputatioPlanner;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlannerOptions;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/**
 * End-to-end pure-Java simulation and empirical benchmark suite for {@link ExecutionEngine}:
 * verifies strict conservation, heterogeneous fast/slow machine latency handling, exponential
 * backoff wakeup, AE2-exact normalized ETA math, and batch-vs-single dispatch speedup.
 */
class ExecutionEngineSimulationTest {
    private static BigInteger bi(long v) {
        return BigInteger.valueOf(v);
    }

    private static final class MapInventory implements InventoryPort<String> {
        final Map<String, Long> stock = new LinkedHashMap<>();

        @Override
        public long getStored(String key) {
            return stock.getOrDefault(key, 0L);
        }

        @Override
        public long extractStored(String key, long amount) {
            long have = stock.getOrDefault(key, 0L);
            long take = Math.min(have, amount);
            if (take > 0L) {
                long rem = have - take;
                if (rem == 0L) {
                    stock.remove(key);
                } else {
                    stock.put(key, rem);
                }
            }
            return take;
        }

        @Override
        public long insertStored(String key, long amount) {
            if (amount > 0L) {
                stock.merge(key, amount, Long::sum);
            }
            return amount;
        }

        @Override
        public void onKeyChanged(String key) {
        }
    }

    private record DelayedOutput(long readyTick, Map<String, Long> outputs) {}

    private static final class DelayedMachine implements ProviderHandle<String, String> {
        private final String id;
        private final boolean batch;
        private final long maxBatch;
        private final int latencyTicks;
        private final int maxConcurrentJobs;
        private final Map<String, Map<String, Long>> outputsByProcess;
        private final Queue<DelayedOutput> queue = new ArrayDeque<>();
        private final AtomicLong currentTick;
        boolean online = true;
        long pushCalls = 0L;
        long totalCraftsAccepted = 0L;

        DelayedMachine(
            String id,
            boolean batch,
            long maxBatch,
            int latencyTicks,
            int maxConcurrentJobs,
            Map<String, Map<String, Long>> outputsByProcess,
            AtomicLong currentTick
        ) {
            this.id = id;
            this.batch = batch;
            this.maxBatch = maxBatch;
            this.latencyTicks = latencyTicks;
            this.maxConcurrentJobs = maxConcurrentJobs;
            this.outputsByProcess = outputsByProcess;
            this.currentTick = currentTick;
        }

        @Override
        public Object identity() {
            return id;
        }

        @Override
        public boolean isBusy() {
            return queue.size() >= maxConcurrentJobs;
        }

        @Override
        public boolean supportsBatch() {
            return batch;
        }

        @Override
        public long maxBatchSize(String process) {
            return isBusy() ? 0L : maxBatch;
        }

        @Override
        public long totalParallelCapacity(String process) {
            return batch ? maxBatch * maxConcurrentJobs : maxConcurrentJobs;
        }

        @Override
        public long pushBatch(String process, List<Map<String, Long>> unitInputs, long maxBatchCount) {
            pushCalls++;
            if (!online || isBusy() || maxBatchCount <= 0L) {
                return 0L;
            }
            long accept = batch ? Math.min(maxBatch, maxBatchCount) : 1L;
            Map<String, Long> unitOut = outputsByProcess.getOrDefault(process, Map.of());
            Map<String, Long> produced = new LinkedHashMap<>();
            unitOut.forEach((k, v) -> produced.put(k, v * accept));
            queue.add(new DelayedOutput(currentTick.get() + latencyTicks, produced));
            totalCraftsAccepted += accept;
            return accept;
        }

        void deliverReady(long tick, ExecutionEngine<String, String> engine, MapInventory inv) {
            while (!queue.isEmpty() && queue.peek().readyTick() <= tick) {
                DelayedOutput ready = queue.poll();
                for (Map.Entry<String, Long> e : ready.outputs().entrySet()) {
                    long accepted = engine.onItemReturned(e.getKey(), e.getValue(), false);
                    assertEquals(e.getValue().longValue(), accepted,
                        "Engine must accept 100% of expected returned outputs for " + e.getKey());
                    inv.insertStored(e.getKey(), accepted);
                }
            }
        }
    }

    @Test
    void heterogeneousFastAndSlowMachinesBeatHardBarrierWithStrictConservation() {
        ProcessSpec<String, String> dup = new ProcessSpec<>(
            "dup_template", 100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(7), List.of("diamond")),
                new InputSpec<>(bi(1), List.of("netherrack"))
            ),
            Map.of("template", bi(2)),
            false
        );
        ProcessSpec<String, String> smith = new ProcessSpec<>(
            "smith_sword", 100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(1), List.of("diamond_sword")),
                new InputSpec<>(bi(1), List.of("netherite_ingot"))
            ),
            Map.of("netherite_sword", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of(
                "template", bi(1),
                "diamond", bi(7_000),
                "netherrack", bi(1_000),
                "diamond_sword", bi(1_000),
                "netherite_ingot", bi(1_000)
            ),
            List.of(dup, smith),
            Set.of(),
            false
        );

        PlanResult<String, String> planResult = ComputatioPlanner.plan(
            graph, "netherite_sword", bi(1_000), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, planResult.status());
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(planResult);

        Map<String, Map<String, Long>> outMap = Map.of(
            "dup_template", Map.of("template", 2L),
            "smith_sword", Map.of("netherite_sword", 1L)
        );

        AtomicLong tick = new AtomicLong(0L);
        List<DelayedMachine> dupMachines = List.of(
            new DelayedMachine("fast-1", true, 256, 5, 1, outMap, tick),
            new DelayedMachine("fast-2", true, 256, 5, 1, outMap, tick),
            new DelayedMachine("fast-3", true, 256, 5, 1, outMap, tick),
            new DelayedMachine("slow-4", true, 256, 100, 1, outMap, tick)
        );
        List<DelayedMachine> smithMachines = List.of(
            new DelayedMachine("smith-1", true, 512, 5, 1, outMap, tick),
            new DelayedMachine("smith-2", true, 512, 5, 1, outMap, tick)
        );

        MapInventory inv = new MapInventory();
        planResult.requiredInitialStock().forEach((k, v) -> inv.insertStored(k, v.longValueExact()));

        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);

        DispatchPort<String, String> port = process -> switch (process) {
            case "dup_template" -> new ArrayList<>(dupMachines);
            case "smith_sword" -> new ArrayList<>(smithMachines);
            default -> List.of();
        };

        long reactiveTicks = 0L;
        while (!engine.isJobComplete() && reactiveTicks < 5_000L) {
            long t = tick.get();
            for (DelayedMachine m : dupMachines) {
                m.deliverReady(t, engine, inv);
            }
            for (DelayedMachine m : smithMachines) {
                m.deliverReady(t, engine, inv);
            }
            engine.tick(t, t * 50_000_000L, 64, inv, port);

            // Conservation invariant on every single tick:
            // stored(diamond) + 7 * totalDupDispatched == 7,000
            long dupDispatched = dupMachines.stream().mapToLong(m -> m.totalCraftsAccepted).sum();
            assertEquals(7_000L, inv.getStored("diamond") + 7L * dupDispatched,
                "Diamond conservation violated at tick " + t);

            if (engine.isJobComplete()) {
                break;
            }
            tick.incrementAndGet();
            reactiveTicks++;
        }

        assertTrue(engine.isJobComplete(), "Job must complete without deadlock");
        assertEquals(1_000L, inv.getStored("netherite_sword"));
        assertEquals(1L, inv.getStored("template"), "Must preserve exact 1 template seed");
        assertEquals(0L, inv.getStored("diamond"));
        assertEquals(0L, inv.getStored("netherrack"));
        assertEquals(0L, inv.getStored("diamond_sword"));
        assertEquals(0L, inv.getStored("netherite_ingot"));
        assertEquals(1.0F, engine.progressTracker().progress(), 1e-6F);

        // Hard round barrier across 10 doubling rounds where round 3..10 wait on the 100-tick slow machine
        // would take > 800 ticks; reactive streaming finishes in ~135 ticks (fast machines keep running!).
        System.out.printf(
            "[BENCH] Heterogeneous 3x5t + 1x100t Netherite 1,000 swords: reactiveTicks=%d (slowMachineAccepted=%d, fastMachinesAccepted=%d)%n",
            reactiveTicks,
            dupMachines.get(3).totalCraftsAccepted,
            dupMachines.get(0).totalCraftsAccepted + dupMachines.get(1).totalCraftsAccepted + dupMachines.get(2).totalCraftsAccepted
        );
        assertTrue(reactiveTicks < 250L,
            "Reactive wave streaming must not stall behind the 100-tick slow machine; took " + reactiveTicks + " ticks");
    }

    @Test
    void multiStepCycleCompletesWithoutDeadlockUnderAsymmetricDelays() {
        ProcessSpec<String, String> charge = new ProcessSpec<>(
            "charge", 100L,
            List.of(new InputSpec<>(bi(1), List.of("seed")), new InputSpec<>(bi(1), List.of("dust"))),
            Map.of("charged", bi(1)),
            false
        );
        ProcessSpec<String, String> split = new ProcessSpec<>(
            "split", 100L,
            List.of(new InputSpec<>(bi(1), List.of("charged"))),
            Map.of("seed", bi(2)),
            false
        );
        ProcessSpec<String, String> forge = new ProcessSpec<>(
            "forge", 100L,
            List.of(new InputSpec<>(bi(1), List.of("seed"))),
            Map.of("product", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("seed", bi(1), "dust", bi(500)),
            List.of(charge, split, forge),
            Set.of(),
            false
        );

        PlanResult<String, String> planResult = ComputatioPlanner.plan(
            graph, "product", bi(500), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, planResult.status());
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(planResult);

        Map<String, Map<String, Long>> outMap = Map.of(
            "charge", Map.of("charged", 1L),
            "split", Map.of("seed", 2L),
            "forge", Map.of("product", 1L)
        );
        AtomicLong tick = new AtomicLong(0L);
        DelayedMachine mCharge = new DelayedMachine("charge-m", true, 128, 3, 2, outMap, tick);
        DelayedMachine mSplit = new DelayedMachine("split-m", true, 128, 7, 2, outMap, tick);
        DelayedMachine mForge = new DelayedMachine("forge-m", true, 256, 2, 2, outMap, tick);

        MapInventory inv = new MapInventory();
        planResult.requiredInitialStock().forEach((k, v) -> inv.insertStored(k, v.longValueExact()));
        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);

        DispatchPort<String, String> port = p -> switch (p) {
            case "charge" -> List.of(mCharge);
            case "split" -> List.of(mSplit);
            case "forge" -> List.of(mForge);
            default -> List.of();
        };

        for (long t = 0L; t < 2_000L && !engine.isJobComplete(); t++) {
            tick.set(t);
            mCharge.deliverReady(t, engine, inv);
            mSplit.deliverReady(t, engine, inv);
            mForge.deliverReady(t, engine, inv);
            engine.tick(t, t * 50_000_000L, 64, inv, port);
        }

        assertTrue(engine.isJobComplete(), "Multi-step cycle must finish without deadlock");
        assertEquals(500L, inv.getStored("product"));
        assertEquals(0L, inv.getStored("dust"));
        assertEquals(0L, inv.getStored("charged"));
    }

    @Test
    void stalledProviderAppliesExponentialBackoffAndRecoversCleanly() {
        ProcessSpec<String, String> smelt = new ProcessSpec<>(
            "smelt", 100L,
            List.of(new InputSpec<>(bi(1), List.of("ore"))),
            Map.of("ingot", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("ore", bi(64)),
            List.of(smelt),
            Set.of(),
            false
        );
        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "ingot", bi(64), PlannerOptions.defaults(false, true, false)
        );
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(result);

        AtomicLong tick = new AtomicLong(0L);
        DelayedMachine furnace = new DelayedMachine(
            "flaky-furnace", true, 64, 1, 1, Map.of("smelt", Map.of("ingot", 1L)), tick
        );
        furnace.online = false; // stalled for first 40 ticks

        MapInventory inv = new MapInventory();
        inv.insertStored("ore", 64L);
        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);

        DispatchPort<String, String> port = p -> List.of(furnace);

        for (long t = 0L; t < 40L; t++) {
            tick.set(t);
            engine.tick(t, t * 50_000_000L, 16, inv, port);
        }
        long pollsWhileStalled = furnace.pushCalls;
        assertTrue(pollsWhileStalled <= 8L,
            "Exponential backoff must avoid polling every tick while stalled; got " + pollsWhileStalled);
        assertEquals(64L, inv.getStored("ore"), "No items lost while provider rejects");

        // Machine comes back online -> finishes cleanly
        furnace.online = true;
        for (long t = 40L; t < 100L && !engine.isJobComplete(); t++) {
            tick.set(t);
            furnace.deliverReady(t, engine, inv);
            engine.tick(t, t * 50_000_000L, 16, inv, port);
        }
        assertTrue(engine.isJobComplete());
        assertEquals(64L, inv.getStored("ingot"));
    }

    @Test
    void normalizedProgressTrackerMatchesAe2EtaFormulaForMixedItemsAndFluids() {
        NormalizedProgressTracker tracker = new NormalizedProgressTracker();
        tracker.reset(0L);
        // 100 items (unit=1 -> 100 work units) + 100,000 mB fluid (unit=1000 -> 100 work units)
        tracker.addExpectedWork(100L, 1);
        tracker.addExpectedWork(100_000L, 1_000);

        // 10 seconds elapsed, all 100,000 mB fluid done, 0 items done -> exact 50% progress!
        long tenSecondsNanos = 10_000_000_000L;
        tracker.tick(tenSecondsNanos);
        tracker.recordCompletedWork(100_000L, 1_000);

        assertEquals(0.5F, tracker.progress(), 1e-5F);
        assertEquals(Integer.MAX_VALUE, tracker.startItemCount());

        // Verify AE2 CraftingCPUScreen's exact ETA formula:
        // etaNanos = (long) (elapsed / max(1.0, start - remaining) * remaining)
        double start = tracker.startItemCount();
        double remaining = tracker.remainingItemCount();
        long ae2EtaNanos = (long) (tracker.elapsedTimeNanos() / Math.max(1.0D, start - remaining) * remaining);
        assertEquals(tenSecondsNanos, ae2EtaNanos, 20_000_000L,
            "AE2 CraftingCPUScreen ETA formula must estimate ~10s remaining at 50% progress");
    }

    @Test
    void benchmarkBatchDispatchVsSingleCraftFor100kItems() {
        long targetCount = 100_000L;
        ProcessSpec<String, String> craft = new ProcessSpec<>(
            "craft_plate", 100L,
            List.of(new InputSpec<>(bi(1), List.of("ingot"))),
            Map.of("plate", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("ingot", bi(targetCount)),
            List.of(craft),
            Set.of(),
            false
        );

        long tPlan0 = System.nanoTime();
        PlanResult<String, String> plan = ComputatioPlanner.plan(
            graph, "plate", bi(targetCount), PlannerOptions.defaults(false, true, false)
        );
        long planMicros = (System.nanoTime() - tPlan0) / 1_000L;
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(plan);

        // Baseline: single-craft ICraftingProvider (supportsBatch = false)
        long singleStart = System.nanoTime();
        BenchRun singleRun = runThroughputBench(compiled, targetCount, false, 1L);
        long singleMicros = (System.nanoTime() - singleStart) / 1_000L;

        // Optimized: IEcoBatchCraftingProvider (supportsBatch = true, batchCap = 1024)
        long batchStart = System.nanoTime();
        BenchRun batchRun = runThroughputBench(compiled, targetCount, true, 1_024L);
        long batchMicros = (System.nanoTime() - batchStart) / 1_000L;

        System.out.printf(
            "[BENCH] 100,000 items | plan=%d us | single: %d ticks, %d pushCalls, %d us | batch(1024): %d ticks, %d pushCalls, %d us (%.1fx fewer calls)%n",
            planMicros,
            singleRun.ticks(), singleRun.pushCalls(), singleMicros,
            batchRun.ticks(), batchRun.pushCalls(), batchMicros,
            (double) singleRun.pushCalls() / Math.max(1L, batchRun.pushCalls())
        );

        assertEquals(targetCount, singleRun.produced());
        assertEquals(targetCount, batchRun.produced());
        assertTrue(batchRun.pushCalls() * 500L < singleRun.pushCalls(),
            "Batch provider must reduce dispatch calls by >500x");
        assertTrue(batchRun.ticks() < singleRun.ticks(),
            "Batch provider must complete in far fewer ticks than single-craft dispatch");
    }

    @Test
    void productFirstDagPipelinesToFinalProductWithoutHoardingLeaves() {
        // Multi-tier storage-component DAG (1k -> 4k -> 16k -> 64k) sharing a single 1-slot machine:
        // Product-first scheduling must promote available intermediates upward immediately instead of
        // crafting all 270 1k components before starting a single 4k/16k/64k.
        ProcessSpec<String, String> c1k = new ProcessSpec<>(
            "c1k", 100L,
            List.of(new InputSpec<>(bi(4), List.of("redstone")), new InputSpec<>(bi(4), List.of("quartz"))),
            Map.of("comp_1k", bi(1)),
            false
        );
        ProcessSpec<String, String> c4k = new ProcessSpec<>(
            "c4k", 100L,
            List.of(new InputSpec<>(bi(3), List.of("comp_1k")), new InputSpec<>(bi(4), List.of("redstone"))),
            Map.of("comp_4k", bi(1)),
            false
        );
        ProcessSpec<String, String> c16k = new ProcessSpec<>(
            "c16k", 100L,
            List.of(new InputSpec<>(bi(3), List.of("comp_4k")), new InputSpec<>(bi(4), List.of("redstone"))),
            Map.of("comp_16k", bi(1)),
            false
        );
        ProcessSpec<String, String> c64k = new ProcessSpec<>(
            "c64k", 100L,
            List.of(new InputSpec<>(bi(3), List.of("comp_16k")), new InputSpec<>(bi(4), List.of("redstone"))),
            Map.of("comp_64k", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("redstone", bi(20_000), "quartz", bi(20_000)),
            List.of(c1k, c4k, c16k, c64k),
            Set.of(),
            false
        );

        PlanResult<String, String> plan = ComputatioPlanner.plan(
            graph, "comp_64k", bi(10), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, plan.status());
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(plan);

        Map<String, Map<String, Long>> outMap = Map.of(
            "c1k", Map.of("comp_1k", 1L),
            "c4k", Map.of("comp_4k", 1L),
            "c16k", Map.of("comp_16k", 1L),
            "c64k", Map.of("comp_64k", 1L)
        );
        AtomicLong tick = new AtomicLong(0L);
        // Single shared batch machine (cap=9 per tick, 1 concurrent lane) shared by all 4 patterns
        DelayedMachine sharedWorker = new DelayedMachine("shared-fx", true, 9, 1, 1, outMap, tick);
        MapInventory inv = new MapInventory();
        plan.requiredInitialStock().forEach((k, v) -> inv.insertStored(k, v.longValueExact()));

        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);
        DispatchPort<String, String> port = p -> List.of(sharedWorker);

        long first64kTick = -1L;
        long all1kDoneTick = -1L;
        long peak1kStored = 0L;
        for (long t = 0L; t < 2_000L && !engine.isJobComplete(); t++) {
            tick.set(t);
            sharedWorker.deliverReady(t, engine, inv);
            peak1kStored = Math.max(peak1kStored, inv.getStored("comp_1k"));
            if (first64kTick < 0L && inv.getStored("comp_64k") > 0L) {
                first64kTick = t;
            }
            boolean stillHas1k = engine.runtimes().stream()
                .anyMatch(rt -> rt.task().process().equals("c1k") && rt.remainingRuns() > 0L);
            if (all1kDoneTick < 0L && !stillHas1k) {
                all1kDoneTick = t;
            }
            engine.tick(t, t * 50_000_000L, 16, inv, port);
        }

        assertTrue(engine.isJobComplete());
        assertEquals(10L, inv.getStored("comp_64k"));
        assertTrue(first64kTick > 0L && first64kTick < all1kDoneTick,
            "Product-first scheduling must finish early 64k outputs before all 270 1k crafts complete (first64k="
                + first64kTick + ", all1kDone=" + all1kDoneTick + ")");
        assertTrue(peak1kStored <= 18L,
            "Product-first scheduling must not hoard 1k leaves (peak1kStored=" + peak1kStored + ")");
    }

    @Test
    void seedDoublingStreamsDownstreamOnceSeedExceedsProviderParallelCapacity() {
        ProcessSpec<String, String> dup = new ProcessSpec<>(
            "dup_template", 100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(7), List.of("diamond")),
                new InputSpec<>(bi(1), List.of("netherrack"))
            ),
            Map.of("template", bi(2)),
            false
        );
        ProcessSpec<String, String> smith = new ProcessSpec<>(
            "smith_sword", 100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(1), List.of("diamond_sword")),
                new InputSpec<>(bi(1), List.of("netherite_ingot"))
            ),
            Map.of("netherite_sword", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of(
                "template", bi(1),
                "diamond", bi(70_000),
                "netherrack", bi(10_000),
                "diamond_sword", bi(10_000),
                "netherite_ingot", bi(10_000)
            ),
            List.of(dup, smith),
            Set.of(),
            false
        );

        PlanResult<String, String> plan = ComputatioPlanner.plan(
            graph, "netherite_sword", bi(10_000), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, plan.status());
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(plan);

        Map<String, Map<String, Long>> outMap = Map.of(
            "dup_template", Map.of("template", 2L),
            "smith_sword", Map.of("netherite_sword", 1L)
        );
        AtomicLong tick = new AtomicLong(0L);
        // dup provider total parallel capacity = 64; smith provider cap = 128
        DelayedMachine dupMachine = new DelayedMachine("dup-64", true, 64, 2, 1, outMap, tick);
        DelayedMachine smithMachine = new DelayedMachine("smith-128", true, 128, 2, 1, outMap, tick);

        MapInventory inv = new MapInventory();
        plan.requiredInitialStock().forEach((k, v) -> inv.insertStored(k, v.longValueExact()));
        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);

        DispatchPort<String, String> port = p -> switch (p) {
            case "dup_template" -> List.of(dupMachine);
            case "smith_sword" -> List.of(smithMachine);
            default -> List.of();
        };

        long dupRemainingWhenFirstSwordDispatched = -1L;
        for (long t = 0L; t < 2_000L && !engine.isJobComplete(); t++) {
            tick.set(t);
            dupMachine.deliverReady(t, engine, inv);
            smithMachine.deliverReady(t, engine, inv);
            engine.tick(t, t * 50_000_000L, 64, inv, port);
            if (dupRemainingWhenFirstSwordDispatched < 0L && smithMachine.totalCraftsAccepted > 0L) {
                dupRemainingWhenFirstSwordDispatched = engine.runtimes().stream()
                    .filter(rt -> rt.task().process().equals("dup_template"))
                    .mapToLong(ExecutionEngine.TaskRuntime::remainingRuns)
                    .sum();
            }
        }

        assertTrue(engine.isJobComplete());
        assertEquals(10_000L, inv.getStored("netherite_sword"));
        assertEquals(1L, inv.getStored("template"), "Must preserve exact 1 template seed");
        assertTrue(dupRemainingWhenFirstSwordDispatched > 9_000L,
            "Downstream smithing must start streaming as soon as seeds exceed dup parallel cap (64), "
                + "not after all 10,000 duplications finish (dupRemaining=" + dupRemainingWhenFirstSwordDispatched + ")");
    }

    @Test
    void sharedWorkerPoolDoesNotStarvePlanksSticksAndSwordsBehindSeedDoubling() {
        // Exact mirror of the in-game scenario: all 6 recipes (template dup, oak planks, sticks,
        // diamond sword, netherite ingot, netherite sword) share ONE single ECO FX worker pool.
        // Once templates exceed provider parallel capacity (64), dup must yield shared workers to
        // planks/sticks/swords so final netherite swords start completing immediately instead of
        // stockpiling all 10,000 templates first.
        ProcessSpec<String, String> dup = new ProcessSpec<>(
            "dup_template", 100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(7), List.of("diamond")),
                new InputSpec<>(bi(1), List.of("netherrack"))
            ),
            Map.of("template", bi(2)),
            false
        );
        ProcessSpec<String, String> planks = new ProcessSpec<>(
            "craft_planks", 100L,
            List.of(new InputSpec<>(bi(1), List.of("oak_log"))),
            Map.of("oak_planks", bi(4)),
            false
        );
        ProcessSpec<String, String> sticks = new ProcessSpec<>(
            "craft_sticks", 100L,
            List.of(new InputSpec<>(bi(2), List.of("oak_planks"))),
            Map.of("stick", bi(4)),
            false
        );
        ProcessSpec<String, String> dSword = new ProcessSpec<>(
            "craft_diamond_sword", 100L,
            List.of(new InputSpec<>(bi(2), List.of("diamond")), new InputSpec<>(bi(1), List.of("stick"))),
            Map.of("diamond_sword", bi(1)),
            false
        );
        ProcessSpec<String, String> nIngot = new ProcessSpec<>(
            "craft_netherite_ingot", 100L,
            List.of(new InputSpec<>(bi(4), List.of("scrap")), new InputSpec<>(bi(4), List.of("gold"))),
            Map.of("netherite_ingot", bi(1)),
            false
        );
        ProcessSpec<String, String> smith = new ProcessSpec<>(
            "smith_sword", 100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(1), List.of("diamond_sword")),
                new InputSpec<>(bi(1), List.of("netherite_ingot"))
            ),
            Map.of("netherite_sword", bi(1)),
            false
        );

        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of(
                "template", bi(1),
                "diamond", bi(100_000),
                "netherrack", bi(20_000),
                "oak_log", bi(20_000),
                "scrap", bi(50_000),
                "gold", bi(50_000)
            ),
            List.of(dup, planks, sticks, dSword, nIngot, smith),
            Set.of(),
            false
        );

        PlanResult<String, String> plan = ComputatioPlanner.plan(
            graph, "netherite_sword", bi(2_000), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, plan.status());
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(plan);

        Map<String, Map<String, Long>> outMap = Map.of(
            "dup_template", Map.of("template", 2L),
            "craft_planks", Map.of("oak_planks", 4L),
            "craft_sticks", Map.of("stick", 4L),
            "craft_diamond_sword", Map.of("diamond_sword", 1L),
            "craft_netherite_ingot", Map.of("netherite_ingot", 1L),
            "smith_sword", Map.of("netherite_sword", 1L)
        );

        AtomicLong tick = new AtomicLong(0L);
        // ONE shared ECO crafting worker pool (4 FX workers x 64 batchCap = 256 total parallel) serving ALL 6 patterns!
        DelayedMachine sharedEcoPool = new DelayedMachine("shared-eco-fx", true, 64, 1, 4, outMap, tick);
        MapInventory inv = new MapInventory();
        plan.requiredInitialStock().forEach((k, v) -> inv.insertStored(k, v.longValueExact()));
        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);

        DispatchPort<String, String> port = p -> List.of(sharedEcoPool);

        long dupRemainingWhenFirstSwordCompleted = -1L;
        long ingotRemainingWhenFirstSwordCompleted = -1L;
        long peakTemplatesStored = 0L;
        long peakIngotsStored = 0L;
        for (long t = 0L; t < 5_000L && !engine.isJobComplete(); t++) {
            tick.set(t);
            sharedEcoPool.deliverReady(t, engine, inv);
            peakTemplatesStored = Math.max(peakTemplatesStored, inv.getStored("template"));
            peakIngotsStored = Math.max(peakIngotsStored, inv.getStored("netherite_ingot"));
            if (dupRemainingWhenFirstSwordCompleted < 0L && inv.getStored("netherite_sword") > 0L) {
                dupRemainingWhenFirstSwordCompleted = engine.runtimes().stream()
                    .filter(rt -> rt.task().process().equals("dup_template"))
                    .mapToLong(ExecutionEngine.TaskRuntime::remainingRuns)
                    .sum();
                ingotRemainingWhenFirstSwordCompleted = engine.runtimes().stream()
                    .filter(rt -> rt.task().process().equals("craft_netherite_ingot"))
                    .mapToLong(ExecutionEngine.TaskRuntime::remainingRuns)
                    .sum();
            }
            engine.tick(t, t * 50_000_000L, 64, inv, port);
        }

        assertTrue(engine.isJobComplete(), "Shared-pool 6-recipe netherite job must finish cleanly");
        assertEquals(2_000L, inv.getStored("netherite_sword"));
        assertEquals(1L, inv.getStored("template"), "Must preserve exact 1 template seed");
        System.out.printf(
            "[BENCH] Shared 4-FX-worker 6-recipe 2,000 Netherite Swords: dupRemAt1stSword=%d, ingotRemAt1stSword=%d, peakTemplates=%d, peakIngots=%d%n",
            dupRemainingWhenFirstSwordCompleted, ingotRemainingWhenFirstSwordCompleted, peakTemplatesStored, peakIngotsStored
        );
        assertTrue(dupRemainingWhenFirstSwordCompleted > 1_200L,
            "Planks/sticks/swords must share workers and complete early swords long before all 2,000 templates finish "
                + "(dupRemaining=" + dupRemainingWhenFirstSwordCompleted + ")");
        assertTrue(ingotRemainingWhenFirstSwordCompleted > 1_000L,
            "Netherite ingots must NOT monopolize all FX workers ahead of planks/sticks/swords "
                + "(ingotRemaining=" + ingotRemainingWhenFirstSwordCompleted + ")");
        assertTrue(peakTemplatesStored <= 600L,
            "Templates must stay bounded near 2x total parallel cap (256) instead of hoarding all 2,000 "
                + "(peakTemplatesStored=" + peakTemplatesStored + ")");
        assertTrue(peakIngotsStored <= 800L,
            "Netherite ingots must stay bounded instead of hoarding all 2,000 before swords start "
                + "(peakIngotsStored=" + peakIngotsStored + ")");
    }

    private record BenchRun(long ticks, long pushCalls, long produced) {}

    private static BenchRun runThroughputBench(
        CompiledExecutionPlan<String, String> compiled,
        long targetCount,
        boolean supportsBatch,
        long batchCap
    ) {
        AtomicLong tick = new AtomicLong(0L);
        Map<String, Map<String, Long>> outMap = Map.of("craft_plate", Map.of("plate", 1L));
        List<DelayedMachine> machines = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            machines.add(new DelayedMachine("m-" + i, supportsBatch, batchCap, 1, 256, outMap, tick));
        }
        MapInventory inv = new MapInventory();
        inv.insertStored("ingot", targetCount);
        ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        engine.start(compiled, inv, 0L);

        DispatchPort<String, String> port = p -> new ArrayList<>(machines);
        long ticks = 0L;
        while (!engine.isJobComplete() && ticks < 10_000L) {
            long t = tick.get();
            for (DelayedMachine m : machines) {
                m.deliverReady(t, engine, inv);
            }
            engine.tick(t, t * 50_000_000L, 256, inv, port);
            if (engine.isJobComplete()) {
                break;
            }
            tick.incrementAndGet();
            ticks++;
        }
        long calls = machines.stream().mapToLong(m -> m.pushCalls).sum();
        return new BenchRun(ticks, calls, inv.getStored("plate"));
    }
}
