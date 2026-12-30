package cn.dancingsnow.neoecoae.content;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import dev.anvilcraft.lib.v2.registrum.util.CreativeTabSection;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;

/**
 * Main creative mode tab for NeoECOAE, organized into AnvilLib {@link CreativeTabSection}s.
 * Subsystem content classes inherit their section via {@code REGISTRUM.defaultCreativeTabSection(...)},
 * while optional integrations insert themselves into the relevant section via
 * {@code tabAddBefore} / {@code tabAddAfter}.
 */
public final class NECreativeTabs {
    public static final ResourceKey<CreativeModeTab> MAIN_KEY =
        ResourceKey.create(Registries.CREATIVE_MODE_TAB, NeoECOAE.id("main"));

    private static final int FULL_ROW_BANNER = 9;
    private static final int BANNER_TEXT_LEFT = 10;
    private static final int BANNER_TEXT_RIGHT = 148;

    public static final CreativeTabSection MATERIALS = sectionBanner("materials");
    public static final CreativeTabSection WORKSTATION = sectionBanner("workstation");
    public static final CreativeTabSection STORAGE = sectionBanner("storage");
    public static final CreativeTabSection CRAFTING = sectionBanner("crafting");
    public static final CreativeTabSection COMPUTATION = sectionBanner("computation");
    public static final CreativeTabSection TOOLS = sectionBanner("tools");

    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> MAIN = REGISTRUM
        .defaultCreativeTab("main", () -> CoreItems.ENERGIZED_CRYSTAL)
        .title("Neo ECO AE Extension")
        .sections(MATERIALS, WORKSTATION, STORAGE, CRAFTING, COMPUTATION, TOOLS)
        .register();

    private NECreativeTabs() {
    }

    public static void init() {
        // Triggers static Registrum creative tab registration.
    }

    private static CreativeTabSection sectionBanner(String id) {
        return CreativeTabSection.builder(NeoECOAE.id("textures/gui/creative_tab/section_" + id + ".png"))
            .bannerLength(FULL_ROW_BANNER)
            .text(Component.translatable("itemGroup.neoecoae.section." + id))
            .textAlignment(CreativeTabSection.TextAlignment.LEFT)
            .textRange(BANNER_TEXT_LEFT, BANNER_TEXT_RIGHT)
            .tooltip(
                Component.translatable("itemGroup.neoecoae.section." + id).withStyle(ChatFormatting.WHITE),
                Component.translatable("itemGroup.neoecoae.section." + id + ".desc").withStyle(ChatFormatting.GRAY)
            )
            .build();
    }
}
