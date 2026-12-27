package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.client.Point;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.widgets.CPUSelectionList;
import appeng.client.gui.widgets.InfoBar;
import appeng.core.localization.Tooltips;
import appeng.menu.me.crafting.CraftingStatusMenu;
import cn.dancingsnow.neoecoae.api.computation.EcoCraftingCpuEntryAccess;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CPUSelectionList.class)
public final class CpuSelectionListMixin {
    @Unique
    private static final int NEO_BUTTON_WIDTH = 67;

    @Inject(
        method = "drawBackgroundLayer",
        at = @At(
            value = "INVOKE",
            target = "Lorg/joml/Matrix3x2fStack;popMatrix()Lorg/joml/Matrix3x2fStack;",
            ordinal = 0,
            shift = At.Shift.AFTER
        )
    )
    private void neoecoae$drawEcoBadge(
        GuiGraphicsExtractor guiGraphics,
        Rect2i bounds,
        Point mouse,
        CallbackInfo ci,
        @Local(ordinal = 0) int x,
        @Local(ordinal = 1) int y,
        @Local CraftingStatusMenu.CraftingCpuListEntry cpu
    ) {
        Identifier overlay = EcoCraftingCpuEntryAccess.of(cpu).neoecoae$getOverlay();
        if (overlay != null) {
            int badgeX = (cpu.currentJob() != null && cpu.isSuspended())
                ? x + NEO_BUTTON_WIDTH - 18
                : x + NEO_BUTTON_WIDTH - 10;
            Blitter.texture(overlay, 7, 7)
                .src(0, 0, 7, 7)
                .dest(badgeX, y + 2, 7, 7)
                .blit(guiGraphics);
        }
    }

    @Inject(method = "formatStorage", at = @At("RETURN"), cancellable = true)
    private void neoecoae$formatExtendedStorage(
        CraftingStatusMenu.CraftingCpuListEntry cpu,
        CallbackInfoReturnable<String> cir
    ) {
        long storage = cpu.storage();
        if (storage == Long.MAX_VALUE) {
            cir.setReturnValue("∞");
        } else if (EcoCraftingCpuEntryAccess.isEcoCpu(cpu) || storage >= 1024L * 1024L * 1024L) {
            cir.setReturnValue(neoecoae$compactBinaryStorage(storage));
        }
    }

    @WrapOperation(
        method = "getTooltip",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/core/localization/Tooltips;ofBytes(J)Lnet/minecraft/network/chat/MutableComponent;"
        )
    )
    private MutableComponent neoecoae$formatStorageTooltip(
        long storage,
        Operation<MutableComponent> original,
        @Local CraftingStatusMenu.CraftingCpuListEntry cpu
    ) {
        if (storage == Long.MAX_VALUE) {
            return Component.literal("∞").withStyle(Tooltips.NUMBER_TEXT);
        }
        if (EcoCraftingCpuEntryAccess.isEcoCpu(cpu) || storage >= 1024L * 1024L * 1024L) {
            return Component.literal(EcoHostFormat.compactBinaryBytes(storage)).withStyle(Tooltips.NUMBER_TEXT);
        }
        return original.call(storage);
    }

    @WrapOperation(
        method = "drawBackgroundLayer",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/client/gui/widgets/InfoBar;add(Ljava/lang/String;IFII)V",
            ordinal = 2
        )
    )
    private void neoecoae$compactCoProcessorCount(
        InfoBar instance,
        String text,
        int color,
        float scale,
        int xPos,
        int yPos,
        Operation<Void> original,
        @Local CraftingStatusMenu.CraftingCpuListEntry cpu
    ) {
        int coProcessors = cpu.coProcessors();
        if (coProcessors == Integer.MAX_VALUE) {
            original.call(instance, "∞", color, scale, xPos, yPos);
        } else if (coProcessors >= 1000) {
            Tooltips.Amount amount = Tooltips.getAmount(coProcessors);
            int dot = amount.digit().indexOf('.');
            String digit = dot > 0 ? amount.digit().substring(0, dot) : amount.digit();
            original.call(instance, digit + amount.unit(), color, scale, xPos, yPos);
        } else {
            original.call(instance, text, color, scale, xPos, yPos);
        }
    }

    @Unique
    private static String neoecoae$compactBinaryStorage(long bytes) {
        long safe = Math.max(0L, bytes);
        String[] units = {"B", "K", "M", "G", "T", "P", "E"};
        int unitIdx = 0;
        double value = safe;
        while (value >= 1024.0D && unitIdx + 1 < units.length) {
            value /= 1024.0D;
            unitIdx++;
        }
        if (unitIdx == 0 || value >= 100.0D) {
            return Math.round(value) + units[unitIdx];
        }
        long tenths = Math.round(value * 10.0D);
        if (tenths % 10L == 0L) {
            return (tenths / 10L) + units[unitIdx];
        }
        return (tenths / 10L) + "." + (tenths % 10L) + units[unitIdx];
    }
}
