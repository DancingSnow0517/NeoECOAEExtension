import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.compile.semantic.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.AE2CraftingPlanBridge;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ECOPlanningResult;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.CraftingGraphBuilder;
import cn.dancingsnow.neoecoae.grid.crafting.planner.graph.scc.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.cycle.BoundedCycleSolver;
import cn.dancingsnow.neoecoae.grid.crafting.planner.solve.supply.PlannerInventorySnapshot;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.LoadingModList;

public final class OrdinaryDagBenchmark {
    private static final ECOCancellation CHECK = ECOCancellation.NONE;
    private static final ComponentPlanner PLANNER = new ComponentPlanner(new AcyclicCraftingSolver(), new BoundedCycleSolver());

    private static CompiledPattern recipe(int id, AEKey output, AEKey... ingredients) {
        var slots = Arrays.stream(ingredients).map(key -> (IPatternDetails.IInput) Proxy.newProxyInstance(
            IPatternDetails.IInput.class.getClassLoader(), new Class<?>[]{IPatternDetails.IInput.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getPossibleInputs" -> new GenericStack[]{new GenericStack(key, 1)};
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "getMultiplier" -> 1L;
                case "isValid" -> key.equals(args[0]);
                default -> null;
            })).toArray(IPatternDetails.IInput[]::new);
        var details = (IPatternDetails) Proxy.newProxyInstance(IPatternDetails.class.getClassLoader(),
            new Class<?>[]{IPatternDetails.class}, (proxy, method, args) -> switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "getDefinition" -> output;
                case "getInputs" -> slots;
                case "getOutputs" -> List.of(new GenericStack(output, 1));
                case "getPrimaryOutput" -> new GenericStack(output, 1);
                default -> null;
            });
        var inputs = Arrays.stream(slots).map(slot -> new CompiledInput(slot, slot.getPossibleInputs()[0].what(), 1, true, "")).toList();
        var outputs = List.of(new GenericStack(output, 1));
        var semantics = new PatternSemantics(details, output, List.of(), outputs, List.of(), List.of(),
            PatternSemantics.MatchingMode.EXACT, PatternSemantics.ExecutionRestriction.NONE, true, true, null);
        return new CompiledPattern(id, details, output, PlannerAmount.ONE, inputs, outputs, true, "", false, semantics);
    }

    private static ComponentPlanner.Outcome run(CompiledNetwork network, KeyCounter stock, boolean fast) throws Exception {
        var inventory = PlannerInventorySnapshot.of(stock);
        if (fast) return PLANNER.planOrdinary(network, Objects.requireNonNull(AcyclicCraftingSolver.ordinaryRoute(network, CHECK)), inventory, 16, CHECK);
        var graph = new CraftingGraphBuilder().build(network, CHECK);
        var components = CondensationGraph.build(graph, new TarjanSccAnalyzer().analyze(graph, CHECK), CHECK);
        return PLANNER.planWithRouteFallback(network, components, PLANNER.selectRoutes(components, true, CHECK), stock, inventory, 16, true, false, CHECK);
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        AEKey goal = AEItemKey.of(Items.DIAMOND), left = AEItemKey.of(Items.COAL), right = AEItemKey.of(Items.IRON_INGOT), leaf = AEItemKey.of(Items.STONE);
        var recipes = new LinkedHashMap<AEKey, List<CompiledPattern>>();
        recipes.put(goal, List.of(recipe(0, goal, left, right)));
        recipes.put(left, List.of(recipe(1, left, leaf)));
        recipes.put(right, List.of(recipe(2, right, leaf)));
        recipes.put(leaf, List.of());
        var network = new CompiledNetwork(goal, recipes, Set.of(), 3, 4);
        for (int scenario = 0; scenario < 3; scenario++) {
            var stock = new KeyCounter();
            stock.add(leaf, scenario == 1 ? 10 : 32);
            if (scenario == 2) stock.add(left, 8);
            long[][] times = new long[2][100];
            for (int round = -100; round < 100; round++) {
                ComponentPlanner.Outcome[] results = new ComponentPlanner.Outcome[2];
                for (int step = 0; step < 2; step++) {
                    int side = (round + step) & 1;
                    long start = System.nanoTime();
                    results[side] = run(network, stock, side == 1);
                    if (round >= 0) times[side][round] = System.nanoTime() - start;
                }
                var baseline = results[0]; var fast = results[1];
                if (!fast.status().name().equals(scenario == 1 ? "MISSING_ITEMS" : "SUCCESS")) throw new AssertionError(fast.status());
                if (round == 99 && scenario != 1) {
                    var plan = new AE2CraftingPlanBridge().success(goal, 16, false, false, fast.state());
                    var result = new ECOPlanningResult(fast.status(), plan, fast.trace(), fast.cycles(), fast.components(),
                        fast.executionComponentOrder(), 0, fast.state().executionProvenance());
                    result.setExactPatternTimes(fast.state().plannerPatternTimes());
                    result.setExactMaterials(fast.state().usedAmounts(), fast.state().emittedAmounts(), fast.state().missingAmounts());
                    if (result.executionPlanError() != null) throw new AssertionError(result.executionPlanError());
                }
                if (baseline.status() != fast.status() || !baseline.state().plannerPatternTimes().equals(fast.state().plannerPatternTimes())
                        || !baseline.state().usedAmounts().equals(fast.state().usedAmounts())
                        || !baseline.state().missingAmounts().equals(fast.state().missingAmounts())) throw new AssertionError("unequal plans");
            }
            for (var samples : times) Arrays.sort(samples);
            System.out.printf("scenario=%d median old/new ns=%d/%d p95=%d/%d%n", scenario, times[0][49], times[1][49], times[0][94], times[1][94]);
        }
        recipes.put(leaf, List.of(recipe(3, leaf, goal)));
        if (AcyclicCraftingSolver.ordinaryRoute(new CompiledNetwork(goal, recipes, Set.of(), 4, 5), CHECK) != null) throw new AssertionError("cycle admitted");
        recipes.put(leaf, List.of());
        recipes.put(left, List.of(recipe(1, left, leaf), recipe(3, left, right)));
        if (AcyclicCraftingSolver.ordinaryRoute(new CompiledNetwork(goal, recipes, Set.of(), 4, 5), CHECK) != null) throw new AssertionError("alternative admitted");
    }
}
