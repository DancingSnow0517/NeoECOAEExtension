package cn.dancingsnow.neoecoae.mixins.ae2.accessor;

import appeng.api.stacks.AEItemKey;
import appeng.crafting.pattern.AECraftingPattern;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AECraftingPattern.class, remap = false)
public interface AECraftingPatternAccessor {
    @Accessor("recipe")
    CraftingRecipe neoecoae$getRecipe();

    @Accessor("definition")
    AEItemKey neoecoae$getDefinitionKey();
}
