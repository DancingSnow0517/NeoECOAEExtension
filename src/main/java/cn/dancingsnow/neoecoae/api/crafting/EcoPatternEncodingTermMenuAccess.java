package cn.dancingsnow.neoecoae.api.crafting;

/**
 * Extension interface mixed into AE2's {@code PatternEncodingTermMenu} to trigger uploading the
 * currently encoded pattern into an available ECO Crafting System on the ME network.
 */
public interface EcoPatternEncodingTermMenuAccess {
    void neoecoae$uploadPattern();
}
