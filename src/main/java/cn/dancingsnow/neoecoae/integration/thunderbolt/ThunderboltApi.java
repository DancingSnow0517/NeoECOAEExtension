package cn.dancingsnow.neoecoae.integration.thunderbolt;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Resolves the relocated Thunderbolt contracts without linking against either version. */
public final class ThunderboltApi {
    private static final Class<?> LOOP_PLAN = findType(
            "com.moakiee.thunderbolt.core.crafting.plan.LoopCraftingPlan");

    public static boolean isLoopPlan(Object plan) {
        return isInstance(LOOP_PLAN, plan);
    }

    private static final Class<?> TIANSHU_LOOP = findType(
            "com.moakiee.ae2lt.logic.tianshu.loop.TianshuClosedLoopPatternDetails");

    // A Tianshu macro describes net outputs. Only its owning CPU can expand and execute it.
    public static boolean isTianshuLoop(Object pattern) {
        return isInstance(TIANSHU_LOOP, pattern);
    }

    public static boolean containsTianshuLoop(java.util.Collection<?> patterns) {
        return TIANSHU_LOOP != null && patterns.stream().anyMatch(ThunderboltApi::isTianshuLoop);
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

    public static void registerFastPathProviders() {
        if (findType("com.moakiee.thunderbolt.api.crafting.batch.BatchProviderAdapters") != null
                && findType("com.moakiee.thunderbolt.api.crafting.batch.BatchJobView") != null) {
            ECOThunderboltRegisteredProvider.register();
        }
    }

    public static void registerPlanningEngine() {
        var mods = net.neoforged.fml.ModList.get();
        if (mods.isLoaded("ae2lt") && mods.isLoaded("thunderbolt")
                && findType("com.moakiee.thunderbolt.api.crafting.CraftingPlanningEngine") != null) {
            ECOThunderboltPlanningEngine.register();
        }
    }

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
