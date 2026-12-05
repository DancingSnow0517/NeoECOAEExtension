package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import appeng.api.features.IPlayerRegistry;
import appeng.core.sync.packets.CraftingJobStatusPacket;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuJob;
import cn.dancingsnow.neoecoae.network.ECOCraftingJobNetworkS2CPacket;
import cn.dancingsnow.neoecoae.network.ECONetwork;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tags AE2 CPU job-start notifications with their source network so pinned rows do not leak across networks. */
@Mixin(value = CraftingCpuLogic.class, remap = false)
public abstract class CraftingCpuLogicMixin {
    @Shadow
    @Final
    CraftingCPUCluster cluster;

    @Inject(method = "notifyJobOwner", at = @At("HEAD"))
    private void neoecoae$attachNetworkId(
            ExecutingCraftingJob job,
            CraftingJobStatusPacket.Status status,
            CallbackInfo ci) {
        if (status != CraftingJobStatusPacket.Status.STARTED) {
            return;
        }
        var accessor = (ECOExternalCpuJob) (Object) job;
        Integer playerId = accessor.neoecoae$playerId();
        if (playerId == null || accessor.neoecoae$finalOutput() == null) {
            return;
        }
        var level = cluster.getLevel();
        if (level == null || level.getServer() == null) {
            return;
        }
        var connectedPlayer = IPlayerRegistry.getConnected(level.getServer(), playerId);
        if (connectedPlayer == null) {
            return;
        }
        long networkId = ECOCraftingNetworkSettings.networkId(cluster.getGrid());
        if (networkId > 0L) {
            ECONetwork.sendToPlayer(
                connectedPlayer,
                new ECOCraftingJobNetworkS2CPacket(accessor.neoecoae$link().getCraftingID(), networkId));
        }
    }
}
