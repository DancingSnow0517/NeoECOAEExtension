package cn.dancingsnow.neoecoae.api.me.network;

import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;

import java.util.Set;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * ECO crafting-planning settings owned by one AE grid's crafting service.
 */
public interface ECOCraftingNetworkSettings {
    /** Legacy access uses frequency 1. Requests and hosts should use their source or explicit frequency. */
    boolean neoecoae$isIgnoringPatternSubstitutions();

    void neoecoae$setIgnoringPatternSubstitutions(boolean ignoringPatternSubstitutions);

    /** Frequency-aware access for ECO controllers. Older implementations retain their grid-wide behavior. */
    default boolean neoecoae$isIgnoringPatternSubstitutions(int frequency) {
        return neoecoae$isIgnoringPatternSubstitutions();
    }

    default void neoecoae$setIgnoringPatternSubstitutions(int frequency, boolean lite) {
        neoecoae$setIgnoringPatternSubstitutions(lite);
    }

    /** Resolve a request before its plan and final CPU reservation are available. */
    default boolean neoecoae$isIgnoringPatternSubstitutionsFor(IActionSource source) {
        return neoecoae$isIgnoringPatternSubstitutions();
    }

    int neoecoae$getSubstitutionPatternCount();

    boolean neoecoae$isFastPlannerEnabled();

    void neoecoae$setFastPlannerEnabled(boolean enabled);

    /**
     * Whether an unavoidable cyclic component may be offered to the cycle solver.
     */
    boolean neoecoae$isCyclePlanningEnabled();

    void neoecoae$setCyclePlanningEnabled(boolean enabled);

    /** Whether ECO may dispatch beyond the host's ordinary parallelism. */
    default boolean neoecoae$isSmartDoublingEnabled() {
        return true;
    }

    default void neoecoae$setSmartDoublingEnabled(boolean enabled) {
    }

    /** Unique runtime identifier for this grid's crafting service within the current server session. */
    default long neoecoae$getNetworkId() {
        return 0L;
    }

    /** @deprecated Logging is controlled by the global Calculating debug configuration now. */
    @Deprecated
    default boolean neoecoae$isPlanningLogEnabled() {
        return false;
    }

    /** @deprecated Logging is controlled by the global Calculating debug configuration now. */
    @Deprecated
    default void neoecoae$setPlanningLogEnabled(boolean enabled) {
    }

    /** @deprecated Logging is controlled by the global Calculating debug configuration now. */
    @Deprecated
    default boolean neoecoae$isSubmissionLogEnabled() {
        return false;
    }

    /** @deprecated Logging is controlled by the global Calculating debug configuration now. */
    @Deprecated
    default void neoecoae$setSubmissionLogEnabled(boolean enabled) {
    }

    boolean neoecoae$hasComputationHost();

    /**
     * Whether this request source has at least one formed, online computation host that accepts it.
     * The source-aware overload keeps automatic-only/player-only CPU modes from selecting an ECO
     * planner that cannot later be submitted by the same request.
     */
    default boolean neoecoae$hasComputationHost(IActionSource actionSource) {
        return neoecoae$hasComputationHost();
    }

    /**
     * Item ids selected by computation interfaces for component-insensitive planning.
     */
    Set<ResourceLocation> neoecoae$getFuzzyPlanningItemIds();

    /**
     * Whether a calculation entering through AE2's normal planning path should opt into ECO. Other planners remain
     * free to handle the marked request before AE2 creates a calculation; ECO never cancels a future they return.
     */
    default boolean neoecoae$shouldUseFastPlanner() {
        return neoecoae$isFastPlannerEnabled() && neoecoae$hasComputationHost();
    }

    static @Nullable ECOCraftingNetworkSettings of(@Nullable IGrid grid) {
        if (grid != null && grid.getCraftingService() instanceof ECOCraftingNetworkSettings settings) {
            return settings;
        }
        return null;
    }

    static long networkId(@Nullable IGrid grid) {
        var settings = of(grid);
        return settings == null ? 0L : settings.neoecoae$getNetworkId();
    }

    /** Compatibility lookup for callers without a frequency. */
    static boolean liteCraftingMode(@Nullable IGrid grid, boolean localValue) {
        var settings = of(grid);
        return settings == null ? localValue : settings.neoecoae$isIgnoringPatternSubstitutions();
    }

    /** Counts distinct patterns with substitutions, returning zero when grid settings are unavailable. */
    static int substitutionPatternCount(@Nullable IGrid grid) {
        var settings = of(grid);
        return settings == null ? 0 : settings.neoecoae$getSubstitutionPatternCount();
    }

    /**
     * Toggles the default frequency after the caller has checked interaction permissions.
     *
     * @return true if the grid handled the toggle, false if the caller should toggle its local value
     */
    static boolean tryToggleLiteCraftingMode(@Nullable IGrid grid) {
        var settings = of(grid);
        if (settings == null) {
            return false;
        }

        settings.neoecoae$setIgnoringPatternSubstitutions(!settings.neoecoae$isIgnoringPatternSubstitutions());
        return true;
    }
}
