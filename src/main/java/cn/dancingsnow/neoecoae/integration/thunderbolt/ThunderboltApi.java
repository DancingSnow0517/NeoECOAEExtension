package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.crafting.planner.compile.CompiledStructureCache;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Resolves the relocated Thunderbolt contracts without linking against either version. */
public final class ThunderboltApi {
    private static final Class<?> LOOP_PLAN = findType("com.moakiee.thunderbolt.core.crafting.plan.LoopCraftingPlan");

    public static boolean isLoopPlan(Object plan) {
        return isInstance(LOOP_PLAN, plan);
    }

    private static final Class<?> TIANSHU_LOOP = findType(
            "com.moakiee.ae2lt.logic.tianshu.loop.TianshuClosedLoopPatternDetails");

    private record LoopQuery(long networkId, long providerRevision, AEKey output) {}

    // Automatic requesters can ask for the same dependency tree every tick. Only cache catalog reachability.
    private static final Cache<LoopQuery, Boolean> LOOP_ROUTES = CacheBuilder.newBuilder().maximumSize(256).build();

    // A Tianshu macro describes net outputs. Only its owning CPU can expand and execute it.
    public static boolean isTianshuLoop(Object pattern) {
        return isInstance(TIANSHU_LOOP, pattern);
    }

    public static boolean containsTianshuLoop(java.util.Collection<?> patterns) {
        return TIANSHU_LOOP != null && patterns.stream().anyMatch(ThunderboltApi::isTianshuLoop);
    }

    public static boolean shouldPlanTianshuLoop(IGrid grid, AEKey output) {
        if (TIANSHU_LOOP == null || grid == null
                || !com.moakiee.ae2lt.crafting.big.BigCraftingMenus.planningEnabled(grid)) {
            return false;
        }

        var service = grid.getCraftingService();
        long networkId = ECOCraftingNetworkSettings.networkId(grid);
        long revision = CompiledStructureCache.revision(service);
        if (networkId == 0 || revision < 0) {
            return reachesPublishedLoop(service, output);
        }

        var query = new LoopQuery(networkId, revision, output);
        return LOOP_ROUTES.asMap().computeIfAbsent(query, ignored -> reachesPublishedLoop(service, output));
    }

    private static boolean reachesPublishedLoop(ICraftingService service, AEKey output) {
        var pending = new ArrayDeque<AEKey>();
        var visited = new HashSet<AEKey>();
        pending.add(output);
        visited.add(output);

        while (!pending.isEmpty()) {
            var key = pending.removeFirst();
            for (var pattern : service.getCraftingFor(key)) {
                // Thunderbolt only plans a recipe under its primary output.
                var primary = pattern.getPrimaryOutput();
                if (primary == null || !key.equals(primary.what())) {
                    continue;
                }
                if (isTianshuLoop(pattern)) {
                    return true;
                }
                enqueueInputs(pattern, pending, visited);
            }
        }
        return false;
    }

    private static void enqueueInputs(IPatternDetails pattern, ArrayDeque<AEKey> pending, Set<AEKey> visited) {
        for (var input : pattern.getInputs()) {
            var options = input == null ? null : input.getPossibleInputs();
            if (options == null) {
                continue;
            }
            for (var option : options) {
                if (option != null && visited.add(option.what())) {
                    pending.addLast(option.what());
                }
            }
        }
    }

    public static final Class<?> OVERLOAD = findType(
            "com.moakiee.thunderbolt.core.crafting.overload.OverloadedPatternDetails",
            "com.moakiee.thunderbolt.ae2.overload.pattern.OverloadedProviderOnlyPatternDetails");
    public static final Class<?> WRAPPER = findType(
            "com.moakiee.thunderbolt.core.crafting.pattern.IWrappedPatternDetails",
            "com.moakiee.thunderbolt.ae2.overload.pattern.WrappedPatternDetails");
    public static final Class<?> PROVIDER_LOOKUP = findType(
            "com.moakiee.thunderbolt.core.crafting.pattern.IProviderLookupPattern");
    public static final Class<?> BATCH_PROVIDER = findType(
            "com.moakiee.thunderbolt.api.crafting.batch.IBatchCraftingProvider",
            "com.moakiee.thunderbolt.ae2.api.crafting.IBatchCraftingProvider");

    private ThunderboltApi() {}

    public static boolean isInstance(Class<?> contract, Object value) {
        return contract != null && contract.isInstance(value);
    }

    public static Method method(Class<?> contract, String name, Class<?>... parameters) {
        if (contract == null) return null;
        try {
            return contract.getMethod(name, parameters);
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("Unsupported Thunderbolt contract: " + contract.getName(), failure);
        }
    }

    public static Object invoke(Method method, Object target, Object... arguments) {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) throw runtime;
            if (failure.getCause() instanceof Error error) throw error;
            throw new IllegalStateException("Thunderbolt invocation failed", failure.getCause());
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot access Thunderbolt contract", failure);
        }
    }

    private static Class<?> findType(String... names) {
        if (cn.dancingsnow.neoecoae.NeoECOAE.UNPORTED_INTEGRATIONS.contains("thunderbolt")) return null;
        for (String name : names) {
            try {
                return Class.forName(name, false, ThunderboltApi.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError unavailable) {
                // Try the previous package layout, or leave this optional integration disabled.
            }
        }
        return null;
    }
}
