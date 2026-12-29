package cn.dancingsnow.neoecoae.grid.crafting.execution.external;

import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.hooks.ticking.TickHandler;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProviders;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingDispatchResult;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingEnergyTransaction;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOProcessingPatternDispatcher;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOProcessingPatternDispatcher.ExternalRequest;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOProviderCursor;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputBuffer;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputPreview;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingInputResolver;
import cn.dancingsnow.neoecoae.grid.crafting.execution.input.ECOCraftingRemainderCache;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One accepted batch consumes one native CPU push slot. */
public final class ECOExternalCpuFastPath {
    private static final Logger LOGGER = LoggerFactory.getLogger("neoecoae");
    private final ECOCraftingEnergyTransaction energy;
    private final Runnable markDirty;
    private final ECOCraftingInputBuffer inputBuffer = new ECOCraftingInputBuffer();
    private final ECOCraftingRemainderCache remainderCache = ECOCraftingRemainderCache.shared();
    private final Object2LongOpenHashMap<AEKey> waitingTotals = new Object2LongOpenHashMap<>();
    private final ECOProcessingPatternDispatcher processing = new ECOProcessingPatternDispatcher();
    private final ECOProviderCursor cursor = new ECOProviderCursor();
    @Nullable
    private ListCraftingInventory previewInventory;
    @Nullable
    private ECOCraftingInputPreview inputPreview;

    public ECOExternalCpuFastPath(Runnable markDirty) {
        this.markDirty = markDirty;
        energy = new ECOCraftingEnergyTransaction(markDirty, () -> TickHandler.instance().getCurrentTick());
    }

    public void resetJob() {
        processing.reset();
        cursor.clear();
        waitingTotals.clear();
        previewInventory = null;
        inputPreview = null;
    }

    private boolean fitsWaiting(ECOExternalCpuJob access, ECOFastPathFacade.PreparedBatch batch) {
        waitingTotals.clear();
        try {
            for (var output : batch.outputs()) {
                waitingTotals.put(output.what(), Math.addExact(waitingTotals.getLong(output.what()), output.amount()));
            }
            for (var output : batch.remainders()) {
                waitingTotals.put(output.what(), Math.addExact(waitingTotals.getLong(output.what()), output.amount()));
            }
            for (var iterator = waitingTotals.object2LongEntrySet().fastIterator(); iterator.hasNext();) {
                var entry = iterator.next();
                Math.addExact(access.neoecoae$waitingFor().list.get(entry.getKey()), entry.getLongValue());
            }
            return true;
        } catch (ArithmeticException overflow) {
            return false;
        }
    }

    public void refundIdleCredit(IEnergyService power) {
        energy.returnIdleCredit(power);
    }

    public void read(CompoundTag tag) {
        resetJob();
        energy.readFromNBT(tag);
    }

    public void write(CompoundTag tag) {
        energy.writeToNBT(tag);
    }

    private ECOCraftingInputPreview preview(ListCraftingInventory inventory) {
        if (inputPreview == null || previewInventory != inventory) {
            previewInventory = inventory;
            inputPreview = new ECOCraftingInputPreview(inventory);
        } else {
            inputPreview.reset();
        }
        return inputPreview;
    }

    public int execute(
            Object job,
            ListCraftingInventory inventory,
            int maxPatterns,
            CraftingService crafting,
            IEnergyService power,
            Level level
    ) {
        energy.returnIdleCredit(power);
        if (!(job instanceof ECOExternalCpuJob access) || access.neoecoae$suspended() || maxPatterns <= 0) {
            return 0;
        }

        try {
            return dispatch(access, inventory, maxPatterns, crafting, power, level);
        } catch (RuntimeException failure) {
            // Do not let either native CPU replay inputs after an uncertain transfer or a ledger failure.
            access.neoecoae$suspended(true);
            markDirty.run();
            throw failure;
        }
    }

