package cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.cycle.ExactCycleAmount;
import java.math.BigInteger;
import net.minecraft.network.FriendlyByteBuf;

/** Packet-safe arbitrary-precision key amount used only by planner diagnostics. */
public record ExactKeyAmount(AEKey key, ExactCycleAmount amount) {
    private static final int MAX_INTEGER_BYTES = 4096;

    static ExactKeyAmount read(FriendlyByteBuf data) {
        return new ExactKeyAmount(CraftingGraphSnapshot.readKey(data), new ExactCycleAmount(readBigInteger(data)));
    }

    void write(FriendlyByteBuf data) {
        CraftingGraphSnapshot.writeKey(data, key);
        byte[] bytes = amount.value().toByteArray();
        if (bytes.length > MAX_INTEGER_BYTES) throw new IllegalArgumentException("Exact cycle amount is too large");
        data.writeByteArray(bytes);
    }

    private static BigInteger readBigInteger(FriendlyByteBuf data) {
        byte[] bytes = data.readByteArray(MAX_INTEGER_BYTES);
        if (bytes.length == 0) throw new IllegalArgumentException("Empty exact cycle amount");
        return new BigInteger(bytes);
    }
}
