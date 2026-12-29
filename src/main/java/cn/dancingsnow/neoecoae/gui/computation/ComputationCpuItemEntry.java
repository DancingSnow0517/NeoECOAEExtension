package cn.dancingsnow.neoecoae.gui.computation;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.BigNumberFormatter;
import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuJob;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import cn.dancingsnow.neoecoae.integration.common.ECONativeCpuStatus;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** One item row in the ECO crafting CPU status page. */
record ComputationCpuItemEntry(AEKey key, BigInteger stored, BigInteger active, BigInteger pending, boolean batched,
        ECOProcessingProgress processing) {
    ComputationCpuItemEntry(AEKey key, BigInteger stored, BigInteger active, BigInteger pending, boolean batched) {
        this(key, stored, active, pending, batched,
            ECOProcessingProgress.EMPTY);
    }

    static List<ComputationCpuItemEntry> nativeItems(ECONativeCpuStatus logic) {
        var stored = logic.getInventory().list;
        var job = logic.neoecoae$currentJob();
        KeyCounter active = null;
        var keys = new LinkedHashSet<AEKey>();
        stored.forEach(entry -> keys.add(entry.getKey()));

        // Read the three ledgers separately. Summing them in a long can hide a key on large jobs.
        var pending = new HashMap<AEKey, BigInteger>();
        if (job != null) {
            active = job.neoecoae$waitingFor().list;
            active.forEach(entry -> keys.add(entry.getKey()));
            for (var task : job.neoecoae$tasks().entrySet()) {
                long copies = ((ECOExternalCpuJob.Task) task.getValue()).neoecoae$value();
                if (copies <= 0) {
                    continue;
                }
                var count = BigInteger.valueOf(copies);
                for (var output : task.getKey().getOutputs()) {
                    var amount = BigInteger.valueOf(output.amount()).multiply(count);
                    pending.merge(output.what(), amount, BigInteger::add);
                    keys.add(output.what());
                }
            }
        }

        var items = new ArrayList<ComputationCpuItemEntry>(keys.size());
        for (var key : keys) {
            long available = Math.max(0L, stored.get(key));
            long waiting = active == null ? 0L : Math.max(0L, active.get(key));
            var scheduled = pending.getOrDefault(key, BigInteger.ZERO);
            if (available > 0 || waiting > 0 || scheduled.signum() > 0) {
                items.add(new ComputationCpuItemEntry(
                        key, BigInteger.valueOf(available), BigInteger.valueOf(waiting), scheduled, false
                ));
            }
        }
        return items;
    }

    ComputationCpuItemEntry withProcessing(ECOProcessingProgress value) {
        return new ComputationCpuItemEntry(key, stored, active, pending, batched, value);
    }

    boolean waitingForMachine() {
        return pending.signum() > 0 && processing.state() == ECOProcessingProgress.State.WAITING;
    }

    String amount(BigInteger value, boolean full) {
        int unit = Math.max(1, key.getAmountPerUnit());
        String number = full
            ? DisplayNumbers.grouped(new BigDecimal(value).divide(BigDecimal.valueOf(unit), 6, RoundingMode.DOWN)
                .stripTrailingZeros().toPlainString())
            : BigNumberFormatter.formatSI(value, unit);
        String suffix = key.getUnitSymbol();
        return number + (suffix == null ? "" : " " + suffix);
    }

    CompoundTag write(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("key", key.toTagGeneric(registries));
        tag.putByteArray("stored", stored.toByteArray());
        tag.putByteArray("active", active.toByteArray());
        tag.putByteArray("pending", pending.toByteArray());
        tag.putBoolean("batched", batched);
        tag.put("processing", processing.write(registries));
        return tag;
    }

    static ComputationCpuItemEntry read(CompoundTag tag, HolderLookup.Provider registries) {
        return new ComputationCpuItemEntry(
            ECOKeyFactory.fromTagGeneric(registries, tag.getCompound("key")),
            new BigInteger(tag.getByteArray("stored")),
            new BigInteger(tag.getByteArray("active")),
            new BigInteger(tag.getByteArray("pending")),
            tag.getBoolean("batched"),
            ECOProcessingProgress.read(tag.getCompound("processing"), registries));
    }
}
