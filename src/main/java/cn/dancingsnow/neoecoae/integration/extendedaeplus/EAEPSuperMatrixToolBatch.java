package cn.dancingsnow.neoecoae.integration.extendedaeplus;

import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.menu.AutoCraftingMenu;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.state.reusable.ECOReusableStateAnalyzer;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.integration.common.ECOMolecularBatchVerification;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.AECraftingPatternAccessor;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixBlockEntity;
import java.util.Arrays;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A native matrix thread carries the verified final returns, not N copies of the tool. */
public final class EAEPSuperMatrixToolBatch {
    private EAEPSuperMatrixToolBatch() {}

    @Nullable
    static ECOFastPathDispatchProvider.Preparation prepare(
            ICraftingProvider provider,
            ECOBatchDispatchContext context,
            ECOMolecularBatchVerification.Copy copyProof) {
        if (!(provider instanceof SuperAssemblerMatrixBlockEntity core)
                || !core.isCore()
                || !(context.pattern() instanceof IMolecularAssemblerSupportedPattern pattern)) return null;
        var base = pattern instanceof AECraftingPattern nativePattern ? nativePattern
                : pattern instanceof ECOExtendedAEPlusMatrixBridge.StrictAssembler strict ? strict.neoecoae$craftingDelegate() : null;
        if (base == null) return null;
        var cluster = core.eap$getSuperMatrixCluster();
        if (cluster == null || cluster.getCore() != core) return null;
        var recipe = ((AECraftingPatternAccessor) base).neoecoae$getRecipe();
        var grid = new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);
        var seed = copyProof.inputs().toArray(ItemStack[]::new);
        var one = copyProof.product();
        var analysis = ECOReusableStateAnalyzer.analyze(copyProof.inputs(), copyProof.remainders());
        if (analysis.rejected() || analysis.model() == null) return null;
        var calculator = ECOFastPathFacade.prepareStatefulCalculator(context, analysis.model());
        // Bound actual recipe evaluations on the server thread. Unprovable/pool-mismatched offers
        // remain single-copy.
        long capacity = Math.min(64L, EAEPSuperMatrixWork.freeToolSlots(cluster));
        if (calculator == null || capacity < 2) return null;
        return new ECOFastPathDispatchProvider.Preparation(
                capacity,
                calculator,
                true,
                batch -> {
                    if (batch.craftCount() < 2
                            || core.eap$getSuperMatrixCluster() != cluster
                            || provider.isBusy()
                            || batch.craftCount() > EAEPSuperMatrixWork.freeToolSlots(cluster))
                        return false;
                    var inputs = new KeyCounter();
                    var outputs = new KeyCounter();
                    var returns = new KeyCounter();
                    var carried = new ItemStack[9];
                    Arrays.fill(carried, ItemStack.EMPTY);
                    for (int copy = 0; copy < batch.craftCount(); copy++) {
                        for (int i = 0; i < 9; i++) {
                            var part = carried[i].isEmpty() ? seed[i] : carried[i];
                            if (carried[i].isEmpty()) add(inputs, part);
                            if (!part.isEmpty()
                                    && !pattern.isItemValid(i, AEItemKey.of(part), context.level()))
                                return false;
                            grid.setItem(i, part.copy());
                        }
                        // AE2 can return the encoded product without assembling this exact grid.
                        if (!recipe.matches(grid, context.level())) return false;
                        var product = recipe.assemble(grid, context.level().registryAccess());
                        if (!ItemStack.matches(one, product) || !ItemStack.matches(product, pattern.assemble(grid, context.level()))) return false;
                        add(outputs, product);
                        var left = pattern.getRemainingItems(grid);
                        if (left.size() != 9) return false;
                        for (int i = 0; i < 9; i++) {
                            var rest = left.get(i);
                            if (copy + 1 < batch.craftCount()
                                    && !rest.isEmpty()
                                    && ItemStack.isSameItem(seed[i], rest))
                                carried[i] = rest.copy();
                            else {
                                carried[i] = ItemStack.EMPTY;
                                add(returns, rest);
                            }
                        }
                    }
                    if (!ECOFastPathStacks.copyCounter(inputs).equals(batch.inputTotal())
                            || !ECOFastPathStacks.copyCounter(outputs).equals(batch.outputTotal())
                            || !ECOFastPathStacks.copyCounter(returns)
                                    .equals(batch.remainingTotal())) return false;
                    for (var entry : returns) {
                        Math.addExact(outputs.get(entry.getKey()), entry.getLongValue());
                        outputs.add(entry.getKey(), entry.getLongValue());
                    }
                    return EAEPSuperMatrixWork.enqueueToolBatch(
                            cluster,
                            pattern,
                            seed,
                            batch.craftCount(),
                            ECOFastPathStacks.copyCounter(outputs));
                });
    }

    private static void add(KeyCounter counter, ItemStack stack) {
        if (!stack.isEmpty()) {
            var item = GenericStack.fromItemStack(stack);
            counter.add(item.what(), item.amount());
        }
    }
}
