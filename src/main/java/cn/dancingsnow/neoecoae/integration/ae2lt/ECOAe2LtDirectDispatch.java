package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.networking.crafting.ICraftingProvider;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.provider.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.grid.crafting.execution.dispatch.ECOCraftingDispatchRequest;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderPatternIntrospection;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.BatchRequest;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.BatchSubmission;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.RejectionReason;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.SubmissionStatus;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider;
import com.moakiee.ae2lt.blockentity.MatrixPatternStorageBlockEntity;
import com.moakiee.ae2lt.integration.neoeco.NeoEcoIntegration;
import com.moakiee.thunderbolt.api.crafting.batch.IBatchCraftingProvider;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongFunction;
import org.jetbrains.annotations.Nullable;

/** Lightning owns target selection, transfer power, blocking and any buffered inputs. */
public final class ECOAe2LtDirectDispatch {
    private ECOAe2LtDirectDispatch() {}

    public record Session(long capacity, LongFunction<ECOBatchAdmission> dispatch) {
        public ECOBatchAdmission submit(long copies) {
            try {
                return dispatch.apply(copies);
            } catch (LinkageError failure) {
                throw new IllegalStateException("Cannot determine AE2LT batch ownership", failure);
            }
        }
    }

    public static boolean supports(ICraftingProvider provider) {
        return ECOAe2LtCallbacks.registered() && Loaded.supports(provider);
    }

    /** A missing session permits a normal push. A zero capacity session waits for the next tick. */
    public static @Nullable Session inspect(ICraftingProvider provider, ECOCraftingDispatchRequest request) {
        if (!ECOAe2LtCallbacks.registered() || request.allowedCrafts() <= 0L) {
            return null;
        }
        return Loaded.inspect(provider, request);
    }

    private static final class Loaded {
        private static final Function<ICraftingProvider, IBatchCraftingProvider> HATCHES =
                NeoEcoIntegration.processingBatchProviders();

        private static Object logic(ICraftingProvider provider) {
            return provider instanceof PatternProviderLogicHost host ? host.getLogic() : provider;
        }

        static boolean supports(ICraftingProvider provider) {
            return logic(provider) instanceof LightningBatchProvider
                    || provider instanceof MatrixPatternStorageBlockEntity
                    || HATCHES.apply(provider) != null;
        }

        static @Nullable Session inspect(ICraftingProvider provider, ECOCraftingDispatchRequest request) {
            var pattern = request.pattern();
            if (provider instanceof MatrixPatternStorageBlockEntity storage) {
                var context = ECOBatchDispatchContext.create(
                        pattern, request.inputs(), request.outputs(), request.remainders(),
                        request.level(), request.job().link.getCraftingID()
                );
                return ECOAe2LtMatrixFastPath.eligible(storage, context) ? counted(storage, request) : null;
            }

            if (!pattern.supportsPushInputsToExternalInventory()
                    || pattern.getInputs().length == 0
                    || pattern.getOutputs().length == 0) {
                return null;
            }
            var hatch = HATCHES.apply(provider);
            if (hatch != null) {
                return counted(hatch, request);
            }
            // Lightning resolves the encoded definition. Custom execution patterns can change its semantics.
            if (!(logic(provider) instanceof LightningBatchProvider target)
                    || !ECOProviderPatternIntrospection.isProcessingPattern(pattern)
                    || target.capabilityVersion() != LightningBatchProvider.API_VERSION
                    || !LightningBatchProvider.CAPABILITY_ID.equals(target.capabilityId())) {
                return null;
            }

            var definition = pattern.getDefinition();
            if (definition == null) {
                return null;
            }
            var inputs = Arrays.stream(request.inputs()).map(ECOFastPathStacks::copyCounter).toList();
            var batch = new BatchRequest(
                    LightningBatchProvider.API_VERSION, LightningBatchProvider.CAPABILITY_ID,
                    definition, inputs,
                    request.allowedCrafts(), UUID.randomUUID()
            );
            var capability = target.inspect(batch);
            if (capability.capabilityVersion() != batch.apiVersion()
                    || !batch.targetCapabilityId().equals(capability.capabilityId())
                    || capability.rejectionReason() == RejectionReason.UNSUPPORTED_PROCESSING) {
                return null;
            }
            long capacity = capability.rejectionReason() == RejectionReason.NONE
                    ? Math.min(batch.requestedAmount(), capability.acceptedAmount())
                    : 0L;
            return new Session(capacity, copies -> {
                // A nonce identifies one immutable request, including its funded amount.
                var funded = batch;
                if (copies != batch.requestedAmount()) {
                    funded = new BatchRequest(
                            batch.apiVersion(), batch.targetCapabilityId(),
                            batch.processingId(), batch.inputsPerCraft(), copies, UUID.randomUUID()
                    );
                }
                return receipt(target.submit(funded), copies);
            });
        }

        private static Session counted(IBatchCraftingProvider provider, ECOCraftingDispatchRequest request) {
            long capacity = provider.getBatchCapacity(request.pattern());
            return new Session(capacity, copies -> {
                var prototype = ECOBatchInputScaling.LINEAR.scale(request.inputs(), 1L);
                long leftover = provider.pushBatch(request.pattern(), prototype, copies);
                if (leftover < 0 || leftover > copies) {
                    return ECOBatchAdmission.indeterminate();
                }
                return leftover == copies
                        ? ECOBatchAdmission.rejected()
                        : ECOBatchAdmission.accepted(copies - leftover, leftover == 0);
            });
        }

        private static ECOBatchAdmission receipt(BatchSubmission result, long copies) {
            long accepted = result.acceptedAmount();
            SubmissionStatus status = SubmissionStatus.PARTIAL;
            if (accepted == 0L) {
                status = SubmissionStatus.REJECTED;
            } else if (accepted == copies) {
                status = SubmissionStatus.ACCEPTED;
            }
            if (accepted < 0L || accepted > copies
                    || result.unacceptedAmount() != copies - accepted
                    || result.status() != status) {
                return ECOBatchAdmission.indeterminate();
            }
            // Acceptance includes buffered inputs. Never infer physical insertion or retry this submission.
            return accepted == 0 ? ECOBatchAdmission.rejected() : ECOBatchAdmission.accepted(accepted, false);
        }
    }
}
