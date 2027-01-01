package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.client.gui.MathExpressionParser;
import appeng.client.gui.NumberEntryType;
import appeng.client.gui.widgets.ConfirmableTextField;
import appeng.client.gui.widgets.NumberEntryWidget;
import appeng.client.gui.widgets.ValidationIcon;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchLongAmountWidget;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchStockAmounts;
import com.google.common.primitives.Longs;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.math.BigDecimal;
import java.math.MathContext;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The original widget remains in use; every hook is gated on this one widget's hatch flag. */
@Mixin(value = NumberEntryWidget.class, remap = false)
public abstract class FluidHatchNumberEntryWidgetMixin implements FluidHatchLongAmountWidget {
    @Shadow @Final private ConfirmableTextField textField;
    @Shadow @Final private DecimalFormat decimalFormat;
    @Shadow @Final private int errorTextColor;
    @Shadow @Final private int normalTextColor;
    @Shadow private NumberEntryType type;
    @Shadow private long minValue;
    @Shadow private long maxValue;
    @Shadow private ValidationIcon validationIcon;
    @Shadow protected abstract boolean isNumber();
    @Unique private boolean neoecoae$longFluidAmount;

    @Override public void neoecoae$enableLongFluidAmount() {
        neoecoae$longFluidAmount = true;
        textField.setMaxLength(64);
    }

    // Both versions expose this parser, but Cosmolite's private widget accessors use double.
    @Unique
    private Optional<BigDecimal> neoecoae$parseFluidAmount() {
        String text = textField.getValue();
        return MathExpressionParser.parse(text.startsWith("=") ? text.substring(1) : text, decimalFormat);
    }

    @Unique
    private BigDecimal neoecoae$displayAmount(long amount) {
        return BigDecimal.valueOf(amount).divide(BigDecimal.valueOf(type.amountPerUnit()), MathContext.DECIMAL128);
    }

    // Only Cosmolite formats a double here. Preserve the original mB before the first edit.
    @ModifyExpressionValue(
            method = "setLongValue",
            at = @At(value = "INVOKE", target = "Ljava/text/DecimalFormat;format(D)Ljava/lang/String;"),
            require = 0
    )
    private String neoecoae$formatInitialAmount(String formatted, @Local(argsOnly = true) long amount) {
        if (!neoecoae$longFluidAmount) {
            return formatted;
        }
        long clamped = Longs.constrainToRange(amount, minValue, maxValue);
        return decimalFormat.format(neoecoae$displayAmount(clamped));
    }

    @Inject(method = "getLongValue", at = @At("HEAD"), cancellable = true)
    private void neoecoae$checkedLongValue(CallbackInfoReturnable<OptionalLong> cir) {
        if (neoecoae$longFluidAmount) {
            cir.setReturnValue(neoecoae$parseFluidAmount().map(value ->
                FluidHatchStockAmounts.checkedValue(value, type.amountPerUnit(), minValue, maxValue))
                .orElseGet(OptionalLong::empty));
        }
    }

    @Inject(method = "validate", at = @At("HEAD"), cancellable = true)
    private void neoecoae$validateExactRange(CallbackInfo ci) {
        if (!neoecoae$longFluidAmount) {
            return;
        }
        var errors = new ArrayList<Component>();
        var information = new ArrayList<Component>();
        var possible = neoecoae$parseFluidAmount();
        if (possible.isEmpty()) {
            errors.add(GuiText.InvalidNumber.text());
        } else if (type.amountPerUnit() == 1 && possible.get().scale() > 0) {
            errors.add(GuiText.NumberNonInteger.text());
        } else {
            var external = FluidHatchStockAmounts.externalValue(possible.get(), type.amountPerUnit());
            if (possible.get().signum() < 0 || external.compareTo(BigDecimal.valueOf(minValue)) < 0) {
                errors.add(GuiText.NumberLessThanMinValue.text(decimalFormat.format(neoecoae$displayAmount(minValue))));
            } else if (external.compareTo(BigDecimal.valueOf(maxValue)) > 0) {
                errors.add(GuiText.NumberGreaterThanMaxValue.text(decimalFormat.format(neoecoae$displayAmount(maxValue))));
            } else if (!isNumber()) {
                information.add(Component.literal("= " + decimalFormat.format(possible.get())));
            }
        }
        boolean valid = errors.isEmpty();
        var tooltip = valid ? information : errors;
        textField.setTextColor(valid ? normalTextColor : errorTextColor);
        textField.setTooltipMessage(tooltip);
        if (validationIcon != null) {
            validationIcon.setValid(valid);
            validationIcon.setTooltip(tooltip);
        }
        ci.cancel();
    }

    @Inject(method = "addQty", at = @At("HEAD"), cancellable = true)
    private void neoecoae$clampWithoutLosingMillibuckets(long delta, CallbackInfo ci) {
        if (!neoecoae$longFluidAmount) {
            return;
        }
        var current = neoecoae$parseFluidAmount().orElse(BigDecimal.ZERO);
        var next = current.add(BigDecimal.valueOf(delta));
        var minimum = neoecoae$displayAmount(minValue);
        var maximum = neoecoae$displayAmount(maxValue);
        if (next.compareTo(minimum) < 0) {
            next = minimum;
        } else if (next.compareTo(maximum) > 0) {
            next = maximum;
        } else if (current.compareTo(BigDecimal.ONE) == 0 && delta > 1) {
            next = next.subtract(BigDecimal.ONE);
        }
        textField.setValue(decimalFormat.format(next));
        ci.cancel();
    }
}
