package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Typed registry entry handle for {@link EcoCellType} registered via {@link NERegistrum}.
 */
public final class EcoCellTypeEntry extends RegistryEntry<EcoCellType, EcoCellType> {
    public EcoCellTypeEntry(AbstractRegistrum<?> owner, DeferredHolder<EcoCellType, EcoCellType> delegate) {
        super(owner, delegate);
    }
}
