package cn.dancingsnow.neoecoae.data.lang;

import cn.dancingsnow.neoecoae.NeoECOAE;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.registrum.providers.RegistrumLangProvider;

/**
 * Registers all NeoECOAE English language Datagen routines on {@link NeoECOAE#REGISTRUM}.
 *
 * <p>Optional mod integrations register their own translations via {@code ProviderType.LANG} or
 * builder {@code .lang(...)} calls inside their respective {@code integration/<modid>/} package.</p>
 */
public final class NELangData {
    private NELangData() {
    }

    public static void init() {
        NeoECOAE.REGISTRUM.addDataGenerator(ProviderType.LANG, NELangData::generate);
    }

    private static void generate(RegistrumLangProvider provider) {
        CoreLangs.accept(provider);
        GuiLangs.accept(provider);
        ConfigLangs.accept(provider);
    }
}
