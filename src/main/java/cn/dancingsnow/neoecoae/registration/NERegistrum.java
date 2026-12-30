package cn.dancingsnow.neoecoae.registration;

import appeng.api.stacks.AEKeyType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import java.util.function.Supplier;
import net.minecraft.world.level.ItemLike;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;

public final class NERegistrum extends AbstractRegistrum<NERegistrum> {

    private NERegistrum(String modid) {
        super(modid);
    }

    public static NERegistrum create(String modid) {
        NERegistrum registrum = new NERegistrum(modid);
        ModList.get()
            .getModContainerById(modid)
            .map(ModContainer::getEventBus)
            .ifPresentOrElse(
                registrum::registerEventListeners,
                () -> {
                    throw new IllegalStateException("Cannot find mod container event bus for modid: " + modid);
                }
            );
        return registrum;
    }

    // Custom NeoECOAE registries

    public EcoTierBuilder<NERegistrum> ecoTier(String name, int level) {
        return ecoTier(self(), name, level);
    }

    public <P> EcoTierBuilder<P> ecoTier(P parent, String name, int level) {
        return entry(name, callback -> new EcoTierBuilder<>(this, parent, name, callback, level));
    }

    public <P> EcoTierBuilder<P> ecoTier(P parent, String name, EcoTierSpec preset) {
        return entry(name, callback -> new EcoTierBuilder<>(this, parent, name, callback, preset));
    }

    public WorkstationModuleBuilder<NERegistrum> workstationModule(
        String name,
        Supplier<? extends ItemLike> moduleItem
    ) {
        return workstationModule(self(), name, moduleItem);
    }

    public <P> WorkstationModuleBuilder<P> workstationModule(
        P parent,
        String name,
        Supplier<? extends ItemLike> moduleItem
    ) {
        return entry(name, callback -> new WorkstationModuleBuilder<>(this, parent, name, callback, moduleItem));
    }

    public EcoCellTypeBuilder.Primary<NERegistrum> ecoCellType(String name, AEKeyType keyType) {
        return ecoCellType(self(), name, keyType);
    }

    public EcoCellTypeBuilder.Primary<NERegistrum> ecoCellType(String name, Supplier<AEKeyType> keyTypeSupplier) {
        return ecoCellType(self(), name, keyTypeSupplier);
    }

    public <P> EcoCellTypeBuilder.Primary<P> ecoCellType(P parent, String name, AEKeyType keyType) {
        return entry(name, callback -> new EcoCellTypeBuilder.Primary<>(this, parent, name, callback, () -> keyType));
    }

    public <P> EcoCellTypeBuilder.Primary<P> ecoCellType(P parent, String name, Supplier<AEKeyType> keyTypeSupplier) {
        return entry(name, callback -> new EcoCellTypeBuilder.Primary<>(this, parent, name, callback, keyTypeSupplier));
    }

    public EcoCellTypeBuilder.Singularity<NERegistrum> ecoSingularityCellType(
        String name,
        Supplier<AEKeyType> keyTypeSupplier
    ) {
        return ecoSingularityCellType(self(), name, keyTypeSupplier);
    }

    public <P> EcoCellTypeBuilder.Singularity<P> ecoSingularityCellType(
        P parent,
        String name,
        Supplier<AEKeyType> keyTypeSupplier
    ) {
        return entry(name, callback -> new EcoCellTypeBuilder.Singularity<>(this, parent, name, callback, keyTypeSupplier));
    }

    public EcoCellTypeBuilder.Infinite<NERegistrum> ecoInfiniteCellType(String name) {
        return ecoInfiniteCellType(self(), name);
    }

    public <P> EcoCellTypeBuilder.Infinite<P> ecoInfiniteCellType(P parent, String name) {
        return entry(name, callback -> new EcoCellTypeBuilder.Infinite<>(this, parent, name, callback));
    }
}
