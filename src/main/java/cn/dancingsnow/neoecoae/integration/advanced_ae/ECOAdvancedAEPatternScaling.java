package cn.dancingsnow.neoecoae.integration.advanced_ae;

import appeng.api.util.IConfigManager;
import net.pedroksl.advanced_ae.common.logic.AdvPatternProviderLogic;
import net.pedroksl.advanced_ae.common.patterns.AdvProcessingPattern;

/** Optional AdvancedAE provider and pattern checks. */
public final class ECOAdvancedAEPatternScaling {
    private static final boolean AVAILABLE = detect();

    private ECOAdvancedAEPatternScaling() {}

    public static boolean isProvider(Object provider) {
        return AVAILABLE && Types.isProvider(provider);
    }

    public static boolean isAdvancedPattern(Object pattern) {
        return AVAILABLE && Types.isAdvancedPattern(pattern);
    }

    public static boolean isBlocking(Object provider) {
        return Types.isBlocking(provider);
    }

    public static IConfigManager configManager(Object provider) {
        return Types.configManager(provider);
    }

    private static boolean detect() {
        try {
            Class.forName("net.pedroksl.advanced_ae.common.logic.AdvPatternProviderLogic", false,
                    ECOAdvancedAEPatternScaling.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return false;
        }
    }

    private static final class Types {
        static boolean isProvider(Object provider) { return provider instanceof AdvPatternProviderLogic; }
        static boolean isAdvancedPattern(Object pattern) { return pattern instanceof AdvProcessingPattern; }
        static boolean isBlocking(Object provider) { return ((AdvPatternProviderLogic) provider).isBlocking(); }
        static IConfigManager configManager(Object provider) {
            return ((AdvPatternProviderLogic) provider).getConfigManager();
        }
    }
}
