package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Lazy {@link AEKeyType} lookup helpers for optional AE2 addon channels (chemical, flux, experience,
 * source, etc.) without hard compile-time dependencies on those mods.
 */
public final class ExternalKeyTypes {
    private ExternalKeyTypes() {
    }

    /**
     * Returns a lazy supplier resolving {@code namespace:path} from {@link AEKeyTypes}.
     * Must only be invoked after {@link AEKeyTypes} registration completes.
     */
    public static Supplier<AEKeyType> byId(String namespace, String path) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        return () -> Objects.requireNonNull(findById(id), "Missing AEKeyType " + id);
    }

    /** Safely queries {@link AEKeyTypes} by {@link Identifier}, returning {@code null} if absent. */
    public static @Nullable AEKeyType findById(Identifier id) {
        for (AEKeyType type : AEKeyTypes.getAll()) {
            if (id.equals(type.getId())) {
                return type;
            }
        }
        return null;
    }
}
