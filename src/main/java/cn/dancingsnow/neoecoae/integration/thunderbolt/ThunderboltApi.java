package cn.dancingsnow.neoecoae.integration.thunderbolt;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Public Thunderbolt 2.0.5 contracts, resolved only when this optional mod is present. */
public final class ThunderboltApi {
    public static final Class<?> OVERLOAD = findType(
            "com.moakiee.thunderbolt.core.crafting.overload.OverloadedPatternDetails");
    public static final Class<?> WRAPPER = findType(
            "com.moakiee.thunderbolt.core.crafting.pattern.IWrappedPatternDetails");
    public static final Class<?> PROVIDER_LOOKUP = findType(
            "com.moakiee.thunderbolt.core.crafting.pattern.IProviderLookupPattern");
    public static final Class<?> BATCH_PROVIDER = findType(
            "com.moakiee.thunderbolt.api.crafting.batch.IBatchCraftingProvider");

    private ThunderboltApi() {}

    public static void registerPlanningEngine() {
        var mods = net.minecraftforge.fml.ModList.get();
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

    private static Class<?> findType(String name) {
        try {
            return Class.forName(name, false, ThunderboltApi.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return null;
        }
    }
}
