package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import appeng.api.networking.IGrid;
import appeng.api.stacks.KeyCounter;
import appeng.hooks.ticking.TickHandler;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider.Batch;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider.ExactPreparation;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider.Preparation;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity.BatchFastPathOffer;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity.VirtualFastPathOffer;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOExtractedPatternExecution;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.state.ECOStatefulBatchCalculator;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOVerifiedFastPathExecution;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOVerifiedFastPathRecipe;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOVerifiedVirtualExecution;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingNetworkCluster;
import com.google.common.collect.MapMaker;
import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Owns worker selection and the ordinary/FastPath dispatch contract for one pattern bus. */
final class ECOCraftingPatternBusDispatcher {
    private final ECOCraftingPatternBusBlockEntity host;
    /** Ordinary one-craft dispatch follows AdvancedAE's successful-target round-robin. */
    private int roundRobinIndex;
    private final Map<Object, OfferScope> issuedOffers = new MapMaker().weakKeys().makeMap();

    ECOCraftingPatternBusDispatcher(ECOCraftingPatternBusBlockEntity host) {
        this.host = host;
    }

    boolean pushPattern(appeng.api.crafting.IPatternDetails patternDetails, KeyCounter[] inputHolder,
                        @Nullable UUID craftingJobId) {
        Level level = host.getLevel();
        ECOExtractedPatternExecution execution = level == null
            ? ECOExtractedPatternExecution.slow(patternDetails, inputHolder)
            : ECOExtractedPatternExecution.fromProviderPush(patternDetails, inputHolder, level);
        return pushPattern(execution, craftingJobId);
    }

    /** Ordinary single-craft fallback without another FastPath lookup. */
    boolean pushPatternSlow(appeng.api.crafting.IPatternDetails pattern,
                            KeyCounter[] inputs, @Nullable UUID craftingJobId) {
        return pushPattern(ECOExtractedPatternExecution.slow(pattern, inputs), craftingJobId);
    }

    boolean pushPattern(ECOExtractedPatternExecution execution, @Nullable UUID craftingJobId) {
        var cluster = host.getCraftingCluster();
        if (execution.molecularPattern() == null || currentController() == null || cluster == null) {
            return false;
        }
        // Match AdvancedAE's ordinary provider routing: visit reachable workers from a rotating cursor and advance
        // only after a successful push. Batch offers use the capacity-ranked path below, but a single craft should
        // not keep concentrating on the worker with the most free slots.
        var candidates = cluster.getDispatchCandidates();
        if (candidates.size() == 0) return false;
        int start = Math.floorMod(roundRobinIndex, candidates.size());
        int from = start;
        int end = candidates.size();
        while (true) {
            var candidate = candidates.next(from);
            if (candidate == null || candidate.index() >= end) {
                if (end == start || start == 0) return false;
                from = 0;
                end = start;
                continue;
            }
            var worker = candidate.worker();
            if (cluster.isDispatchCandidate(worker)
                    && host.recordProcessingTarget(worker, worker.pushPattern(execution, craftingJobId))) {
                roundRobinIndex = (candidate.index() + 1) % candidates.size();
                return true;
            }
            if (host.getCraftingCluster() != cluster || cluster.getDispatchCandidates() != candidates) return false;
            from = candidate.index() + 1;
        }
    }

    @Nullable
    Preparation prepareFastPath(ECOBatchDispatchContext context) {
        var controller = currentController();
        if (controller == null || context.level() != host.getLevel()) {
            return null;
        }

        var execution = context.execution();
        if (!execution.canUseFastPath()) {
            return null;
        }

        var offer = selectOffer(controller, execution);
        if (offer == null) {
            return null;
        }

        long capacity = offer.capacity();
        if (capacity <= 0L) {
            return null;
        }

        var calculator = ECOStatefulBatchCalculator.create(offer.recipe(), execution);
        var jobId = context.craftingJobId();
        return new Preparation(
                capacity,
                calculator,
                !offer.recipe().isStatelessWithoutRemainders(),
                batch -> batch.craftCount() <= capacity && submit(offer, batch, jobId)
        );
    }

