package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.stacks.AEKeyType;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/**
 * Native registry entry ({@code neoecoae:eco_cell_type}) describing a storage channel supported by
 * ECO storage matrices and the Storage Host telemetry breakdown.
 */
public record EcoCellType(
    AEKeyType keyType,
    Component displayName,
    int maxTypes,
    int accentColor,
    boolean visible
) {
    public EcoCellType {
        Objects.requireNonNull(keyType, "keyType");
        Objects.requireNonNull(displayName, "displayName");
        if (maxTypes < 1) {
            throw new IllegalArgumentException("maxTypes must be >= 1: " + maxTypes);
        }
    }
}
