package cn.dancingsnow.neoecoae.integration;

import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOExecutionOptimization;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOExecutionOptimizationAdapter;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOExecutionOptimizationRegistry;
import cn.dancingsnow.neoecoae.integration.extendedaeplus.ECOExtendedAEPlusMatrixBridge.StrictAssembler;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOPatternWrappers;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOPatternSemanticsRegistry;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderPatternSemanticAdapter;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ThunderboltApi;
import java.lang.reflect.Method;
import net.minecraft.resources.ResourceLocation;

/** Optional pattern capabilities are registered here rather than enumerated by the planner. */
public final class ECOPatternIntegrations {
    private static boolean initialized;

    private ECOPatternIntegrations() {}

    public static synchronized void initialize() {
        if (initialized) return;
        cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOProcessingMonitor.initialize();
        cn.dancingsnow.neoecoae.integration.ae2.ECORemoteProviderLocator.initialize();
        cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge.initialize();
        if (net.minecraftforge.fml.ModList.get().isLoaded("extendedae_plus")) {
            // AE2 may route a matrix-published strict pattern to an F-series bus with the same definition.
            // Inherit only the native delegate's execution capability, not its broader input matching.
            ECOExecutionOptimizationRegistry.register(id("eaep_strict_assembler"), 100, new ECOExecutionOptimizationAdapter() {
                @Override public boolean supports(IPatternDetails pattern) { return pattern instanceof StrictAssembler; }
                @Override public ECOExecutionOptimization describe(IPatternDetails pattern) {
                    return ECOExecutionOptimizationRegistry.resolve(((StrictAssembler) pattern).neoecoae$craftingDelegate());
                }
            });
        }
        if (ThunderboltApi.OVERLOAD != null) {
            ECOPatternSemanticsRegistry.register(id("thunderbolt_semantics"), 200,
                new ThunderPatternSemanticAdapter());
        }
        registerWrapper("thunderbolt_provider_lookup", 200, ThunderboltApi.PROVIDER_LOOKUP,
            "providerLookupPattern");
        registerWrapper("thunderbolt_wrapper", 100, ThunderboltApi.WRAPPER, "wrappedPatternDetails");
        initialized = true;
    }

    private static void registerWrapper(String name, int priority, Class<?> contract, String methodName) {
        if (contract == null) return;
        Method method = ThunderboltApi.method(contract, methodName);
        ECOPatternWrappers.register(id(name), priority, contract,
            wrapper -> (IPatternDetails) ThunderboltApi.invoke(method, wrapper));
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("neoecoae", path);
    }
}