    private boolean submit(OfferScope offer, Batch batch, @Nullable UUID jobId) {
        if (!validatesOffer(offer, batch.craftCount())) {
            return false;
        }

        var worker = offer.worker();
        if (offer.virtual()) {
            var verified = offer.recipe().withVirtualBatch(
                    batch.craftCount(),
                    jobId,
                    batch.inputTotal(),
                    batch.outputTotal(),
                    batch.remainingTotal()
            );
            return verified != null && host.recordProcessingTarget(worker, worker.pushVirtualBatch(verified));
        }

        var verified = offer.recipe().withBatch(
                Math.toIntExact(batch.craftCount()),
                jobId,
                batch.inputTotal(),
                batch.outputTotal(),
                batch.remainingTotal()
        );
        return verified != null && host.recordProcessingTarget(worker, worker.pushBatch(verified));
    }

    @Nullable
    ExactPreparation prepareExactFastPath(ECOBatchDispatchContext context, BigInteger requested) {
        var controller = currentController();
        var jobId = context.craftingJobId();
        if (requested.signum() <= 0
                || controller == null
                || !controller.isFullVirtualCraftingMode()
                || context.level() != host.getLevel()
                || jobId == null) {
            return null;
        }

        var execution = context.execution();
        if (!execution.canUseFastPath()) {
            return null;
        }

        var offer = selectOffer(controller, execution);
        if (offer == null || !offer.virtual() || offer.recipe().reusableStateModel() != null
                || offer.recipe().durabilityModel() != null) {
            return null;
        }

        return new ExactPreparation(
                requested,
                () -> {
                    if (!validatesOffer(offer, 1L)) {
                        return false;
                    }

                    var worker = offer.worker();
                    boolean accepted = worker.pushExactVirtualBatch(offer.recipe(), requested, jobId);
                    return host.recordProcessingTarget(worker, accepted);
                }
        );
    }

    private @Nullable ECOCraftingSystemBlockEntity currentController() {
        var cluster = host.getCraftingCluster();
        var controller = host.getCraftingController();
        if (host.isRemoved()
                || cluster == null
                || cluster.isDestroyed()
                || controller == null
                || controller.isRemoved()
                || controller.getCluster() != cluster) {
            return null;
        }
        return controller;
    }

    @Nullable
    private OfferScope selectOffer(
            ECOCraftingSystemBlockEntity controller,
            ECOExtractedPatternExecution execution
    ) {
        var cluster = host.getCraftingCluster();
        if (cluster == null || controller.getCluster() != cluster) {
            return null;
        }

        var best = cluster.getDispatchCandidates().best();
        if (best == null || !cluster.isDispatchCandidate(best.worker())) {
            return null;
        }

        // Recipe-level verification is shared knowledge, so it is resolved once for the whole search instead of
        // once per candidate worker.
        var lookup = cluster.getFastPathCache().lookup(
                execution,
                TickHandler.instance().getCurrentTick(),
                AE2PatternIntrospection.reloadGeneration()
        );
        var recipe = lookup.recipe();
        if (recipe == null || !recipe.isVerifiedFor(execution)) {
            return null;
        }

        var network = cluster.getNetworkCluster();
        return new OfferScope(
                best,
                recipe,
                controller.isFullVirtualCraftingMode(),
                cluster,
                controller,
                controller.getMainNode().getGrid(),
                network,
                cluster.getDispatchGeneration(),
                network == null ? 0 : network.getDispatchGeneration()
        );
    }

    private boolean validatesOffer(OfferScope offer, long crafts) {
        var controller = currentController();
        if (controller == null
                || controller != offer.controller()
                || host.getCraftingCluster() != offer.cluster()
                || controller.getMainNode().getGrid() != offer.grid()) {
            return false;
        }

        var cluster = offer.cluster();
        var network = cluster.getNetworkCluster();
        long requiredSlots = offer.virtual() ? 1L : crafts;
        return cluster.getDispatchGeneration() == offer.clusterGeneration()
                && network == offer.network()
                && (network == null || network.getDispatchGeneration() == offer.networkGeneration())
                && cluster.isDispatchCandidate(offer.worker())
                && offer.recipe().isIssuedBy(cluster.getFastPathCache())
                && controller.isFullVirtualCraftingMode() == offer.virtual()
                && offer.worker().getAvailableBatchCapacity() >= requiredSlots;
    }

