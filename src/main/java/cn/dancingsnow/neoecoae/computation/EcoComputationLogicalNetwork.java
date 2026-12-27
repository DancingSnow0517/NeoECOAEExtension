package cn.dancingsnow.neoecoae.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.crafting.CraftingSubmitErrorCode;
import appeng.api.networking.security.IActionSource;
import appeng.crafting.execution.CraftingSubmitResult;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingFrequency;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.jspecify.annotations.Nullable;

/**
 * Logical pooling of 2..8 switch-equipped ECO Computation Hosts sharing the same ME {@link IGrid}
 * and 4-channel network frequency.
 *
 * <p>Only the deterministic leader host advertises the group's placeholder CPU to AE2 so crafting
 * terminals never double-count pooled free capacity, while every member retains ownership of its
 * own real hardware, drives, threading cores, and persisted jobs.</p>
 */
public final class EcoComputationLogicalNetwork {
    private static final WeakHashMap<IGrid, Map<Integer, EcoComputationLogicalNetwork>> BY_GRID = new WeakHashMap<>();

    private final List<EcoComputationSystemBlockEntity> members = new ArrayList<>();

    private EcoComputationLogicalNetwork() {
    }

    public static void refresh(@Nullable EcoComputationSystemBlockEntity host) {
        if (host == null) {
            return;
        }
        IGrid grid = host.hostGrid();
        if (grid != null) {
            rebuildForGrid(grid);
        } else {
            host.setLogicalNetwork(null);
        }
    }

    public static void rebuildForGrid(IGrid grid) {
        Map<Integer, List<EcoComputationSystemBlockEntity>> grouped = new HashMap<>();
        for (EcoComputationSystemBlockEntity host : grid.getMachines(EcoComputationSystemBlockEntity.class)) {
            if (host.isRemoved() || !host.isMultiblockFormed() || !host.hasNetworkSwitch()) {
                host.setLogicalNetwork(null);
                continue;
            }
            int freq = EcoCraftingFrequency.normalize(host.networkFrequency());
            grouped.computeIfAbsent(freq, ignored -> new ArrayList<>()).add(host);
        }

        Map<Integer, EcoComputationLogicalNetwork> active = new HashMap<>();
        for (Map.Entry<Integer, List<EcoComputationSystemBlockEntity>> entry : grouped.entrySet()) {
            List<EcoComputationSystemBlockEntity> list = entry.getValue();
            list.sort(Comparator.comparing(
                EcoComputationSystemBlockEntity::getBlockPos,
                Comparator.<net.minecraft.core.BlockPos>comparingInt(p -> p.getX())
                    .thenComparingInt(p -> p.getY())
                    .thenComparingInt(p -> p.getZ())
            ));
            if (list.size() < 2) {
                for (EcoComputationSystemBlockEntity solo : list) {
                    solo.setLogicalNetwork(null);
                }
                continue;
            }
            int limit = Math.min(EcoCraftingFrequency.HOST_LIMIT, list.size());
            EcoComputationLogicalNetwork net = new EcoComputationLogicalNetwork();
            for (int i = 0; i < limit; i++) {
                EcoComputationSystemBlockEntity member = list.get(i);
                net.members.add(member);
                member.setLogicalNetwork(net);
            }
            for (int i = limit; i < list.size(); i++) {
                list.get(i).setLogicalNetwork(null);
            }
            net.synchronizeSelectionModeFromLeader();
            active.put(entry.getKey(), net);
        }

        if (active.isEmpty()) {
            BY_GRID.remove(grid);
        } else {
            BY_GRID.put(grid, active);
        }
    }

    public List<EcoComputationSystemBlockEntity> members() {
        return members;
    }

    public boolean isLeader(EcoComputationSystemBlockEntity host) {
        return !members.isEmpty() && members.getFirst() == host;
    }

    public void synchronizeSelectionModeFromLeader() {
        if (members.isEmpty()) {
            return;
        }
        CpuSelectionMode mode = members.getFirst().cpuSelectionMode();
        for (EcoComputationSystemBlockEntity member : members) {
            member.applyNetworkCpuSelectionMode(mode);
        }
    }

    public void broadcastSelectionMode(CpuSelectionMode mode) {
        for (EcoComputationSystemBlockEntity member : members) {
            member.applyNetworkCpuSelectionMode(mode);
        }
    }

    public ComputationCapabilitySnapshot capabilitySnapshot() {
        List<ComputationCapabilitySnapshot.MemberInput> inputs = new ArrayList<>(members.size());
        for (EcoComputationSystemBlockEntity member : members) {
            if (!member.isRemoved() && member.isMultiblockFormed()) {
                inputs.add(member.toMemberInput());
            }
        }
        return ComputationCapabilitySnapshot.compute(inputs);
    }

    public List<EcoCraftingCpu> allActiveCpus() {
        List<EcoCraftingCpu> result = new ArrayList<>();
        for (EcoComputationSystemBlockEntity member : members) {
            result.addAll(member.localActiveCpus());
        }
        return result;
    }

    public ICraftingSubmitResult submitJob(
        IGrid grid,
        ICraftingPlan job,
        IActionSource src,
        @Nullable ICraftingRequester requester
    ) {
        boolean anyActive = false;
        for (EcoComputationSystemBlockEntity member : members) {
            if (member.isCpuHostActive()) {
                anyActive = true;
                break;
            }
        }
        if (!anyActive) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        ComputationCapabilitySnapshot cap = capabilitySnapshot();
        if (job.bytes() > cap.availableBytes()) {
            return CraftingSubmitResult.CPU_TOO_SMALL;
        }
        ICraftingSubmitResult lastResult = null;
        for (EcoComputationSystemBlockEntity member : members) {
            ICraftingSubmitResult result = member.trySpawnLocalJob(grid, job, src, requester);
            if (result != null) {
                if (result.successful() || result.errorCode() == CraftingSubmitErrorCode.MISSING_INGREDIENT) {
                    return result;
                }
                lastResult = result;
            }
        }
        return lastResult == null ? CraftingSubmitResult.NO_CPU_FOUND : lastResult;
    }
}
