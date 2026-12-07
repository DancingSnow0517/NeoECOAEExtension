package cn.dancingsnow.neoecoae.integration.clothconfig;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.integration.Integration;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Optional link with Cloth Config: when it is installed, the mod list's config button opens a Cloth screen
 * built from NeoECO's own {@code ModConfigSpec}s. The config files stay NeoForge TOML; nothing here is stored
 * by Cloth, and NeoECO runs unchanged without it.
 */
@Integration(ClothConfigIntegration.MOD_ID)
public final class ClothConfigIntegration {
    public static final String MOD_ID = "cloth_config";

    public void applyClient() {
        ModList.get().getModContainerById(NeoECOAE.MOD_ID).orElseThrow().registerExtensionPoint(
            IConfigScreenFactory.class,
            (container, parent) -> ClothConfigScreen.create(container, parent));
    }
}
