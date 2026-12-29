package cn.dancingsnow.neoecoae;

import cn.dancingsnow.neoecoae.api.integration.EcoIntegrationManager;
import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.content.NEContent;
import cn.dancingsnow.neoecoae.multiblock.world.LevelMultiblockRegistry;
import cn.dancingsnow.neoecoae.network.ECONetwork;
import cn.dancingsnow.neoecoae.registration.NERegistrum;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(NeoECOAE.MOD_ID)
public final class NeoECOAE {
    public static final String MOD_ID = "neoecoae";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final NERegistrum REGISTRUM = NERegistrum.create(MOD_ID);

    public NeoECOAE(IEventBus modBus, ModContainer modContainer) {
        LOGGER.info("Initializing {} ({})", MOD_ID, modContainer.getModInfo().getVersion());

        NEContent.register(modBus);
        EcoIntegrationManager.INSTANCE.loadCommon(modBus, modContainer);
        modBus.addListener(ECONetwork::register);
        NeoForge.EVENT_BUS.addListener(LevelMultiblockRegistry::onLevelUnload);

        modContainer.registerConfig(ModConfig.Type.SYNCED, NEServerConfig.SPEC, "neoeco/server.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT, NEClientConfig.SPEC, "neoeco/client.toml");
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
