package cn.dancingsnow.neoecoae.api.client;

import cn.dancingsnow.neoecoae.NeoECOAE;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/**
 * Client registry mapping ECO storage matrix items to their 3D baked drive-bay block models.
 */
public final class EcoCellModels {
    public static final Identifier DEFAULT_MODEL = NeoECOAE.id("block/cell/storage_cell_default");

    private static final Map<Holder<Item>, Identifier> DEFERRED = new HashMap<>();
    private static final Map<Item, Identifier> REGISTRY = new IdentityHashMap<>();

    private EcoCellModels() {
    }

    public static Identifier getModelLocation(@Nullable Item item) {
        if (item == null) {
            return DEFAULT_MODEL;
        }
        return REGISTRY.getOrDefault(item, DEFAULT_MODEL);
    }

    public static void register(Holder<Item> item, Identifier model) {
        DEFERRED.put(item, model);
    }

    public static void register(Item item, Identifier model) {
        REGISTRY.put(item, model);
    }

    public static void runDeferredRegistration() {
        DEFERRED.forEach((holder, model) -> {
            if (holder.isBound()) {
                REGISTRY.put(holder.value(), model);
            }
        });
    }

    public static Map<Item, Identifier> getRegistry() {
        runDeferredRegistration();
        return new IdentityHashMap<>(REGISTRY);
    }
}
