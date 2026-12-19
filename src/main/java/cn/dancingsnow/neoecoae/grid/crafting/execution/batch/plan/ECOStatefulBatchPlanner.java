package cn.dancingsnow.neoecoae.grid.crafting.execution.batch.plan;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchExecutor;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.state.ECOStatefulBatchCalculator;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Prepares a batch for the selected provider; job accounting remains owned by the CPU. */
public final class ECOStatefulBatchPlanner {
    private static final Logger LOGGER = LoggerFactory.getLogger(NeoECOAE.MOD_ID);

    private ECOStatefulBatchPlanner() {}

    @Nullable
    public static PreparedBatch prepare(
            ECOFastPathDispatchProvider provider,
            IPatternDetails pattern,
            KeyCounter[] inputs,
            KeyCounter outputs,
            KeyCounter containers,
            ListCraftingInventory inventory,
            long maxCrafts,
            double power,
            IEnergyService energyService,
            Level level,
            @Nullable UUID craftingJobId
    ) {
        return prepare(
                provider,
                pattern,
                inputs,
                outputs,
                containers,
                inventory,
                maxCrafts,
                power,
                energyService,
                level,
                craftingJobId,
                false
        );
    }

    @Nullable
    public static PreparedBatch prepare(
            ECOFastPathDispatchProvider provider,
            IPatternDetails pattern,
            KeyCounter[] inputs,
            KeyCounter outputs,
            KeyCounter containers,
            ListCraftingInventory inventory,
            long maxCrafts,
            double power,
            IEnergyService energyService,
            Level level,
            @Nullable UUID craftingJobId,
            boolean exactOrder
    ) {
        return prepare(provider, pattern, inputs, outputs, containers, inventory, maxCrafts, power,
                energyService, level, craftingJobId, exactOrder, false);
    }

    @Nullable
    public static PreparedBatch prepareAllocated(
            ECOFastPathDispatchProvider provider, IPatternDetails pattern, KeyCounter[] inputs,
            KeyCounter outputs, ListCraftingInventory inventory, long maxCrafts, Level level, UUID craftingJobId) {
        return prepare(provider, pattern, inputs, outputs, new KeyCounter(), inventory, maxCrafts, 0,
            null, level, craftingJobId, false, true);
    }

    @Nullable
    private static PreparedBatch prepare(
            ECOFastPathDispatchProvider provider, IPatternDetails pattern,
            KeyCounter[] inputs, KeyCounter outputs, KeyCounter containers,
            ListCraftingInventory inventory, long maxCrafts, double power, IEnergyService energyService,
            Level level, UUID craftingJobId, boolean exactOrder, boolean statelessOnly) {
        if (maxCrafts <= 0) {
            return null;
        }

        try {
            var context = ECOBatchDispatchContext.create(
                    pattern,
                    inputs,
                    outputs,
                    containers,
                    level,
                    craftingJobId
            );
            var preparation = provider.eco$prepareFastPath(context);
            if (preparation == null || pattern.getDefinition() == null) {
                return null;
            }

            var calculator = preparation.statefulCalculator();
            if (statelessOnly && (calculator != null || preparation.statefulCalculatorRequired())) {
                return null;
            }
            boolean exactInputs = exactOrder
                    && inventory instanceof ECOExactInventory exact
                    && exact.isEnabled()
                    && preparation.supportsExactInputs()
                    && calculator == null;
            long upper = Math.min(maxCrafts, preparation.capacity());
            upper = Math.min(upper, arithmeticLimit(context, preparation, exactInputs));
            if (upper <= 0L) {
                return null;
            }

            var perCopy = context.inputItems();
            ECOStatefulBatchCalculator.BatchContract statefulBatch = null;
            long available;
            if (calculator != null) {
                statefulBatch = calculator.prepareBatch(inventory, upper);
                if (statefulBatch == null || statefulBatch.craftCount() > upper) {
                    return null;
                }
                available = statefulBatch.craftCount();
            } else if (exactInputs) {
                available = ECOExactBatchPlanner.limitByInventory(
                        context,
                        inventory,
                        PlannerAmount.of(upper),
                        Map.of()
                ).longValueExact();
            } else {
                available = ECOBatchCraftingHelper.maxCraftsFromInventory(inventory, perCopy, upper);
            }

            long size = ECOBatchCraftingHelper.maxAffordableCrafts(
                    power,
                    available,
                    amount -> energyService.extractAEPower(amount, Actionable.SIMULATE, PowerMultiplier.CONFIG)
            );
            if (size <= 0L) {
                return null;
            }

            if (calculator != null && size != available) {
                statefulBatch = calculator.prepareBatch(inventory, size);
                if (statefulBatch == null || statefulBatch.craftCount() != size) {
                    return null;
                }
            }

            List<GenericStack> inputTotal;
            List<GenericStack> remainderTotal;
            if (statefulBatch != null) {
                inputTotal = statefulBatch.inputs();
                remainderTotal = statefulBatch.remainders();
            } else {
                inputTotal = exactInputs ? List.of() : ECOBatchCraftingHelper.multiply(perCopy, size);
                remainderTotal = ECOBatchCraftingHelper.multiply(context.containerItems(), size);
            }

            Map<AEKey, BigInteger> exactTotal = exactInputs ? ECOExactInventory.totals(perCopy, size) : Map.of();
            var outputTotal = ECOBatchCraftingHelper.multiply(context.outputs(), size);
            var batch = new ECOFastPathDispatchProvider.Batch(
                    size,
                    inputTotal,
                    outputTotal,
                    remainderTotal,
                    exactTotal
            );
            return new PreparedBatch(
                    size,
                    inputTotal,
                    outputTotal,
                    remainderTotal,
                    ECOBatchCraftingHelper.energyRequest(power, size),
                    () -> preparation.push(batch),
                    exactTotal
            );
        } catch (RuntimeException unavailable) {
            if (NEConfig.ecoDispatchWatchdogDebug) {
                LOGGER.debug("ECO batch preparation unavailable; no inputs extracted", unavailable);
            }
            return null;
        }
    }

