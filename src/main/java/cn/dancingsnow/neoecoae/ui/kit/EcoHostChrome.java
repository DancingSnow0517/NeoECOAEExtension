package cn.dancingsnow.neoecoae.ui.kit;

import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Shared dashboard header chrome ({@code 242x18} tier-badge header bar + angled tech divider) and
 * framed host block icon well reused across the 253px Storage, Computation, and Crafting host
 * panels.
 */
public final class EcoHostChrome {
    public static final int INNER_WIDTH = 242;

    private EcoHostChrome() {
    }

    public record HeaderParts(UIElement row, TextElement titleLabel) {
    }

    public static String tierDigitClass(int tierLevel) {
        return tierLevel >= 3 ? "eco-host-tier-9" : (tierLevel >= 2 ? "eco-host-tier-6" : "eco-host-tier-4");
    }

    public static String tierTag(int tierLevel) {
        return tierLevel >= 3 ? "l9" : (tierLevel >= 2 ? "l6" : "l4");
    }

    /**
     * Builds the standard {@code 242x18} multiblock host header: {@code 28x18} letter+digit tier
     * badge, {@code 204x18} right section containing the title, optional right status label, and
     * angled {@code .eco-host-header-divider}.
     */
    public static HeaderParts header(
        String letterClass,
        int tierLevel,
        Component title,
        int titleTop,
        int titleWidth,
        @Nullable TextElement rightBadge
    ) {
        UIElement tierLetter = new UIElement().addClass(letterClass).layout(l -> l.width(13).height(18));
        UIElement tierDigit = new UIElement().addClass(tierDigitClass(tierLevel)).layout(l -> l.width(13).height(18));
        UIElement tierBadge = EcoLayout.row(tierLetter, tierDigit)
            .layout(l -> l.width(28).height(18).marginLeft(2).gapColumn(2));

        TextElement titleLabel = new TextElement();
        titleLabel.setText(title);
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(2).top(titleTop).width(titleWidth).height(10));

        UIElement headerDivider = new UIElement()
            .addClass("eco-host-header-divider")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(8).width(204).height(10));
        headerDivider.setAllowHitTest(false);

        UIElement headerRight = new UIElement()
            .layout(l -> l.width(204).height(18).marginLeft(6))
            .addChild(titleLabel);
        if (rightBadge != null) {
            headerRight.addChild(rightBadge);
        }
        headerRight.addChild(headerDivider);

        UIElement headerRow = EcoLayout.row(tierBadge, headerRight)
            .layout(l -> l.width(INNER_WIDTH).height(18));
        return new HeaderParts(headerRow, titleLabel);
    }

    /**
     * Builds the outer-framed {@code 22 x outerHeight} host block icon badge with top/bottom tier
     * markers used by Computation and Crafting host racks.
     */
    public static UIElement framedHostIcon(
        ItemStack hostBlockStack,
        String markerPrefix,
        int tierLevel,
        int markerWidth,
        int markerHeight,
        int outerHeight
    ) {
        String tag = tierTag(tierLevel);
        UIElement topMarker = new UIElement()
            .addClass(markerPrefix + "-" + tag + "-top")
            .layout(l -> l.width(markerWidth).height(markerHeight));
        UIElement botMarker = new UIElement()
            .addClass(markerPrefix + "-" + tag + "-bot")
            .layout(l -> l.width(markerWidth).height(markerHeight));
        UIElement hostBlockIcon = new UIElement().layout(l -> l.width(16).height(16));
        hostBlockIcon.getStyle().backgroundTexture(new ItemStackTexture(hostBlockStack));
        hostBlockIcon.setAllowHitTest(false);

        UIElement hostBadge = EcoLayout.column(topMarker, hostBlockIcon, botMarker)
            .addClass("eco-host-icon-bg")
            .layout(l -> l.width(16).height(34).alignItems(AlignItems.CENTER).justifyContent(AlignContent.CENTER));
        UIElement hostWell = EcoLayout.row(hostBadge)
            .addClass("eco-host-drive-well")
            .layout(l -> l.width(18).height(36));
        return EcoLayout.row(hostWell)
            .addClass("eco-computation-well-outer")
            .layout(l -> l.width(22).height(outerHeight));
    }
}
