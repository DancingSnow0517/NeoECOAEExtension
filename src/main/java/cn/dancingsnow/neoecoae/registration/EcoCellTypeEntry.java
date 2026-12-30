package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Typed registry entry handle for {@link EcoCellType} implementations registered via {@link NERegistrum}.
 */
public final class EcoCellTypeEntry<T extends EcoCellType> extends RegistryEntry<EcoCellType, T> {
    public EcoCellTypeEntry(AbstractRegistrum<?> owner, DeferredHolder<EcoCellType, T> delegate) {
        super(owner, delegate);
    }
}
