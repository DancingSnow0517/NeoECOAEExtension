package cn.dancingsnow.neoecoae.crafting;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingWorkerBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.DoublePredicate;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/**
 * Logical pooling of 2-8 network-switch-equipped {@link EcoCraftingSystemBlockEntity} hosts sharing
 * the same AE2 {@link IGrid} and {@link EcoCraftingFrequency}.
 *
 * <p>Backed by a {@link WeakHashMap} keyed by {@link IGrid} so dissolved AE2 grids are garbage
 * collected automatically without cross-world leaks.</p>
 */
public final class EcoCraftingLogicalNetwork {
    private static final Map<IGrid, Map<Integer, EcoCraftingLogicalNetwork>> BY_GRID = new WeakHashMap<>();

    private final List<EcoCraftingSystemBlockEntity> members = new ArrayList<>();
    private long virtualPowerTick = Long.MIN_VALUE;
    private boolean virtualPowerPaid;
    private @Nullable CraftingCapabilitySnapshot cachedSnapshot;

    private EcoCraftingLogicalNetwork() {
    }

    public static synchronized void refresh(EcoCraftingSystemBlockEntity host) {
        detach(host);
        if (host.isRemoved() || !host.isMultiblockFormed() || !host.hasNetworkSwitch()) {
            return;
        }
        IGrid grid = host.getMainNode().getGrid();
        if (grid == null || !host.getMainNode().isOnline()) {
            return;
        }
        int freq = host.networkFrequency();
        Map<Integer, EcoCraftingLogicalNetwork> channels =
            BY_GRID.computeIfAbsent(grid, ignored -> new java.util.HashMap<>());
        EcoCraftingLogicalNetwork group = channels.computeIfAbsent(freq, ignored -> new EcoCraftingLogicalNetwork());
        group.addMember(host);
    }

    public static synchronized void detach(EcoCraftingSystemBlockEntity host) {
        EcoCraftingLogicalNetwork existing = host.logicalNetwork();
        if (existing == null) {
            return;
        }
        existing.removeMember(host);
        host.setLogicalNetwork(null);
        if (existing.members.size() < 2) {
            for (EcoCraftingSystemBlockEntity remaining : List.copyOf(existing.members)) {
                remaining.setLogicalNetwork(null);
            }
            existing.members.clear();
            purgeEmpty(existing);
        }
    }

    private static void purgeEmpty(EcoCraftingLogicalNetwork group) {
        for (Map<Integer, EcoCraftingLogicalNetwork> channels : BY_GRID.values()) {
            channels.values().removeIf(g -> g == group && g.members.isEmpty());
        }
    }

