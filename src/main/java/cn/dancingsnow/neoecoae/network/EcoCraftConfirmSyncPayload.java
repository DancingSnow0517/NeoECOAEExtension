package cn.dancingsnow.neoecoae.network;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C synchronization payload for {@link EcoCraftConfirmMenu}, carrying compact AE2 plan entries
 * extended with ECO cycle, borrowed-seed, returnable-seed, stage, and CPU selection metadata.
 */
public record EcoCraftConfirmSyncPayload(
    int containerId,
    boolean calculating,
    boolean hasPlan,
    boolean simulation,
    boolean undecided,
    long usedBytes,
    long requestedAmount,
    long plannedAmount,
    long planningTimeNanos,
    int cycleTaskCount,
    boolean hasBorrowedSeeds,
    boolean noCpu,
    boolean cpuAutoSelected,
    boolean selectedCpuIsEco,
    long cpuBytesAvail,
    int cpuCoProcessors,
    Component cpuName,
    Component submitError,
    List<PlanEntry> entries
) implements CustomPacketPayload {
    public static final Type<EcoCraftConfirmSyncPayload> TYPE =
        new Type<>(NeoECOAE.id("eco_craft_confirm_sync"));

    public static final byte FLAG_IN_CYCLE = 1;
    public static final byte FLAG_SELF_AMPLIFYING = 1 << 1;
    public static final byte FLAG_CYCLE_SEED = 1 << 2;

    public record PlanEntry(
        AEKey what,
        long storedAmount,
        long borrowedAmount,
        long craftAmount,
        long emittedAmount,
        long missingAmount,
        long returnSeedAmount,
        byte flags,
        long cycleRuns,
        int stageOrder
    ) {
        public boolean inCycle() {
            return (flags & FLAG_IN_CYCLE) != 0;
        }

        public boolean selfAmplifying() {
            return (flags & FLAG_SELF_AMPLIFYING) != 0;
        }

        public boolean isCycleSeed() {
            return (flags & FLAG_CYCLE_SEED) != 0;
        }

        public boolean hasMissing() {
            return missingAmount > 0L;
        }

        public boolean hasBorrowed() {
            return borrowedAmount > 0L;
        }

        public boolean hasReturnSeed() {
            return returnSeedAmount > 0L;
        }

        public static void write(RegistryFriendlyByteBuf buf, PlanEntry e) {
            AEKey.writeKey(buf, e.what);
            buf.writeVarLong(Math.max(0L, e.storedAmount));
            buf.writeVarLong(Math.max(0L, e.borrowedAmount));
            buf.writeVarLong(Math.max(0L, e.craftAmount));
            buf.writeVarLong(Math.max(0L, e.emittedAmount));
            buf.writeVarLong(Math.max(0L, e.missingAmount));
            buf.writeVarLong(Math.max(0L, e.returnSeedAmount));
            buf.writeByte(e.flags);
            buf.writeVarLong(Math.max(0L, e.cycleRuns));
            buf.writeVarInt(e.stageOrder);
        }

        public static PlanEntry read(RegistryFriendlyByteBuf buf) {
            AEKey what = AEKey.readKey(buf);
            long stored = buf.readVarLong();
            long borrowed = buf.readVarLong();
            long craft = buf.readVarLong();
            long emitted = buf.readVarLong();
            long missing = buf.readVarLong();
            long returnSeed = buf.readVarLong();
            byte flags = buf.readByte();
            long cycleRuns = buf.readVarLong();
            int stageOrder = buf.readVarInt();
            return new PlanEntry(
                what, stored, borrowed, craft, emitted, missing, returnSeed, flags, cycleRuns, stageOrder
            );
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, EcoCraftConfirmSyncPayload> STREAM_CODEC =
        StreamCodec.of(EcoCraftConfirmSyncPayload::write, EcoCraftConfirmSyncPayload::read);

    public static EcoCraftConfirmSyncPayload emptyCalculating(int containerId) {
        return new EcoCraftConfirmSyncPayload(
            containerId,
            true,
            false,
            false,
            false,
            0L,
            0L,
            0L,
            0L,
            0,
            false,
            true,
            true,
            false,
            0L,
            0,
            Component.empty(),
            Component.empty(),
            List.of()
        );
    }

    private static void write(RegistryFriendlyByteBuf buf, EcoCraftConfirmSyncPayload p) {
        buf.writeVarInt(p.containerId);
        int bitset = 0;
        if (p.calculating) bitset |= 1;
        if (p.hasPlan) bitset |= 1 << 1;
        if (p.simulation) bitset |= 1 << 2;
        if (p.undecided) bitset |= 1 << 3;
        if (p.hasBorrowedSeeds) bitset |= 1 << 4;
        if (p.noCpu) bitset |= 1 << 5;
        if (p.cpuAutoSelected) bitset |= 1 << 6;
        if (p.selectedCpuIsEco) bitset |= 1 << 7;
        buf.writeByte(bitset);
        buf.writeVarLong(Math.max(0L, p.usedBytes));
        buf.writeVarLong(Math.max(0L, p.requestedAmount));
        buf.writeVarLong(Math.max(0L, p.plannedAmount));
        buf.writeVarLong(Math.max(0L, p.planningTimeNanos));
        buf.writeVarInt(Math.max(0, p.cycleTaskCount));
        buf.writeVarLong(Math.max(0L, p.cpuBytesAvail));
        buf.writeVarInt(Math.max(0, p.cpuCoProcessors));
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, p.cpuName);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, p.submitError);
        buf.writeVarInt(p.entries.size());
        for (PlanEntry entry : p.entries) {
            PlanEntry.write(buf, entry);
        }
    }

    private static EcoCraftConfirmSyncPayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        int bitset = buf.readByte() & 0xFF;
        boolean calculating = (bitset & 1) != 0;
        boolean hasPlan = (bitset & (1 << 1)) != 0;
        boolean simulation = (bitset & (1 << 2)) != 0;
        boolean undecided = (bitset & (1 << 3)) != 0;
        boolean hasBorrowedSeeds = (bitset & (1 << 4)) != 0;
        boolean noCpu = (bitset & (1 << 5)) != 0;
        boolean cpuAutoSelected = (bitset & (1 << 6)) != 0;
        boolean selectedCpuIsEco = (bitset & (1 << 7)) != 0;
        long usedBytes = buf.readVarLong();
        long requestedAmount = buf.readVarLong();
        long plannedAmount = buf.readVarLong();
        long planningTimeNanos = buf.readVarLong();
        int cycleTaskCount = buf.readVarInt();
        long cpuBytesAvail = buf.readVarLong();
        int cpuCoProcessors = buf.readVarInt();
        Component cpuName = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
        Component submitError = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
        int count = buf.readVarInt();
        List<PlanEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(PlanEntry.read(buf));
        }
        return new EcoCraftConfirmSyncPayload(
            containerId,
            calculating,
            hasPlan,
            simulation,
            undecided,
            usedBytes,
            requestedAmount,
            plannedAmount,
            planningTimeNanos,
            cycleTaskCount,
            hasBorrowedSeeds,
            noCpu,
            cpuAutoSelected,
            selectedCpuIsEco,
            cpuBytesAvail,
            cpuCoProcessors,
            cpuName,
            submitError,
            List.copyOf(entries)
        );
    }

    @Override
    public Type<EcoCraftConfirmSyncPayload> type() {
        return TYPE;
    }

    public static void handleClient(EcoCraftConfirmSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof EcoCraftConfirmMenu menu
                && menu.containerId == payload.containerId) {
                menu.applyClientSync(payload);
            }
        });
    }
}
