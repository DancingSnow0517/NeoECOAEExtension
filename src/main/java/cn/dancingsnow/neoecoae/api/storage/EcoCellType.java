package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.stacks.AEKeyType;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Native registry entry ({@code neoecoae:eco_cell_type}) describing a storage channel supported by
 * ECO storage matrices and the Storage Host UI.
 *
 * <p>Keyed channels that store a specific {@link AEKeyType} with a bounded type count implement
 * {@link KeyedEcoCellType} (e.g. {@link PrimaryEcoCellType}, {@link SingularityEcoCellType}).
 * Non-keyed channels such as infinite resource matrices implement this interface directly
 * (e.g. {@link InfiniteEcoCellType}).</p>
 */
public interface EcoCellType {
    /**
     * Visual presentation mode used by the Storage Host right-hand channel card list.
     */
    enum CardStyle {
        /** Standard types/bytes ratio bars (Item, Fluid, Chemical, Quantum, Infinite Domain). */
        STANDARD,
        /** Icon-row preview + click-to-open overview window with formatted quantities (Digital Singularity). */
        SINGULARITY,
        /** Icon-row preview + click-to-open overview window listing fixed infinite resources. */
        INFINITE_RESOURCES
    }

    Component displayName();

    /** Accent color (ARGB) used by capacity/resource bars and tooltips. */
    int accentColor();

    /** Text color (ARGB) used by the Storage Host channel card title; defaults to {@link #accentColor()}. */
    default int titleColor() {
        return accentColor();
    }

    /**
     * Optional 8x8 icon texture rendered inside the Storage Host channel card header (server-safe
     * texture {@link Identifier}, e.g. {@code neoecoae:textures/gui/storage/host/icon_item.png}).
     */
    @Nullable Identifier iconTexture();

    default boolean visible() {
        return true;
    }

    /** How the Storage Host renders this channel's card. */
    CardStyle cardStyle();

    /**
     * Finds the registered {@link PrimaryEcoCellType} channel ID matching {@code keyType} in
     * deterministic registration order, or {@code null} if no primary channel is registered for it.
     */
    static @Nullable Identifier findPrimaryChannelId(AEKeyType keyType) {
        for (EcoCellType cellType : NERegistries.ECO_CELL_TYPE) {
            if (cellType instanceof PrimaryEcoCellType primary && primary.keyType().equals(keyType)) {
                Identifier id = NERegistries.ECO_CELL_TYPE.getKey(cellType);
                if (id != null) {
                    return id;
                }
            }
        }
        return null;
    }

    /**
     * Resolves the canonical {@link NERegistries#ECO_CELL_TYPE} channel ID for an {@link AEKeyType}
     * deterministically in registration order, preferring {@link PrimaryEcoCellType} entries over
     * secondary variants (such as {@link SingularityEcoCellType}).
     */
    static Identifier resolvePrimaryChannelId(AEKeyType keyType) {
        Identifier primary = findPrimaryChannelId(keyType);
        if (primary != null) {
            return primary;
        }
        for (EcoCellType cellType : NERegistries.ECO_CELL_TYPE) {
            if (cellType instanceof KeyedEcoCellType keyed && keyed.keyType().equals(keyType)) {
                Identifier id = NERegistries.ECO_CELL_TYPE.getKey(cellType);
                if (id != null) {
                    return id;
                }
            }
        }
        return keyType.getId();
    }
}
