package cn.dancingsnow.neoecoae.content.core;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.NETags;
import dev.anvilcraft.lib.v2.registrum.util.entry.FluidEntry;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

/**
 * Core fluid registrations (Cryotheum Solution coolant).
 */
public final class CoreFluids {
    public static final FluidEntry<BaseFlowingFluid> CRYOTHEUM_SOLUTION = REGISTRUM
        .fluid(
            "cryotheum_solution",
            NeoECOAE.id("block/cryotheum_solution_still"),
            NeoECOAE.id("block/cryotheum_solution_flow")
        )
        .fluidModel(
            NeoECOAE.id("block/cryotheum_solution_still"),
            NeoECOAE.id("block/cryotheum_solution_flow")
        )
        .tag(NETags.Fluids.CRYOTHEUM_SOLUTION)
        .dynamicBucketModel()
        .register();

    private CoreFluids() {
    }

    public static void init() {
        // Triggers static Registrum registration.
    }
}