    private static long arithmeticLimit(
            ECOBatchDispatchContext context,
            ECOFastPathDispatchProvider.Preparation preparation,
            boolean exactInputs
    ) {
        var calculator = preparation.statefulCalculator();
        if (calculator != null) {
            return calculator.arithmeticBatchLimit();
        }

        if (preparation.statefulCalculatorRequired()) {
            if (!context.isNormalRecipe()) {
                return 0L;
            }
            if (!exactInputs) {
                return context.execution().arithmeticBatchLimit();
            }
        }

        return ECOBatchCraftingHelper.maxBatchSizeForPerCraftStacks(
                exactInputs ? List.of() : context.inputItems(),
                context.outputs(),
                context.containerItems()
        );
    }

    public record PreparedBatch(
            long craftCount,
            List<GenericStack> inputTotal,
            List<GenericStack> outputs,
            List<GenericStack> remainders,
            double power,
            BooleanSupplier dispatch,
            Map<AEKey, BigInteger> exactInputs
    ) {
        public PreparedBatch(
                long count,
                List<GenericStack> inputs,
                List<GenericStack> outputs,
                List<GenericStack> remainders,
                double power,
                BooleanSupplier dispatch
        ) {
            this(count, inputs, outputs, remainders, power, dispatch, Map.of());
        }

        public Map<AEKey, BigInteger> exactInputTotal() {
            return exactInputs.isEmpty() ? ECOExactInventory.totals(inputTotal, 1) : exactInputs;
        }

        @Override
        public List<GenericStack> inputTotal() {
            if (exactInputs.isEmpty()) {
                return inputTotal;
            }

            return exactInputs.entrySet().stream()
                    .map(entry -> new GenericStack(entry.getKey(), entry.getValue().longValueExact()))
                    .collect(Collectors.toCollection(ArrayList::new));
        }

        public PreparedBatch {
            BooleanSupplier target = dispatch;
            AtomicBoolean submitted = new AtomicBoolean();
            dispatch = () -> {
                if (!submitted.compareAndSet(false, true)) {
                    throw new IllegalStateException("Batch already submitted");
                }
                return target.getAsBoolean();
            };
        }

        /** All physical ownership and rollback are handled by the shared batch executor. */
        public boolean submit(ListCraftingInventory inventory, ECOFastPathFacade.Reservation energy) {
            return ECOBatchExecutor.executePrepared(
                    inventory,
                    inputTotal,
                    exactInputs,
                    energy,
                    dispatch::getAsBoolean
            );
        }
    }
}
