package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.stacks.AEKeyType;

/**
 * {@link EcoCellType} specialization for storage channels bound to a single {@link AEKeyType}
 * with a maximum distinct-type limit (e.g. {@link PrimaryEcoCellType}, {@link SingularityEcoCellType}).
 */
public interface KeyedEcoCellType extends EcoCellType {
    AEKeyType keyType();

    int maxTypes();

    static KeyedEcoCellType require(EcoCellType cellType) {
        if (cellType instanceof KeyedEcoCellType keyed) {
            return keyed;
        }
        throw new IllegalStateException("Expected KeyedEcoCellType, got: " + cellType.getClass().getName());
    }
}
