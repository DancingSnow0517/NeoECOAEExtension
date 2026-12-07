package cn.dancingsnow.neoecoae.mixins.ae2.menu;

import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.menu.AEBaseMenu;
import appeng.menu.implementations.PatternProviderMenu;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingMachineActions;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderActions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PatternProviderMenu.class)
public abstract class PatternProviderMenuMixin extends AEBaseMenu implements ECOProviderActions.MachineMenu {
    private PatternProviderMenuMixin() {
        super(null, 0, null, null);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/world/entity/player/Inventory;"
        + "Lappeng/helpers/patternprovider/PatternProviderLogicHost;)V", at = @At("TAIL"))
    private void neoecoae$registerMachineAction(CallbackInfo ci) {
        registerClientAction(ECOProviderActions.OPEN_ADJACENT_MACHINE, this::neoecoae$openAdjacentMachine);
    }

    @Override
    public void neoecoae$openAdjacentMachine() {
        if (isClientSide()) {
            sendClientAction(ECOProviderActions.OPEN_ADJACENT_MACHINE);
            return;
        }
        if (!(getPlayer() instanceof ServerPlayer player) || player.containerMenu != this || !stillValid(player)
                || !(getTarget() instanceof PatternProviderLogicHost host)) return;
        var targets = ECOProviderActions.adjacentMachines(host);
        for (var machine : ECOProviderActions.findMachines(targets, player.level())) {
            if (machine.openMachine(player)) return;
        }
        var machines = ECOProcessingMachineActions.find(player.getServer(), targets);
        for (var machine : machines) {
            if (machine.open(player) == null) return;
        }
        player.displayClientMessage(Component.translatable(machines.isEmpty() ? "gui.neoecoae.processing.no_machine"
            : ECOProcessingMachineActions.OPEN_UNAVAILABLE), true);
    }
}
