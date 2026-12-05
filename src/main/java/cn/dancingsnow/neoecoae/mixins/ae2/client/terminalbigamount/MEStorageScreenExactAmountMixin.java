package cn.dancingsnow.neoecoae.mixins.ae2.client.terminalbigamount;

import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.common.Repo;
import appeng.api.config.SortOrder;
import appeng.menu.me.common.GridInventoryEntry;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.ExactAmountClientCache;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.ExactAmountFormatter;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MEStorageScreen.class, remap = false)
public abstract class MEStorageScreenExactAmountMixin {
    @Shadow @Final protected Repo repo;
    @Unique private long neoecoae$exactAmountRevision = -1;

    @Inject(method = {"containerTick()V", "m_181908_()V"}, at = @At("TAIL"), require = 1)
    private void neoecoae$refreshExactAmountOrder(CallbackInfo ci) {
        long revision = ExactAmountClientCache.revision();
        if (neoecoae$exactAmountRevision != revision) {
            neoecoae$exactAmountRevision = revision;
            var self = (MEStorageScreen<?>) (Object) this;
            if (self.getSortBy() == SortOrder.AMOUNT) {
                // updateView preserves AE's paused (Shift-held) and pinned-row behavior.
                repo.updateView();
            }
        }
    }

    @Inject(method = {"removed()V", "m_7861_()V"}, at = @At("HEAD"))
    private void neoecoae$clearExactAmounts(CallbackInfo ci) {
        var self = (MEStorageScreen<?>) (Object) this;
        ExactAmountClientCache.clear(self.getMenu().containerId);
    }

    @ModifyExpressionValue(method = {"renderSlot(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V",
        "m_280092_(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V"}, at = @At(value = "INVOKE", target =
        "Lappeng/api/stacks/AEKey;formatAmount(JLappeng/api/stacks/AmountFormat;)Ljava/lang/String;"))
    private String neoecoae$renderExactSlotAmount(String original, @Local GridInventoryEntry entry) {
        MEStorageScreen<?> self = (MEStorageScreen<?>) (Object) this;
        var exact = ExactAmountClientCache.get(self.getMenu().containerId, entry.getWhat());
        return exact == null ? original : ExactAmountFormatter.slot(entry.getWhat(), exact);
    }

    @ModifyExpressionValue(method = "renderGridInventoryEntryTooltip", at = @At(value = "INVOKE", target =
        "Lappeng/core/localization/Tooltips;getAmountTooltip(Lappeng/core/localization/ButtonToolTips;Lappeng/api/stacks/AEKey;J)Lnet/minecraft/network/chat/Component;"))
    private net.minecraft.network.chat.Component neoecoae$renderExactTooltip(
            net.minecraft.network.chat.Component original, @Local(argsOnly = true) GridInventoryEntry entry) {
        var self = (MEStorageScreen<?>) (Object) this;
        var exact = ExactAmountClientCache.get(self.getMenu().containerId, entry.getWhat());
        return exact == null ? original : appeng.core.localization.ButtonToolTips.StoredAmount
            .text(ExactAmountFormatter.full(entry.getWhat(), exact))
            .withStyle(appeng.core.localization.Tooltips.MUTED_COLOR);
    }
}
