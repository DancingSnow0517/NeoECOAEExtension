package cn.dancingsnow.neoecoae.grid.crafting.planner.solve;

import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOPlanningStageLogger;

/** One invocation's optional counters; no node logging or state shared with another solve. */
public final class AcyclicSolveMetrics {
    public final long startedNanos = System.nanoTime();
    public int attempts;
    public int candidateSwitches;
    public int universeBuilds;
    public long universeNanos;
    public int activeGraphBuilds;
    public long activeGraphNanos;
    public int prunedGraphBuilds;
    public long prunedGraphNanos;
    public int sccPasses;
    public long sccNanos;
    public int condensationBuilds;
    public long condensationNanos;
    /** Complete material passes; resumed passes are counted by incrementalRestores. */
    public int runOnceCalls;
    public long runOnceNanos;
    public int incrementalRestores;
    public int incrementalFallbacks;
    public int checkpointCopies;
    public String checkpointBoundary = "NONE";
    public String checkpointDecision = "NOT_REQUESTED";
    public int checkpointPrefixSteps;
    public int checkpointPrefixExpansions;
    public long checkpointPrefixInputs;
    public long checkpointNanos;
    public long prefixCheckNanos;
    public long restoreNanos;
    public long retainedMaterialVisits;
    public long retainedPatternExpansions;
    public long retainedInputExpansions;
    public long materialVisits;
    public long patternExpansions;
    public long inputExpansions;
    public int graphCacheHits;
    public int graphInvalidations;
    public long edgeRowsReused;
    public long edgeRowsRebuilt;
    public long expansionCacheHits;
    public long expansionCacheMisses;
    public long expansionInvalidations;
    public long expansionCacheBypasses;
    public String status = "INTERRUPTED";

    public void finish() {
        ECOPlanningStageLogger.statistics("acyclic_retries", startedNanos,
            "status=" + status + " attempts=" + attempts + " switches=" + candidateSwitches
                + " universeBuilds=" + universeBuilds + " universeMs=" + universeNanos / 1_000_000.0D
                + " graphBuilds=" + activeGraphBuilds + " graphMs=" + activeGraphNanos / 1_000_000.0D
                + " prunedGraphBuilds=" + prunedGraphBuilds + " prunedGraphMs=" + prunedGraphNanos / 1_000_000.0D
                + " sccPasses=" + sccPasses + " sccMs=" + sccNanos / 1_000_000.0D
                + " condensationBuilds=" + condensationBuilds + " condensationMs=" + condensationNanos / 1_000_000.0D
                + " runOnce=" + runOnceCalls + " runOnceMs=" + runOnceNanos / 1_000_000.0D
                + " incrementalRestores=" + incrementalRestores + " incrementalFallbacks=" + incrementalFallbacks
                + " checkpointCopies=" + checkpointCopies + " checkpointMs=" + checkpointNanos / 1_000_000.0D
                + " checkpointBoundary=" + checkpointBoundary + " checkpointDecision=" + checkpointDecision
                + " checkpointPrefixSteps=" + checkpointPrefixSteps
                + " checkpointPrefixExpansions=" + checkpointPrefixExpansions + " checkpointPrefixInputs=" + checkpointPrefixInputs
                + " prefixCheckMs=" + prefixCheckNanos / 1_000_000.0D + " restoreMs=" + restoreNanos / 1_000_000.0D
                + " retainedMaterialVisits=" + retainedMaterialVisits
                + " retainedPatternExpansions=" + retainedPatternExpansions + " retainedInputExpansions=" + retainedInputExpansions
                + " materialVisits=" + materialVisits + " patternExpansions=" + patternExpansions
                + " inputExpansions=" + inputExpansions
                + " graphCacheHits=" + graphCacheHits + " graphInvalidations=" + graphInvalidations
                + " edgeRowsReused=" + edgeRowsReused + " edgeRowsRebuilt=" + edgeRowsRebuilt
                + " expansionCacheHits=" + expansionCacheHits + " expansionCacheMisses=" + expansionCacheMisses
                + " expansionInvalidations=" + expansionInvalidations + " expansionCacheBypasses=" + expansionCacheBypasses);
    }
}
