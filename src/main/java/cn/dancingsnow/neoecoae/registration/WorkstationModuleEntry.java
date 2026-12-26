package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Type-safe {@link RegistryEntry} handle for a {@link WorkstationModule} in {@code neoecoae:workstation_module}.
 */
public final class WorkstationModuleEntry extends RegistryEntry<WorkstationModule, WorkstationModule> {
    public WorkstationModuleEntry(
        AbstractRegistrum<?> owner,
        DeferredHolder<WorkstationModule, WorkstationModule> delegate
    ) {
        super(owner, delegate);
    }
}
