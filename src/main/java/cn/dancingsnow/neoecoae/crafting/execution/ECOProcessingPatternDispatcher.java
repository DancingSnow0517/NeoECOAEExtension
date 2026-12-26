package cn.dancingsnow.neoecoae.crafting.execution;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import cn.dancingsnow.neoecoae.crafting.execution.batch.ECOBatchMaterializer;
import cn.dancingsnow.neoecoae.crafting.execution.batch.ECOBatchPlan;
import cn.dancingsnow.neoecoae.crafting.execution.batch.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.crafting.execution.batch.ECOBatchAdmission.StopReason;
import cn.dancingsnow.neoecoae.crafting.execution.ECOCraftingProviderDispatcher.ECOCraftingNormalPush;
import cn.dancingsnow.neoecoae.crafting.execution.ECOLinearBatchDispatch.Path;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAEPatternScaling;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderPatternIntrospection;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCallbacks;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtMatrixFastPath;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import cn.dancingsnow.neoecoae.integration.mekenergistics.ECOMekEnergisticsBatchCapability;
import cn.dancingsnow.neoecoae.integration.mmcr.ECOMmcrPatternDispatch;
import com.google.common.collect.MapMaker;
import com.y271727uy.computatio.api.math.SafeMath;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/**
 * Processing batches use the current simulation, explicit capacity or a counted receipt.
 */
final class ECOProcessingPatternDispatcher {
    private final ECOLinearBatchDispatch linear;
    private final Map<ICraftingProvider, Set<IPatternDetails>> paused = new Reference2ObjectOpenHashMap<>();
    // Hints survive provider rotation, but must not keep detached machines alive for a long-running job.
    private final Map<ICraftingProvider, Map<IPatternDetails, RetryOffer>> retryOffers =
            new MapMaker().weakKeys().makeMap();
    private long tick = Long.MIN_VALUE;

    ECOProcessingPatternDispatcher(ECOLinearBatchDispatch linear) {
        this.linear = linear;
    }

    void beginTick(long gameTick) {
        if (tick == gameTick) {
            return;
        }

        paused.clear();
        tick = gameTick;
    }

    void reset() {
        paused.clear();
        retryOffers.clear();
        tick = Long.MIN_VALUE;
    }

    void pause(ICraftingProvider provider, IPatternDetails pattern) {
        paused.computeIfAbsent(provider, ignored -> new ReferenceOpenHashSet<>()).add(pattern);
    }

    boolean isPaused(ICraftingProvider provider, IPatternDetails pattern) {
        var deferred = paused.get(provider);
        return deferred != null && deferred.contains(pattern);
    }

