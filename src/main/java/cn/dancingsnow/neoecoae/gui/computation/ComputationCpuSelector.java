package cn.dancingsnow.neoecoae.gui.computation;

import appeng.client.api.AEKeyRendering;
import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.crafting.ICraftingCPU;
import cn.dancingsnow.neoecoae.gui.theme.ECOIcon;
import appeng.client.gui.widgets.Scrollbar;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.gui.crafting.CraftingListCard;
import cn.dancingsnow.neoecoae.crafting.execution.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.crafting.display.format.NEByteFormatter;
import cn.dancingsnow.neoecoae.gui.common.GuiDraw;
import cn.dancingsnow.neoecoae.gui.common.HostText;
import cn.dancingsnow.neoecoae.gui.common.HostProgressAnimation;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import net.minecraft.client.renderer.RenderPipelines;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** CPU list sidebar; only the visible page and the selected CPU cross the menu boundary. */
final class ComputationCpuSelector extends BindableValue<CompoundTag> {
    static final int WIDTH = 90, HEIGHT = 164, ROWS = 6;
    private static final int LIST_X = 8, LIST_Y = 19, ROW_WIDTH = 67, ROW_HEIGHT = 22, ROW_STRIDE = 23;
    private static final int TRACK_X = 78, TRACK_Y = 19, TRACK_HEIGHT = 137;
    private static final IGuiTexture BACKGROUND = sprite(0, 0, WIDTH, HEIGHT);
    private static final IGuiTexture NORMAL = sprite(100, 0, ROW_WIDTH, ROW_HEIGHT);
    private static final IGuiTexture SELECTED = sprite(100, 22, ROW_WIDTH, ROW_HEIGHT);

    private final ComputationControllerUI.Config config;
    private final IntConsumer openDetails;
    private final BindableValue<Integer> selectionRequest = new BindableValue<>(-1);
    private final BindableValue<CompoundTag> scrollRequest = new BindableValue<>(new CompoundTag());
    private final ComputationScrollbar scrollbar;
    private final HostProgressAnimation opening = new HostProgressAnimation();
    private List<ComputationCpuEntry> page = List.of();
    private int selectedSerial = -1, total, offset, pageOffset;
    private boolean scrollPending;
    private long scrollSequence;

