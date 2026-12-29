package cn.dancingsnow.neoecoae.api.crafting;

import cn.dancingsnow.neoecoae.NeoECOAE;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import org.jspecify.annotations.Nullable;

/**
 * NeoForge block capabilities exposed by NeoECOAE for third-party crafting machine integration.
 */
public final class EcoCraftingCapabilities {
    /**
     * Sided block capability queried on crafting machines (including targets adjacent to AE2 Pattern
     * Providers as well as self-executing multiblock controllers/buses) to inspect live per-pattern
     * execution progress.
     */
    public static final BlockCapability<IEcoCraftingProgressProvider, @Nullable Direction> CRAFTING_PROGRESS =
        BlockCapability.createSided(
            NeoECOAE.id("crafting_progress"),
            IEcoCraftingProgressProvider.class
        );

    private EcoCraftingCapabilities() {
    }
}
