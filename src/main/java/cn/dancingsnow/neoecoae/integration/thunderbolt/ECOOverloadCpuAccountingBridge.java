package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachment;
import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachmentRegistry;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobResult;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimRequest;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimSink;
import cn.dancingsnow.neoecoae.api.me.ECOCraftingCPU;
import com.moakiee.ae2lt.api.crafting.Ae2LtCraftingIntegration;
import java.util.UUID;
import java.util.function.LongPredicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** Optional public AE2LT accounting API; no foreign CPU fields or mixin targets are inspected. */
public final class ECOOverloadCpuAccountingBridge {
    private static final ResourceLocation ATTACHMENT = new ResourceLocation("ae2lt", "overload_outputs");
    private static final Registration ORDINARY = new Registration(true, amount -> true);
    private static boolean enabled;

    private ECOOverloadCpuAccountingBridge() {}

    public static synchronized void initialize() {
        if (enabled || !ModList.get().isLoaded("ae2lt")) {
            return;
        }

        ECOCraftingJobAttachmentRegistry.register(ATTACHMENT, context -> {
            if (!(context.cpu() instanceof ECOCraftingCPU cpu)) {
                return null;
            }
            var sink = cpu.getOutputClaimSink();
            return sink == null ? null : new Attachment(sink, context.craftingJobId());
        });
        enabled = true;
    }

    public record Registration(boolean canDispatch, LongPredicate accepted) {
        public void registerAccepted(long amount) {
            if (!accepted.test(amount)) {
                throw new IllegalStateException("AE2LT rejected accepted-output accounting");
            }
        }
    }

    public static Registration prepare(
            Object owner,
            IPatternDetails pattern,
            UUID jobId,
            @Nullable AEKey output,
            @Nullable KeyCounter waiting
    ) {
        if (!enabled) {
            return ORDINARY;
        }
        var registration = waiting == null || owner == null
                ? Ae2LtCraftingIntegration.prepareOverload(owner, pattern, jobId, output)
                : Ae2LtCraftingIntegration.prepareOverload(owner, pattern, jobId, output, waiting);
        return new Registration(registration.canDispatch(), registration::registerAccepted);
    }

    public static long strictMatch(Object owner, AEKey actual, long rawMatch, long exactWaiting) {
        return enabled ? Ae2LtCraftingIntegration.strictOutputMatch(owner, actual, rawMatch, exactWaiting) : rawMatch;
    }

    public static long claim(ECOCraftingOutputClaimSink owner, UUID jobId, AEKey actual, long amount, Actionable mode) {
        if (!enabled || amount <= 0) {
            return 0L;
        }
        return Ae2LtCraftingIntegration.claimOverloadOutput(
                owner, jobId, actual, amount, mode,
                (expected, action) -> {
                    var request = new ECOCraftingOutputClaimRequest(
                            jobId, expected.what(), actual, expected.amount(), action
                    );
                    return owner.claimCraftingOutput(request).claimedAmount();
                }
        );
    }

    public static void clear(Object owner) {
        if (enabled) {
            Ae2LtCraftingIntegration.clearOverloadState(owner);
        }
    }

    private record Attachment(ECOCraftingOutputClaimSink owner, UUID jobId) implements ECOCraftingJobAttachment {
        @Override
        public ResourceLocation id() {
            return ATTACHMENT;
        }

        @Override
        public CompoundTag save() {
            return Ae2LtCraftingIntegration.saveOverloadState(owner, jobId, RegistryAccess.EMPTY);
        }

        @Override
        public void load(CompoundTag tag) {
            Ae2LtCraftingIntegration.loadOverloadState(owner, jobId, tag, RegistryAccess.EMPTY);
        }

        @Override
        public void clear(ECOCraftingJobResult result) {
            ECOOverloadCpuAccountingBridge.clear(owner);
        }
    }
}
