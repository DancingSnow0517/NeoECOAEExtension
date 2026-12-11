package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.menu.AutoCraftingMenu;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.CraftingToolUse;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AECraftingPattern.class, remap = false)
public abstract class CraftingToolSlotMixin {
    @Shadow @Final private GenericStack[] sparseInputs;
    @Shadow @Final private CraftingRecipe recipe;
    @Shadow @Final public boolean canSubstitute;
    @Shadow @Final private ItemStack output;

    @Shadow
    protected abstract Ingredient getRecipeIngredient(int slot);

    @Inject(method = "isItemValid", at = @At("HEAD"), cancellable = true)
    private void neoecoae$allowContinuedTool(
            int slot, AEItemKey actual, Level level, CallbackInfoReturnable<Boolean> cir) {
        if (actual == null || sparseInputs[slot] == null
                || !(sparseInputs[slot].what() instanceof AEItemKey encoded) || encoded.equals(actual)) return;
        ItemStack candidate = actual.toStack(1);
        ItemStack sample = encoded.toStack(1);
        if (sample.getItem() == candidate.getItem()) {
            if (!CraftingToolUse.sameWearFamily(sample, candidate)) return;
        } else {
            if (!canSubstitute || level != null) return; // With a world, AE2 checks substitutions itself.
            // The planner has no Level. Use only an alternative explicitly enumerated by this slot;
            // do not run AE2's world-dependent test against a null level and its shared test frame.
            sample = ItemStack.EMPTY;
            for (ItemStack choice : getRecipeIngredient(slot).getItems()) {
                if (ItemStack.isSameItemSameTags(choice, candidate)
                        || CraftingToolUse.sameWearFamily(choice, candidate)) {
                    sample = choice;
                    break;
                }
            }
            if (sample.isEmpty()) {
                cir.setReturnValue(false);
                return;
            }
        }
        var grid = neoecoae$toolGrid();
        grid.setItem(slot, sample.copy());
        ItemStack returned = recipe.getRemainingItems(grid).get(slot);
        if (returned.isEmpty() && sample.isDamaged()) {
            // A last-use encoded sample breaks. Prove the family using its undamaged state,
            // without claiming that this last firing actually returns anything.
            sample = sample.copy();
            sample.setDamageValue(0);
            grid.setItem(slot, sample);
            returned = recipe.getRemainingItems(grid).get(slot);
        }
        if (!ItemStack.isSameItemSameTags(sample, returned)
                && !CraftingToolUse.sameWearFamily(sample, returned)) {
            if (level == null) cir.setReturnValue(false);
            return;
        }
        grid.setItem(slot, candidate);
        if (level == null) {
            // Vanilla shaped/shapeless recipes have fixed outputs and world-independent matching.
            cir.setReturnValue((recipe.getClass() == ShapedRecipe.class || recipe.getClass() == ShapelessRecipe.class)
                    && getRecipeIngredient(slot).isSimple() && recipe.matches(grid, null));
        } else {
            cir.setReturnValue(recipe.matches(grid, level)
                    && ItemStack.matches(output, recipe.assemble(grid, level.registryAccess())));
        }
    }

    @Inject(method = "getRecipeRemainder", at = @At("HEAD"), cancellable = true)
    private void neoecoae$isolatedToolRemainder(int slot, AEItemKey key, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack candidate = key.toStack(1);
        if (!candidate.isDamageableItem()) return;
        var grid = neoecoae$toolGrid();
        grid.setItem(slot, candidate);
        cir.setReturnValue(recipe.getRemainingItems(grid).get(slot));
    }

    @Unique
    private TransientCraftingContainer neoecoae$toolGrid() {
        var grid = new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);
        for (int i = 0; i < sparseInputs.length; i++) {
            if (sparseInputs[i] != null) grid.setItem(i, ((AEItemKey) sparseInputs[i].what()).toStack(1));
        }
        return grid;
    }
}
