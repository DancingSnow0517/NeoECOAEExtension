package cn.dancingsnow.neoecoae.network;

import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermalDifficulty;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.platform.network.NEPacketContext;
import cn.dancingsnow.neoecoae.platform.network.NEStreamCodec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

public record ECOWorkstationSettingsS2CPacket(
        LargeWorkstationThermalDifficulty difficulty,
        boolean ignoreUpgradeCards
) {
    public static final NEStreamCodec<FriendlyByteBuf, ECOWorkstationSettingsS2CPacket> STREAM_CODEC =
            NEStreamCodec.of(
                    (buf, packet) -> buf.writeEnum(packet.difficulty()).writeBoolean(packet.ignoreUpgradeCards()),
                    buf -> new ECOWorkstationSettingsS2CPacket(
                            buf.readEnum(LargeWorkstationThermalDifficulty.class), buf.readBoolean()
                    )
            );

    public static ECOWorkstationSettingsS2CPacket current() {
        return new ECOWorkstationSettingsS2CPacket(
                NEConfig.largeWorkstationThermalDifficulty, NEConfig.largeWorkstationIgnoreUpgradeCards
        );
    }

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ECONetwork.sendToPlayer(player, current());
        }
    }

    public static void handle(ECOWorkstationSettingsS2CPacket packet, NEPacketContext context) {
        if (!context.context().getNetworkManager().isMemoryConnection()) {
            context.context().enqueueWork(() -> {
                NEConfig.largeWorkstationThermalDifficulty = packet.difficulty();
                NEConfig.largeWorkstationIgnoreUpgradeCards = packet.ignoreUpgradeCards();
            });
        }
    }
}
