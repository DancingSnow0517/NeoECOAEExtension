package cn.dancingsnow.neoecoae.integration.bigger_ae2;

import appeng.api.stacks.AEKeyType;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.integration.common.ExternalKeyTypes;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Channel metadata for Bigger AE2's Quantum (L6) and Digital Singularity (L9) ECO Storage Matrices.
 *
 * <p>Item and Fluid channels are always enabled when {@code bigger_ae2} is loaded; optional addon
 * channels ({@code appmek}, {@code appflux}, {@code appex}, {@code arseng}) activate automatically
 * once their respective mods are present.</p>
 */
enum BiggerAE2Channel {
    ITEM(
        "item", "Item", null, 5, 0xFFF89737, 0xFFEC8600,
        NeoECOAE.id("textures/gui/storage/host/icon_item.png"), AEKeyType::items, true
    ),
    FLUID(
        "fluid", "Fluid", null, 5, 0xFF9BC9FE, 0xFF3894FF,
        NeoECOAE.id("textures/gui/storage/host/icon_fluid.png"), AEKeyType::fluids, false
    ),
    CHEMICAL(
        "chemical", "Chemical", "appmek", 5, 0xFF17B86D, 0xFF17B86D,
        NeoECOAE.id("textures/gui/storage/host/icon_chemical.png"), ExternalKeyTypes.byId("appmek", "chemical"), false
    ),
    FE(
        "fe", "FE", "appflux", 1, 0xFFDD504C, 0xFFDD504C,
        null, ExternalKeyTypes.byId("appflux", "flux"), false
    ),
    EXPERIENCE(
        "experience", "Experience", "appex", 1, 0xFF74D56D, 0xFF74D56D,
        null, ExternalKeyTypes.byId("appex", "experience"), false
    ),
    SOURCE(
        "source", "Source", "arseng", 1, 0xFF9D60D1, 0xFF9D60D1,
        null, ExternalKeyTypes.byId("arseng", "source"), false
    );

    private final String id;
    private final String englishName;
    private final @Nullable String requiredMod;
    private final int typeLimit;
    private final int accentColor;
    private final int titleColor;
    private final @Nullable Identifier iconTexture;
    private final Supplier<AEKeyType> keyTypeSupplier;
    private final boolean supportsFuzzy;

    BiggerAE2Channel(
        String id,
        String englishName,
        @Nullable String requiredMod,
        int typeLimit,
        int accentColor,
        int titleColor,
        @Nullable Identifier iconTexture,
        Supplier<AEKeyType> keyTypeSupplier,
        boolean supportsFuzzy
    ) {
        this.id = id;
        this.englishName = englishName;
        this.requiredMod = requiredMod;
        this.typeLimit = typeLimit;
        this.accentColor = accentColor;
        this.titleColor = titleColor;
        this.iconTexture = iconTexture;
        this.keyTypeSupplier = keyTypeSupplier;
        this.supportsFuzzy = supportsFuzzy;
    }

    String id() {
        return id;
    }

    String englishName() {
        return englishName;
    }

    @Nullable String requiredMod() {
        return requiredMod;
    }

    int typeLimit() {
        return typeLimit;
    }

    int accentColor() {
        return accentColor;
    }

    int titleColor() {
        return titleColor;
    }

    @Nullable Identifier iconTexture() {
        return iconTexture;
    }

    Supplier<AEKeyType> keyTypeSupplier() {
        return keyTypeSupplier;
    }

    boolean supportsFuzzy() {
        return supportsFuzzy;
    }

    boolean isAvailable(Predicate<String> modLoadedCheck) {
        return requiredMod == null || modLoadedCheck.test(requiredMod);
    }

    String singularityCellTypeId() {
        return id + "_singularity";
    }

    String englishSingularityTypeName() {
        return englishName + " Singularity";
    }

    String quantumFallbackCellTypeId() {
        return "bigger_ae2_" + id;
    }

    String englishQuantumFallbackTypeName() {
        return "Bigger AE2 " + englishName;
    }

    String cellId(boolean singularity) {
        return "eco_" + (singularity ? "digital_singularity_" : "quantum_") + id + "_storage_cell";
    }

    String englishCellName(boolean singularity) {
        return singularity
            ? "ECO - L9 Digital Singularity Storage Matrix (" + englishName + ")"
            : "ECO - L6 Quantum Storage Matrix (" + englishName + ")";
    }

    Identifier driveModelId(boolean singularity) {
        String family = singularity ? "digital_singularity_l9" : "quantum_l6";
        return NeoECOAE.id("block/cell/storage_cell_" + family + "_" + id);
    }
}