    private record OfferScope(
            ECOCraftingPatternDispatch.Candidate candidate,
            ECOVerifiedFastPathRecipe recipe,
            boolean virtual,
            NECraftingCluster cluster,
            ECOCraftingSystemBlockEntity controller,
            @Nullable IGrid grid,
            @Nullable NECraftingNetworkCluster network,
            long clusterGeneration,
            long networkGeneration
    ) {
        ECOCraftingWorkerBlockEntity worker() {
            return candidate.worker();
        }

        long capacity() {
            if (virtual) {
                return recipe.statefulDispatchArithmeticBatchLimit();
            }

            int slots = batchSize(Integer.MAX_VALUE);
            if (slots <= 0) {
                return 0L;
            }

            return controller.getCraftingCoolantCraftLimit(5, controller.getEffectiveOverclockTimes(), slots);
        }

        int batchSize(int requested) {
            return ECOCraftingPatternBusBlockEntity.calculateBatchOfferSize(
                    requested,
                    candidate.availableSlots(),
                    controller.getDispatchThreadCapacity(),
                    recipe.statefulDispatchArithmeticBatchLimit()
            );
        }
    }

    @Nullable
    VirtualFastPathOffer findVirtualFastPathOffer(ECOExtractedPatternExecution execution) {
        var controller = currentController();
        if (controller == null || !controller.isFullVirtualCraftingMode()) {
            return null;
        }

        var scope = selectOffer(controller, execution);
        if (scope == null || !scope.virtual()) {
            return null;
        }

        var offer = new VirtualFastPathOffer(scope.worker(), scope.recipe());
        issuedOffers.put(offer, scope);
        return offer;
    }

    @Nullable
    BatchFastPathOffer findBatchFastPathOffer(ECOExtractedPatternExecution execution, int requestedBatchSize) {
        var controller = currentController();
        if (controller == null || requestedBatchSize <= 0 || controller.isFullVirtualCraftingMode()) {
            return null;
        }

        var scope = selectOffer(controller, execution);
        if (scope == null || scope.virtual()) {
            return null;
        }

        int size = scope.batchSize(requestedBatchSize);
        if (size <= 0) {
            return null;
        }

        var offer = new BatchFastPathOffer(scope.worker(), scope.recipe(), size);
        issuedOffers.put(offer, scope);
        return offer;
    }

    boolean acceptVerifiedBatch(ECOVerifiedFastPathExecution verified, @Nullable BatchFastPathOffer offer) {
        if (offer == null || verified.recipe() != offer.recipe() || verified.batchSize() > offer.maxBatchSize()) {
            return false;
        }

        var scope = issuedOffers.get(offer);
        return scope != null
                && validatesOffer(scope, verified.batchSize())
                && host.recordProcessingTarget(scope.worker(), scope.worker().pushBatch(verified));
    }

    boolean pushVirtualBatch(ECOVerifiedVirtualExecution verified, @Nullable VirtualFastPathOffer offer) {
        if (offer == null || verified.recipe() != offer.recipe()) {
            return false;
        }

        var scope = issuedOffers.get(offer);
        return scope != null
                && validatesOffer(scope, verified.craftCount())
                && host.recordProcessingTarget(scope.worker(), scope.worker().pushVirtualBatch(verified));
    }

    boolean recoverJobToNetwork(UUID craftingJobId, appeng.api.storage.MEStorage storage) {
        var cluster = host.getCraftingCluster();
        if (cluster == null) {
            return false;
        }
        boolean recoveredAll = true;
        for (var worker : ECOCraftingJobLifecycle.loadedWorkersForJob(host.getLevel(), craftingJobId)) {
            if (cluster.isDispatchCandidate(worker) && !worker.recoverJobToNetwork(craftingJobId, storage)) {
                recoveredAll = false;
            }
        }
        return recoveredAll;
    }

    boolean isBusy() {
        var cluster = host.getCraftingCluster();
        return cluster == null
            || currentController() == null
            || !cluster.hasAvailableDispatchCandidate();
    }

    int availableThreadSlots() {
        var cluster = host.getCraftingCluster();
        if (cluster == null || currentController() == null) {
            return 0;
        }
        return cluster.getDispatchCandidates().availableSlots();
    }
}