    ComputationCpuSelector(ComputationControllerUI.Config config, IntConsumer openDetails,
            CpuSelectionState.Identities<ICraftingCPU> identities) {
        super(new CompoundTag());
        this.config = config;
        this.openDetails = openDetails;
        layout(layout -> layout.width(WIDTH).height(HEIGHT).paddingAll(0));
        style(style -> style.backgroundTexture(BACKGROUND));
        setOverflowVisible(true);
        ServerState server = new ServerState(config, identities);
        bind(DataBindingBuilder.create(server::snapshot, ignored -> {})
            .syncType(CompoundTag.class).c2sStrategy(SyncStrategy.NONE).build());
        selectionRequest.bind(DataBindingBuilder.intValC2S(server::select).build());
        scrollRequest.bind(DataBindingBuilder.<CompoundTag>create(CompoundTag::new, server::scroll)
            .syncType(CompoundTag.class).s2cStrategy(SyncStrategy.NONE).build());
        selectionRequest.setDisplay(false);
        scrollRequest.setDisplay(false);
        addChildren(selectionRequest, scrollRequest);
        for (int row = 0; row < ROWS; row++) addChild(rowHitbox(row));

        scrollbar = new ComputationScrollbar(this, TRACK_X, TRACK_Y, TRACK_HEIGHT, Scrollbar.SMALL, ComputationScrollbar.SMALL_WIDTH, this::scrollTo);
        addChild(scrollbar);
        addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            if (event.x < getPositionX() + LIST_X || event.x >= getPositionX() + TRACK_X + ComputationScrollbar.SMALL_WIDTH
                || event.y < getPositionY() + LIST_Y || event.y >= getPositionY() + LIST_Y + ROWS * ROW_STRIDE) return;
            scrollTo(offset + (event.deltaY < 0 ? 2 : -2));
            event.stopImmediatePropagation();
        }, true);
    }

    @Override
    protected void onRemoved() {
        super.onRemoved();
        opening.reset();
    }

    @Override
    public ComputationCpuSelector setValue(CompoundTag value, boolean notify) {
        super.setValue(value, notify);
        if (value == null || !value.contains("total")) return this;
        total = value.getIntOr("total", 0);
        offset = Math.clamp(offset, 0, Math.max(0, total - ROWS));
        selectedSerial = value.getIntOr("selectedSerial", 0);
        int receivedOffset = value.getIntOr("offset", 0);
        if (!scrollPending || value.getLongOr("scrollSequence", 0L) == scrollSequence) {
            offset = pageOffset = receivedOffset;
            page = value.getListOrEmpty("page").stream()
                .map(tag -> ComputationCpuEntry.read((CompoundTag) tag, config.registries())).toList();
            scrollPending = false;
            scrollRequest.setValue(scrollTag(scrollSequence, offset), false);
        }
        scrollbar.update(offset, total - ROWS, ROWS / 3);
        selectionRequest.setValue(selectedSerial, false);
        return this;
    }

    private UIElement rowHitbox(int row) {
        UIElement hitbox = hitbox(LIST_X, LIST_Y + row * ROW_STRIDE, ROW_WIDTH, ROW_HEIGHT);
        hitbox.setId("computation-cpu-row-" + row);
        hitbox.addEventListener(UIEvents.MOUSE_DOWN, event -> event.stopImmediatePropagation());
        hitbox.addEventListener(UIEvents.MOUSE_UP, event -> {
            if (event.button != 0) return;
            ComputationCpuEntry entry = rowEntry(row);
            if (entry == null) return;
            if (entry.serial() == selectedSerial) {
                openDetails.accept(entry.serial());
            } else {
                selectedSerial = entry.serial();
                selectionRequest.setValue(entry.serial());
            }
            event.stopImmediatePropagation();
        });
        hitbox.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            ComputationCpuEntry entry = rowEntry(row);
            if (entry != null) event.hoverTooltips = CraftingListCard.hover(ComputationCards.cpu(entry));
        });
        return hitbox;
    }

    private ComputationCpuEntry rowEntry(int row) {
        return pageOffset == offset && row < page.size() ? page.get(row) : null;
    }

    private void scrollTo(int requested) {
        int next = Math.clamp(requested, 0, Math.max(0, total - ROWS));
        if (next == offset) return;
        offset = next;
        scrollPending = true;
        scrollbar.update(offset, total - ROWS, ROWS / 3);
        scrollRequest.setValue(scrollTag(++scrollSequence, offset));
    }

    private static CompoundTag scrollTag(long sequence, int offset) {
        var tag = new CompoundTag();
        tag.putLong("sequence", sequence);
        tag.putInt("offset", offset);
        return tag;
    }

    @Override
    public void drawBackgroundAdditional(IGUIContext ctx) {
        if (!(ctx instanceof GUIContext context)) return;
        // Leave drawContents to LDLib2 so inventory, toolbar and floating windows are drawn too.
        Font font = Minecraft.getInstance().font;
        float x = getPositionX(), y = getPositionY();
        var heading = GuiText.CPUs.text().append(" (" + total + ")");
        GuiDraw.hostText(context.graphics, heading, x + 8, y + 6, 70, 0x3F3D52, Horizontal.LEFT);
        for (int row = 0; row < ROWS; row++) {
            // Retain the last complete page until the requested page arrives.
            ComputationCpuEntry entry = row < page.size() ? page.get(row) : null;
            if (entry != null) drawRow(context, font, entry, x + LIST_X, y + LIST_Y + row * ROW_STRIDE);
        }
    }

    private void drawRow(GUIContext context, Font font, ComputationCpuEntry entry, float x, float y) {
        drawCpuRow(context, font, entry, x, y, entry.serial() == selectedSerial, NORMAL, SELECTED,
            opening.value(entry.progress()));
    }

    static void drawCpuRow(GUIContext context, Font font, ComputationCpuEntry entry, float x, float y,
            boolean chosen, IGuiTexture normal, IGuiTexture selected, float progress) {
        context.drawTexture(chosen ? selected : normal, x, y, ROW_WIDTH, ROW_HEIGHT);
        int color = 0x413F54;
        boolean busy = entry.output() != null && !entry.status().equals("idle");
        boolean restricted = !busy && entry.mode() != CpuSelectionMode.ANY;
        int nameWidth = entry.overlay() == null ? 62 : 50;
        if (restricted) {
            var mode = entry.mode() == CpuSelectionMode.PLAYER_ONLY ? ECOIcon.S_TERMINAL : ECOIcon.S_MACHINE;
            icon(context, mode, x + nameWidth - 7, y);
            nameWidth -= 12;
        }
        GuiDraw.hostText(context.graphics, name(entry), x + 3, y + 2, nameWidth, color, Horizontal.LEFT);
        if (entry.overlay() != null) {
            context.graphics.blit(RenderPipelines.GUI_TEXTURED, entry.overlay(), Math.round(x + 55), Math.round(y),
                0, 0, 10, 10, 10, 10);
        }
        if (busy) {
            icon(context, ECOIcon.S_CRAFT, x + 2, y + 10);
            var amount = Component.literal(entry.amount(entry.requested(), false));
            GuiDraw.hostText(context.graphics, amount, x + 14, y + 12, 39, color, Horizontal.LEFT);
            key(context, entry, x + 55, y + 10, 0.625F);
            context.graphics.fill(Math.round(x + 1), Math.round(y + 20), Math.round(x + 1 + progress * 66), Math.round(y + 21),
                chosen ? 0xFF7DA9D2 : 0xFFACE9FF);
            return;
        }

        int storageX = 1;
        if (entry.parallel() > 0) {
            icon(context, ECOIcon.S_PROCESSOR, x + 1, y + 10);
            String parallel = GuiDraw.hostValue(
                    font, 20, HostText.ae2Amount(entry.parallel()),
                    DisplayNumbers.compact(entry.parallel(), 1), DisplayNumbers.compact(entry.parallel(), 0)
            );
            GuiDraw.hostText(context.graphics, Component.literal(parallel), x + 12, y + 12, 20, color, Horizontal.LEFT);
            storageX = 32;
        }
        icon(context, ECOIcon.S_STORAGE, x + storageX, y + 10);
        int width = ROW_WIDTH - storageX - 11;
        String storage = GuiDraw.hostValue(font, width, NEByteFormatter.cpuStorageCandidates(entry.storage()));
        GuiDraw.hostText(
                context.graphics, Component.literal(storage),
                x + storageX + 11, y + 12, width, color, Horizontal.LEFT
        );
    }

    static void fittedText(GUIContext context, Font font, String value, float x, float y, int width, float scale, int color) {
        float fittedScale = Math.min(scale, width / (float) Math.max(1, font.width(value)));
        context.graphics.pose().pushMatrix();
        context.graphics.pose().translate(x, y + (scale - fittedScale) * font.lineHeight / 2);
        context.graphics.pose().scale(fittedScale, fittedScale);
        context.graphics.text(font, value, 0, 0, 0xFF000000 | color, false);
        context.graphics.pose().popMatrix();
    }

    private static void key(GUIContext context, ComputationCpuEntry entry, float x, float y, float scale) {
        context.graphics.pose().pushMatrix();
        context.graphics.pose().translate(x, y);
        context.graphics.pose().scale(scale, scale);
        AEKeyRendering.drawInGui(Minecraft.getInstance(), context.graphics, 0, 0, entry.output());
        context.graphics.pose().popMatrix();
    }

    private static void icon(GUIContext context, ECOIcon icon, float x, float y) {
        context.graphics.pose().pushMatrix();
        context.graphics.pose().translate(x, y);
        icon.blit(context.graphics, 0, 0);
        context.graphics.pose().popMatrix();
    }

    static Component name(ComputationCpuEntry entry) {
        return entry.name().isEmpty() ? GuiText.CPUs.text().append(" #" + entry.serial()) : Component.literal(entry.name());
    }

    static Component status(ComputationCpuEntry entry) {
        return Component.translatable("gui.neoecoae.cpu.status." + entry.status());
    }

    private static IGuiTexture sprite(int x, int y, int width, int height) {
        return SpriteTexture.of(Identifier.fromNamespaceAndPath("neoecoae", "textures/guis/cpu_selector.png")).setSprite(x, y, width, height);
    }

    private static UIElement hitbox(int x, int y, int width, int height) {
        return new UIElement().layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(x).top(y).width(width).height(height));
    }

    private static final class ServerState {
        private final ComputationControllerUI.Config config;
        private final CpuSelectionState<ICraftingCPU> selection;
        private CompoundTag cached;
        private long sampledTick = Long.MIN_VALUE, revision, scrollSequence;

        private ServerState(ComputationControllerUI.Config config, CpuSelectionState.Identities<ICraftingCPU> identities) {
            this.config = config;
            selection = new CpuSelectionState<>(ROWS, identities);
        }
        private void refresh() {
            selection.update(config.cpus().get(), ICraftingCPU::isBusy,
                cpu -> cpu.getName() == null ? null : cpu.getName().getString());
        }
        private void select(int serial) {
            if (!config.canInteract().getAsBoolean()) return;
            refresh();
            selection.select(serial);
            cached = null;
            revision++;
        }
        private void scroll(CompoundTag request) {
            if (!config.canInteract().getAsBoolean()) return;
            refresh();
            selection.scroll(request.getIntOr("offset", 0));
            scrollSequence = request.getLongOr("sequence", 0L);
            cached = null;
            revision++;
        }
        private CompoundTag snapshot() {
            long tick = config.gameTime().getAsLong();
            if (cached != null && tick >= sampledTick && tick - sampledTick < 5) return cached;
            sampledTick = tick;
            refresh();
            CompoundTag tag = new CompoundTag();
            tag.putLong("revision", revision);
            tag.putInt("total", selection.size());
            tag.putInt("offset", selection.offset());
            tag.putLong("scrollSequence", scrollSequence);
            tag.putInt("selectedSerial", selection.selectedSerial());
            var registries = config.registries();
            ListTag page = new ListTag();
            for (ICraftingCPU cpu : selection.page()) page.add(ComputationCpuEntry.sample(cpu, selection.serial(cpu)).write(registries));
            tag.put("page", page);
            return cached = tag;
        }
    }
}
