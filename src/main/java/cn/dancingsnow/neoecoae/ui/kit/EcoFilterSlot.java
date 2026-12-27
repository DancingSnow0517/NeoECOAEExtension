package cn.dancingsnow.neoecoae.ui.kit;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.behaviors.EmptyingAction;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.lowdragmc.lowdraglib2.gui.slot.LocalSlot;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jspecify.annotations.Nullable;

/**
 * Reusable phantom {@link AEKey} filter/mark slot component styled exclusively through {@code eco.lss}.
 *
 * <p>Wraps non-item keys with {@code amount = 0L} ({@link GenericStack#wrapInItemStack(AEKey, long)})
 * so AE2 renders the resource sprite cleanly with zero count/volume overlay text (matching AE2's Cell
 * Workbench). Supports both generic any-key slots (left-click marks item, right-click marks contained
 * fluid/type, empty hand clears) and fluid-only slots (e.g., Smart Cooling coolant filter), plus XEI
 * phantom drag-and-drop.
 */
public final class EcoFilterSlot {
    /** Marker CSS class inspected by {@code NeoECOAEClient} to draw AE2's carried-container emptying tooltip. */
    public static final String EMPTYING_TOOLTIP_CLASS = "eco-emptying-tooltip";

    private final ItemSlot slot;
    private final Supplier<@Nullable AEKey> getter;
    private final @Nullable UIElement emptyOverlay;
    private boolean applyingVisual = false;

    private EcoFilterSlot(
        ItemSlot slot,
        Supplier<@Nullable AEKey> getter,
        @Nullable UIElement emptyOverlay
    ) {
        this.slot = slot;
        this.getter = getter;
        this.emptyOverlay = emptyOverlay;
    }

    /**
     * Creates an AE2 Cell Workbench-style generic {@link AEKey} mark slot:
     * <ul>
     *   <li>Empty cursor: left- or right-click clears the slot.</li>
     *   <li>Carried item: left-click marks the item itself (or unwrapped {@link GenericStack});
     *       right-click marks its contained fluid/type (or clears if none).</li>
     *   <li>Client XEI phantom drag-and-drop supported automatically.</li>
     * </ul>
     */
    public static EcoFilterSlot anyKey(
        Player player,
        Supplier<@Nullable AEKey> getter,
        Consumer<@Nullable AEKey> setter,
        BooleanSupplier canEdit
    ) {
        return create(player, getter, setter, canEdit, key -> true, false, "eco-filter-slot", null, null);
    }

    /**
     * Creates a fluid-only phantom mark slot (e.g., Smart Cooling coolant filter):
     * <ul>
     *   <li>Left-click with a fluid container or wrapped fluid marks the fluid; empty hand clears.</li>
     *   <li>Right-click clears the slot.</li>
     *   <li>Client XEI phantom drag-and-drop extracts the fluid from dropped stacks/containers.</li>
     * </ul>
     */
    public static EcoFilterSlot fluidOnly(
        @Nullable Player player,
        Supplier<@Nullable AEFluidKey> getter,
        Consumer<@Nullable AEFluidKey> setter,
        BooleanSupplier canEdit,
        String slotCssClass,
        @Nullable UIElement emptyOverlay,
        @Nullable Supplier<@Nullable HoverTooltips> customTooltip
    ) {
        return create(
            player,
            getter::get,
            key -> setter.accept(key instanceof AEFluidKey fk ? fk : null),
            canEdit,
            key -> key instanceof AEFluidKey,
            true,
            slotCssClass,
            emptyOverlay,
            customTooltip
        );
    }

    private static EcoFilterSlot create(
        @Nullable Player player,
        Supplier<@Nullable AEKey> getter,
        Consumer<@Nullable AEKey> setter,
        BooleanSupplier canEdit,
        Predicate<AEKey> keyFilter,
        boolean fluidOnly,
        String slotCssClass,
        @Nullable UIElement emptyOverlay,
        @Nullable Supplier<@Nullable HoverTooltips> customTooltip
    ) {
        ItemSlot slot = new ItemSlot(new PhantomLocalSlot());
        if (!slotCssClass.isEmpty()) {
            slot.addClass(slotCssClass);
        }
        if (!fluidOnly) {
            slot.addClass(EMPTYING_TOOLTIP_CLASS);
        }
        slot.layout(l -> l.width(18).height(18));
        if (emptyOverlay != null) {
            emptyOverlay.setAllowHitTest(false);
            slot.addChild(emptyOverlay);
        }

        EcoFilterSlot handle = new EcoFilterSlot(slot, getter, emptyOverlay);

        if (player != null) {
            RPCEmitter clickRpc = slot.addRPCEvent(RPCEventBuilder.simple(Integer.class, button -> {
                if (button == null || !canEdit.getAsBoolean()) {
                    return;
                }
                ItemStack carried = player.containerMenu.getCarried();
                if (carried.isEmpty()) {
                    setter.accept(null);
                    return;
                }
                if (fluidOnly) {
                    if (button == 1) {
                        setter.accept(null);
                        return;
                    }
                    AEKey sampled = sampleFluid(carried, player);
                    if (sampled != null && keyFilter.test(sampled)) {
                        setter.accept(sampled);
                    } else {
                        setter.accept(null);
                    }
                    return;
                }
                if (button == 0) {
                    AEKey sampled = sampleItemOrWrapped(carried);
                    if (sampled != null && keyFilter.test(sampled)) {
                        setter.accept(sampled);
                    }
                } else if (button == 1) {
                    EmptyingAction emptying = resolveEmptyingAction(carried, player);
                    AEKey contained = emptying != null ? emptying.what() : null;
                    setter.accept(contained != null && keyFilter.test(contained) ? contained : null);
                }
            }));

            RPCEmitter dropRpc = slot.addRPCEvent(RPCEventBuilder.simple(ItemStack.class, dropped -> {
                if (!canEdit.getAsBoolean()) {
                    return;
                }
                if (dropped == null || dropped.isEmpty()) {
                    setter.accept(null);
                    return;
                }
                AEKey sampled = fluidOnly ? sampleFluid(dropped, null) : sampleItemOrWrapped(dropped);
                if (sampled != null && keyFilter.test(sampled)) {
                    setter.accept(sampled);
                }
            }));

            slot.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                if (e.button == 0 || e.button == 1) {
                    clickRpc.send(e.button);
                    e.hasHandler = true;
                    e.stopImmediatePropagation();
                }
            });

