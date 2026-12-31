package cn.dancingsnow.neoecoae.computation.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.computation.engine.plan.ComputatioPlanner;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlannerOptions;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Pure-Java verification of {@link ComputatioPlanner} and {@link CompiledExecutionPlan}.
 */
class ComputatioPlannerTest {
    private static BigInteger bi(long v) {
        return BigInteger.valueOf(v);
    }

    private static PlanGraph<String, String> netheriteGraph(long templates, long diamonds, long netherrack, long swords) {
        ProcessSpec<String, String> dup = new ProcessSpec<>(
            "dup_template",
            100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(7), List.of("diamond")),
                new InputSpec<>(bi(1), List.of("netherrack"))
            ),
            Map.of("template", bi(2)),
            false
        );
        ProcessSpec<String, String> smith = new ProcessSpec<>(
            "smith_sword",
            100L,
            List.of(
                new InputSpec<>(bi(1), List.of("template")),
                new InputSpec<>(bi(1), List.of("diamond_sword")),
                new InputSpec<>(bi(1), List.of("netherite_ingot"))
            ),
            Map.of("netherite_sword", bi(1)),
            false
        );
        return new PlanGraph<>(
            Map.of(
                "template", bi(templates),
                "diamond", bi(diamonds),
                "netherrack", bi(netherrack),
                "diamond_sword", bi(swords),
                "netherite_ingot", bi(swords)
            ),
            List.of(dup, smith),
            Set.of(),
            false
        );
    }

    @Test
    void netheriteSeedDoublingPreservesOneSeedAndExtractsExactInitialSeed() {
        PlanGraph<String, String> graph = netheriteGraph(1, 7_000, 1_000, 1_000);
        PlannerOptions opts = PlannerOptions.defaults(false, true, false);

        PlanResult<String, String> result = ComputatioPlanner.plan(graph, "netherite_sword", bi(1_000), opts);

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertFalse(result.simulation());
        assertEquals(bi(1_000), result.plannedAmount());
        // Must extract exact 1 template seed from storage (not 0 and not 1000!)
        assertEquals(bi(1), result.requiredInitialStock().get("template"));
        assertEquals(bi(7_000), result.requiredInitialStock().get("diamond"));
        assertEquals(bi(1_000), result.requiredInitialStock().get("netherrack"));
        assertEquals(bi(1_000), result.processCounts().get("dup_template"));
        assertEquals(bi(1_000), result.processCounts().get("smith_sword"));

        // Compiled plan merges all doubling rounds into Stage 0 (selfAmplifying) and smithing into Stage 1
        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(result);
        assertEquals(2, compiled.tasks().size());
        assertEquals("dup_template", compiled.tasks().get(0).process());
        assertEquals(0, compiled.tasks().get(0).stageOrder());
        assertEquals(1_000L, compiled.tasks().get(0).totalRuns());
        assertTrue(compiled.tasks().get(0).selfAmplifying());

        assertEquals("smith_sword", compiled.tasks().get(1).process());
        assertEquals(1, compiled.tasks().get(1).stageOrder());
        assertEquals(1_000L, compiled.tasks().get(1).totalRuns());
        assertFalse(compiled.tasks().get(1).selfAmplifying());
    }

    @Test
    void netheriteSeedDoublingFallsBackToConsumingSeedWhenDiamondsTight() {
        // Only enough diamonds for 999 duplications -> must consume the initial template to reach 1,000 swords
        PlanGraph<String, String> graph = netheriteGraph(1, 6_993, 999, 1_000);
        PlannerOptions opts = PlannerOptions.defaults(false, true, false);

        PlanResult<String, String> result = ComputatioPlanner.plan(graph, "netherite_sword", bi(1_000), opts);

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertFalse(result.simulation());
        assertEquals(bi(1), result.requiredInitialStock().get("template"));
        assertEquals(bi(999), result.processCounts().get("dup_template"));
        assertEquals(bi(1_000), result.processCounts().get("smith_sword"));
    }

    @Test
    void craftsNewUnitsEvenWhenTargetAlreadyInStock() {
        ProcessSpec<String, String> smelt = new ProcessSpec<>(
            "smelt_iron",
            100L,
            List.of(new InputSpec<>(bi(1), List.of("iron_ore"))),
            Map.of("iron_ingot", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("iron_ingot", bi(500), "iron_ore", bi(100)),
            List.of(smelt),
            Set.of(),
            false
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "iron_ingot", bi(50), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertEquals(bi(50), result.processCounts().get("smelt_iron"));
        assertEquals(bi(50), result.requiredInitialStock().get("iron_ore"));
        assertEquals(null, result.requiredInitialStock().get("iron_ingot"));
    }

    @Test
    void reusableCatalystExtractsSingleCatalyst() {
        ProcessSpec<String, String> saw = new ProcessSpec<>(
            "sawing",
            100L,
            List.of(
                new InputSpec<>(bi(1), List.of("saw")),
                new InputSpec<>(bi(1), List.of("log"))
            ),
            Map.of("plank", bi(4), "saw", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("saw", bi(1), "log", bi(250)),
            List.of(saw),
            Set.of(),
            false
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "plank", bi(1_000), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertEquals(bi(1), result.requiredInitialStock().get("saw"));
        assertEquals(bi(250), result.requiredInitialStock().get("log"));
        assertEquals(bi(250), result.processCounts().get("sawing"));
    }

    @Test
    void mixedSubstitutionsDecomposeIntoExactUniformSlices() {
        ProcessSpec<String, String> sticks = new ProcessSpec<>(
            "make_sticks",
            100L,
            List.of(new InputSpec<>(bi(2), List.of("oak_plank", "birch_plank"))),
            Map.of("stick", bi(4)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("oak_plank", bi(7), "birch_plank", bi(3)),
            List.of(sticks),
            Set.of(),
            false
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "stick", bi(20), PlannerOptions.defaults(true, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertEquals(bi(5), result.processCounts().get("make_sticks"));

        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(result);
        long totalOak = 0L;
        long totalBirch = 0L;
        long totalRuns = 0L;
        for (var task : compiled.tasks()) {
            totalRuns += task.totalRuns();
            totalOak += task.unitInputAmount("oak_plank") * task.totalRuns();
            totalBirch += task.unitInputAmount("birch_plank") * task.totalRuns();
        }
        assertEquals(5L, totalRuns);
        assertEquals(7L, totalOak);
        assertEquals(3L, totalBirch);
    }

    @Test
    void craftLessFindsExactMaximumCraftableAmount() {
        ProcessSpec<String, String> recipe = new ProcessSpec<>(
            "craft_widget",
            100L,
            List.of(new InputSpec<>(bi(3), List.of("ingot"))),
            Map.of("widget", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("ingot", bi(112)), // floor(112 / 3) = 37
            List.of(recipe),
            Set.of(),
            false
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "widget", bi(100), PlannerOptions.defaults(false, true, true)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertFalse(result.simulation());
        assertEquals(bi(37), result.plannedAmount());
        assertEquals(bi(111), result.requiredInitialStock().get("ingot"));
    }

    @Test
    void missingItemsReportsShortageUsedStockAndSimulatedCrafts() {
        // Have 70 diamonds (enough for 10 dups) out of 693 needed for 99 dups -> missing 623 diamonds,
        // while still populating used stock (1 template, 70 diamonds, 99 netherrack, 100 swords/ingots)
        // and simulated process counts so AE2 displays Available, Missing, To Craft, and accurate bytes.
        PlanGraph<String, String> graph = netheriteGraph(1, 70, 100, 100);
        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "netherite_sword", bi(100), PlannerOptions.defaults(false, true, false)
        );

        assertTrue(result.simulation());
        assertFalse(result.missingItems().isEmpty());
        assertNotNull(result.missingItems().get("diamond"));
        assertEquals(bi(70), result.requiredInitialStock().get("diamond"));
        assertEquals(bi(1), result.requiredInitialStock().get("template"));
        assertEquals(bi(100), result.requiredInitialStock().get("diamond_sword"));
        assertEquals(bi(100), result.requiredInitialStock().get("netherite_ingot"));
        assertEquals(bi(99), result.processCounts().get("dup_template"));
        assertEquals(bi(100), result.processCounts().get("smith_sword"));
        // used + missing == exact total diamond demand (99 * 7 = 693)
        assertEquals(
            bi(693),
            result.requiredInitialStock().get("diamond").add(result.missingItems().get("diamond"))
        );
    }

    @Test
    void emittableItemsPopulateEmittedMapWithoutStorageExtraction() {
        ProcessSpec<String, String> recipe = new ProcessSpec<>(
            "press",
            100L,
            List.of(new InputSpec<>(bi(2), List.of("emitted_silicon"))),
            Map.of("printed_silicon", bi(1)),
            false
        );
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of(),
            List.of(recipe),
            Set.of("emitted_silicon"),
            false
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "printed_silicon", bi(25), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertEquals(bi(50), result.emittedItems().get("emitted_silicon"));
        assertTrue(result.requiredInitialStock().isEmpty());

        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(result);
        assertEquals(50L, compiled.emittedItems().get("emitted_silicon"));
    }

    @Test
    void oneBillionNetheriteSwordsWithCreativeStockSolvesExactly() {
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
        ProcessSpec<String, String> dSword = new ProcessSpec<>(
            "craft_diamond_sword", 100L,
            List.of(
                new InputSpec<>(bi(2), List.of("diamond")),
                new InputSpec<>(bi(1), List.of("stick"))
            ),
            Map.of("diamond_sword", bi(1)),
            false
        );
        ProcessSpec<String, String> nIngot = new ProcessSpec<>(
            "craft_netherite_ingot", 100L,
            List.of(
                new InputSpec<>(bi(4), List.of("netherite_scrap")),
                new InputSpec<>(bi(4), List.of("gold_ingot"))
            ),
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

        long creative = Long.MAX_VALUE;
        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of(
                "template", bi(1),
                "diamond", bi(creative),
                "netherrack", bi(creative),
                "stick", bi(creative),
                "netherite_scrap", bi(creative),
                "gold_ingot", bi(creative)
            ),
            List.of(dup, dSword, nIngot, smith),
            Set.of(),
            false
        );

        long request = 1_000_000_000L;
        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "netherite_sword", bi(request), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertFalse(result.simulation());
        assertEquals(bi(request), result.plannedAmount());
        assertEquals(bi(1), result.requiredInitialStock().get("template"));
        assertEquals(bi(9_000_000_000L), result.requiredInitialStock().get("diamond"));
        assertEquals(bi(4_000_000_000L), result.requiredInitialStock().get("netherite_scrap"));
        assertEquals(bi(4_000_000_000L), result.requiredInitialStock().get("gold_ingot"));
        assertEquals(bi(1_000_000_000L), result.requiredInitialStock().get("netherrack"));
        assertEquals(bi(1_000_000_000L), result.requiredInitialStock().get("stick"));

        CompiledExecutionPlan<String, String> compiled = CompiledExecutionPlan.compile(result);
        assertEquals(request, compiled.finalAmount());
    }

    @Test
    void higherPriorityMultiStepRecipeStrictlyBeatsLowerPriorityBulkRecipe() {
        // High-priority (+10) 2-step 1x recipe vs low-priority (0) 1-step 9x recipe.
        // Without strict priority tiers, 1 run of 9x (cost ~105) would undercut 18 runs of 1x (cost 1800).
        ProcessSpec<String, String> crushOre = new ProcessSpec<>(
            "crush_ore", 100L,
            List.of(new InputSpec<>(bi(1), List.of("iron_ore"))),
            Map.of("iron_dust", bi(1)),
            false,
            0
        );
        ProcessSpec<String, String> smeltDustHigh = new ProcessSpec<>(
            "smelt_dust_high", 100L,
            List.of(new InputSpec<>(bi(1), List.of("iron_dust"))),
            Map.of("iron_ingot", bi(1)),
            false,
            10
        );
        ProcessSpec<String, String> unpackBlockLow = new ProcessSpec<>(
            "unpack_block_low", 100L,
            List.of(new InputSpec<>(bi(1), List.of("iron_block"))),
            Map.of("iron_ingot", bi(9)),
            false,
            0
        );

        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("iron_ore", bi(100), "iron_block", bi(100)),
            List.of(unpackBlockLow, crushOre, smeltDustHigh),
            Set.of(),
            true
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "iron_ingot", bi(18), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertFalse(result.simulation());
        assertEquals(bi(18), result.processCounts().get("smelt_dust_high"));
        assertEquals(bi(18), result.processCounts().get("crush_ore"));
        assertEquals(null, result.processCounts().get("unpack_block_low"));
    }

    @Test
    void higherPriorityExhaustedFirstThenSpillsOverToLowerPriorityTiersInOrder() {
        // Provider A (+10) has enough stock for 60, Provider B (0) has stock for 50,
        // Provider C (-10) has stock for 100. Requesting 90 must use 60 from A + 30 from B + 0 from C.
        ProcessSpec<String, String> recipeA = new ProcessSpec<>(
            "provider_a_high", 100L,
            List.of(new InputSpec<>(bi(1), List.of("mat_a"))),
            Map.of("target", bi(1)),
            false,
            10
        );
        ProcessSpec<String, String> recipeB = new ProcessSpec<>(
            "provider_b_mid", 100L,
            List.of(new InputSpec<>(bi(1), List.of("mat_b"))),
            Map.of("target", bi(9)),
            false,
            0
        );
        ProcessSpec<String, String> recipeC = new ProcessSpec<>(
            "provider_c_low", 100L,
            List.of(new InputSpec<>(bi(1), List.of("mat_c"))),
            Map.of("target", bi(64)),
            false,
            -10
        );

        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("mat_a", bi(60), "mat_b", bi(10), "mat_c", bi(10)),
            List.of(recipeC, recipeB, recipeA),
            Set.of(),
            true
        );

        PlanResult<String, String> result90 = ComputatioPlanner.plan(
            graph, "target", bi(90), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result90.status());
        assertFalse(result90.simulation());
        // Minimum possible mid-priority B runs is ceil((90 - 60) / 9) = 4 (36 items), so A supplies
        // the exact remaining 54 without over-crafting, and low-priority C is never touched.
        assertEquals(bi(54), result90.processCounts().get("provider_a_high"));
        assertEquals(bi(4), result90.processCounts().get("provider_b_mid"));
        assertEquals(null, result90.processCounts().get("provider_c_low"));

        PlanResult<String, String> result96 = ComputatioPlanner.plan(
            graph, "target", bi(96), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, result96.status());
        assertEquals(bi(60), result96.processCounts().get("provider_a_high"));
        assertEquals(bi(4), result96.processCounts().get("provider_b_mid"));
        assertEquals(null, result96.processCounts().get("provider_c_low"));
    }

    @Test
    void lowerPriorityRecipeWithUnrequestedByproductDoesNotBypassPriority() {
        ProcessSpec<String, String> high = new ProcessSpec<>(
            "high_clean", 100L,
            List.of(new InputSpec<>(bi(1), List.of("raw_a"))),
            Map.of("ingot", bi(1)),
            false,
            10
        );
        ProcessSpec<String, String> lowWithByproduct = new ProcessSpec<>(
            "low_byproduct", 100L,
            List.of(new InputSpec<>(bi(1), List.of("raw_b"))),
            Map.of("ingot", bi(9), "slag_byproduct", bi(1)),
            false,
            0
        );

        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("raw_a", bi(50), "raw_b", bi(50)),
            List.of(lowWithByproduct, high),
            Set.of(),
            true
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "ingot", bi(18), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertEquals(bi(18), result.processCounts().get("high_clean"));
        assertEquals(null, result.processCounts().get("low_byproduct"));
    }

    @Test
    void nestedHighPriorityRecipeUsesDeepFallbackBeforeOuterLowPriorityRecipe() {
        // Target X: high (+10) needs Y, low (0) needs raw_low.
        // Intermediate Y: high (+5) needs ore (0 stock), low (0) needs dust (10 stock).
        // Vanilla AE2 tries X_high -> Y_high (fails) -> Y_low (succeeds), never touching X_low.
        ProcessSpec<String, String> xHigh = new ProcessSpec<>(
            "x_high", 100L,
            List.of(new InputSpec<>(bi(1), List.of("y"))),
            Map.of("x", bi(1)),
            false,
            10
        );
        ProcessSpec<String, String> xLow = new ProcessSpec<>(
            "x_low", 100L,
            List.of(new InputSpec<>(bi(1), List.of("raw_low"))),
            Map.of("x", bi(1)),
            false,
            0
        );
        ProcessSpec<String, String> yHigh = new ProcessSpec<>(
            "y_high", 100L,
            List.of(new InputSpec<>(bi(1), List.of("ore"))),
            Map.of("y", bi(1)),
            false,
            5
        );
        ProcessSpec<String, String> yLow = new ProcessSpec<>(
            "y_low", 100L,
            List.of(new InputSpec<>(bi(1), List.of("dust"))),
            Map.of("y", bi(1)),
            false,
            0
        );

        PlanGraph<String, String> graph = new PlanGraph<>(
            Map.of("dust", bi(10), "raw_low", bi(10)),
            List.of(xLow, xHigh, yLow, yHigh),
            Set.of(),
            true
        );

        PlanResult<String, String> result = ComputatioPlanner.plan(
            graph, "x", bi(5), PlannerOptions.defaults(false, true, false)
        );

        assertEquals(PlanResult.Status.SOLVED, result.status());
        assertEquals(bi(5), result.processCounts().get("x_high"));
        assertEquals(bi(5), result.processCounts().get("y_low"));
        assertEquals(null, result.processCounts().get("x_low"));
    }
}
