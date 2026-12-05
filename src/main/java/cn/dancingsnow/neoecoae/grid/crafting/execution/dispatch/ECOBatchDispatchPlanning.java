package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.materialize.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.*;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.Map;

/** Captures live CPU limits without taking ownership of any material or energy. */
final class ECOBatchDispatchPlanning {
    private static final ECOBatchPlanner PLANNER = new ECOBatchPlanner();

    private ECOBatchDispatchPlanning() {}

    static ECOBatchPlan plan(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            long capacity, long quota, double singlePower, IEnergyService energy, ECOBatchMode mode) {
        return prepare(request, provider).plan(capacity, quota, singlePower, energy, mode);
    }

    static Prepared prepare(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        return prepare(request, provider, ECOBatchInputScaling.LINEAR);
    }

    static Prepared prepare(ECOCraftingDispatchRequest request, ICraftingProvider provider,
            ECOBatchInputScaling inputScaling) {
        return new Prepared(request, provider, inputScaling);
    }

    /** Reuses recipe structure within one visit; all mutable resource limits are read for every offer. */
    static final class Prepared {
        private final ECOCraftingDispatchRequest request;
        private final ECOPatternIdentity identity;
        private final Object2LongOpenHashMap<AEKey> inputs = new Object2LongOpenHashMap<>();
        private final Object2LongOpenHashMap<AEKey> waitingPerCraft = new Object2LongOpenHashMap<>();
        private final long arithmetic;
        private final ECOBatchInputScaling inputScaling;

        private Prepared(ECOCraftingDispatchRequest request, ICraftingProvider provider,
                ECOBatchInputScaling inputScaling) {
            this.request = request;
            this.inputScaling = inputScaling;
            this.identity = ECOPatternIdentity.of(request.pattern(), provider);
            long limit;
            try {
                // These are lookup totals only. Physical counters retain the pattern's sparse slot order.
                // Fast-path host entry limits do not constrain ordinary or external provider dispatch.
                for (var counter : request.inputs()) accumulate(counter, inputs);
                accumulate(request.outputs(), waitingPerCraft);
                accumulate(request.remainders(), waitingPerCraft);
                limit = Math.min(arithmeticLimit(inputs, inputScaling),
                        arithmeticLimit(waitingPerCraft, ECOBatchInputScaling.LINEAR));
            } catch (ArithmeticException overflow) {
                limit = 0L;
            }
            arithmetic = limit;
        }

        private static void accumulate(KeyCounter counter, Object2LongOpenHashMap<AEKey> totals) {
            if (counter != null) {
                for (var entry : counter) {
                    long count = entry.getLongValue();
                    if (count <= 0) continue;
                    totals.put(entry.getKey(), Math.addExact(totals.getLong(entry.getKey()), count));
                }
            }
        }

        private static long arithmeticLimit(Object2LongOpenHashMap<AEKey> totals, ECOBatchInputScaling scaling) {
            long limit = Long.MAX_VALUE;
            for (var it = totals.object2LongEntrySet().fastIterator(); it.hasNext();) {
                var input = it.next();
                if (!scaling.perBatch().test(input.getKey())) {
                    limit = Math.min(limit, ECOBatchCraftingHelper.maxBatchSizeForAmount(input.getLongValue()));
                }
            }
            return limit;
        }

        ECOBatchPlan plan(long capacity, long quota, double singlePower, IEnergyService energy, ECOBatchMode mode) {
            return plan(capacity, quota, singlePower, 0.0, energy, mode);
        }

        ECOBatchPlan plan(long capacity, long quota, double singlePower, double idleReserve,
                IEnergyService energy, ECOBatchMode mode) {
            long upper = Math.min(request.allowedCrafts(), Math.min(arithmetic,
                    Math.min(Math.max(0, capacity), Math.max(0, quota))));
            if (request.job().executionRuntime != null && request.candidate() != null) {
                upper = request.job().executionRuntime.limitCycleBatch(request.candidate(), request.inputs(),
                    request.inventory(), upper);
            }
            if (mode == ECOBatchMode.SINGLE) upper = Math.min(upper, 1L);
            if (upper <= 0) return null;
            long material = upper;
            var protectedSeeds = request.job().executionRuntime == null ? Map.<AEKey, cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount>of()
                    : request.job().executionRuntime.protectedStartupSeed(request.candidate());
            for (var it = inputs.object2LongEntrySet().fastIterator(); it.hasNext();) {
                var input = it.next();
                var seed = protectedSeeds.getOrDefault(input.getKey(), cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount.ZERO);
                long available;
                if (request.inventory() instanceof ECOExactInventory exact && exact.isEnabled()) {
                    var amount = exact.quantity(input.getKey()).subtract(seed).max(cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount.ZERO);
                    // Arithmetic already bounds each aggregate debit to long, so excess stock cannot limit it.
                    if (amount.bitLength() > 63) continue;
                    available = amount.longValue();
                } else {
                    available = cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount.of(request.inventory().list.get(input.getKey()))
                        .subtract(seed).max(cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount.ZERO).longValueSaturated();
                }
                if (inputScaling.perBatch().test(input.getKey())) {
                    if (available < input.getLongValue()) return null;
                } else {
                    material = Math.min(material, available / input.getLongValue());
                }
                if (material == 0) return null;
            }
            long waiting = Math.min(upper, ECOCraftingEnergyTransaction.maxSafeCrafts(singlePower));
            if (!request.job().exactOrder) {
                for (var it = waitingPerCraft.object2LongEntrySet().fastIterator(); it.hasNext();) {
                    var output = it.next();
                    long stored = request.job().waitingFor.list.get(output.getKey());
                    if (stored < 0) return null;
                    waiting = Math.min(waiting, (Long.MAX_VALUE - stored) / output.getLongValue());
                }
            }
            long affordable = ECOBatchCraftingHelper.maxAffordableCrafts(singlePower, Math.min(material, waiting), amount -> {
                double requested = amount + idleReserve;
                return Double.isFinite(requested)
                        ? energy.extractAEPower(requested, Actionable.SIMULATE, PowerMultiplier.CONFIG) - idleReserve
                        : 0.0;
            });
            return PLANNER.plan(new ECOBatchPlanRequest(identity, request.allowedCrafts(), material,
                    Math.max(0, capacity), affordable, waiting, Math.max(0, quota), arithmetic,
                    Long.MAX_VALUE, Long.MAX_VALUE, mode));
        }
    }
}
