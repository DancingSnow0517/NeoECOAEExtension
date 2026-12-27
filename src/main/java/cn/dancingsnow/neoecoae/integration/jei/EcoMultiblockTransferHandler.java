package cn.dancingsnow.neoecoae.integration.jei;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.integration.modules.itemlists.EncodingHelper;
import appeng.menu.me.items.PatternEncodingTermMenu;
import cn.dancingsnow.neoecoae.integration.xei.multiblock.EcoMultiblockPreviewEntry;
import cn.dancingsnow.neoecoae.integration.xei.multiblock.EcoMultiblockPreviewUI;
import cn.dancingsnow.neoecoae.multiblock.world.RequiredMaterial;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Transfers the live configured multiblock material list (respecting the player's currently selected
 * preview length / Smart Cooling toggle) into AE2's {@link PatternEncodingTermMenu} as a processing
 * pattern outputting a named dummy paper item.
 */
final class EcoMultiblockTransferHandler
    implements IRecipeTransferHandler<PatternEncodingTermMenu, EcoMultiblockPreviewEntry> {

    @Override
    public Class<? extends PatternEncodingTermMenu> getContainerClass() {
        return PatternEncodingTermMenu.class;
    }

    @Override
    public Optional<MenuType<PatternEncodingTermMenu>> getMenuType() {
        return Optional.empty();
    }

    @Override
    public IRecipeType<EcoMultiblockPreviewEntry> getRecipeType() {
        return EcoJeiPlugin.MULTIBLOCK_TYPE;
    }

    @Override
    public @Nullable IRecipeTransferError transferRecipe(
        IRecipeTransferContext<EcoMultiblockPreviewEntry, PatternEncodingTermMenu> context,
        boolean doTransfer
    ) {
        if (!doTransfer) {
            return null;
        }
        try {
            EcoMultiblockPreviewEntry entry = context.getRecipe();
            EcoMultiblockPreviewUI.PreviewSelection selection = EcoMultiblockPreviewUI.currentSelection(entry);
            List<RequiredMaterial> materials = entry.requiredMaterials(selection.repeats(), selection.smartCooling());

            List<List<GenericStack>> inputs = new ArrayList<>(materials.size());
            for (RequiredMaterial mat : materials) {
                AEItemKey key = AEItemKey.of(mat.item());
                if (key != null && mat.count() > 0) {
                    inputs.add(List.of(new GenericStack(key, mat.count())));
                }
            }

            ItemStack paper = entry.namedPaperOutput(selection.repeats(), selection.smartCooling());
            GenericStack output = GenericStack.fromItemStack(paper);
            EncodingHelper.encodeProcessingRecipe(
                context.getContainer(),
                inputs,
                output == null ? List.of() : List.of(output)
            );
        } catch (RuntimeException failure) {
            context.completeRecipeTransfer(RecipeTransferResult.REJECTED);
            throw failure;
        }
        context.completeRecipeTransfer(RecipeTransferResult.SUCCESS);
        return null;
    }
}
