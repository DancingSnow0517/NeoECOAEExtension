package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.hooks.ticking.TickHandler;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchExecutor;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOPatternIdentity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchLimits;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchMode;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchPlan;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan.ECOBatchPlanner;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchProvider;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge;
import cn.dancingsnow.neoecoae.integration.thunderbolt.ECOOverloadCpuAccountingBridge.Registration;
import com.y271727uy.computatio.api.amount.PlannerAmount;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ECOLinearBatchDispatch {
    private static final Logger LOGGER = LoggerFactory.getLogger("neoecoae.dispatch");
    private static final ECOBatchPlanner PLANNER = new ECOBatchPlanner();

    enum Path {
        ORDINARY, PARALLEL, PROCESSING, SCALED
    }

    /** Per-copy amounts and live limits shared by ECO and native CPU inventories. */
    interface Request {
        UUID jobId();

        boolean suspended();

        /** Exact orders track arbitrary-precision amounts and have no long counter to bound. */
        @Nullable
        KeyCounter boundedWaitingFor();

        IPatternDetails pattern();

        KeyCounter[] inputs();

        KeyCounter outputs();

        KeyCounter remainders();

        long allowedCrafts();

        ListCraftingInventory inventory();

        Level level();
    }

    private final ECOCraftingCPULogic owner;
    private final ECOCraftingEnergyTransaction energy;
    private final ECOCraftingDispatchAccounting accounting;

    ECOLinearBatchDispatch(
            ECOCraftingCPULogic owner,
            ECOCraftingEnergyTransaction energy,
            ECOCraftingDispatchAccounting accounting
    ) {
        this.owner = owner;
        this.energy = energy;
        this.accounting = accounting;
    }

    Registration prepareOverload(ECOCraftingDispatchRequest request) {
        var job = request.job();
        return ECOOverloadCpuAccountingBridge.prepare(
                owner,
                request.pattern(),
                job.link.getCraftingID(),
                job.finalOutput == null ? null : job.finalOutput.what(),
                job.waitingFor.list
        );
    }

    Prepared prepare(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double singlePower,
            IEnergyService service
    ) {
        return new Prepared(request, provider, singlePower, service);
    }

    /** Resource planning and ownership transfer are independent of the CPU that records the receipt. */
    static class Offer<R extends Request> {
        final R request;
        final ICraftingProvider provider;
        private final ECOCraftingEnergyTransaction energy;
        private final double singlePower;
        private final IEnergyService service;
        private final ECOPatternIdentity identity;
        private final Object2LongOpenHashMap<AEKey> inputs = new Object2LongOpenHashMap<>();
        private final Object2LongOpenHashMap<AEKey> waitingPerCraft = new Object2LongOpenHashMap<>();
        private final long arithmetic;

        Offer(
                R request,
                ICraftingProvider provider,
                double singlePower,
                IEnergyService service,
                ECOCraftingEnergyTransaction energy
        ) {
            this.request = request;
            this.provider = provider;
            this.energy = energy;
            this.singlePower = singlePower;
            this.service = service;
            this.identity = ECOPatternIdentity.of(request.pattern(), provider);

            long limit;
            try {
                // These are lookup totals only. Physical counters retain the pattern's sparse slot order.
                // Fast-path host entry limits do not constrain ordinary or external provider dispatch.
                for (var counter : request.inputs()) {
                    accumulate(counter, inputs);
                }
                accumulate(request.outputs(), waitingPerCraft);
                accumulate(request.remainders(), waitingPerCraft);
                limit = Math.min(arithmeticLimit(inputs), arithmeticLimit(waitingPerCraft));
            } catch (ArithmeticException overflow) {
                limit = 0L;
            }
            arithmetic = limit;
        }

        private static void accumulate(KeyCounter counter, Object2LongOpenHashMap<AEKey> totals) {
            if (counter != null) {
                for (var entry : counter) {
                    long count = entry.getLongValue();
                    if (count <= 0) {
                        continue;
                    }

                    totals.put(entry.getKey(), Math.addExact(totals.getLong(entry.getKey()), count));
                }
            }
        }

        private static long arithmeticLimit(Object2LongOpenHashMap<AEKey> totals) {
            long limit = Long.MAX_VALUE;
            for (var it = totals.values().iterator(); it.hasNext();) {
                limit = Math.min(limit, ECOBatchCraftingHelper.maxBatchSizeForAmount(it.nextLong()));
            }
            return limit;
        }

        @Nullable
        ECOBatchPlan planSingle() {
            return plan(1L, 1L, ECOBatchMode.SINGLE);
        }

        @Nullable
        ECOBatchPlan plan(long capacity, long quota) {
            return plan(capacity, quota, ECOBatchMode.LINEAR);
        }

        @Nullable
        private ECOBatchPlan plan(long capacity, long quota, ECOBatchMode mode) {
            long upper = Math.min(request.allowedCrafts(), arithmetic);
            upper = Math.min(upper, Math.max(0L, Math.min(capacity, quota)));
            upper = limitCycleBatch(upper);
            if (upper <= 0) {
                return null;
            }

            long material = materialLimit(upper);
            if (material == 0) {
                return null;
            }

            long waiting = waitingLimit(upper);
            long affordable = ECOBatchCraftingHelper.maxAffordableCrafts(
                    singlePower,
                    Math.min(material, waiting),
                    amount -> service.extractAEPower(amount, Actionable.SIMULATE, PowerMultiplier.CONFIG)
            );
            var limits = new ECOBatchLimits(
                    request.allowedCrafts(),
                    material,
                    capacity,
                    affordable,
                    waiting,
                    quota,
                    arithmetic,
                    Long.MAX_VALUE,
                    Long.MAX_VALUE
            );
            return PLANNER.plan(identity, limits, mode);
        }

        long limitCycleBatch(long upper) {
            return upper;
        }

        Map<AEKey, PlannerAmount> protectedSeeds() {
            return Map.of();
        }

        private long materialLimit(long upper) {
            var protectedSeeds = protectedSeeds();

            for (var it = inputs.object2LongEntrySet().fastIterator(); it.hasNext();) {
                var input = it.next();
                var seed = protectedSeeds.getOrDefault(input.getKey(), PlannerAmount.ZERO);
                var stock = ECOExactInventory.quantity(request.inventory(), input.getKey());
                // Arithmetic already bounds each aggregate debit to long, so excess stock cannot limit it.
                long available = stock.subtract(seed).max(PlannerAmount.ZERO).longValueSaturated();
                upper = Math.min(upper, available / input.getLongValue());
                if (upper == 0) {
                    break;
                }
            }
            return upper;
        }

        private long waitingLimit(long upper) {
            long waiting = Math.min(upper, ECOCraftingEnergyTransaction.maxSafeCrafts(singlePower));
            var waitingFor = request.boundedWaitingFor();
            if (waitingFor == null) {
                return waiting;
            }

            for (var it = waitingPerCraft.object2LongEntrySet().fastIterator(); it.hasNext();) {
                var output = it.next();
                long stored = waitingFor.get(output.getKey());
                if (stored < 0) {
                    return 0L;
                }

                waiting = Math.min(waiting, (Long.MAX_VALUE - stored) / output.getLongValue());
            }
            return waiting;
        }

        ECOBatchAdmission transfer(ECOBatchPlan plan, ECOBatchProvider submit) {
            return ECOBatchExecutor.execute(
                    plan,
                    request.inputs(), request.outputs(), request.remainders(),
                    request.inventory(), request.level(), request.jobId(),
                    () -> energy.reserve(service, singlePower, plan.craftCount()),
                    submit
            );
        }
    }

    final class Prepared extends Offer<ECOCraftingDispatchRequest> {
        private Prepared(
                ECOCraftingDispatchRequest request,
                ICraftingProvider provider,
                double singlePower,
                IEnergyService service
        ) {
            super(request, provider, singlePower, service, ECOLinearBatchDispatch.this.energy);
        }

        @Override
        long limitCycleBatch(long upper) {
            var runtime = request.job().executionRuntime;
            if (runtime == null || request.candidate() == null) {
                return upper;
            }
            return runtime.limitCycleBatch(request.candidate(), request.inputs(), request.inventory(), upper);
        }

        @Override
        Map<AEKey, PlannerAmount> protectedSeeds() {
            var runtime = request.job().executionRuntime;
            return runtime == null ? Map.of() : runtime.protectedStartupSeed(request.candidate());
        }

        long executeOrdinary(
                ECOBatchPlan plan,
                ECODispatchStallDiagnostics diagnostics,
                ECOBatchProvider submit
        ) {
            boolean single = plan.mode() == ECOBatchMode.SINGLE;
            var overload = single ? prepareOverload(request) : null;
            if (overload != null && !overload.canDispatch()) {
                return 0L;
            }

            var admission = execute(
                    plan,
                    single ? Path.ORDINARY : Path.PARALLEL,
                    overload,
                    submit
            );
            if (admission.status() == ECOBatchAdmission.Status.ACCEPTED) {
                diagnostics.progress(TickHandler.instance().getCurrentTick());
            } else if (admission.status() == ECOBatchAdmission.Status.REJECTED) {
                diagnostics.pushRejected(request.pattern(), provider);
            }

            return admission.acceptedCrafts();
        }

        ECOBatchAdmission executeProcessing(
                ECOBatchPlan plan,
                Path path,
                Registration overload,
                ECOBatchProvider submit
        ) {
            return execute(plan, path, overload, submit);
        }

        private ECOBatchAdmission execute(
                ECOBatchPlan plan,
                Path path,
                @Nullable Registration overload,
                ECOBatchProvider submit
        ) {
            ECOBatchAdmission admission;
            try {
                admission = transfer(plan, submit);
            } catch (ECOIndeterminateBatchException failure) {
                request.job().failPermanently("AMBIGUOUS_" + path + "_PROVIDER_OWNERSHIP");
                if (NEConfig.ecoDispatchWatchdogDebug) {
                    LOGGER.error(
                            "ECO {} provider {} has uncertain ownership. Job suspended without replaying inputs",
                            path,
                            provider.getClass().getName(),
                            failure
                    );
                }
                return ECOBatchAdmission.indeterminate();
            } catch (RuntimeException failure) {
                request.job().failPermanently(path + "_BATCH_SETTLEMENT_FAILURE");
                throw failure;
            }

            if (admission.status() != ECOBatchAdmission.Status.ACCEPTED) {
                return admission;
            }

            try {
                long accepted = admission.acceptedCrafts();
                if (overload != null) {
                    overload.registerAccepted(accepted);
                }

                var result = plan.mode() == ECOBatchMode.SINGLE
                        ? ECOCraftingDispatchResult.single(request.outputs(), request.remainders())
                        : ECOCraftingDispatchResult.linear(request, accepted);
                accounting.apply(request, result, provider);
            } catch (RuntimeException failure) {
                var ledger = path == Path.SCALED ? Path.PROCESSING : path;
                request.job().failPermanently("POST_ACCEPT_" + ledger + "_ACCOUNTING_FAILURE");
                throw failure;
            }

            return admission;
        }
    }
}
