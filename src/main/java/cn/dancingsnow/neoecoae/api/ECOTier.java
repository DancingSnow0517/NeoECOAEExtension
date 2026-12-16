package cn.dancingsnow.neoecoae.api;

import cn.dancingsnow.neoecoae.config.NEConfig;
import lombok.Getter;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public enum ECOTier implements IECOTier {
    L4(
        1,
        24,
        32,
        64,
        4,
        1 << 26,
        1 << 24,
        10_000_000,
        ResourceLocation.fromNamespaceAndPath("neoecoae", "textures/gui/computation/cpu_overlay/l4.png"),
        0
    ),
    L6(
        2,
        72,
        96,
        192,
        16,
        1 << 28,
        1 << 26,
        100_000_000,
        ResourceLocation.fromNamespaceAndPath("neoecoae", "textures/gui/computation/cpu_overlay/l6.png"),
        13
    ),
    L9(
        3,
        256,
        384,
        576,
        64,
        1 << 30,
        1 << 28,
        1_000_000_000,
        ResourceLocation.fromNamespaceAndPath("neoecoae", "textures/gui/computation/cpu_overlay/l9.png"),
        26
    );
    @Getter
    private final int tier;
    @Getter
    private final long storageTotalBytes;
    @Getter
    private final long powerStorageSize;
    private final ResourceLocation cpuOverlayTexture;
    private final ECOCpuTierGlyph craftConfirmCpuTierGlyph;
    private final ECOTierValues defaultValues;
    private volatile ResolvedValues resolved;

    ECOTier(
        int tier,
        int crafterParallel,
        int overclockedCrafterParallel,
        int cpuAccelerators,
        int cpuThreads,
        long cpuTotalBytes,
        long storageTotalBytes,
        long powerStorageSize,
        ResourceLocation cpuOverlayTexture,
        int craftConfirmGlyphU
    ) {
        this.tier = tier;
        this.defaultValues = new ECOTierValues(
            crafterParallel, overclockedCrafterParallel, cpuAccelerators, cpuThreads, cpuTotalBytes, 16.0D);
        this.storageTotalBytes = storageTotalBytes;
        this.powerStorageSize = powerStorageSize;
        this.cpuOverlayTexture = cpuOverlayTexture;
        this.craftConfirmCpuTierGlyph = new ECOCpuTierGlyph(
            ResourceLocation.fromNamespaceAndPath("neoecoae", "textures/guis/crafting_widgets.png"),
            craftConfirmGlyphU, 0, 288, 256);
    }

    /** Built-in numbers, before any {@link ECOTierValueProfiles} replacement. */
    public ECOTierValues getDefaultValues() {
        return defaultValues;
    }

    /** Numbers after {@link ECOTierValueProfiles} replacement. */
    public ECOTierValues getValues() {
        long revision = ECOTierValueProfiles.revision();
        ResolvedValues cached = resolved;
        if (cached == null || cached.revision() != revision) {
            cached = new ResolvedValues(revision, ECOTierValueProfiles.resolve(this, defaultValues));
            resolved = cached;
        }
        return cached.values();
    }

    private record ResolvedValues(long revision, ECOTierValues values) {}

    @Override
    public double getComponentIdlePower() {
        return getValues().componentIdlePower();
    }

    @Override
    public Component getPanelTierName() {
        return Component.literal(name());
    }

    @Override
    public int getCrafterParallel() {
        return getValues().crafterParallel();
    }

    @Override
    public int getOverclockedCrafterParallel() {
        return getValues().overclockedCrafterParallel();
    }

    @Override
    public int getCPUAccelerators() {
        return getValues().cpuAccelerators();
    }

    @Override
    public int getCPUThreads() {
        return getValues().cpuThreads();
    }

    @Override
    public long getCPUTotalBytes() {
        return getValues().cpuTotalBytes();
    }

    @Override
    public ResourceLocation getCPUOverlayTexture() {
        return cpuOverlayTexture;
    }

    @Override
    public ECOCpuTierGlyph getCraftConfirmCpuTierGlyph() {
        return craftConfirmCpuTierGlyph;
    }
}
