package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.core.network.clientbound.CraftingStatusPacket;
import appeng.menu.AEBaseMenu;
import appeng.menu.me.common.IncrementalUpdateHelper;
import appeng.menu.me.crafting.CraftingCPUMenu;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpuLogic;
import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.function.Consumer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows AE2's native {@link CraftingCPUMenu} (and {@code CraftingStatusMenu}) to monitor,
 * suspend/resume, and cancel {@link EcoCraftingCpu} jobs directly.
 */
@Mixin(CraftingCPUMenu.class)
public abstract class CraftingCPUMenuMixin extends AEBaseMenu {
    @Final
    @Shadow
    private IncrementalUpdateHelper incrementalUpdateHelper;

    @Final
    @Shadow
    private Consumer<AEKey> cpuChangeListener;

    @Shadow
    public CpuSelectionMode schedulingMode;

    @Shadow
    public boolean cantStoreItems;

    @Unique
    private @Nullable EcoCraftingCpu neoecoae$ecoCpu;

    protected CraftingCPUMenuMixin(MenuType<?> menuType, int id, Inventory playerInventory, Object host) {
        super(menuType, id, playerInventory, host);
    }

    @WrapMethod(method = "setCPU")
    private void neoecoae$onSetCpu(@Nullable ICraftingCPU c, Operation<Void> original) {
        boolean leavingEco = this.neoecoae$ecoCpu != null;
        if (leavingEco) {
            this.neoecoae$ecoCpu.logic().removeListener(this.cpuChangeListener);
            this.neoecoae$ecoCpu = null;
        }

        original.call(c);

        if (c instanceof EcoCraftingCpu ecoCpu) {
            this.incrementalUpdateHelper.reset();
            this.neoecoae$ecoCpu = ecoCpu;
            KeyCounter allItems = new KeyCounter();
            ecoCpu.logic().getAllItems(allItems);
            for (Object2LongMap.Entry<AEKey> entry : allItems) {
                this.incrementalUpdateHelper.addChange(entry.getKey());
            }
            ecoCpu.logic().addListener(this.cpuChangeListener);
        } else if (leavingEco && c == null) {
            this.incrementalUpdateHelper.reset();
            this.sendPacketToClient(new CraftingStatusPacket(containerId, CraftingStatus.EMPTY));
        }
    }

    @Inject(method = "cancelCrafting", at = @At("TAIL"))
    private void neoecoae$onCancelCrafting(CallbackInfo ci) {
        if (!this.isClientSide() && this.neoecoae$ecoCpu != null) {
            this.neoecoae$ecoCpu.cancelJob();
        }
    }

    @Inject(method = "toggleScheduling", at = @At("TAIL"))
    private void neoecoae$onToggleScheduling(CallbackInfo ci) {
        if (!this.isClientSide() && this.neoecoae$ecoCpu != null) {
            EcoCraftingCpuLogic logic = this.neoecoae$ecoCpu.logic();
            logic.setSuspended(!logic.isSuspended());
        }
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void neoecoae$onRemoved(Player player, CallbackInfo ci) {
        if (this.neoecoae$ecoCpu != null) {
            this.neoecoae$ecoCpu.logic().removeListener(this.cpuChangeListener);
            this.neoecoae$ecoCpu = null;
        }
    }

    @Inject(method = "broadcastChanges", at = @At("HEAD"))
    private void neoecoae$onBroadcastChanges(CallbackInfo ci) {
        if (this.isServerSide() && this.neoecoae$ecoCpu != null) {
            EcoCraftingCpuLogic logic = this.neoecoae$ecoCpu.logic();
            this.schedulingMode = this.neoecoae$ecoCpu.getSelectionMode();
            this.cantStoreItems = logic.isCantStoreItems();
            if (this.incrementalUpdateHelper.hasChanges()) {
                CraftingStatus status = neoecoae$buildStatus(this.incrementalUpdateHelper, logic);
                this.incrementalUpdateHelper.commitChanges();
                this.sendPacketToClient(new CraftingStatusPacket(containerId, status));
            }
        }
    }

    @Unique
    private static CraftingStatus neoecoae$buildStatus(IncrementalUpdateHelper changes, EcoCraftingCpuLogic logic) {
        boolean full = changes.isFullUpdate();
        ImmutableList.Builder<CraftingStatusEntry> entries = ImmutableList.builder();
        for (AEKey what : changes) {
            long stored = logic.getStored(what);
            long active = logic.getWaitingFor(what);
            long pending = logic.getPendingOutputs(what);
            AEKey sent = (!full && changes.getSerial(what) != null) ? null : what;
            CraftingStatusEntry entry = new CraftingStatusEntry(
                changes.getOrAssignSerial(what), sent, stored, active, pending
            );
            entries.add(entry);
            if (entry.isDeleted()) {
                changes.removeSerial(what);
            }
        }
        return new CraftingStatus(
            full,
            logic.elapsedTimeNanos(),
            logic.remainingItemCount(),
            logic.startItemCount(),
            entries.build(),
            logic.isSuspended()
        );
    }
}
