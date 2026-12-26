package cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogic;
import cn.dancingsnow.neoecoae.grid.crafting.amount.NEMath;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission.StopReason;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingProviderDispatcher.ECOCraftingNormalPush;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOLinearBatchDispatch.Path;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAEPatternScaling;
import cn.dancingsnow.neoecoae.integration.ae2.ECOExternalProviderBlocking;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderPatternIntrospection;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtDirectDispatch;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import cn.dancingsnow.neoecoae.integration.gregtech.ECOGregTechProcessingDispatch;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.PatternProviderLogicAccessor;
import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Processing batches use the current simulation, explicit capacity or a counted receipt.
 */
final class ECOProcessingPatternDispatcher {
    private static final List<String> DIRECTIONAL_ACCESSORS =
        List.of("getProviderMode", "getWirelessDispatchMode", "getPushDirection");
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

    boolean canProcess(IPatternDetails pattern) {
        return hasExternalInputs(pattern) && ECOProviderPatternIntrospection.isProcessingPattern(pattern);
    }

    private static boolean hasExternalInputs(IPatternDetails pattern) {
        return pattern.supportsPushInputsToExternalInventory()
                && pattern.getInputs().length > 0
                && pattern.getOutputs().length > 0;
    }

    boolean canScale(ECOCraftingDispatchRequest request, ICraftingProvider provider, boolean smartDoubling) {
        var pattern = request.pattern();
        if (ECOGregTechProcessingDispatch.isBatchProvider(provider)) {
            return hasExternalInputs(pattern) && ECOGregTechProcessingDispatch.supportsInputs(request.inputs());
        }
        if (!smartDoubling || ECOProviderPatternIntrospection.unwrap(pattern) != pattern) {
            return false;
        }

        var logic = providerLogic(provider);
        boolean advanced = ECOAdvancedAEPatternScaling.isProvider(logic);
        if (!advanced && (!(logic instanceof PatternProviderLogicAccessor)
                || !NATIVE_PUSH.get(logic.getClass())
                || ECOAdvancedAEPatternScaling.isAdvancedPattern(pattern))) {
            return false;
        }

        // Directional and wireless transports may split an offer across multiple destinations.
        for (String method : DIRECTIONAL_ACCESSORS) {
            try {
                var accessor = ProcessingReflection.publicNoArgMethod(provider.getClass(), method);
                if (accessor == null) {
                    continue;
                }
                Object value = accessor.invoke(provider);
                if (value != null && !value.toString().equalsIgnoreCase("NORMAL")) {
                    return false;
                }
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                return false;
            }
        }
        return true;
    }

