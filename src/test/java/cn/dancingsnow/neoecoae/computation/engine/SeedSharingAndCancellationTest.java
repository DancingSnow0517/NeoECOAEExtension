package cn.dancingsnow.neoecoae.computation.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.CraftingPlan;
import appeng.crafting.execution.CraftingSubmitResult;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpuHost;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.DispatchPort;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.InventoryPort;
import cn.dancingsnow.neoecoae.computation.engine.exec.ExecutionEngine.ProviderHandle;
import cn.dancingsnow.neoecoae.computation.engine.plan.ComputatioPlanner;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlannerOptions;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * End-to-end tests for Approach 1 (early surplus seed return) and Approach 2 (inter-CPU seed
 * borrowing & direct handoff) across normal execution, chained orders A -> B -> C, 1:1 reusable
 * catalysts, all cancellation timings, and NBT reload persistence.
 */
@ExtendWith(EphemeralTestServerProvider.class)
final class SeedSharingAndCancellationTest {

    private static final String TEMPLATE = "template";
    private static final String DIAMOND = "diamond";
    private static final String SWORD = "netherite_sword";
    private static final String PRESS = "inscriber_press";
    private static final String SILICON = "silicon";
    private static final String PRINTED = "printed_silicon";
    private static final String PROCESSOR = "processor";

    private static List<ProcessSpec<String, String>> netheriteSwordRecipes() {
        return List.of(
            // 1 template + 7 diamond -> 2 template
            new ProcessSpec<>(
                "dupe_template",
                100L,
                List.of(
                    new InputSpec<>(BigInteger.ONE, List.of(TEMPLATE)),
                    new InputSpec<>(BigInteger.valueOf(7), List.of(DIAMOND))
                ),
                Map.of(TEMPLATE, BigInteger.TWO),
                false
            ),
            // 1 template + 2 diamond -> 1 netherite_sword
            new ProcessSpec<>(
                "craft_sword",
                100L,
                List.of(
                    new InputSpec<>(BigInteger.ONE, List.of(TEMPLATE)),
                    new InputSpec<>(BigInteger.TWO, List.of(DIAMOND))
                ),
                Map.of(SWORD, BigInteger.ONE),
                false
            )
        );
    }

    private static List<ProcessSpec<String, String>> catalystRecipes() {
        return List.of(
            // 1 press + 1 silicon -> 1 press + 1 printed_silicon (1:1 reusable catalyst)
            new ProcessSpec<>(
                "inscribe",
                100L,
                List.of(
                    new InputSpec<>(BigInteger.ONE, List.of(PRESS)),
                    new InputSpec<>(BigInteger.ONE, List.of(SILICON))
                ),
                Map.of(PRESS, BigInteger.ONE, PRINTED, BigInteger.ONE),
                false
            ),
            // 1 printed_silicon -> 1 processor (downstream step not using press)
            new ProcessSpec<>(
                "assemble",
                100L,
                List.of(new InputSpec<>(BigInteger.ONE, List.of(PRINTED))),
                Map.of(PROCESSOR, BigInteger.ONE),
                false
            )
        );
    }

    @Test
    void plannerAllowsBorrowingSeedAndForbidsConsumingBorrowedConsumables() {
        // Real stock has 0 templates, 1000 diamonds; active CPU A anchors 1 loanable template
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of(DIAMOND, BigInteger.valueOf(1_000L)),
            netheriteSwordRecipes(),
            Set.of(),
            false,
            Map.of(TEMPLATE, BigInteger.ONE)
        );
        PlanResult<String, String> res = ComputatioPlanner.plan(
            graph, SWORD, BigInteger.valueOf(10L), PlannerOptions.defaults(false, true, false)
        );

        assertFalse(res.simulation(), "Order B should solve using loanable template seed");
        assertEquals(BigInteger.ONE, res.requiredInitialStock().get(TEMPLATE));
        assertEquals(BigInteger.ONE, res.returnableSeeds().get(TEMPLATE));
        assertEquals(BigInteger.valueOf(90L), res.requiredInitialStock().get(DIAMOND));
        assertFalse(res.returnableSeeds().containsKey(DIAMOND));