            if (player.level().isClientSide()) {
                slot.xeiPhantom();
                slot.registerValueListener(dropped -> {
                    if (!handle.applyingVisual) {
                        dropRpc.send(dropped == null ? ItemStack.EMPTY : dropped.copy());
                    }
                });
            }
        }

        slot.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
            if (customTooltip != null) {
                HoverTooltips custom = customTooltip.get();
                if (custom != null) {
                    e.hoverTooltips = custom;
                }
                return;
            }
            AEKey key = getter.get();
            if (key != null) {
                e.hoverTooltips = HoverTooltips.create(
                    key.getDisplayName().copy().withStyle(ChatFormatting.WHITE)
                );
            }
        });

        handle.refresh();
        return handle;
    }

    public ItemSlot element() {
        return slot;
    }

    public void refresh() {
        AEKey key = getter.get();
        ItemStack display = toDisplayStack(key);
        applyingVisual = true;
        try {
            if (!ItemStack.matches(slot.getValue(), display)) {
                slot.setValue(display, false);
            }
        } finally {
            applyingVisual = false;
        }
        if (emptyOverlay != null) {
            emptyOverlay.layout(l -> l.display(key == null ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
        }
    }

    /**
     * Converts a marked {@link AEKey} into its display {@link ItemStack}. Non-item keys use
     * {@code amount = 0L} so AE2 renders the resource sprite without a {@code .001} volume overlay.
     */
    public static ItemStack toDisplayStack(@Nullable AEKey key) {
        if (key == null) {
            return ItemStack.EMPTY;
        }
        if (key instanceof AEItemKey itemKey) {
            return itemKey.toStack(1);
        }
        return GenericStack.wrapInItemStack(key, 0L);
    }

    public static @Nullable AEKey sampleItemOrWrapped(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        GenericStack unwrapped = GenericStack.unwrapItemStack(stack);
        if (unwrapped != null) {
            return unwrapped.what();
        }
        return AEItemKey.of(stack);
    }

    public static @Nullable AEFluidKey sampleFluid(ItemStack stack, @Nullable Player player) {
        if (stack.isEmpty()) {
            return null;
        }
        GenericStack unwrapped = GenericStack.unwrapItemStack(stack);
        if (unwrapped != null) {
            return unwrapped.what() instanceof AEFluidKey fk ? fk : null;
        }
        EmptyingAction emptying = resolveEmptyingAction(stack, player);
        return emptying != null && emptying.what() instanceof AEFluidKey fk ? fk : null;
    }

    public static @Nullable EmptyingAction resolveEmptyingAction(ItemStack carried, @Nullable Player player) {
        if (carried.isEmpty() || GenericStack.isWrapped(carried)) {
            return null;
        }
        EmptyingAction strategyAction = ContainerItemStrategies.getEmptyingAction(carried);
        if (strategyAction != null) {
            return strategyAction;
        }
        // Fallback via NeoForge 26.4 Capabilities.Fluid.ITEM so fluid buckets/tanks always work on right-click.
        var fluidCap = player != null
            ? ItemAccess.forPlayerCursor(player, player.containerMenu).getCapability(Capabilities.Fluid.ITEM)
            : null;
        if (fluidCap == null) {
            fluidCap = ItemAccess.forStack(carried).getCapability(Capabilities.Fluid.ITEM);
        }
        if (fluidCap != null && fluidCap.size() > 0) {
            FluidResource resource = fluidCap.getResource(0);
            if (!resource.isEmpty()) {
                AEFluidKey fluidKey = AEFluidKey.of(resource);
                return new EmptyingAction(fluidKey.getDisplayName(), fluidKey, fluidCap.getAmountAsLong(0));
            }
        }
        if (carried.getItem() instanceof BucketItem bucket && bucket.getContent() != Fluids.EMPTY) {
            AEFluidKey fluidKey = AEFluidKey.of(bucket.getContent());
            return new EmptyingAction(fluidKey.getDisplayName(), fluidKey, AEFluidKey.AMOUNT_BUCKET);
        }
        return null;
    }

    private static final class PhantomLocalSlot extends LocalSlot {
        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public int getMaxStackSize() {
            return 0;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return 0;
        }

        @Override
        public ItemStack remove(int amount) {
            return ItemStack.EMPTY;
        }
    }
}
