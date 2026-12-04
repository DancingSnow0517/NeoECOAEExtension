package cn.dancingsnow.neoecoae.network;

import cn.dancingsnow.neoecoae.platform.network.NEPacketContext;
import cn.dancingsnow.neoecoae.platform.network.NEStreamCodec;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.network.FriendlyByteBuf;

/** Associates a crafting job status notification with the runtime ME network that started it. */
public record ECOCraftingJobNetworkS2CPacket(UUID jobId, long networkId) {
    public static final NEStreamCodec<FriendlyByteBuf, ECOCraftingJobNetworkS2CPacket> STREAM_CODEC = NEStreamCodec.of(
        (buf, packet) -> {
            buf.writeUUID(packet.jobId);
            buf.writeVarLong(packet.networkId);
        },
        buf -> new ECOCraftingJobNetworkS2CPacket(buf.readUUID(), buf.readVarLong())
    );

    private static volatile BiConsumer<UUID, Long> clientHandler = (jobId, networkId) -> {};

    public static void setClientHandler(BiConsumer<UUID, Long> handler) {
        clientHandler = handler;
    }

    public static void handle(ECOCraftingJobNetworkS2CPacket packet, NEPacketContext context) {
        context.enqueueWork(() -> clientHandler.accept(packet.jobId(), packet.networkId()));
    }
}
