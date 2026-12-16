package cn.dancingsnow.neoecoae.client.gui.crafting;

import appeng.api.networking.crafting.CraftingSubmitErrorCode;
import appeng.api.networking.crafting.UnsuitableCpus;
import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AESubScreen;
import appeng.client.gui.me.common.ClientDisplaySlot;
import appeng.core.localization.GuiText;
import appeng.menu.SlotSemantics;
import appeng.menu.me.crafting.CraftConfirmMenu;
import java.util.ArrayList;
import java.util.List;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCraftConfirmMenuMode;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ECOPlanningService;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import cn.dancingsnow.neoecoae.network.ECONetwork;
import cn.dancingsnow.neoecoae.network.ECOBigOrderStartC2SPacket;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.BigNumberFormatter;
import java.math.BigInteger;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shows AE2 crafting submission errors while preserving the ECO confirmation screen as its parent. */
public final class ECOCraftErrorScreen extends AESubScreen<CraftConfirmMenu, ECOCraftConfirmScreen> {
    private ClientDisplaySlot missingIngredientSlot;
    private GenericStack missingIngredient;
    private Button retry;
    private Button force;
    private BigInteger supplyShortfall;

    public ECOCraftErrorScreen(ECOCraftConfirmScreen parent, CraftingSubmitErrorCode errorCode, Object details) {
        super(parent, "/screens/craft_error.json");

        var mode = menu instanceof ECOCraftConfirmMenuMode eco ? eco : null;
        String planRejection = mode == null ? "" : mode.neoecoae$getPlanRejection();
        var errorText = switch (errorCode) {
            case INCOMPLETE_PLAN -> planRejection.isEmpty() ? GuiText.CraftErrorIncompletePlan.text()
                : Component.translatable(planRejection);
            case NO_CPU_FOUND -> GuiText.CraftErrorNoCpuFound.text();
            case NO_SUITABLE_CPU_FOUND -> {
                MutableComponent text = GuiText.CraftErrorNoSuitableCpu.text();
                if (details instanceof UnsuitableCpus unsuitableCpus) {
                    var stats = new ArrayList<Component>();
                    if (unsuitableCpus.offline() > 0) {
                        stats.add(GuiText.CraftErrorNoSuitableCpuOffline.text(unsuitableCpus.offline()));
                    }
                    if (unsuitableCpus.busy() > 0) {
                        stats.add(GuiText.CraftErrorNoSuitableCpuBusy.text(unsuitableCpus.busy()));
                    }
                    if (unsuitableCpus.tooSmall() > 0) {
                        stats.add(GuiText.CraftErrorNoSuitableCpuTooSmall.text(unsuitableCpus.tooSmall()));
                    }
                    if (unsuitableCpus.excluded() > 0) {
                        stats.add(GuiText.CraftErrorNoSuitableCpuExcluded.text(unsuitableCpus.excluded()));
                    }

                    MutableComponent suffix = Component.literal("(");
                    for (int i = 0; i < stats.size(); i++) {
                        if (i != 0) {
                            suffix.append(", ");
                        }
                        suffix.append(stats.get(i));
                    }
                    suffix.append(")");
                    text.append(" ").append(suffix);
                }

                yield text;
            }
            case CPU_BUSY -> GuiText.CraftErrorCpuBusy.text();
            case CPU_OFFLINE -> GuiText.CraftErrorCpuOffline.text();
            case CPU_TOO_SMALL -> GuiText.CraftErrorCpuTooSmall.text();
            case MISSING_INGREDIENT -> {
                if (details instanceof GenericStack missing) {
                    missingIngredient = missing;
                    if (mode != null && !mode.neoecoae$getSupplyShortfall().isEmpty()) {
                        supplyShortfall = new BigInteger(mode.neoecoae$getSupplyShortfall());
                    }
                    missingIngredientSlot = new ClientDisplaySlot(supplyShortfall != null && supplyShortfall.bitLength() > 63
                        ? new GenericStack(missing.what(), 1) : missing);
                    addClientSideSlot(missingIngredientSlot, SlotSemantics.MISSING_INGREDIENT);
                }

                yield supplyShortfall == null ? GuiText.CraftErrorMissingIngredient.text()
                    : Component.translatable("gui.neoecoae.craft_error.supply_warning");
            }
        };

        setTextContent("errorText", errorText);

        widgets.addButton("replan", GuiText.CraftErrorReplan.text(), () -> {
            returnToParent();
            menu.replan();
        });
        // A refused calculation has no preview to review or submit again.
        if (mode == null || mode.neoecoae$getOptimizationState() != ECOPlanningService.Request.REJECTED) {
            retry = widgets.addButton("retry", planRejection.isEmpty() ? GuiText.CraftErrorRetry.text()
                : Component.translatable("gui.neoecoae.craft_error.review_plan"), () -> {
                returnToParent();
                if (planRejection.isEmpty()) parent.retrySubmission();
            });
            if (supplyShortfall != null && planRejection.isEmpty()) {
                long revision = mode.neoecoae$getDisplayedPlanRevision();
                force = Button.builder(Component.translatable("gui.neoecoae.craft_error.force_order"), button -> {
                    button.active = false;
                    returnToParent();
                    ECONetwork.sendToServer(new ECOBigOrderStartC2SPacket(menu.containerId, true, revision, true));
                }).size(50, 20).tooltip(Tooltip.create(Component.translatable(
                    "gui.neoecoae.craft_error.supply_hint"))).build();
            }
        }
        widgets.addButton("cancel", GuiText.Cancel.text(), () -> {
            returnToParent();
            menu.goBack();
        });
    }

    @Override
    protected void init() {
        super.init();
        if (force != null) {
            // AE2's 219px dialog fits four 50px buttons with 3px gaps.
            retry.setX(leftPos + 58);
            force.setPosition(leftPos + 111, retry.getY());
            addRenderableWidget(force);
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (missingIngredient != null && getSlotUnderMouse() == missingIngredientSlot
                && menu.getCarried().isEmpty()) {
            // AE2 reports requested minus extracted, after attempting to return the taken inputs.
            // It does not report which storage backend refused extraction or why.
            List<Component> lines = new ArrayList<>(AEKeyRendering.getTooltip(missingIngredient.what()));
            lines.add(Component.empty());
            if (supplyShortfall != null) {
                lines.add(Component.translatable("gui.neoecoae.craft_error.supply_gap",
                    BigNumberFormatter.formatTooltipAmount(supplyShortfall,
                        missingIngredient.what().getAmountPerUnit(), true)).withStyle(ChatFormatting.RED));
                lines.add(Component.translatable("gui.neoecoae.craft_error.supply_hint").withStyle(ChatFormatting.YELLOW));
                drawTooltipWithHeader(graphics, mouseX, mouseY, lines);
                return;
            }
            lines.add(Component.translatable("gui.neoecoae.craft_error.shortfall",
                DisplayNumbers.grouped(missingIngredient.what().formatAmount(
                    missingIngredient.amount(), AmountFormat.FULL))).withStyle(ChatFormatting.RED));
            for (String detail : List.of("meaning", "unknown_cause", "stock_changed", "storage_offline",
                    "extraction_blocked", "transfer_limit", "retry", "replan")) {
                lines.add(Component.translatable("gui.neoecoae.craft_error." + detail)
                    .withStyle(detail.equals("unknown_cause") ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
            }
            drawTooltipWithHeader(graphics, mouseX, mouseY, lines);
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void onReturnToParent() {
        menu.clearError();
    }
}