        // Even if a consumable (diamond) were somehow listed as loanable, the mandatory ending
        // demand guarantees it can NEVER be net-consumed from another CPU.
        PlanGraph<String, String> badConsumableGraph = new PlanGraph<>(
            Map.of(TEMPLATE, BigInteger.ONE, DIAMOND, BigInteger.ZERO),
            netheriteSwordRecipes(),
            Set.of(),
            false,
            Map.of(DIAMOND, BigInteger.valueOf(1_000L))
        );
        PlanResult<String, String> badRes = ComputatioPlanner.plan(
            badConsumableGraph, SWORD, BigInteger.valueOf(5L), PlannerOptions.defaults(false, true, false)
        );
        assertTrue(badRes.simulation(), "Loanable pool must never be net-consumed as a consumable");
    }

    @Test
    void approach1EarlyReturnReleasesSeedRightAfterFirstDoublingAndCompletesLosslessly() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(TEMPLATE, 1L);
        net.meStorage.put(DIAMOND, 1_000L);

        SimCpu cpuA = net.submitOrder(SWORD, 10L, netheriteSwordRecipes());
        assertEquals(0L, net.meStorage.getOrDefault(TEMPLATE, 0L), "A extracted the sole template");
        assertEquals(1L, cpuA.engine.anchoredReturnableQuota(TEMPLATE));

        // Tick 1: A dispatches 1 doubling craft (1 -> 2)
        net.stepTick(1L);
        assertEquals(0L, net.meStorage.getOrDefault(TEMPLATE, 0L), "Still in flight before first doubling completes");

        // Tick 2: First doubling completes (2 templates arrive) -> A immediately releases 1 back to ME!
        net.stepTick(2L);
        assertEquals(1L, net.meStorage.getOrDefault(TEMPLATE, 0L),
            "Seed must return to ME immediately after first 1->2 doubling, long before job finishes");
        assertEquals(0L, cpuA.engine.anchoredReturnableQuota(TEMPLATE));
        assertFalse(cpuA.engine.isJobComplete(), "Order A should still be executing remaining crafts");

        // Run to completion
        net.runUntilAllIdle(100);
        assertTrue(cpuA.finished);
        assertEquals(10L, net.delivered.getOrDefault(SWORD, 0L));
        assertEquals(1L, net.meStorage.getOrDefault(TEMPLATE, 0L), "Exact conservation: still 1 template total");
        assertEquals(1_000L - 90L, net.meStorage.getOrDefault(DIAMOND, 0L));
    }

    @Test
    void approach2ChainedOrdersABCCompleteWithDirectHandoffAndStrictConservation() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(TEMPLATE, 1L);
        net.meStorage.put(DIAMOND, 10_000L);

        // Submit A, B, and C back-to-back BEFORE a single tick runs!
        SimCpu cpuA = net.submitOrder(SWORD, 8L, netheriteSwordRecipes());
        SimCpu cpuB = net.submitOrder(SWORD, 6L, netheriteSwordRecipes());
        SimCpu cpuC = net.submitOrder(SWORD, 4L, netheriteSwordRecipes());

        assertEquals(0L, cpuA.engine.waitingSeedsView().getOrDefault(TEMPLATE, 0L));
        assertEquals(1L, cpuB.engine.waitingSeedsView().getOrDefault(TEMPLATE, 0L));
        assertEquals(1L, cpuC.engine.waitingSeedsView().getOrDefault(TEMPLATE, 0L));
        // Neither B nor C has a fake template in inventory
        assertEquals(0L, cpuB.inventory.getStored(TEMPLATE));
        assertEquals(0L, cpuC.inventory.getStored(TEMPLATE));

        net.runUntilAllIdle(200);

        assertTrue(cpuA.finished);
        assertTrue(cpuB.finished);
        assertTrue(cpuC.finished);
        assertEquals(18L, net.delivered.getOrDefault(SWORD, 0L));
        assertEquals(1L, net.meStorage.getOrDefault(TEMPLATE, 0L),
            "Strict conservation: exactly 1 real template returned to ME after A, B, and C finish");
        assertEquals(10_000L - 18L * 9L, net.meStorage.getOrDefault(DIAMOND, 0L));
    }

    @Test
    void cancelABeforeHandoffWhileHeldTransfersRealSeedDirectlyToB() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(TEMPLATE, 1L);
        net.meStorage.put(DIAMOND, 2_000L);

        SimCpu cpuA = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());
        SimCpu cpuB = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());

        // Cancel A immediately while A still holds the real template in inventory
        net.cancelCpu(cpuA);

        assertEquals(0L, cpuB.engine.waitingSeedsView().getOrDefault(TEMPLATE, 0L), "B must receive A's real seed immediately");
        assertEquals(1L, cpuB.inventory.getStored(TEMPLATE));
        assertEquals(0L, net.meStorage.getOrDefault(TEMPLATE, 0L));

        net.runUntilAllIdle(100);
        assertTrue(cpuB.finished);
        assertEquals(5L, net.delivered.getOrDefault(SWORD, 0L));
        assertEquals(1L, net.meStorage.getOrDefault(TEMPLATE, 0L), "Exact conservation after A canceled");
        assertEquals(2_000L - 45L, net.meStorage.getOrDefault(DIAMOND, 0L));
    }

    @Test
    void cancelAWhileSeedIsInFlightLetsBInterceptReturningMachineOutput() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(TEMPLATE, 1L);
        net.meStorage.put(DIAMOND, 2_000L);

        SimCpu cpuA = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());
        SimCpu cpuB = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());

        // Tick 1: A pushes its 1 template into the machine (now in-flight, A inventory has 0)
        net.stepTick(1L);
        assertEquals(0L, cpuA.inventory.getStored(TEMPLATE));

        // Cancel A mid-craft while the 1 template is inside the machine!
        net.cancelCpu(cpuA);
        assertEquals(1L, cpuB.engine.waitingSeedsView().getOrDefault(TEMPLATE, 0L));

        // Next ticks: machine finishes A's in-flight craft -> outputs 2 templates -> B intercepts 1,
        // other 1 goes to ME -> B finishes all 5 swords!
        net.runUntilAllIdle(100);
        assertTrue(cpuB.finished);
        assertEquals(5L, net.delivered.getOrDefault(SWORD, 0L));
        // 1 template started + 1 net template created by A's already-paid in-flight doubling (7 diamonds spent) = 2 templates
        assertEquals(2L, net.meStorage.getOrDefault(TEMPLATE, 0L));
        assertEquals(2_000L - 7L - 45L, net.meStorage.getOrDefault(DIAMOND, 0L));
    }

    @Test
    void cancelBBeforeReceivingSeedNeverDuplicatesSeed() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(TEMPLATE, 1L);
        net.meStorage.put(DIAMOND, 2_000L);

        SimCpu cpuA = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());
        SimCpu cpuB = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());

        // Cancel B before B ever receives a template
        net.cancelCpu(cpuB);

        // B only returned its own 45 diamonds; 0 templates added to ME
        assertEquals(0L, net.meStorage.getOrDefault(TEMPLATE, 0L));
        assertEquals(2_000L - 45L, net.meStorage.getOrDefault(DIAMOND, 0L));

        // A finishes cleanly and returns the single real template to ME
        net.runUntilAllIdle(100);
        assertTrue(cpuA.finished);
        assertEquals(5L, net.delivered.getOrDefault(SWORD, 0L));
        assertEquals(1L, net.meStorage.getOrDefault(TEMPLATE, 0L), "Zero template duplication on early cancel of B");
        assertEquals(2_000L - 45L, net.meStorage.getOrDefault(DIAMOND, 0L));
    }

    @Test
    void cancelBAfterReceivingSeedHandsOffDirectlyToWaitingC() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(TEMPLATE, 1L);
        net.meStorage.put(DIAMOND, 3_000L);

        SimCpu cpuA = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());
        SimCpu cpuB = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());
        SimCpu cpuC = net.submitOrder(SWORD, 5L, netheriteSwordRecipes());

        // Advance until B receives its real seed from A (while C is still waiting)
        long tick = 1L;
        while (cpuB.engine.hasWaitingSeeds() && tick < 20L) {
            net.stepTick(tick++);
        }
        assertFalse(cpuB.engine.hasWaitingSeeds());
        assertTrue(cpuC.engine.hasWaitingSeeds());

        // Cancel B now -> B's held/in-flight template reaches C, and both A and C finish cleanly!
        net.cancelCpu(cpuB);
        net.runUntilAllIdle(150);

        assertTrue(cpuA.finished);
        assertTrue(cpuC.finished);
        assertEquals(10L, net.delivered.getOrDefault(SWORD, 0L));
        assertTrue(net.meStorage.getOrDefault(TEMPLATE, 0L) >= 1L);
    }

    @Test
    void reusableCatalystReleasesImmediatelyAfterLastCatalystStepFinishes() {
        SimNetwork net = new SimNetwork();
        net.meStorage.put(PRESS, 1L);
        net.meStorage.put(SILICON, 100L);

        SimCpu cpuA = net.submitOrder(PROCESSOR, 3L, catalystRecipes());
        SimCpu cpuB = net.submitOrder(PROCESSOR, 2L, catalystRecipes());

        assertEquals(1L, cpuA.engine.anchoredReturnableQuota(PRESS));
        assertEquals(1L, cpuB.engine.waitingSeedsView().getOrDefault(PRESS, 0L));

        net.runUntilAllIdle(100);

        assertTrue(cpuA.finished);
        assertTrue(cpuB.finished);
        assertEquals(5L, net.delivered.getOrDefault(PROCESSOR, 0L));
        assertEquals(1L, net.meStorage.getOrDefault(PRESS, 0L), "1:1 catalyst strictly conserved across A -> B");
        assertEquals(95L, net.meStorage.getOrDefault(SILICON, 0L));
    }

    @Test
    void earlyReturnQuotaAndWaitingSeedsPersistAcrossNbtSaveLoad(MinecraftServer server) {
        FakeAeHost host = new FakeAeHost(server.overworld());
        AEItemKey template = AEItemKey.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        AEItemKey sword = AEItemKey.of(Items.NETHERITE_SWORD);

        // Seed an NBT snapshot containing non-empty earlyReturnQuota and waitingSeeds, load -> save -> reload
        TagValueOutput seeded = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
        seeded.putBoolean("jobActive", true);
        seeded.putBoolean("suspended", false);
        seeded.putLong("elapsedNanos", 1234L);
        seeded.store("finalOutput", GenericStack.CODEC, new GenericStack(sword, 4L));
        var planOut = seeded.child("plan");
        planOut.store("output", GenericStack.CODEC, new GenericStack(sword, 4L));
        planOut.putLong("bytes", 4_096L);
        planOut.putBoolean("simulation", false);
        planOut.putBoolean("multiplePaths", false);
        var quotaItem = seeded.childrenList("earlyReturnQuota").addChild();
        quotaItem.store("key", AEKey.CODEC, template);
        quotaItem.putLong("amount", 1L);
        var waitItem = seeded.childrenList("waitingSeeds").addChild();
        waitItem.store("key", AEKey.CODEC, template);
        waitItem.putLong("amount", 1L);

        EcoCraftingCpu loaded = new EcoCraftingCpu(host, null);
        assertTrue(loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), seeded.buildResult())));
        assertEquals(1L, loaded.logic().earlyReturnQuotaView().get(template));
        assertEquals(1L, loaded.logic().waitingSeedsView().get(template));
        assertTrue(loaded.logic().hasWaitingSeeds());

        // While waiting for seed, CPU must NOT anchor seed for others
        Map<AEKey, Long> anchoredBefore = new LinkedHashMap<>();
        loaded.logic().collectAnchoredReturnableSeeds(anchoredBefore);
        assertTrue(anchoredBefore.isEmpty());

        // Save -> reload round-trip preserves both maps losslessly
        TagValueOutput savedOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
        loaded.save(savedOut);
        EcoCraftingCpu reloaded = new EcoCraftingCpu(host, null);
        assertTrue(reloaded.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), savedOut.buildResult())));
        assertEquals(1L, reloaded.logic().earlyReturnQuotaView().get(template));
        assertEquals(1L, reloaded.logic().waitingSeedsView().get(template));

        // Direct handoff satisfies waitingSeeds, inserts real item into inventory, and promotes CPU to anchor
        assertEquals(1L, reloaded.logic().receiveSeedDirect(template, 1L));
        assertFalse(reloaded.logic().hasWaitingSeeds());
        assertEquals(1L, reloaded.logic().getStored(template));
        Map<AEKey, Long> anchoredAfter = new LinkedHashMap<>();
        reloaded.logic().collectAnchoredReturnableSeeds(anchoredAfter);
        assertEquals(1L, anchoredAfter.get(template));
    }

    // =========================================================================
    // Pure-Java multi-CPU network harness mirroring EcoCraftingCpuLogic semantics
    // =========================================================================

    private static final class SimNetwork {
        final Map<String, Long> meStorage = new LinkedHashMap<>();
        final Map<String, Long> delivered = new LinkedHashMap<>();
        final List<SimCpu> cpus = new ArrayList<>();
        final ArrayDeque<InFlightDelivery> machineQueue = new ArrayDeque<>();

        record InFlightDelivery(long readyTick, Map<String, Long> outputs) {}

        SimCpu submitOrder(String target, long amount, List<ProcessSpec<String, String>> recipes) {
            Map<String, BigInteger> stock = new LinkedHashMap<>();
            meStorage.forEach((k, v) -> {
                if (v > 0L) {
                    stock.put(k, BigInteger.valueOf(v));
                }
            });
            Map<String, Long> anchored = collectAnchored(null);
            Map<String, BigInteger> loanable = new LinkedHashMap<>();
            anchored.forEach((k, v) -> {
                if (v > 0L) {
                    loanable.put(k, BigInteger.valueOf(v));
                }
            });

            PlanGraph<String, String> graph = new PlanGraph<>(stock, recipes, Set.of(), false, loanable);
            PlanResult<String, String> res = ComputatioPlanner.plan(
                graph, target, BigInteger.valueOf(amount), PlannerOptions.defaults(false, true, false)
            );
            assertFalse(res.simulation(), "Expected solvable plan for " + target + " x" + amount + ", missing=" + res.missingItems());
            CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(res);

            SimCpu cpu = new SimCpu(this, target, amount);
            Map<String, Long> waiting = new LinkedHashMap<>();
            for (Map.Entry<String, BigInteger> req : res.requiredInitialStock().entrySet()) {
                String k = req.getKey();
                long need = req.getValue().longValueExact();
                long avail = meStorage.getOrDefault(k, 0L);
                long take = Math.min(need, avail);
                if (take > 0L) {
                    meStorage.put(k, avail - take);
                    cpu.inventory.insertStored(k, take);
                }
                long shortAmt = need - take;
                if (shortAmt > 0L) {
                    long allowed = Math.min(
                        compiled.returnableSeeds().getOrDefault(k, 0L),
                        anchored.getOrDefault(k, 0L)
                    );
                    assertTrue(shortAmt <= allowed, "Shortfall exceeded allowed seed loan for " + k);
                    waiting.put(k, shortAmt);
                }
            }
            cpu.engine.start(compiled, cpu.inventory, 0L, waiting);
            cpus.add(cpu);
            return cpu;
        }

        Map<String, Long> collectAnchored(@Nullable SimCpu exclude) {
            Map<String, Long> out = new LinkedHashMap<>();
            for (SimCpu cpu : cpus) {
                if (cpu != exclude && !cpu.finished && !cpu.canceled) {
                    cpu.engine.collectAnchoredReturnableSeeds(out);
                }
            }
            return out;
        }

        void cancelCpu(SimCpu cpu) {
            cpu.canceled = true;
            cpu.engine.finishAndReset();
            flushCpuInventory(cpu);
        }

        void stepTick(long tick) {
            // Deliver completed machine crafts scheduled for this tick
            while (!machineQueue.isEmpty() && machineQueue.peek().readyTick <= tick) {
                InFlightDelivery delivery = machineQueue.poll();
                for (Map.Entry<String, Long> out : delivery.outputs.entrySet()) {
                    routeIncomingItem(out.getKey(), out.getValue());
                }
            }

            // Tick all active CPUs
            for (SimCpu cpu : List.copyOf(cpus)) {
                if (cpu.finished || cpu.canceled) {
                    continue;
                }
                pullWaitingFromMe(cpu);
                releaseEarlySeeds(cpu);

                DispatchPort<String, String> port = process -> List.of(new ProviderHandle<>() {
                    @Override
                    public Object identity() {
                        return process;
                    }

                    @Override
                    public boolean isBusy() {
                        return false;
                    }

                    @Override
                    public boolean supportsBatch() {
                        return false;
                    }

                    @Override
                    public long maxBatchSize(String p) {
                        return 1L;
                    }

                    @Override
                    public long pushBatch(String p, List<Map<String, Long>> unitInputs, long maxBatchCount) {
                        Map<String, Long> outs = new LinkedHashMap<>();
                        for (ExecutionEngine.TaskRuntime<String, String> rt : cpu.engine.runtimes()) {
                            if (rt.task().process().equals(p)) {
                                rt.task().unitOutputs().forEach((k, v) -> outs.put(k, v * maxBatchCount));
                                break;
                            }
                        }
                        machineQueue.add(new InFlightDelivery(tick + 1L, outs));
                        return maxBatchCount;
                    }
                });
                cpu.engine.tick(tick, tick * 50_000_000L, 4, cpu.inventory, port);
                releaseEarlySeeds(cpu);
                tryFinish(cpu);
            }
        }

        void runUntilAllIdle(int maxTicks) {
            for (int t = 1; t <= maxTicks; t++) {
                boolean anyActive = !machineQueue.isEmpty();
                for (SimCpu cpu : cpus) {
                    if (!cpu.finished && !cpu.canceled) {
                        anyActive = true;
                        break;
                    }
                }
                if (!anyActive) {
                    return;
                }
                stepTick(t);
            }
        }

        private void routeIncomingItem(String key, long amount) {
            long rem = amount;
            for (SimCpu cpu : cpus) {
                if (cpu.finished || cpu.canceled || rem <= 0L) {
                    continue;
                }
                long craftAccept = cpu.engine.onItemReturned(key, rem, false);
                rem -= craftAccept;
                long seedAccept = rem > 0L ? cpu.engine.onSeedReceived(key, rem, false) : 0L;
                rem -= seedAccept;
                long total = craftAccept + seedAccept;
                if (total > 0L) {
                    cpu.inventory.insertStored(key, total);
                    releaseEarlySeeds(cpu);
                    tryFinish(cpu);
                }
            }
            if (rem > 0L) {
                meStorage.merge(key, rem, Long::sum);
            }
        }

        private void pullWaitingFromMe(SimCpu cpu) {
            if (!cpu.engine.hasWaitingSeeds()) {
                return;
            }
            for (Map.Entry<String, Long> entry : List.copyOf(cpu.engine.waitingSeedsView().entrySet())) {
                String k = entry.getKey();
                long need = entry.getValue();
                long avail = meStorage.getOrDefault(k, 0L);
                long take = Math.min(need, avail);
                if (take > 0L) {
                    meStorage.put(k, avail - take);
                    long acc = cpu.engine.onSeedReceived(k, take, false);
                    cpu.inventory.insertStored(k, acc);
                    if (take > acc) {
                        meStorage.merge(k, take - acc, Long::sum);
                    }
                }
            }
        }

        private void releaseEarlySeeds(SimCpu cpu) {
            if (cpu.finished || cpu.canceled || !cpu.engine.hasEarlyReturnQuota()) {
                return;
            }
            Map<String, Long> releasable = cpu.engine.computeReleasableSeeds(cpu.inventory);
            for (Map.Entry<String, Long> entry : releasable.entrySet()) {
                String k = entry.getKey();
                long amt = Math.min(entry.getValue(), cpu.inventory.getStored(k));
                if (amt <= 0L) {
                    continue;
                }
                long handed = handoffToWaiting(cpu, k, amt);
                long rem = amt - handed;
                if (rem > 0L) {
                    meStorage.merge(k, rem, Long::sum);
                }
                cpu.inventory.extractStored(k, amt);
                cpu.engine.recordEarlySeedReleased(k, amt);
            }
        }

        private long handoffToWaiting(SimCpu source, String key, long available) {
            long rem = available;
            for (SimCpu other : cpus) {
                if (other == source || other.finished || other.canceled || !other.engine.hasWaitingSeeds()) {
                    continue;
                }
                long acc = other.engine.onSeedReceived(key, rem, false);
                if (acc > 0L) {
                    other.inventory.insertStored(key, acc);
                    rem -= acc;
                    if (rem <= 0L) {
                        break;
                    }
                }
            }
            return available - rem;
        }

        private void tryFinish(SimCpu cpu) {
            if (cpu.finished || cpu.canceled || !cpu.engine.isJobComplete()) {
                return;
            }
            long got = cpu.inventory.extractStored(cpu.target, cpu.amount);
            delivered.merge(cpu.target, got, Long::sum);
            cpu.finished = true;
            cpu.engine.finishAndReset();
            flushCpuInventory(cpu);
        }

        private void flushCpuInventory(SimCpu cpu) {
            for (Map.Entry<String, Long> e : List.copyOf(cpu.inventory.items.entrySet())) {
                long held = e.getValue();
                if (held <= 0L) {
                    continue;
                }
                long handed = handoffToWaiting(cpu, e.getKey(), held);
                cpu.inventory.extractStored(e.getKey(), held);
                if (held > handed) {
                    meStorage.merge(e.getKey(), held - handed, Long::sum);
                }
            }
        }
    }

    private static final class SimCpu {
        final SimNetwork network;
        final String target;
        final long amount;
        final MapInventoryPort inventory = new MapInventoryPort();
        final ExecutionEngine<String, String> engine = new ExecutionEngine<>(k -> 1);
        boolean finished;
        boolean canceled;

        SimCpu(SimNetwork network, String target, long amount) {
            this.network = network;
            this.target = target;
            this.amount = amount;
        }
    }

    private static final class MapInventoryPort implements InventoryPort<String> {
        final Map<String, Long> items = new LinkedHashMap<>();

        @Override
        public long getStored(String key) {
            return items.getOrDefault(key, 0L);
        }

        @Override
        public long extractStored(String key, long amount) {
            long have = items.getOrDefault(key, 0L);
            long take = Math.min(have, amount);
            if (take > 0L) {
                if (have == take) {
                    items.remove(key);
                } else {
                    items.put(key, have - take);
                }
            }
            return take;
        }

        @Override
        public long insertStored(String key, long amount) {
            if (amount > 0L) {
                items.merge(key, amount, Long::sum);
            }
            return amount;
        }

        @Override
        public void onKeyChanged(String key) {
        }
    }

    private static final class NoopInventoryPort<N> implements InventoryPort<N> {
        @Override
        public long getStored(N key) {
            return 0L;
        }

        @Override
        public long extractStored(N key, long amount) {
            return 0L;
        }

        @Override
        public long insertStored(N key, long amount) {
            return amount;
        }

        @Override
        public void onKeyChanged(N key) {
        }
    }

    private static final class FakeAeHost implements EcoCraftingCpuHost {
        private final Level level;

        private FakeAeHost(Level level) {
            this.level = level;
        }

        @Override
        public int hostTierLevel() {
            return 3;
        }

        @Override
        public boolean isCpuHostActive() {
            return true;
        }

        @Override
        public long pooledAvailableStorage() {
            return 64_000L;
        }

        @Override
        public int pooledCoProcessors() {
            return 16;
        }

        @Override
        public CpuSelectionMode cpuSelectionMode() {
            return CpuSelectionMode.ANY;
        }

        @Override
        public Level hostLevel() {
            return level;
        }

        @Override
        public @Nullable IGrid hostGrid() {
            return null;
        }

        @Override
        public IActionSource hostActionSource() {
            return IActionSource.empty();
        }

        @Override
        public boolean isPlanRegistered(ICraftingPlan plan) {
            return false;
        }

        @Override
        public void onCpuDeactivated(EcoCraftingCpu cpu) {
        }

        @Override
        public void markCpuDirty(EcoCraftingCpu cpu) {
        }

        @Override
        public ICraftingSubmitResult submitJobToHost(
            IGrid grid,
            ICraftingPlan job,
            IActionSource src,
            @Nullable ICraftingRequester requester
        ) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
    }
}
