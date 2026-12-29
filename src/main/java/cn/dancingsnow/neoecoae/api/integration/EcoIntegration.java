package cn.dancingsnow.neoecoae.api.integration;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares an optional mod integration discovered automatically from NeoForge {@code ModFileScanData}.
 *
 * <p>Annotated classes MUST implement {@link IEcoIntegration} and declare a public no-arg constructor.
 * The class is never class-loaded unless {@link #value()} and every mod in {@link #requiredMods()}
 * are loaded, keeping optional mod bytecode strictly isolated when target mods are absent.</p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface EcoIntegration {
    /** Primary mod ID required for this integration to activate. */
    String value();

    /** Additional mod IDs that must ALL be loaded alongside {@link #value()}. */
    String[] requiredMods() default {};

    /** Execution priority; higher values run earlier. Ties break deterministically by class name. */
    int priority() default 0;
}
