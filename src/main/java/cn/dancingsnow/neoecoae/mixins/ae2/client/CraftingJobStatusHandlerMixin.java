package cn.dancingsnow.neoecoae.mixins.ae2.client;

import appeng.api.stacks.AEKey;
import appeng.client.AEClientboundPacketHandler;
import appeng.client.gui.me.common.PinnedKeys;
import appeng.core.network.clientbound.CraftingJobStatusPacket;
import cn.dancingsnow.neoecoae.client.gui.crafting.ECONetworkPinnedJobs;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** 26.1 AE2 processes the status in its client handler, not on the payload record. */
@Mixin(AEClientboundPacketHandler.class)
public abstract class CraftingJobStatusHandlerMixin {
    @Inject(method = "handleCraftingJobStatusPacket", at = @At("HEAD"))
    private void neoecoae$track(CraftingJobStatusPacket packet, Minecraft minecraft, Player player, CallbackInfo ci) {
        ECONetworkPinnedJobs.handleJobStatus(packet.jobId(), packet.what(), packet.status());
    }

    @WrapOperation(method = "handleCraftingJobStatusPacket", at = @At(value = "INVOKE",
        target = "Lappeng/client/gui/me/common/PinnedKeys;pinKey(Lappeng/api/stacks/AEKey;Lappeng/client/gui/me/common/PinnedKeys$PinReason;)V"))
    private void neoecoae$pinUnbound(AEKey key, PinnedKeys.PinReason reason, Operation<Void> original,
            CraftingJobStatusPacket packet, Minecraft minecraft, Player player) {
        if (!ECONetworkPinnedJobs.hasBoundNetwork(packet.jobId())) original.call(key, reason);
    }
}
