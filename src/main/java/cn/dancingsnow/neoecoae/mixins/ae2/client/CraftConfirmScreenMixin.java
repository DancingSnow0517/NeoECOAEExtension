package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.CraftConfirmScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;
import cn.dancingsnow.neoecoae.api.client.ECOCraftingGraphClient;
import cn.dancingsnow.neoecoae.client.gui.crafting.ECOCraftConfirmScreen;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Unique;
import appeng.core.localization.GuiText;
import appeng.menu.me.crafting.CraftConfirmMenu;
import cn.dancingsnow.neoecoae.crafting.display.format.NEByteFormatter;
import cn.dancingsnow.neoecoae.api.me.menu.ECOCraftConfirmMenuMode;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import cn.dancingsnow.neoecoae.network.ECOForceCraftStartFlagC2SPacket;

/** Formats ECO CPU status in AE2's native confirmation screen. */
@Mixin(value = CraftConfirmScreen.class, priority = 1100)
public abstract class CraftConfirmScreenMixin extends AEBaseScreen<CraftConfirmMenu> {
    @Shadow private Button start;
    @Shadow private Button selectCPU;
    @Unique private IconButton neoecoae$graph;
    @Unique private net.minecraft.client.gui.components.Tooltip neoecoae$cpuTooltip;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void neoecoae$addGraphButton(CraftConfirmMenu menu, Inventory inventory, Component title,
            ScreenStyle style, CallbackInfo ci) {
        if (!ModList.get().isLoaded("thunderbolt")) return;
        neoecoae$graph = addToLeftToolbar(ECOCraftConfirmScreen.createGraphButton(
            () -> ECOCraftingGraphClient.openThunderboltGraph(this, menu)));
        neoecoae$graph.visible = false;
    }

    @Inject(method = "updateBeforeRender", at = @At("TAIL"))
    private void neoecoae$enableForceStart(CallbackInfo ci) {
        if (neoecoae$graph != null) neoecoae$graph.visible = ECOCraftingGraphClient.hasThunderboltGraph(getMenu());
        var plan = getMenu().getPlan();
        if (plan != null && plan.isSimulation() && net.minecraft.client.Minecraft.getInstance().hasShiftDown()) {
            start.active = !getMenu().hasNoCPU();
            start.setMessage(Component.translatable("gui.neoecoae.force_start"));
            selectCPU.active = true;
        } else {
            start.setMessage(GuiText.Start.text());
        }
        if ((Object) getMenu() instanceof ECOCraftConfirmMenuMode mode && !mode.neoecoae$cpuRejection().isEmpty()) {
            start.active = false;
            neoecoae$cpuTooltip = net.minecraft.client.gui.components.Tooltip.create(
                    Component.translatable(mode.neoecoae$cpuRejection())
            );
            start.setTooltip(neoecoae$cpuTooltip);
        } else if (neoecoae$cpuTooltip != null) {
            start.setTooltip(null);
            neoecoae$cpuTooltip = null;
        }
    }

    // Carry the intent and submission together, before EAEP sends its separate flag packet.
    // The server selects EAEP's implementation when installed, including from the ECO report screen.
    @Inject(method = "start", at = @At("HEAD"), cancellable = true, order = 500)
    private void neoecoae$submitWithForceIntent(CallbackInfo ci) {
        if (start.active) {
            var plan = getMenu().getPlan();
            ClientPacketDistributor.sendToServer(new ECOForceCraftStartFlagC2SPacket(getMenu().containerId,
                net.minecraft.client.Minecraft.getInstance().hasShiftDown() && plan != null && plan.isSimulation()));
        }
        ci.cancel();
    }

    protected CraftConfirmScreenMixin(CraftConfirmMenu menu,
                                      Inventory playerInventory,
                                      Component title,
                                      ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    @WrapOperation(
        method = "updateBeforeRender",
        at = @org.spongepowered.asm.mixin.injection.At(
            value = "INVOKE",
            target = "Lappeng/core/localization/GuiText;text([Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"
        )
    )
    private MutableComponent neoecoae$formatCpuStatus(
            GuiText text, Object[] args, Operation<MutableComponent> original) {
        if (!((Object) getMenu() instanceof ECOCraftConfirmMenuMode mode) || !mode.neoecoae$isSelectedCpuEco()
                || text != GuiText.ConfirmCraftCpuStatus || args.length < 2
                || !(args[0] instanceof Number storage)
                || !(args[1] instanceof Number coProcessors)) {
            return original.call(text, args);
        }

        return original.call(text, new Object[] {
            Component.literal(NEByteFormatter.formatCpuStorage(storage.longValue())),
            Component.literal(NEByteFormatter.formatCpuCoProcessors(coProcessors.longValue()))
        });
    }
}
