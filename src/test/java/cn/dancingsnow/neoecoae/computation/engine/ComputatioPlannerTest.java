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
}
