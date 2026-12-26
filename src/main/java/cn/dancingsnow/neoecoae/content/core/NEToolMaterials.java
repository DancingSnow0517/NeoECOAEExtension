package cn.dancingsnow.neoecoae.content.core;

import cn.dancingsnow.neoecoae.content.NETags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ToolMaterial;

/**
 * Tool material definitions for Aluminum, Aluminum Alloy, Tungsten, and Black Tungsten Alloy.
 */
public final class NEToolMaterials {
    public static final ToolMaterial ALUMINUM = new ToolMaterial(
        BlockTags.INCORRECT_FOR_IRON_TOOL,
        250,
        6.0F,
        2.0F,
        14,
        NETags.Items.ALUMINUM_INGOT
    );

    public static final ToolMaterial ALUMINUM_ALLOY = new ToolMaterial(
        BlockTags.INCORRECT_FOR_IRON_TOOL,
        500,
        6.0F,
        2.0F,
        14,
        NETags.Items.ALUMINUM_ALLOY_INGOT
    );

    public static final ToolMaterial TUNGSTEN = new ToolMaterial(
        BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
        1700,
        8.0F,
        3.0F,
        10,
        NETags.Items.TUNGSTEN_INGOT
    );

    public static final ToolMaterial BLACK_TUNGSTEN_ALLOY = new ToolMaterial(
        BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
        2500,
        9.9F,
        4.0F,
        15,
        NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT
    );

    private NEToolMaterials() {
    }
}
