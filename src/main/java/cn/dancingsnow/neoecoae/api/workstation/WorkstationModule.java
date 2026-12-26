package cn.dancingsnow.neoecoae.api.workstation;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Native registry entry ({@code neoecoae:workstation_module}) describing an upgrade module installable in the
 * Large Integrated Working Station's single module slot, including its 3D accent palette and optional recipe source.
 */
public record WorkstationModule(
    Supplier<? extends ItemLike> moduleItem,
    ModulePalette palette,
    WorkstationRecipeSource recipeSource
) {
    /**
     * RGB accent colors (0xRRGGBB) applied to the formed 3x2x2 workstation's 5 tinted emissive layers:
     * screen dark/middle/light (tintIndex 1..3) and body light idle/working (tintIndex 4..5).
     * {@code tintIndex == 0} is intentionally reserved as untinted white ({@code 0xFFFFFFFF}) so Minecraft's
     * {@code TerrainParticle} block-break particles are never tinted blue.
     */
    public record ModulePalette(
        int screenDark,
        int screenMiddle,
        int screenLight,
        int idleLightDark,
        int idleLightBright,
        int workingLightDark,
        int workingLightBright
    ) {
        /** Default ECO blue accent palette (matches legacy {@code colormap/normal.png}). */
        public static final ModulePalette DEFAULT = new ModulePalette(
            0x337FF0,
            0x3CABFF,
            0x6BCDFF,
            0x337FF0,
            0x40C1FF,
            0x3CABFF,
            0x6BCDFF
        );

        public int colorForTint(int tintIndex, boolean working) {
            int rgb = switch (tintIndex) {
                case 1 -> screenDark;
                case 2 -> screenMiddle;
                case 3 -> screenLight;
                case 4 -> working ? workingLightDark : idleLightDark;
                case 5 -> working ? workingLightBright : idleLightBright;
                default -> 0xFFFFFF;
            };
            return 0xFF000000 | (rgb & 0xFFFFFF);
        }
    }

    public WorkstationModule {
        Objects.requireNonNull(moduleItem, "moduleItem");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(recipeSource, "recipeSource");
    }

    public Item item() {
        return moduleItem.get().asItem();
    }

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && stack.is(item());
    }
}
