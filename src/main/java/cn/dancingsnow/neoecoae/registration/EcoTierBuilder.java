package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Fluent Registrum builder for registering {@link EcoTierSpec} entries into {@link NERegistries#ECO_TIER}.
 */
public final class EcoTierBuilder<P> extends AbstractBuilder<EcoTierSpec, EcoTierSpec, P, EcoTierBuilder<P>> {
    private int level;
    private int crafterParallel = 1;
    private int overclockedCrafterParallel = 1;
    private int overclockedQueueMultiplier = 1;
    private int overclockedPowerMultiplier = 1;
    private int cpuAccelerators = 1;
    private int cpuThreads = 1;
    private long cpuTotalBytes = 1L;
    private long storageTotalBytes = 1L;
    private long powerStorageSize = 1L;
    private double componentIdlePower = 16.0D;
    private final EnumSet<EcoFeature> features = EnumSet.noneOf(EcoFeature.class);

    public EcoTierBuilder(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback,
        int level
    ) {
        super(owner, parent, name, callback, NERegistries.Keys.ECO_TIER);
        this.level = level;
    }

    public EcoTierBuilder(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback,
        EcoTierSpec preset
    ) {
        this(owner, parent, name, callback, preset.level());
        this.crafterParallel = preset.crafterParallel();
        this.overclockedCrafterParallel = preset.overclockedCrafterParallel();
        this.overclockedQueueMultiplier = preset.overclockedQueueMultiplier();
        this.overclockedPowerMultiplier = preset.overclockedPowerMultiplier();
        this.cpuAccelerators = preset.cpuAccelerators();
        this.cpuThreads = preset.cpuThreads();
        this.cpuTotalBytes = preset.cpuTotalBytes();
        this.storageTotalBytes = preset.storageTotalBytes();
        this.powerStorageSize = preset.powerStorageSize();
        this.componentIdlePower = preset.componentIdlePower();
        this.features.addAll(preset.features());
    }

    public EcoTierBuilder<P> level(int level) {
        this.level = level;
        return this;
    }

    public EcoTierBuilder<P> crafterParallel(int base, int overclocked) {
        this.crafterParallel = base;
        this.overclockedCrafterParallel = overclocked;
        return this;
    }

    public EcoTierBuilder<P> overclockMultiplier(int queueMultiplier, int powerMultiplier) {
        this.overclockedQueueMultiplier = queueMultiplier;
        this.overclockedPowerMultiplier = powerMultiplier;
        return this;
    }

    public EcoTierBuilder<P> cpuAccelerators(int accelerators) {
        this.cpuAccelerators = accelerators;
        return this;
    }

    public EcoTierBuilder<P> cpuThreads(int threads) {
        this.cpuThreads = threads;
        return this;
    }

    public EcoTierBuilder<P> cpuTotalBytes(long bytes) {
        this.cpuTotalBytes = bytes;
        return this;
    }

    public EcoTierBuilder<P> storageTotalBytes(long bytes) {
        this.storageTotalBytes = bytes;
        return this;
    }

    public EcoTierBuilder<P> powerStorageSize(long power) {
        this.powerStorageSize = power;
        return this;
    }

    public EcoTierBuilder<P> componentIdlePower(double idlePower) {
        this.componentIdlePower = idlePower;
        return this;
    }

    public EcoTierBuilder<P> features(EcoFeature... features) {
        this.features.addAll(Arrays.asList(features));
        return this;
    }

    public EcoTierBuilder<P> features(Set<EcoFeature> features) {
        this.features.addAll(features);
        return this;
    }

    @Override
    protected EcoTierSpec createEntry() {
        return new EcoTierSpec(
            level,
            crafterParallel,
            overclockedCrafterParallel,
            overclockedQueueMultiplier,
            overclockedPowerMultiplier,
            cpuAccelerators,
            cpuThreads,
            cpuTotalBytes,
            storageTotalBytes,
            powerStorageSize,
            componentIdlePower,
            features
        );
    }

    @Override
    protected EcoTierEntry createEntryWrapper(DeferredHolder<EcoTierSpec, EcoTierSpec> delegate) {
        return new EcoTierEntry(getOwner(), delegate);
    }

    @Override
    public EcoTierEntry register() {
        return (EcoTierEntry) super.register();
    }
}