    private int dispatch(
            ECOExternalCpuJob access,
            ListCraftingInventory inventory,
            int maxPatterns,
            CraftingService crafting,
            IEnergyService power,
            Level level
    ) {
        long tick = TickHandler.instance().getCurrentTick();
        processing.beginTick(tick);
        cursor.beginPass(crafting, tick);
        boolean smartDoubling = crafting instanceof ECOCraftingNetworkSettings settings
                && settings.neoecoae$isSmartDoublingEnabled();
        var server = level.getServer();
        long deadline = server == null ? Long.MAX_VALUE : server.getNextTickTime();
        BooleanSupplier hasTime = () -> deadline == Long.MAX_VALUE || Util.getNanos() - deadline < 0;

        int dispatched = 0;
        var iterator = access.neoecoae$tasks().entrySet().iterator();
        while (iterator.hasNext() && dispatched < maxPatterns && !access.neoecoae$suspended()) {
            var task = iterator.next();
            var pattern = task.getKey();
            var progress = (ECOExternalCpuJob.Task) task.getValue();
            long limit = progress.neoecoae$value();
            if (limit < 2) {
                continue;
            }

            var providers = cursor.availableProviders(
                    pattern,
                    () -> crafting.getProviders(pattern),
                    hasTime,
                    provider -> !processing.isPaused(provider, pattern),
                    (provider, busy) -> {},
                    (provider, busy) -> !busy
            );
            ExternalRequest request = null;
            double singlePower = 0.0;
            while (providers.hasNext()) {
                var provider = providers.next();
                var parallel = ECOParallelCraftingProviders.find(provider);
                boolean verified = parallel != null || ECOParallelCraftingProviders.findFastPath(provider) != null;
                if (!verified && (!smartDoubling || !processing.canScaleExternal(provider, pattern))) {
                    continue;
                }
                if (ECOExternalProviderBlocking.isEnabled(provider)) {
                    continue;
                }

                if (request == null) {
                    var inputs = ECOCraftingInputResolver.extractPatternInputsFromDisposablePreview(
                            pattern, preview(inventory), level, inputBuffer, remainderCache
                    );
                    if (inputs == null) {
                        break;
                    }
                    singlePower = CraftingCpuHelper.calculatePatternPower(inputs);
                    request = new ExternalRequest(
                            access, pattern,
                            inputs, inputBuffer.outputs(), inputBuffer.remainders(),
                            limit, inventory, level
                    );
                }

                var result = verified
                        ? dispatchVerified(request, provider, parallel, singlePower, power)
                        : processing.dispatchExternal(
                                request, provider, singlePower, power, energy,
                                attempted -> cursor.advanceAfter(pattern, attempted),
                                hasTime
                        );
                if (result == null) {
                    continue;
                }

                progress.neoecoae$value(limit - result.acceptedCrafts());
                for (var output : result.outputs()) {
                    access.neoecoae$waitingFor().insert(output.what(), output.amount(), Actionable.MODULATE);
                }
                for (var remainder : result.remainders()) {
                    access.neoecoae$waitingFor().insert(remainder.what(), remainder.amount(), Actionable.MODULATE);
                    access.neoecoae$addRemainderItems(remainder.amount(), remainder.what().getType());
                }
                if (progress.neoecoae$value() == 0) {
                    iterator.remove();
                    cursor.forget(pattern);
                }
                markDirty.run();
                dispatched++;
                break;
            }
        }
        return dispatched;
    }

    @Nullable
    private ECOCraftingDispatchResult dispatchVerified(
            ExternalRequest request,
            ICraftingProvider provider,
            @Nullable ECOParallelCraftingProvider parallel,
            double singlePower,
            IEnergyService power
    ) {
        var batch = parallel != null
                ? ECOFastPathFacade.prepareParallel(
                        parallel, request.pattern(), request.inputs(), request.outputs(), request.remainders(),
                        request.inventory(), request.allowedCrafts(), singlePower, power,
                        request.level(), request.jobId()
                )
                : ECOFastPathFacade.prepare(
                        provider, request.pattern(), request.inputs(), request.outputs(), request.remainders(),
                        request.inventory(), request.allowedCrafts(), singlePower, power,
                        request.level(), request.jobId()
                );
        if (batch == null || batch.craftCount() < 2 || !fitsWaiting(request.job(), batch)) {
            return null;
        }

        cursor.advanceAfter(request.pattern(), provider);
        try {
            if (!batch.submit(amount -> energy.reserve(power, amount))) {
                return null;
            }
        } catch (ECOIndeterminateBatchException failure) {
            throw failure;
        } catch (RuntimeException rejected) {
            if (NEConfig.ecoDispatchWatchdogDebug) {
                LOGGER.warn("External CPU batch rejected; resources restored", rejected);
            }
            return null;
        }
        return ECOCraftingDispatchResult.batch(batch.craftCount(), batch.outputs(), batch.remainders());
    }
}
