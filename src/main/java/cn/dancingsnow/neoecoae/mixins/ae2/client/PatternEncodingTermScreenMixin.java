package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.items.PatternEncodingTermScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.menu.me.items.PatternEncodingTermMenu;
import cn.dancingsnow.neoecoae.api.crafting.EcoPatternEncodingTermMenuAccess;
import cn.dancingsnow.neoecoae.client.gui.UploadButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Adds the ECO Crafting System quick-upload button to AE2's {@link PatternEncodingTermScreen}
 * and reports its bounds to {@link #getExclusionZones()} so JEI/REI/EMI avoid overlapping it.
 */
@Mixin(PatternEncodingTermScreen.class)
public abstract class PatternEncodingTermScreenMixin<C extends PatternEncodingTermMenu> extends MEStorageScreen<C> {
    @Unique
    private @Nullable UploadButton neoecoae$uploadButton;

    protected PatternEncodingTermScreenMixin(
        C menu,
        Inventory playerInventory,
        Component title,
        ScreenStyle style
    ) {
        super(menu, playerInventory, title, style);
    }

    @Override
    public void init() {
        super.init();
        int left = this.leftPos + this.imageWidth;
        int top = this.topPos + this.imageHeight - 173;
        this.neoecoae$uploadButton = addRenderableWidget(new UploadButton(
            left,
            top,
            button -> ((EcoPatternEncodingTermMenuAccess) this.getMenu()).neoecoae$uploadPattern()
        ));
    }

    @Override
    public List<Rect2i> getExclusionZones() {
        List<Rect2i> zones = new ArrayList<>(super.getExclusionZones());
        UploadButton button = this.neoecoae$uploadButton;
        if (button != null && button.isTooltipAreaVisible()) {
            zones.add(new Rect2i(button.getX() - 1, button.getY(), 18, 21));
        }
        return zones;
    }
}
