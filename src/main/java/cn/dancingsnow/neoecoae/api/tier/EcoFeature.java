package cn.dancingsnow.neoecoae.api.tier;

/**
 * Capability flags supported by an {@link EcoTierSpec}.
 */
public enum EcoFeature {
    /** Allows C9/F9 logical cluster networking via network switches. */
    NETWORK_SWITCH,
    /** Allows F9 crafting clusters to enter virtual crafting mode. */
    VIRTUAL_CRAFTING,
    /** Allows L9 storage hosts and storage cells to participate in infinite storage domains. */
    INFINITE_STORAGE
}
