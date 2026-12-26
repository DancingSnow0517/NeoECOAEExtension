package cn.dancingsnow.neoecoae.api.storage;

import net.minecraft.util.StringRepresentable;

/**
 * Operating mode of an ECO Storage Interface, mirrored onto the formed Storage Host's screen state.
 */
public enum EcoStorageMode implements StringRepresentable {
    STORAGE("storage"),
    INPUT("input"),
    OUTPUT("output");

    private final String serializedName;

    EcoStorageMode(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }
}