    private static Object providerLogic(ICraftingProvider provider) {
        if (provider instanceof PatternProviderLogic || ECOAdvancedAEPatternScaling.isProvider(provider)) {
            return provider;
        }
        try {
            var accessor = ProcessingReflection.publicNoArgMethod(provider.getClass(), "getLogic");
            return accessor == null ? null : accessor.invoke(provider);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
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

    long dispatchNative(
            ECOCraftingDispatchRequest request,
            ICraftingProvider provider,
            double onePower,
            IEnergyService service,
            Consumer<ICraftingProvider> mark,
            ECOAe2LtDirectDispatch.Session direct
    ) {
        var overload = linear.prepareOverload(request);
        if (!overload.canDispatch()) {
            return 0L;
        }

        if (direct.capacity() <= 0L) {
            pause(provider, request.pattern());
            return 0L;
        }

        var prepared = linear.prepare(request, provider, onePower, service);
        var plan = prepared.plan(direct.capacity(), request.allowedCrafts());
        if (plan == null) {
            pause(provider, request.pattern());
            return 0L;
        }

        var admission = prepared.executeProcessing(
                plan, Path.PROCESSING, overload,
                batch -> {
                    mark.accept(provider);
                    return direct.submit(batch.craftCount());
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
            ECOCraftingDispatchBudget budget
    ) {
        var overload = linear.prepareOverload(request);
        if (!overload.canDispatch()) {
            return 0L;
        }

        boolean gtBatch = ECOGregTechProcessingDispatch.isBatchProvider(provider);
        Object logic = gtBatch ? provider : providerLogic(provider);
        boolean nativePush = !gtBatch && !ECOAdvancedAEPatternScaling.isProvider(logic);
        Object target = logic == null ? provider : logic;
        var scaling = ECOGregTechProcessingDispatch.inputScaling(target);
        var prepared = linear.prepareProcessing(request, provider, onePower, service, scaling);
        long limit = request.allowedCrafts();
        long transportLimit = Long.MAX_VALUE;

        var retries = retryOffers.get(provider);
        var probe = retries == null ? null : retries.get(request.pattern());
        long firstOffer = probe == null ? limit : Math.min(probe.copies(), limit);
        long lastRejected = probe == null ? 0L : probe.lastRejected();
        RetryOffer nextOffer = null;

        long acceptedCrafts = 0L;
        boolean canContinue = false;
        boolean offerIncludedInStep = true;

        // Only capacity refusals retry here. A successful batch yields to the next candidate.
        while (!request.job().suspended
                && !request.job().isProcessingStepStopped(request.pattern())
                && (offerIncludedInStep || budget.tryStartStep())
                && !provider.isBusy()
                && !ECOExternalProviderBlocking.isEnabled(provider)) {
            offerIncludedInStep = false;
            var plan = prepared.plan(transportLimit, firstOffer);
            if (plan == null) {
                break;
            }

            if (gtBatch) {
                long capacity = ECOGregTechProcessingDispatch.maxOperations(
                        target, request.pattern(), request.inputs(), plan.craftCount()
                );
                if (capacity < plan.craftCount()) {
                    plan = prepared.plan(capacity, firstOffer);
                    if (plan == null) {
                        break;
                    }
                }
            }

            long offer = plan.craftCount();
            var executionPattern = executionPattern(request, offer, scaling, nativePush);
            var admission = prepared.executeProcessing(
                    plan, Path.SCALED, overload,
                    batch -> {
                        mark.accept(provider);
                        if (gtBatch) {
                            boolean accepted = ECOGregTechProcessingDispatch.pushBuffer(
                                    provider, request.pattern(), executionPattern, batch.inputCounters()
                            );
                            return scaledAdmission(accepted, batch.craftCount(), provider.isBusy());
                        }

                        var scaledRequest = request.forPush(executionPattern, batch);
                        boolean accepted = normalPush.push(scaledRequest, provider);
                        boolean buffered = logic instanceof PatternProviderLogicAccessor accessor
                                && !accessor.neoecoae$getSendList().isEmpty();
                        return scaledAdmission(accepted, batch.craftCount(), buffered || provider.isBusy());
                    }
            );

            if (admission.status() == ECOBatchAdmission.Status.INDETERMINATE) {
                return 0L;
            }
            if (admission.status() == ECOBatchAdmission.Status.REJECTED) {
                if (admission.stopReason() != StopReason.CAPACITY || offer <= 1) {
                    break;
                }

                boolean outOfSteps = !budget.hasSteps();
                long lastAccepted = outOfSteps && probe != null ? probe.lastAccepted() : 0L;
                long retry = executionPattern instanceof ECOProcessingExecutionPattern scaled
                        ? scaled.retryCopies(lastAccepted) : 1L;
                if (retry >= offer) {
                    break;
                }

                lastRejected = offer;
                if (outOfSteps) {
                    offerIncludedInStep = true;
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
                return new RetryOffer(NEMath.saturatingMultiply(accepted, 2L), accepted, 0L);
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


    private static IPatternDetails executionPattern(
            ECOCraftingDispatchRequest request,
            long offer,
            ECOBatchInputScaling scaling,
            boolean nativePush
    ) {
        var pattern = request.pattern();
        // Even one copy can put two different items in competition for the last slot.
        if (offer == 1 && (!nativePush || !ECOProcessingExecutionPattern.hasMultipleItems(request.inputs()))) {
            return pattern;
        }
        if (ECOAdvancedAEPatternScaling.isAdvancedPattern(pattern)) {
            return ECOAdvancedAEPatternScaling.scale(pattern, offer);
        }
        return new ECOProcessingExecutionPattern(pattern, offer, scaling);
    }
}
