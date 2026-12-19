package cn.dancingsnow.neoecoae.gui.multiblock;

import cn.dancingsnow.neoecoae.gui.common.ElementRenderHooks;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.gui.common.AE2BackButton;
import cn.dancingsnow.neoecoae.gui.common.HostElements;
import cn.dancingsnow.neoecoae.gui.common.HostSideButtonBar;
import cn.dancingsnow.neoecoae.gui.json.NeoUiJsonContext;
import cn.dancingsnow.neoecoae.gui.json.NeoUiJsonLoader;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController.SwitchMode;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockPlacementPlan;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockPlacementService;
import cn.dancingsnow.neoecoae.multiblock.placement.RequiredItem;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockRotation;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.IBindable;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.IDataSource;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import cn.dancingsnow.neoecoae.gui.NEGuiColors;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import com.google.gson.JsonObject;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class MultiblockBuilderUI {
    private static final int CONFLICT_TOOLTIP_LIMIT = 8;
    private static final int MATERIAL_COUNT_ENOUGH_COLOR = NEGuiColors.textColor(0x55ff55);
    private static final int MATERIAL_COUNT_MISSING_COLOR = NEGuiColors.textColor(0xff5555);
    private static final int MATERIAL_COLUMNS = 5;
    private static final int MATERIAL_SLOT_COUNT = 24;

    // Reuse the existing border and flat fill for the original 36px controls and 100px status bar.
    private static final class Artwork extends UIElement implements ElementRenderHooks.Background {
        static { ElementRenderHooks.register(Artwork.class); }
        private static final IGuiTexture BACKGROUND = slice(0, 0, 176, 177);
        private static final IGuiTexture EDGE = slice(8, 167, 64, 1);
        private static final IGuiTexture FILL = slice(8, 168, 118, 1);
        private static final IGuiTexture STATUS_EDGE = slice(78, 150, 1, 18);
        private static final IGuiTexture STATUS_FILL = slice(79, 150, 46, 18);
        private static final IGuiTexture STATUS_RIGHT = slice(125, 150, 1, 18);

        private static IGuiTexture slice(int x, int y, int width, int height) {
            return SpriteTexture.of(NeoECOAE.id("textures/guis/multiblock_builder.png")).setSprite(x, y, width, height);
        }

        @Override
        public void drawBackgroundAdditional(IGUIContext ctx, Runnable drawParent) {
            if (!(ctx instanceof GUIContext context)) {
                return;
            }
            float x = getPositionX();
            float y = getPositionY();
            context.drawTexture(EDGE, x + 8, y + 144, 64, 1);
            context.drawTexture(FILL, x + 8, y + 145, 118, 23);
            context.drawTexture(STATUS_EDGE, x + 8, y + 150, 1, 18);
            context.drawTexture(STATUS_FILL, x + 9, y + 150, 98, 18);
            context.drawTexture(STATUS_RIGHT, x + 107, y + 150, 1, 18);
        }
    }

    private MultiblockBuilderUI() {
    }

    public record Config(
        Player player,
        IntSupplier selectedLength,
        BooleanSupplier mirrored,
        Consumer<Boolean> setMirrored,
        Runnable decreaseLength,
        Runnable increaseLength,
        Runnable build,
        BooleanSupplier formed,
        BooleanSupplier buildInProgress,
        Supplier<MultiBlockPlacementPlan> previewPlan,
        Supplier<MultiBlockDefinition> definition
    ) {
    }

    public static UIElement createFloatingPanel(Config config) {
        return createFloatingPanel(config, null);
    }

    public static UIElement createFloatingPanel(Config config, @Nullable MultiBlockBuildController controller) {
        NetworkSelector network = new NetworkSelector(config, controller);
        UIElement[] windowRef = new UIElement[1];
        UIElement window = NeoUiJsonLoader.load(NeoECOAE.id("screens/multiblock_builder"),
            new NeoUiJsonContext() {
                @Override
                public UIElement createCustom(JsonObject node) {
                    return switch (node.has("name") ? node.get("name").getAsString() : "") {
                        case "multiblock_window" -> new UIElement();
                        case "multiblock_close" -> new AE2BackButton();
                        case "multiblock_artwork" -> new Artwork();
                        case "multiblock_preview" -> createPreview(config, network);
                        case "multiblock_controls" -> createControlPanel(config);
                        case "multiblock_materials" -> new MaterialPanel(config);
                        case "multiblock_footer" -> createFooter(config, network);
                        default -> null;
                    };
                }

                @Override
                public void configure(JsonObject node, UIElement element) {
                    String name = node.has("name") ? node.get("name").getAsString() : "";
                    if ("multiblock_window".equals(name)) {
                        element.layout(layout -> layout.display(TaffyDisplay.NONE)
                            .paddingAll(0).gapAll(0));
                        element.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
                    } else if ("multiblock_artwork".equals(name)) {
                        element.style(style -> style.backgroundTexture(Artwork.BACKGROUND));
                    } else if ("multiblock_title_bar".equals(name)) {
                        element.layout(layout -> layout.paddingAll(0).gapAll(0));
                    } else if ("multiblock_title".equals(name) && element instanceof TextElement text) {
                        text.textStyle(MultiblockBuilderUI::darkTextStyle);
                    } else if ("multiblock_close".equals(name) && element instanceof Button close) {
                        close.layout(layout -> layout.paddingAll(0));
                        close.setOnClick(event -> windowRef[0].layout(layout -> layout.display(TaffyDisplay.NONE)));
                        close.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = new HoverTooltips(
                            List.of(Component.translatable("gui.neoecoae.multiblock.close_builder")),
                            null, null, null, null));
                    }
                }
            });
        windowRef[0] = window;
        window.selectId("multiblock-title-bar").findFirst()
            .ifPresent(titleBar -> WindowDragHelper.setDragMove(titleBar, window, null, null));
        return window;
    }

    public static UIElement createOpenButton(UIElement window) {
        return HostSideButtonBar.left(createInlineOpenButton(window));
    }

    public static Button createInlineOpenButton(UIElement window) {
        Button button = HostSideButtonBar.createButton();
        button.noText().addPostIcon(NETextures.MULTIBLOCK);
        button.setOnClick(event -> window.layout(layout -> layout.display(TaffyDisplay.FLEX)));
        button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = new HoverTooltips(
                List.of(Component.translatable("gui.neoecoae.multiblock.builder")),
                null,
                null,
                null
            , null));
        button.layout(layout -> layout.width(18).height(20));
        return button;
    }

    private static final class NetworkSelector extends UIElement {
        private final Label status = HostElements.absolute(new Label(), 11, 1, 94, 16);
        private SwitchMode selected = SwitchMode.UNSUPPORTED;
        private ItemStack material = ItemStack.EMPTY;

        private NetworkSelector(Config config, @Nullable MultiBlockBuildController controller) {
            if (controller == null) {
                setDisplay(false);
                return;
            }
            Button button = HostSideButtonBar.createButton().noText();
            UIElement icon = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
            button.addChild(icon);
            HostSideButtonBar.placeButton(button, 0, 0);
            button.setOnServerClick(event -> controller.cycleSwitch(config.player()));
            addChild(button);
            button.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                if (!material.isEmpty()) {
                    event.hoverTooltips = HoverTooltips.empty().append(material.getHoverName());
                }
            });
            Consumer<Integer> update = value -> {
                selected = SwitchMode.values()[value];
                boolean supported = selected != SwitchMode.UNSUPPORTED;
                setDisplay(supported);
                status.layout(layout -> layout.width(supported ? 76 : 94));
                if (!supported || !config.player().level().isClientSide()) {
                    return;
                }
                MultiBlockDefinition definition = MultiBlockBuildController.withSwitch(
                        config.definition().get(),
                        selected
                );
                // Read the same local slot used by the preview, before rotation or mirroring.
                material = definition == null
                        ? ItemStack.EMPTY
                        : definition.requirements(definition.getExpandMin()).stream()
                                .filter(block -> block.relativePos().equals(MultiBlockRotation.CONTROLLER_ANCHOR.east()))
                                .map(block -> block.requiredItem())
                                .findFirst().orElse(ItemStack.EMPTY);
                icon.style(style -> style.backgroundTexture(new ItemStackTexture(material)));
            };
            int initial = controller.switchMode().ordinal();
            update.accept(initial);
            addChild(new SyncReceiver<>(initial, update)
                .bind(DataBindingBuilder.intValS2C(() -> controller.switchMode().ordinal()).build()));
            bindEditable(button, () -> !config.buildInProgress().getAsBoolean());
        }
    }

    private static void bindEditable(UIElement element, BooleanSupplier editable) {
        element.setActive(editable.getAsBoolean());
        element.addChild(new SyncReceiver<>(
                editable.getAsBoolean(),
                value -> element.setActive(Boolean.TRUE.equals(value))
        )
            .bind(DataBindingBuilder.boolS2C(editable::getAsBoolean).build()));
    }

    private static UIElement createPreview(Config config, NetworkSelector network) {
        UIElement preview = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        // The server constructs the same menu bindings without linking a client renderer.
        if (config.player().level().isClientSide()) {
            MultiblockPreviewScene.attach(
                    preview,
                    () -> MultiBlockBuildController.withSwitch(config.definition().get(), network.selected),
                    config.selectedLength(),
                    config.mirrored()
            );
        }
        return preview;
    }

    private static UIElement createControlPanel(Config config) {
        UIElement panel = new UIElement().layout(layout -> layout.paddingAll(2).gapAll(2));
        UIElement length = new UIElement().setId("multiblock-length-row")
            .layout(layout -> layout.height(14).flexDirection(FlexDirection.ROW)
                .alignItems(AlignItems.CENTER).gapAll(1));
        length.addChildren(
            lengthButton("-", "gui.neoecoae.multiblock.decrease_length", config.decreaseLength()),
            syncedLabel(() -> Component.translatable("gui.neoecoae.multiblock.length",
                config.selectedLength().getAsInt()))
                .textStyle(MultiblockBuilderUI::compactCenteredTextStyle)
                .layout(layout -> layout.width(32).height(14)),
            lengthButton("+", "gui.neoecoae.multiblock.increase_length", config.increaseLength())
        );
        UIElement mirror = new UIElement().setId("multiblock-mirror-row")
            .layout(layout -> layout.height(14).flexDirection(FlexDirection.ROW)
                .alignItems(AlignItems.CENTER).gapAll(1));
        mirror.addChildren(
            new TextElement().setText(Component.translatable("gui.neoecoae.multiblock.mirror"))
                .textStyle(MultiblockBuilderUI::compactTextStyle)
                .layout(layout -> layout.width(24).height(14)),
            new ToggleSwitch(config.mirrored(), config.setMirrored(),
                "gui.neoecoae.multiblock.mirror.off.tooltip", "gui.neoecoae.multiblock.mirror.on.tooltip")
        );
        bindEditable(mirror, () -> !config.formed().getAsBoolean() && !config.buildInProgress().getAsBoolean());
        return panel.addChildren(length, mirror);
    }

    private static Button lengthButton(String text, String tooltip, Runnable action) {
        Button button = new Button().setText(text).setOnServerClick(event -> action.run());
        centerButtonText(button);
        button.layout(layout -> layout.width(12).height(14).paddingAll(0).flexShrink(0));
        return HostElements.tooltips(button, Component.translatable(tooltip));
    }

    private static final class MaterialPanel extends UIElement {
        private static final int VISIBLE_ROWS = 2;
        private final List<UIElement> rows = new ArrayList<>();
        private int firstRow;
        private int lastStartRow;

        private MaterialPanel(Config config) {
            for (int i = 0; i < MATERIAL_SLOT_COUNT; i++) {
                int column = i % MATERIAL_COLUMNS;
                if (column == 0) {
                    UIElement row = HostElements.absolute(new UIElement(), 0, 0, MATERIAL_COLUMNS * 18, 18);
                    rows.add(row);
                    addChild(row);
                }
                int index = i;
                RequiredItemSlot slot = new RequiredItemSlot(
                        () -> hasRequiredItem(config, index),
                        () -> getRequiredItem(config, index).count()
                );
                slot.setValue(getRequiredItemStack(config, index));
                slot.bind(DataBindingBuilder.itemStackS2C(() -> getRequiredItemStack(config, index)).build());
                rows.getLast().addChild(HostElements.absolute(slot, column * 18, 0, 18, 18));
            }
            int count = getRequiredItems(config).size();
            resetRows(count);
            addChild(new SyncReceiver<>(count, value -> resetRows(value == null ? 0 : value))
                .bind(DataBindingBuilder.intValS2C(() -> getRequiredItems(config).size()).build()));
            addEventListener(UIEvents.MOUSE_WHEEL, event -> {
                if (event.deltaY == 0 || lastStartRow == 0) {
                    return;
                }
                showRows(Math.clamp(firstRow + (event.deltaY > 0 ? -1 : 1), 0, lastStartRow));
                event.hasHandler = true;
                event.stopImmediatePropagation();
            }, true);
        }

        private void resetRows(int count) {
            int rowCount = Math.ceilDiv(Math.min(count, MATERIAL_SLOT_COUNT), MATERIAL_COLUMNS);
            lastStartRow = Math.max(0, rowCount - VISIBLE_ROWS);
            showRows(0);
        }

        private void showRows(int start) {
            firstRow = start;
            for (int i = 0; i < rows.size(); i++) {
                int relative = i - start;
                UIElement row = rows.get(i);
                boolean visible = relative >= 0 && relative < VISIBLE_ROWS;
                row.setDisplay(visible);
                if (visible) {
                    row.layout(layout -> layout.top(relative * 18));
                }
            }
        }
    }

    private static UIElement createFooter(Config config, NetworkSelector network) {
        UIElement footer = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        Component[] tooltip = {buildResultTooltip(config)};
        footer.addChild(new SyncReceiver<>(tooltip[0], value ->
            tooltip[0] = value == null ? Component.empty() : value)
            .bind(DataBindingBuilder.componentS2C(() -> buildResultTooltip(config)).build()));
        Label status = network.status;
        status.textStyle(MultiblockBuilderUI::compactTextStyle);
        status.addEventListener(UIEvents.HOVER_TOOLTIPS, event ->
            event.hoverTooltips = tooltipLines(tooltip[0]));
        Button build = new Button().setText(buildButtonKey(config.formed().getAsBoolean()), true)
            .setOnServerClick(event -> config.build().run());
        build.layout(layout -> layout.paddingAll(0));
        centerButtonText(build);
        build.addChild(new SyncReceiver<>(
                config.formed().getAsBoolean(),
                formed -> build.setText(buildButtonKey(Boolean.TRUE.equals(formed)), true)
        )
            .bind(DataBindingBuilder.boolS2C(config.formed()::getAsBoolean).build()));
        Consumer<Integer> updateStatus = value -> {
            BuildStatus current = BuildStatus.values()[value];
            status.setText(current.text());
            build.setActive(current.enabled);
        };
        int initial = buildStatus(config).ordinal();
        updateStatus.accept(initial);
        footer.addChild(new SyncReceiver<>(initial, updateStatus)
            .bind(DataBindingBuilder.intValS2C(() -> buildStatus(config).ordinal()).build()));
        build.addEventListener(UIEvents.HOVER_TOOLTIPS, event ->
            event.hoverTooltips = tooltipLines(tooltip[0]));
        footer.addChildren(
                status,
                HostElements.absolute(network, 91, -1, 16, 20),
                HostElements.absolute(build, 111, 0, 58, 18)
        );
        return footer;
    }

    private static String buildButtonKey(boolean formed) {
        return formed ? "gui.neoecoae.multiblock.extend" : "gui.neoecoae.multiblock.build";
    }

    private static Component buildResultTooltip(Config config) {
        return buildStatus(config).text().copy()
            .append("\n").append(Component.translatable("gui.neoecoae.multiblock.missing", getMissingBlockCount(config)))
            .append("\n").append(Component.translatable("gui.neoecoae.multiblock.reused", getReusedBlockCount(config)))
            .append("\n").append(
                    Component.translatable("gui.neoecoae.multiblock.required_items", getRequiredItemCount(config))
            )
            .append("\n").append(
                    Component.translatable("gui.neoecoae.multiblock.conflicts", getConflictBlockCount(config))
            )
            .append("\n").append(buildConflictTooltipComponent(getConflictPositions(config)));
    }

    private enum BuildStatus {
        BUSY("build_in_progress", false, 0x236f80),
        EXTEND_HINT("extend_hint", false, 0x3f3d52),
        UNAVAILABLE("no_definition", false, 0x913331),
        CONFLICT("conflicts_detected", true, 0x913331),
        MISSING("not_enough_items", true, 0x913331),
        COMPLETE("structure_ready", true, 0x205c35),
        READY("ready_to_build", true, 0x205c35),
        EXTEND("ready_to_extend", true, 0x205c35);

        private final String key;
        private final boolean enabled;
        private final int color;

        BuildStatus(String key, boolean enabled, int color) {
            this.key = key;
            this.enabled = enabled;
            this.color = color;
        }

        private Component text() {
            return Component.translatable("gui.neoecoae.multiblock.status." + key).withColor(color);
        }
    }

    private static BuildStatus buildStatus(Config config) {
        if (config.buildInProgress().getAsBoolean()) {
            return BuildStatus.BUSY;
        }
        boolean formed = config.formed().getAsBoolean();
        MultiBlockPlacementPlan plan = config.previewPlan().get();
        if (plan == null) {
            return formed ? BuildStatus.EXTEND_HINT : BuildStatus.UNAVAILABLE;
        }
        if (!plan.getConflictPositions().isEmpty()) {
            return BuildStatus.CONFLICT;
        }
        if (plan.getMissingBlocks().isEmpty()) {
            return formed ? BuildStatus.EXTEND_HINT : BuildStatus.COMPLETE;
        }
        if (!config.player().isCreative()
                && !MultiBlockPlacementService.hasRequiredItems(config.player(), plan.getRequiredItems())) {
            return BuildStatus.MISSING;
        }
        return formed ? BuildStatus.EXTEND : BuildStatus.READY;
    }

    private static int getMissingBlockCount(Config config) {
        MultiBlockPlacementPlan plan = config.previewPlan().get();
        return plan == null ? 0 : plan.getMissingBlocks().size();
    }

    private static int getConflictBlockCount(Config config) {
        return getConflictPositions(config).size();
    }

    private static int getReusedBlockCount(Config config) {
        MultiBlockPlacementPlan plan = config.previewPlan().get();
        return plan == null ? 0 : plan.getReusedBlockCount();
    }

    private static int getRequiredItemCount(Config config) {
        MultiBlockPlacementPlan plan = config.previewPlan().get();
        return plan == null ? 0 : plan.getRequiredItemCount();
    }

    private static RequiredItem getRequiredItem(Config config, int index) {
        List<RequiredItem> requiredItems = getRequiredItems(config);
        if (index < 0 || index >= requiredItems.size()) {
            return new RequiredItem(ItemStack.EMPTY, 0);
        }
        return requiredItems.get(index);
    }

    private static ItemStack getRequiredItemStack(Config config, int index) {
        return getRequiredItem(config, index).stack();
    }

    private static boolean hasRequiredItem(Config config, int index) {
        RequiredItem requiredItem = getRequiredItem(config, index);
        if (requiredItem.isEmpty() || config.player().isCreative()) {
            return true;
        }
        return MultiBlockPlacementService.countMatchingItems(config.player(), requiredItem.stack()) >= requiredItem.count();
    }

    private static List<RequiredItem> getRequiredItems(Config config) {
        MultiBlockPlacementPlan plan = config.previewPlan().get();
        return plan == null ? List.of() : plan.getRequiredItems();
    }

    private static List<BlockPos> getConflictPositions(Config config) {
        MultiBlockPlacementPlan plan = config.previewPlan().get();
        return plan == null ? List.of() : plan.getConflictPositions();
    }

    private static List<Component> buildConflictTooltip(List<BlockPos> positions) {
        List<Component> lines = new ArrayList<>();
        if (positions.isEmpty()) {
            lines.add(Component.translatable("gui.neoecoae.multiblock.no_conflicts"));
            return lines;
        }
        lines.add(Component.translatable("gui.neoecoae.multiblock.conflict_positions"));
        int limit = Math.min(CONFLICT_TOOLTIP_LIMIT, positions.size());
        for (int i = 0; i < limit; i++) {
            BlockPos pos = positions.get(i);
            lines.add(Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()));
        }
        if (positions.size() > limit) {
            lines.add(Component.translatable("gui.neoecoae.multiblock.more_conflicts", positions.size() - limit));
        }
        return lines;
    }

    private static Component buildConflictTooltipComponent(List<BlockPos> positions) {
        List<Component> lines = buildConflictTooltip(positions);
        var result = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                result.append("\n");
            }
            result.append(lines.get(i));
        }
        return result;
    }

    private static Label syncedLabel(Supplier<Component> text) {
        Label label = new Label();
        label.setText(text.get());
        label.bind(DataBindingBuilder.componentS2C(text).build());
        return label;
    }

    private static void darkTextStyle(TextElement.TextStyle style) {
        style.adaptiveHeight(false).adaptiveWidth(false).fontSize(7)
            .textWrap(TextWrap.HOVER_ROLL).textAlignVertical(Vertical.CENTER)
            .textColor(NEGuiColors.textColor(0x3f3d52)).textShadow(false);
    }

    private static void centeredTextStyle(TextElement.TextStyle style) {
        darkTextStyle(style);
        style.textAlignHorizontal(Horizontal.CENTER);
    }

    /** Fixed-width control and status labels; size 7 overflows their slots. */
    private static void compactTextStyle(TextElement.TextStyle style) {
        darkTextStyle(style);
        style.fontSize(6);
    }

    private static void compactCenteredTextStyle(TextElement.TextStyle style) {
        centeredTextStyle(style);
        style.fontSize(6);
    }

    /** Button text is a non-adaptive child of a row; stretch it so CENTER aligns against the full button. */
    private static void centerButtonText(Button button) {
        button.textStyle(MultiblockBuilderUI::centeredTextStyle);
        button.text.layout(layout -> layout.flexGrow(1).marginHorizontal(0));
    }

    /** The synced tooltip uses '\n' separators; a single tooltip line would render them as glyphs. */
    private static HoverTooltips tooltipLines(Component tooltip) {
        List<Object> lines = new ArrayList<>();
        for (String line : tooltip.getString().split("\n")) {
            lines.add(Component.literal(line));
        }
        return new HoverTooltips(lines, null, null, null, null);
    }

    /** AE2 terminal-settings style on/off switch (guis/checkbox.png, 22x12). */
    private static final class ToggleSwitch extends Button implements IBindable<Boolean> {
        private boolean syncedSelected;

        private ToggleSwitch(
            BooleanSupplier selected,
            Consumer<Boolean> setSelected,
            String offTooltipKey,
            String onTooltipKey
        ) {
            this.syncedSelected = selected.getAsBoolean();
            noText();
            layout(layout -> layout.width(22).height(12).paddingAll(0).flexShrink(0));
            setOnServerClick(event -> setSelected.accept(!selected.getAsBoolean()));
            addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = new HoverTooltips(
                List.of(Component.translatable(syncedSelected ? onTooltipKey : offTooltipKey)),
                null, null, null, null));
            bind(DataBindingBuilder.boolS2C(selected::getAsBoolean).build());
            refreshTextures();
        }

        private void refreshTextures() {
            buttonStyle(style -> style
                .baseTexture(syncedSelected ? NETextures.SWITCH_ON : NETextures.SWITCH_OFF)
                .hoverTexture(syncedSelected ? NETextures.SWITCH_ON_HOVER : NETextures.SWITCH_OFF_HOVER)
                .pressedTexture(syncedSelected ? NETextures.SWITCH_ON_HOVER : NETextures.SWITCH_OFF_HOVER));
        }

        @Override
        public Boolean getValue() {
            return syncedSelected;
        }

        @Override
        public IDataSource<Boolean> setValue(@Nullable Boolean value) {
            syncedSelected = Boolean.TRUE.equals(value);
            refreshTextures();
            return this;
        }
    }

    private static final class RequiredItemSlot extends ItemSlot {
        private boolean syncedHasRequiredItem;
        private int syncedCount;

        private RequiredItemSlot(BooleanSupplier hasRequiredItem, IntSupplier count) {
            syncedHasRequiredItem = hasRequiredItem.getAsBoolean();
            syncedCount = count.getAsInt();
            getStyle().backgroundTexture(IGuiTexture.EMPTY);
            layout(layout -> layout.paddingAll(1).flexShrink(0));
            slotStyle(style -> style.slotOverlay(IGuiTexture.EMPTY));
            addChild(new SyncReceiver<>(syncedHasRequiredItem, value -> syncedHasRequiredItem = Boolean.TRUE.equals(value))
                .bind(DataBindingBuilder.boolS2C(hasRequiredItem::getAsBoolean).build()));
            addChild(new SyncReceiver<>(syncedCount, value -> syncedCount = value == null ? 0 : value)
                .bind(DataBindingBuilder.intValS2C(count::getAsInt).build()));
            addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                ItemStack stack = getValue();
                if (stack.isEmpty()) {
                    return;
                }
                Component state = syncedHasRequiredItem
                    ? Component.translatable("gui.neoecoae.multiblock.material_enough")
                    : Component.translatable("gui.neoecoae.multiblock.material_missing");
                event.hoverTooltips = new HoverTooltips(
                    List.of(stack.getHoverName(),
                        Component.translatable("gui.neoecoae.multiblock.item_required", syncedCount), state),
                    null, null, null
                , null);
            });
        }

        @Override
        protected void drawItemStack(IGUIContext ctx, ItemStack itemStack) {
            if (itemStack.isEmpty() || !(ctx instanceof GUIContext guiContext)) {
                return;
            }
            DrawerHelperClient.drawItemStack(guiContext, itemStack.copyWithCount(1), 0, 0, -1);
            int color = syncedHasRequiredItem ? MATERIAL_COUNT_ENOUGH_COLOR : MATERIAL_COUNT_MISSING_COLOR;
            // 26.1 GUI render state is layered by submission order; no z translate needed.
            DrawerHelperClient.drawStringFixedCorner(guiContext, String.valueOf(syncedCount), 17, 17, color, true, 0.8f);
        }
    }

    private static final class SyncReceiver<T> extends UIElement implements IBindable<T> {
        private T value;
        private final Consumer<T> consumer;

        private SyncReceiver(T value, Consumer<T> consumer) {
            this.value = value;
            this.consumer = consumer;
            layout(layout -> layout.width(0).height(0));
        }

        @Override
        public T getValue() {
            return value;
        }

        @Override
        public IDataSource<T> setValue(@Nullable T value) {
            this.value = value;
            consumer.accept(value);
            return this;
        }
    }
}
