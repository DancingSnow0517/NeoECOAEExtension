package cn.dancingsnow.neoecoae.integration.thunderbolt;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;

/** Public Thunderbolt contracts, resolved only when this optional mod is present. */
public final class ThunderboltApi {
    public static final Class<?> OVERLOAD = findType(
            "com.moakiee.thunderbolt.core.crafting.overload.OverloadedPatternDetails");
    public static final Class<?> WRAPPER = findType(
            "com.moakiee.thunderbolt.core.crafting.pattern.IWrappedPatternDetails");
    public static final Class<?> PROVIDER_LOOKUP = findType(
            "com.moakiee.thunderbolt.core.crafting.pattern.IProviderLookupPattern");
    private static final Class<?> TIANSHU_LOOP = findType(
            "com.moakiee.ae2lt.logic.tianshu.loop.TianshuClosedLoopPatternDetails");
    private static final Class<?> LOOP_PLAN = findType("com.moakiee.thunderbolt.core.crafting.plan.LoopCraftingPlan");

    private ThunderboltApi() {}

    public static boolean isLoopPlan(Object plan) {
        return isInstance(LOOP_PLAN, plan);
    }

    // A Tianshu macro describes net outputs. Only its owning CPU can expand and execute it.
    public static boolean isTianshuLoop(Object pattern) {
        return isInstance(TIANSHU_LOOP, pattern);
    }

    public static boolean containsTianshuLoop(Collection<?> patterns) {
        return TIANSHU_LOOP != null && patterns.stream().anyMatch(ThunderboltApi::isTianshuLoop);
    }

    public static void registerIntegrations() {
        var mods = net.minecraftforge.fml.ModList.get();
        if (mods.isLoaded("thunderbolt")) {
            ECOThunderboltRegisteredProvider.register();
        }
        if (mods.isLoaded("ae2lt") && mods.isLoaded("thunderbolt")) {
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

    private static Class<?> findType(String name) {
        try {
            return Class.forName(name, false, ThunderboltApi.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return null;
        }
    }
}
