package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import cn.dancingsnow.neoecoae.crafting.execution.batch.ECOBatchAdmission;
import cn.dancingsnow.neoecoae.crafting.execution.fastpath.ECOFastPathStacks;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.BatchRequest;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.BatchSubmission;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.RejectionReason;
import com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider.SubmissionStatus;
import java.util.Arrays;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** AE2LT owns target selection, blocking, adaptive sizing, transfer power and overflow. */
public final class ECOAe2LtDirectDispatch {
    private ECOAe2LtDirectDispatch() {}

    private static final boolean AVAILABLE = available();

    private static boolean available() {
        try {
            Class.forName(
                    "com.moakiee.ae2lt.api.lightning.batch.LightningBatchProvider",
                    false,
                    ECOAe2LtDirectDispatch.class.getClassLoader()
            );
            return true;
        } catch (ClassNotFoundException | LinkageError missing) {
            return false;
        }
    }

    public interface Session {
        long capacity();
        ECOBatchAdmission submit(long copies);
    }

    private static Object logic(ICraftingProvider provider) {
        return provider instanceof PatternProviderLogicHost host ? host.getLogic() : provider;
    }

    public static boolean supports(ICraftingProvider provider) {
        return AVAILABLE && Loaded.supports(logic(provider));
    }

    /** Null means use the provider's ordinary push. Zero capacity means wait. */
    public static @Nullable Session inspect(
            ICraftingProvider provider,
            IPatternDetails pattern,
            KeyCounter[] inputs,
            long requested
    ) {
        if (!AVAILABLE || requested <= 0) {
            return null;
        }
        try {
            return Loaded.inspect(logic(provider), pattern, inputs, requested);
        } catch (RuntimeException | LinkageError unavailable) {
            // Inspection has no side effects. Only this stage may fall back to an ordinary push.
            return null;
        }
    }

    private record Loaded(LightningBatchProvider provider, BatchRequest request, long capacity) implements Session {
        static boolean supports(Object logic) {
            return logic instanceof LightningBatchProvider;
        }

        static @Nullable Session inspect(Object logic, IPatternDetails pattern, KeyCounter[] inputs, long requested) {
            if (!(logic instanceof LightningBatchProvider provider)
                    || provider.capabilityVersion() != LightningBatchProvider.API_VERSION
                    || !LightningBatchProvider.CAPABILITY_ID.equals(provider.capabilityId())) {
                return null;
            }
            var request = new BatchRequest(
                    LightningBatchProvider.API_VERSION, LightningBatchProvider.CAPABILITY_ID,
                    pattern.getDefinition(), Arrays.stream(inputs).map(ECOFastPathStacks::copyCounter).toList(),
                    requested, UUID.randomUUID()
            );
            var capability = provider.inspect(request);
            if (capability == null || capability.capabilityVersion() != request.apiVersion()
                    || !request.targetCapabilityId().equals(capability.capabilityId())
                    || capability.rejectionReason() == RejectionReason.UNSUPPORTED_PROCESSING) {
                return null;
            }
            long capacity = capability.rejectionReason() == RejectionReason.NONE
                    ? Math.min(requested, capability.acceptedAmount()) : 0L;
            return new Loaded(provider, request, capacity);
        }

        @Override
        public ECOBatchAdmission submit(long copies) {
            if (copies <= 0 || copies > capacity) {
                return ECOBatchAdmission.rejected();
            }
            // A nonce identifies one immutable request. Planning can lower the amount after inspection.
            var funded = copies == request.requestedAmount() ? request : new BatchRequest(
                    request.apiVersion(), request.targetCapabilityId(), request.processingId(),
                    request.inputsPerCraft(), copies, UUID.randomUUID()
            );
            return receipt(provider.submit(funded), copies);
        }

        private static ECOBatchAdmission receipt(BatchSubmission result, long copies) {
            if (result == null) {
                return ECOBatchAdmission.indeterminate();
            }
            long accepted = result.acceptedAmount();
            var status = accepted == 0 ? SubmissionStatus.REJECTED
                    : accepted == copies ? SubmissionStatus.ACCEPTED : SubmissionStatus.PARTIAL;
            if (accepted > copies || result.unacceptedAmount() != copies - accepted || result.status() != status) {
                return ECOBatchAdmission.indeterminate();
            }
            // Acceptance includes buffered inputs. Never infer physical insertion or retry this submission.
            return accepted == 0 ? ECOBatchAdmission.rejected() : ECOBatchAdmission.accepted(accepted, false);
        }
    }
}