    @Nullable
    ECOProcessingBatch nativeBatch(ICraftingProvider provider, ECOCraftingDispatchRequest request) {
        var pattern = request.pattern();
        if (ECOAe2LtCallbacks.registered() && pattern instanceof IMolecularAssemblerSupportedPattern) {
            return ECOAe2LtMatrixFastPath.verifiedBatch(provider, request);
        }
        var batch = processingBatch(provider);
        return batch != null && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(pattern)) ? batch : null;
    }

    @Nullable
    ECOAe2LtDirectDispatch.Session inspectDirect(ECOCraftingDispatchRequest request, ICraftingProvider provider) {
        var pattern = request.pattern();
        return hasExternalInputs(pattern) && isProcessingPattern(ECOProviderPatternIntrospection.unwrap(pattern))
                ? ECOAe2LtDirectDispatch.inspect(provider, pattern, request.inputs(), request.allowedCrafts())
                : null;
    }

    boolean canScale(ICraftingProvider provider, IPatternDetails pattern) {
        return usesNativePush(provider)
                && hasExternalInputs(pattern)
                && pattern instanceof AEProcessingPattern
                && ECOProviderPatternIntrospection.unwrap(pattern) == pattern;
    }

    private static boolean hasExternalInputs(IPatternDetails pattern) {
        return pattern.supportsPushInputsToExternalInventory()
                && pattern.getInputs().length > 0
                && !pattern.getOutputs().isEmpty();
    }

    long dispatchNative(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            ECOProcessingBatch batchProvider,
            double onePower,
            IEnergyService service,
            Consumer<ICraftingProvider> mark
    ) {
        if (ECOExternalProviderBlocking.isEnabled(provider)) {
            return 0L;
        }

        var overload = linear.prepareOverload(request);
        if (!overload.canDispatch()) {
            return 0L;
        }

        long capacity;
        try {
            capacity = batchProvider.inspect(request.pattern(), request.inputs(), request.allowedCrafts());
        } catch (RuntimeException unavailable) {
            // Probing capacity transfers no ownership. Other providers can still take this task.
            pause(provider, request.pattern());
            return 0L;
        }

        var prepared = linear.prepare(request, provider, onePower, service);
        var plan = prepared.plan(capacity, Long.MAX_VALUE);
        if (plan == null) {
            return 0L;
        }

        var admission = prepared.executeProcessing(
                plan,
                Path.PROCESSING,
                overload,
                batch -> {
                    mark.accept(provider);

                    // Native APIs take one-copy counters plus a count; the materializer owns the total debit.
                    var prototype = ECOBatchMaterializer.scaleCounters(request.inputs(), 1L);
                    long leftover = batchProvider.submit(
                            batch.identity().originalPattern(),
                            prototype,
                            batch.craftCount()
                    );
                    if (leftover < 0 || leftover > batch.craftCount()) {
                        return ECOBatchAdmission.indeterminate();
                    }

                    long accepted = batch.craftCount() - leftover;
                    return accepted == 0
                            ? ECOBatchAdmission.rejected()
                            : ECOBatchAdmission.accepted(accepted, leftover == 0);
                }
        );
        if (!admission.canContinue()) {
            pause(provider, request.pattern());
        }

        return admission.acceptedCrafts();
    }

    long dispatchScaled(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double onePower,
            IEnergyService service,
            Consumer<ICraftingProvider> mark,
            ECOCraftingNormalPush normalPush,
            BooleanSupplier hasTime,
            @Nullable ECOAe2LtDirectDispatch.Session direct,
            @Nullable ECOMmcrPatternDispatch.Session mmcr
    ) {
        long transportLimit = direct == null ? Long.MAX_VALUE : direct.capacity();
        var overload = linear.prepareOverload(request);
        if (!overload.canDispatch()) {
            return 0L;
        }

        var prepared = linear.prepare(request, provider, onePower, service);
        long limit = request.allowedCrafts();
        boolean nativePush = direct == null && mmcr == null;
        var retries = nativePush ? retryOffers.get(provider) : null;
        var probe = retries == null ? null : retries.get(request.pattern());
        long firstOffer = probe == null ? limit : Math.min(probe.copies(), limit);
        long lastRejected = probe == null ? 0L : probe.lastRejected();
        RetryOffer nextOffer = null;
        long acceptedCrafts = 0L;
        boolean canContinue = false;
        boolean allowOfferAfterDeadline = true;

        // Retry capacity refusals here. A successful push yields to the next candidate.
        while (!request.job().suspended
                && (allowOfferAfterDeadline || hasTime.getAsBoolean())
                && !provider.isBusy()
                && (direct != null || !ECOExternalProviderBlocking.isEnabled(provider))) {
            allowOfferAfterDeadline = false;
            var fundedPlan = prepared.plan(transportLimit, firstOffer);
            if (fundedPlan == null) {
                break;
            }

            // MMCR previews which native lane the offered materials can actually fund.
            long offer = mmcr == null
                    ? fundedPlan.craftCount()
                    : mmcr.suggestCopies(request.inputs(), fundedPlan.craftCount());
            if (offer <= 0L) {
                break;
            }

            var plan = offer == fundedPlan.craftCount()
                    ? fundedPlan
                    : new ECOBatchPlan(fundedPlan.identity(), offer, fundedPlan.mode(), fundedPlan.limits());
            // A retry down to one copy can still put two different items in competition for the last slot.
            boolean checkInputs = nativePush
                    && (offer > 1 || ECOProcessingExecutionPattern.hasMultipleItems(request.inputs()));
            IPatternDetails executionPattern = checkInputs
                    ? new ECOProcessingExecutionPattern(request.pattern(), offer)
                    : request.pattern();

            var admission = prepared.executeProcessing(
                    plan,
                    Path.SCALED,
                    overload,
                    batch -> {
                        mark.accept(provider);
                        if (direct != null) {
                            return direct.submit(batch.craftCount());
                        }

                        if (mmcr != null) {
                            return mmcr.submit(batch.inputCounters(), batch.craftCount());
                        }

                        // Only this external API boundary needs an AE2 pattern-shaped execution view.
                        // The task, plan and accounting retain the original pattern identity.
                        var scaledRequest = request.forPush(executionPattern, batch);
                        boolean accepted = normalPush.push(scaledRequest, provider);
                        return scaledAdmission(accepted, batch.craftCount(), provider.isBusy());
                    }
            );

            if (admission.status() == ECOBatchAdmission.Status.INDETERMINATE) {
                return 0L;
            }

            if (admission.status() == ECOBatchAdmission.Status.REJECTED) {
                // Only a zero-ownership capacity refusal permits another attempt.
                if (admission.stopReason() != StopReason.CAPACITY
                        || offer <= 1
                        || !(executionPattern instanceof ECOProcessingExecutionPattern scaled)) {
                    break;
                }

                boolean outOfTime = !hasTime.getAsBoolean();
                long retry = outOfTime && probe != null
                        ? scaled.retryCopies(probe.lastAccepted())
                        : scaled.retryCopies();
                if (retry >= offer) {
                    break;
                }

                lastRejected = offer;
                if (outOfTime) {
                    allowOfferAfterDeadline = true;
                    if (transportLimit != Long.MAX_VALUE) {
                        // Keep the single-copy fallback for this tick, then resume the interrupted search.
                        nextOffer = new RetryOffer(Math.max(2L, retry), 0L, offer);
                        retry = 1L;
                    }
                }
                transportLimit = retry;
                continue;
            }

            acceptedCrafts = admission.acceptedCrafts();
            canContinue = admission.canContinue() && admission.fullyInsertedCrafts() == offer;
            break;
        }

        if (nextOffer == null && acceptedCrafts > 0 && acceptedCrafts < limit
                && (probe != null || lastRejected > 0L)) {
            nextOffer = RetryOffer.afterAcceptance(acceptedCrafts, lastRejected);
        }

        if (nextOffer != null) {
            retryOffers.computeIfAbsent(provider, ignored -> new Reference2ObjectOpenHashMap<>())
                    .put(request.pattern(), nextOffer);
        } else if (probe != null) {
            retries.remove(request.pattern());
            if (retries.isEmpty()) {
                retryOffers.remove(provider);
            }
        }

        // A fully inserted batch can return on the next round, even within this tick.
        if (acceptedCrafts < limit && !canContinue) {
            pause(provider, request.pattern());
        }

        return acceptedCrafts;
    }

    private record RetryOffer(long copies, long lastAccepted, long lastRejected) {
        static RetryOffer afterAcceptance(long accepted, long rejected) {
            if (accepted >= rejected) {
                return new RetryOffer(SafeMath.saturatingMultiply(accepted, 2L), accepted, 0L);
            }

            // Probe between the known sizes. Once adjacent, retry the refused size to detect growth.
            long next = accepted + Math.max(1L, (rejected - accepted) / 2L);
            return new RetryOffer(next, accepted, rejected);
        }
    }

    private static ECOBatchAdmission scaledAdmission(boolean accepted, long offered, boolean busy) {
        if (!accepted) {
            return ECOBatchAdmission.rejected(busy ? StopReason.TARGET_UNAVAILABLE : StopReason.CAPACITY);
        }

        if (busy) {
            return ECOBatchAdmission.accepted(offered, 0L, StopReason.BUFFERED);
        }

        return ECOBatchAdmission.accepted(offered, offered, StopReason.NONE);
    }

    private static boolean isProcessingPattern(Object pattern) {
        return pattern instanceof AEProcessingPattern || ECOAdvancedAEPatternScaling.isAdvancedPattern(pattern);
    }

    // Only inherited AE2 pushes are guaranteed to pass through the same simulation hook.
    private static final ClassValue<Boolean> NATIVE_PUSH = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("pushPattern", IPatternDetails.class, KeyCounter[].class)
                        .getDeclaringClass() == PatternProviderLogic.class;
            } catch (NoSuchMethodException | SecurityException unavailable) {
                return false;
            }
        }
    };

    private static boolean usesNativePush(ICraftingProvider provider) {
        return provider instanceof PatternProviderLogic && NATIVE_PUSH.get(provider.getClass());
    }

    private static @Nullable ECOProcessingBatch processingBatch(ICraftingProvider provider) {
        // Prefer Mek-E's smart queue. AE2LT opts in only providers without adaptive ramps.
        var mek = ECOMekEnergisticsBatchCapability.open(provider);
        return mek != null ? mek : ECOAe2LtCallbacks.processingProvider(provider);
    }
}
