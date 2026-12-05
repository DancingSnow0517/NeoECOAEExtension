package cn.dancingsnow.neoecoae.grid.crafting.planner.report.trace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** Explanation-only DTO. Solver decisions never depend on this object. */
public final class ECOPlanTrace {
    private final List<PlanTraceNode> nodes = new ArrayList<>();
    private final List<PlanTraceEdge> edges = new ArrayList<>();
    private final List<ComponentTrace> components = new ArrayList<>();
    private final List<CycleTrace> cycles = new ArrayList<>();
    private final List<PlannerDiagnostic> diagnostics = new ArrayList<>();

    private @Nullable QuantityBoundTrace quantityBound;

    public @Nullable QuantityBoundTrace quantityBound() { return quantityBound; }
    public void setQuantityBound(QuantityBoundTrace bound) { quantityBound = bound; }

    /** Published previews must not share the lists still being annotated by route search. */
    public ECOPlanTrace copy() {
        ECOPlanTrace copy = new ECOPlanTrace();
        copy.nodes.addAll(nodes);
        copy.edges.addAll(edges);
        copy.components.addAll(components);
        copy.cycles.addAll(cycles);
        copy.diagnostics.addAll(diagnostics);
        copy.quantityBound = quantityBound;
        return copy;
    }

    public void addNode(PlanTraceNode node) { nodes.add(node); }
    public void addEdge(PlanTraceEdge edge) { edges.add(edge); }
    public void addComponent(ComponentTrace component) { components.add(component); }
    public void addCycle(CycleTrace cycle) { cycles.add(cycle); }
    public void addDiagnostic(PlannerDiagnostic diagnostic) { diagnostics.add(diagnostic); }
    public List<PlanTraceNode> nodes() { return nodes; }
    public List<PlanTraceEdge> edges() { return edges; }
    public List<ComponentTrace> components() { return components; }
    public List<CycleTrace> cycles() { return cycles; }
    public List<PlannerDiagnostic> diagnostics() { return diagnostics; }
}
