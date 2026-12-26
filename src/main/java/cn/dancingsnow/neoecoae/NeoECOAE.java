package cn.dancingsnow.neoecoae;

import com.mojang.logging.LogUtils;
import dev.anvilcraft.lib.v2.registrum.Registrum;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(NeoECOAE.MOD_ID)
public final class NeoECOAE {
    public static final String MOD_ID = "neoecoae";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final Registrum REGISTRUM = Registrum.create(MOD_ID);

    public NeoECOAE(IEventBus modBus, ModContainer modContainer) {
        LOGGER.info("Initializing {} ({})", MOD_ID, modContainer.getModInfo().getVersion());
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
