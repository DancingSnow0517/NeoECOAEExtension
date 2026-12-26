package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import appeng.api.config.Actionable;
import cn.dancingsnow.neoecoae.integration.ae2.ECOItemSlotSimulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "appeng.me.storage.ExternalStorageFacade$ResourceHandlerFacade", remap = false)
public abstract class ResourceHandlerFacadeMixin {
    @WrapOperation(method = "insertExternal", at = @At(value = "INVOKE", target =
            "Lnet/neoforged/neoforge/transfer/ResourceHandler;insert("
                    + "Lnet/neoforged/neoforge/transfer/resource/Resource;I"
                    + "Lnet/neoforged/neoforge/transfer/transaction/TransactionContext;)I"))
    private int neoecoae$simulateTogether(
            ResourceHandler<ItemResource> handler,
            Resource resource,
            int amount,
            TransactionContext transaction,
            Operation<Integer> original,
            @Local(argsOnly = true) Actionable mode
    ) {
        var simulation = mode.isSimulate() ? ECOItemSlotSimulation.current() : null;
        if (simulation == null || !(resource instanceof ItemResource item)) {
            return original.call(handler, resource, amount, transaction);
        }
        if (!simulation.replay(handler, transaction)) {
            return 0;
        }

        int accepted = original.call(handler, item, amount, transaction);
        simulation.reserve(handler, item, accepted);
        return accepted;
    }
}