    private void addMember(EcoCraftingSystemBlockEntity host) {
        members.removeIf(m -> m == host || m.isRemoved() || !m.isMultiblockFormed() || !m.hasNetworkSwitch());
        if (members.size() >= EcoCraftingFrequency.HOST_LIMIT) {
            return;
        }
        members.add(host);
        members.sort(Comparator.comparing(
            EcoCraftingSystemBlockEntity::getBlockPos,
            Comparator.<BlockPos>comparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getY)
                .thenComparingInt(BlockPos::getZ)
        ));
        invalidateSnapshot();
        if (members.size() >= 2) {
            EcoCraftingSystemBlockEntity leader = members.getFirst();
            for (EcoCraftingSystemBlockEntity member : members) {
                member.setLogicalNetwork(this);
                member.applyNetworkModes(leader.isLocallyOverclocked(), leader.isLocallyActiveCooling());
            }
        } else {
            host.setLogicalNetwork(this);
        }
    }

    private void removeMember(EcoCraftingSystemBlockEntity host) {
        members.remove(host);
        invalidateSnapshot();
    }

    public boolean isPooled() {
        return members.size() >= 2;
    }

    public List<EcoCraftingSystemBlockEntity> members() {
        return List.copyOf(members);
    }

    public void invalidateSnapshot() {
        cachedSnapshot = null;
    }

    public boolean isOverclocked() {
        return !members.isEmpty() && members.getFirst().isLocallyOverclocked();
    }

    public boolean isActiveCooling() {
        return !members.isEmpty() && members.getFirst().isLocallyActiveCooling();
    }

    public void broadcastModes(boolean overclocked, boolean activeCooling) {
        for (EcoCraftingSystemBlockEntity member : members) {
            member.applyNetworkModes(overclocked, activeCooling);
        }
        invalidateSnapshot();
    }

    public List<EcoCraftingWorkerBlockEntity> candidateWorkers() {
        List<EcoCraftingWorkerBlockEntity> workers = new ArrayList<>();
        for (EcoCraftingSystemBlockEntity member : members) {
            if (!member.isRemoved() && member.isMultiblockFormed()) {
                workers.addAll(member.localWorkers());
            }
        }
        return workers;
    }

    public List<EcoCraftingPatternBusBlockEntity> patternBuses() {
        List<EcoCraftingPatternBusBlockEntity> buses = new ArrayList<>();
        for (EcoCraftingSystemBlockEntity member : members) {
            if (!member.isRemoved() && member.isMultiblockFormed()) {
                buses.addAll(member.localPatternBuses());
            }
        }
        return buses;
    }

    public CraftingCapabilitySnapshot capabilitySnapshot() {
        if (cachedSnapshot != null) {
            return cachedSnapshot;
        }
        int physicalFx = 0;
        int activeFx = 0;
        int runningBatches = 0;
        int normalSwitches = 0;
        int highEnergySwitches = 0;
        long ftParallel = 0L;
        long coolantAmount = 0L;
        long coolantCapacity = 0L;
        int coolantMaxOc = -1;
        List<CraftingCapabilitySnapshot.VirtualHost> virtualHosts = new ArrayList<>(members.size());

        for (EcoCraftingSystemBlockEntity member : members) {
            if (member.isRemoved() || !member.isMultiblockFormed()) {
                continue;
            }
            List<EcoCraftingWorkerBlockEntity> workers = member.localWorkers();
            int wCount = workers.size();
            physicalFx += wCount;
            for (EcoCraftingWorkerBlockEntity worker : workers) {
                if (worker.isWorking()) {
                    activeFx++;
                    runningBatches++;
                }
            }
            if (member.hasHighEnergyNetworkSwitch()) {
                highEnergySwitches++;
            } else if (member.hasNormalNetworkSwitch()) {
                normalSwitches++;
            }
            ftParallel = CraftingCapabilitySnapshot.saturatingAdd(ftParallel, member.localFtParallelCapacity());
            coolantAmount += member.localCoolantAmount();
            coolantCapacity += EcoCraftingCoolingController.MAX_COOLANT;
            coolantMaxOc = Math.max(coolantMaxOc, member.localCoolingMaxOverclock());
            virtualHosts.add(new CraftingCapabilitySnapshot.VirtualHost(
                member.tier().supportsFeature(EcoFeature.VIRTUAL_CRAFTING),
                member.hasHighEnergyNetworkSwitch(),
                wCount,
                member.maxRepeats()
            ));
        }

        EcoCraftingSystemBlockEntity leader = members.isEmpty() ? null : members.getFirst();
        boolean overclocked = leader != null && leader.isLocallyOverclocked();
        boolean activeCooling = leader != null && leader.isLocallyActiveCooling();
        int powerMultiplier = leader == null ? 1 : leader.tier().overclockedPowerMultiplier();

        CraftingCapabilitySnapshot snapshot = CraftingCapabilitySnapshot.calculate(new CraftingCapabilitySnapshot.Input(
            physicalFx,
            activeFx,
            normalSwitches,
            highEnergySwitches,
            CraftingCapabilitySnapshot.F9_OVERCLOCKED_BATCH_PER_FX,
            ftParallel,
            runningBatches,
            overclocked,
            activeCooling,
            powerMultiplier,
            CraftingCapabilitySnapshot.isVirtualTopologyEligible(virtualHosts),
            new CraftingCapabilitySnapshot.CoolantState(activeCooling, coolantAmount, coolantCapacity, coolantMaxOc)
        ));
        cachedSnapshot = snapshot;
        return snapshot;
    }

    public boolean hasCoolant(int amount, int requiredOverclock) {
        int available = 0;
        for (EcoCraftingSystemBlockEntity member : members) {
            available += member.localAvailableCoolant(amount - available, requiredOverclock);
            if (available >= amount) {
                return true;
            }
        }
        return available >= amount;
    }

    public boolean tryConsumeCoolant(int amount, int requiredOverclock) {
        if (amount <= 0) {
            return true;
        }
        if (!hasCoolant(amount, requiredOverclock)) {
            return false;
        }
        int remaining = amount;
        for (EcoCraftingSystemBlockEntity member : members) {
            int available = member.localAvailableCoolant(remaining, requiredOverclock);
            if (available > 0 && member.tryConsumeLocalCoolant(available, requiredOverclock)) {
                remaining -= available;
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return remaining <= 0;
    }

    public FluidStack displayedCoolantFluid() {
        for (EcoCraftingSystemBlockEntity member : members) {
            if (member.localCoolantAmount() > 0 && !member.localCoolantFluid().isEmpty()) {
                return member.localCoolantFluid();
            }
        }
        return FluidStack.EMPTY;
    }

    public boolean tryConsumeVirtualCraftingPower(long gameTick, DoublePredicate extractor) {
        if (virtualPowerTick == gameTick) {
            return virtualPowerPaid;
        }
        virtualPowerTick = gameTick;
        virtualPowerPaid = extractor.test(CraftingCapabilitySnapshot.VIRTUAL_CRAFTING_POWER_PER_TICK);
        return virtualPowerPaid;
    }
}
