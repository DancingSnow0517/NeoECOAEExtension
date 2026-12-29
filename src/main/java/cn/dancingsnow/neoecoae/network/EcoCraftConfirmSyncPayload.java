package cn.dancingsnow.neoecoae.network;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C synchronization payload for {@link EcoCraftConfirmMenu}, serialized exclusively with
 * declarative {@link StreamCodec#composite} codecs.
 */
public record EcoCraftConfirmSyncPayload(
    int containerId,
    PlanState planState,
    PlanMetrics planMetrics,
    CpuSelection cpuSelection,
    Component submitError,
    List<PlanEntry> entries
) implements CustomPacketPayload {
    public static final Type<EcoCraftConfirmSyncPayload> TYPE =
        new Type<>(NeoECOAE.id("eco_craft_confirm_sync"));

    public record PlanState(
        boolean calculating,
        boolean hasPlan,
        boolean simulation,
        boolean undecided,
        boolean hasBorrowedSeeds
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PlanState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, PlanState::calculating,
            ByteBufCodecs.BOOL, PlanState::hasPlan,
            ByteBufCodecs.BOOL, PlanState::simulation,
            ByteBufCodecs.BOOL, PlanState::undecided,
            ByteBufCodecs.BOOL, PlanState::hasBorrowedSeeds,
            PlanState::new
        );
    }

    public record PlanMetrics(
        long usedBytes,
        long requestedAmount,
        long plannedAmount,
        long planningTimeNanos,
        int cycleTaskCount
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PlanMetrics> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, PlanMetrics::usedBytes,
            ByteBufCodecs.VAR_LONG, PlanMetrics::requestedAmount,
            ByteBufCodecs.VAR_LONG, PlanMetrics::plannedAmount,
            ByteBufCodecs.VAR_LONG, PlanMetrics::planningTimeNanos,
            ByteBufCodecs.VAR_INT, PlanMetrics::cycleTaskCount,
            PlanMetrics::new
        );
    }

    public record CpuSelection(
        boolean noCpu,
        boolean cpuAutoSelected,
        boolean selectedCpuIsEco,
        long cpuBytesAvail,
        int cpuCoProcessors,
        Component cpuName
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CpuSelection> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CpuSelection::noCpu,
            ByteBufCodecs.BOOL, CpuSelection::cpuAutoSelected,
            ByteBufCodecs.BOOL, CpuSelection::selectedCpuIsEco,
            ByteBufCodecs.VAR_LONG, CpuSelection::cpuBytesAvail,
            ByteBufCodecs.VAR_INT, CpuSelection::cpuCoProcessors,
            ComponentSerialization.TRUSTED_STREAM_CODEC, CpuSelection::cpuName,
            CpuSelection::new
        );
    }

    public record PlanAmounts(
        long storedAmount,
        long borrowedAmount,
        long craftAmount,
        long emittedAmount,
        long missingAmount,
        long returnSeedAmount
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PlanAmounts> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, PlanAmounts::storedAmount,
            ByteBufCodecs.VAR_LONG, PlanAmounts::borrowedAmount,
            ByteBufCodecs.VAR_LONG, PlanAmounts::craftAmount,
            ByteBufCodecs.VAR_LONG, PlanAmounts::emittedAmount,
            ByteBufCodecs.VAR_LONG, PlanAmounts::missingAmount,
            ByteBufCodecs.VAR_LONG, PlanAmounts::returnSeedAmount,
            PlanAmounts::new
        );
    }

    public record CycleInfo(
        boolean inCycle,
        boolean selfAmplifying,
        boolean isCycleSeed,
        long cycleRuns,
        int stageOrder
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CycleInfo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CycleInfo::inCycle,
            ByteBufCodecs.BOOL, CycleInfo::selfAmplifying,
            ByteBufCodecs.BOOL, CycleInfo::isCycleSeed,
            ByteBufCodecs.VAR_LONG, CycleInfo::cycleRuns,
            ByteBufCodecs.VAR_INT, CycleInfo::stageOrder,
            CycleInfo::new
        );
    }

    public record PlanEntry(
        AEKey what,
        PlanAmounts amounts,
        CycleInfo cycleInfo
    ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PlanEntry> STREAM_CODEC = StreamCodec.composite(
            AEKey.STREAM_CODEC, PlanEntry::what,
            PlanAmounts.STREAM_CODEC, PlanEntry::amounts,
            CycleInfo.STREAM_CODEC, PlanEntry::cycleInfo,
            PlanEntry::new
        );

        public PlanEntry(
            AEKey what,
            long storedAmount,
            long borrowedAmount,
            long craftAmount,
            long emittedAmount,
            long missingAmount,
            long returnSeedAmount,
            boolean inCycle,
            boolean selfAmplifying,
            boolean isCycleSeed,
            long cycleRuns,
            int stageOrder
        ) {
            this(
                what,
                new PlanAmounts(
                    Math.max(0L, storedAmount),
                    Math.max(0L, borrowedAmount),
                    Math.max(0L, craftAmount),
                    Math.max(0L, emittedAmount),
                    Math.max(0L, missingAmount),
                    Math.max(0L, returnSeedAmount)
                ),
                new CycleInfo(inCycle, selfAmplifying, isCycleSeed, Math.max(0L, cycleRuns), stageOrder)
            );
        }

        public long storedAmount() {
            return amounts.storedAmount();
        }

        public long borrowedAmount() {
            return amounts.borrowedAmount();
        }

        public long craftAmount() {
            return amounts.craftAmount();
        }

        public long emittedAmount() {
            return amounts.emittedAmount();
        }

        public long missingAmount() {
            return amounts.missingAmount();
        }

        public long returnSeedAmount() {
            return amounts.returnSeedAmount();
        }

        public boolean inCycle() {
            return cycleInfo.inCycle();
        }

        public boolean selfAmplifying() {
            return cycleInfo.selfAmplifying();
        }

        public boolean isCycleSeed() {
            return cycleInfo.isCycleSeed();
        }

        public long cycleRuns() {
            return cycleInfo.cycleRuns();
        }

        public int stageOrder() {
            return cycleInfo.stageOrder();
        }

        public boolean hasMissing() {
            return amounts.missingAmount() > 0L;
        }

        public boolean hasBorrowed() {
            return amounts.borrowedAmount() > 0L;
        }

        public boolean hasReturnSeed() {
            return amounts.returnSeedAmount() > 0L;
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, EcoCraftConfirmSyncPayload> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EcoCraftConfirmSyncPayload::containerId,
            PlanState.STREAM_CODEC, EcoCraftConfirmSyncPayload::planState,
            PlanMetrics.STREAM_CODEC, EcoCraftConfirmSyncPayload::planMetrics,
            CpuSelection.STREAM_CODEC, EcoCraftConfirmSyncPayload::cpuSelection,
            ComponentSerialization.TRUSTED_STREAM_CODEC, EcoCraftConfirmSyncPayload::submitError,
            PlanEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), EcoCraftConfirmSyncPayload::entries,
            EcoCraftConfirmSyncPayload::new
        );

    public EcoCraftConfirmSyncPayload(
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
    ) {
        this(
            containerId,
            new PlanState(calculating, hasPlan, simulation, undecided, hasBorrowedSeeds),
            new PlanMetrics(
                Math.max(0L, usedBytes),
                Math.max(0L, requestedAmount),
                Math.max(0L, plannedAmount),
                Math.max(0L, planningTimeNanos),
                Math.max(0, cycleTaskCount)
            ),
            new CpuSelection(
                noCpu,
                cpuAutoSelected,
                selectedCpuIsEco,
                Math.max(0L, cpuBytesAvail),
                Math.max(0, cpuCoProcessors),
                cpuName
            ),
            submitError,
            List.copyOf(entries)
        );
    }

    public static EcoCraftConfirmSyncPayload emptyCalculating(int containerId) {
        return new EcoCraftConfirmSyncPayload(
            containerId, true, false, false, false,
            0L, 0L, 0L, 0L, 0, false, true, true, false,
            0L, 0, Component.empty(), Component.empty(), List.of()
        );
    }

    public boolean calculating() {
        return planState.calculating();
    }

    public boolean hasPlan() {
        return planState.hasPlan();
    }

    public boolean simulation() {
        return planState.simulation();
    }

    public boolean undecided() {
        return planState.undecided();
    }

    public boolean hasBorrowedSeeds() {
        return planState.hasBorrowedSeeds();
    }

    public boolean noCpu() {
        return cpuSelection.noCpu();
    }

    public boolean cpuAutoSelected() {
        return cpuSelection.cpuAutoSelected();
    }

    public boolean selectedCpuIsEco() {
        return cpuSelection.selectedCpuIsEco();
    }

    public long usedBytes() {
        return planMetrics.usedBytes();
    }

    public long requestedAmount() {
        return planMetrics.requestedAmount();
    }

    public long plannedAmount() {
        return planMetrics.plannedAmount();
    }

    public long planningTimeNanos() {
        return planMetrics.planningTimeNanos();
    }

    public int cycleTaskCount() {
        return planMetrics.cycleTaskCount();
    }

    public long cpuBytesAvail() {
        return cpuSelection.cpuBytesAvail();
    }

    public int cpuCoProcessors() {
        return cpuSelection.cpuCoProcessors();
    }

    public Component cpuName() {
        return cpuSelection.cpuName();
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
