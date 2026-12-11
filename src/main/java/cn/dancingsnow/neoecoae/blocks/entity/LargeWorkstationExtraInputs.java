package cn.dancingsnow.neoecoae.blocks.entity;

import appeng.api.config.Actionable;
import cn.dancingsnow.neoecoae.integration.ae2lt.WorkstationLightningInputs;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;

/** Transfers additional recipe costs into the same recoverable ownership ledger as CPU inputs. */
final class LargeWorkstationExtraInputs {
    private LargeWorkstationExtraInputs() {}

    /** Reprice only the unpaid part of this portion. SIMULATE never enters the ownership ledger. */
    static boolean prepareLightning(WorkstationLightningInputs pair, boolean allowMixed, boolean substituted,
            KeyCounter missing, KeyCounter owned, MEStorage storage, IActionSource source,
            long count, long craftCount, Runnable onSubstitution) {
        long ownedE = owned.get(pair.extreme()), ownedH = owned.get(pair.high());
        long totalE = Math.addExact(ownedE, missing.get(pair.extreme()));
        long totalH = Math.addExact(ownedH, missing.get(pair.high()));
        // Do not reinterpret a separate HV ingredient as payment for EHV.
        if (!substituted && totalH != 0) return true;
        long fullPrice = Math.addExact(totalE, totalH / pair.ratio());
        long units = portionAmount(fullPrice, count, craftCount);
        long highUnits = Math.min(units, totalH / pair.ratio());
        long requested = units - highUnits - ownedE;
        if (requested <= 0) return true;
        long available = storage.extract(pair.extreme(), requested, Actionable.SIMULATE, source);
        if (available < 0 || available > requested) throw new IllegalStateException("Invalid simulated EHV extraction");
        if (available == requested) return true;
        // Assembly and simulation choose one voltage; only overload can mix within an operation.
        long replace = requested - available;
        if (!allowMixed) {
            if (fullPrice % craftCount != 0) return false;
            long perCraft = fullPrice / craftCount;
            // Charge whole copies in HV. Never convert an already partly paid EHV copy.
            long copies = 1 + (replace - 1) / perCraft;
            if (copies > requested / perCraft) return false;
            replace = copies * perCraft;
        }
        long highCost, highRequest;
        try {
            highCost = Math.multiplyExact(replace, pair.ratio());
            Math.addExact(totalH, highCost);
            highRequest = Math.multiplyExact(highUnits + replace, pair.ratio()) - ownedH;
        } catch (ArithmeticException unrepresentable) {
            return false;
        }
        if (highRequest > 0 && storage.extract(pair.high(), highRequest, Actionable.SIMULATE, source) != highRequest) return false;
        missing.remove(pair.extreme(), replace);
        missing.add(pair.high(), highCost);
        onSubstitution.run();
        return true;
    }

    /** Divide the price once in EHV units. Rounding each voltage separately could pay less than a full craft. */
    static void priceLightningPortion(KeyCounter total, KeyCounter portion, long count, long craftCount) {
        for (var entry : total) {
            var pair = WorkstationLightningInputs.forExtreme(entry.getKey());
            if (pair == null) continue;
            long highUnits = total.get(pair.high()) / pair.ratio();
            long units = portionAmount(Math.addExact(entry.getLongValue(), highUnits), count, craftCount);
            long paidInHigh = Math.min(units, highUnits);
            portion.set(pair.extreme(), units - paidInHigh);
            portion.set(pair.high(), paidInHigh * pair.ratio());
            return;
        }
    }

    static long portionAmount(long amount, long count, long totalCount) {
        return amount / totalCount * count + amount % totalCount * count / totalCount;
    }

    static boolean acquire(KeyCounter missing, KeyCounter owned, MEStorage storage, IActionSource source, Runnable changed) {
        for (var extra : ECOFastPathStacks.copyCounter(missing)) {
            long extracted = storage.extract(extra.what(), extra.amount(), Actionable.MODULATE, source);
            if (extracted < 0 || extracted > extra.amount()) throw new IllegalStateException("Invalid extra input extraction");
            if (extracted > 0) {
                owned.add(extra.what(), extracted);
                missing.remove(extra.what(), extracted);
                changed.run();
            }
        }
        for (var entry : missing) if (entry.getLongValue() > 0) return false;
        return true;
    }

    static boolean returnOwned(KeyCounter owned, MEStorage storage, IActionSource source, Runnable changed) {
        for (var stack : ECOFastPathStacks.copyCounter(owned)) {
            long inserted = storage.insert(stack.what(), stack.amount(), Actionable.MODULATE, source);
            if (inserted < 0L || inserted > stack.amount()) {
                throw new IllegalStateException("Invalid owned input recovery insertion amount");
            }
            if (inserted > 0L) {
                owned.remove(stack.what(), inserted);
                changed.run();
            }
            if (inserted < stack.amount()) return false;
        }
        return true;
    }
}
