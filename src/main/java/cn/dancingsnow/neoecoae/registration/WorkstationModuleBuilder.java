package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationRecipeSource;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Registrum builder for registering {@link WorkstationModule} entries into {@link NERegistries#WORKSTATION_MODULE}.
 */
public final class WorkstationModuleBuilder<P>
    extends AbstractBuilder<WorkstationModule, WorkstationModule, P, WorkstationModuleBuilder<P>> {
    private final Supplier<? extends ItemLike> moduleItem;
    private WorkstationModule.ModulePalette palette = WorkstationModule.ModulePalette.DEFAULT;
    private WorkstationRecipeSource recipeSource = WorkstationRecipeSource.EMPTY;

    public WorkstationModuleBuilder(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback,
        Supplier<? extends ItemLike> moduleItem
    ) {
        super(owner, parent, name, callback, NERegistries.Keys.WORKSTATION_MODULE);
        this.moduleItem = Objects.requireNonNull(moduleItem, "moduleItem");
    }

    public WorkstationModuleBuilder<P> palette(WorkstationModule.ModulePalette palette) {
        this.palette = Objects.requireNonNull(palette, "palette");
        return this;
    }

    public WorkstationModuleBuilder<P> recipeSource(WorkstationRecipeSource recipeSource) {
        this.recipeSource = Objects.requireNonNull(recipeSource, "recipeSource");
        return this;
    }

    @Override
    protected WorkstationModule createEntry() {
        return new WorkstationModule(moduleItem, palette, recipeSource);
    }

    @Override
    protected RegistryEntry<WorkstationModule, WorkstationModule> createEntryWrapper(
        DeferredHolder<WorkstationModule, WorkstationModule> delegate
    ) {
        return new WorkstationModuleEntry(getOwner(), delegate);
    }

    @Override
    public WorkstationModuleEntry register() {
        return (WorkstationModuleEntry) super.register();
    }
}
