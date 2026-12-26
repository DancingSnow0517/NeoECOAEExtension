package cn.dancingsnow.neoecoae.client;

import cn.dancingsnow.neoecoae.NeoECOAE;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(value = NeoECOAE.MOD_ID, dist = Dist.CLIENT)
public final class NeoECOAEClient {
    public NeoECOAEClient(ModContainer container) {
        NeoECOAE.LOGGER.debug("Initialized {} client entrypoint", NeoECOAE.MOD_ID);
    }
}
