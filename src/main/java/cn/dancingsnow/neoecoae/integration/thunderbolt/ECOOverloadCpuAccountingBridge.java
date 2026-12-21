package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.me.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachment;
import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachmentRegistry;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobResult;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimRequest;
import cn.dancingsnow.neoecoae.api.me.output.ECOCraftingOutputClaimSink;
import com.moakiee.ae2lt.api.crafting.Ae2LtCraftingIntegration;
import com.moakiee.ae2lt.api.crafting.Ae2LtCraftingIntegration.OverloadRegistration;
import java.lang.reflect.Modifier;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Optional public AE2LT accounting API. Resolve supported operations once, before dispatch. */
public final class ECOOverloadCpuAccountingBridge {
    private static final ResourceLocation ATTACHMENT = ResourceLocation.fromNamespaceAndPath("ae2lt", "overload_outputs");
    private static final Registration ORDINARY = new Registration() {
        @Override
        public boolean canDispatch() {
            return true;
        }

        @Override
        public void registerAccepted(long amount) {
        }
    };

    private static final @Nullable Class<?> API = findApi();
    private static final @Nullable Class<?> REGISTRATION = registrationType();
    private static final boolean PREPARE = supports(
            "prepareOverload", REGISTRATION,
            Object.class, IPatternDetails.class, UUID.class, AEKey.class
    );
    private static final boolean PREPARE_WITH_WAITING = supports(
            "prepareOverload", REGISTRATION,
            Object.class, IPatternDetails.class, UUID.class, AEKey.class, KeyCounter.class
    );
    private static final boolean STRICT = supports(
            "strictOutputMatch", long.class,
            Object.class, AEKey.class, long.class, long.class
    );
    private static final boolean CLAIM = supports(
            "claimOverloadOutput", long.class,
            Object.class, UUID.class, AEKey.class, long.class, Actionable.class, BiFunction.class
    );
    private static final boolean SAVE = supports(
            "saveOverloadState", CompoundTag.class,
            Object.class, UUID.class, HolderLookup.Provider.class
    );
    private static final boolean LOAD = supports(
            "loadOverloadState", void.class,
            Object.class, UUID.class, CompoundTag.class, HolderLookup.Provider.class
    );
    private static final boolean CLEAR = supports("clearOverloadState", void.class, Object.class);
    private static final boolean CHECKPOINTS = CLAIM && SAVE && LOAD && CLEAR;
    private static final @Nullable ECOAe2LtReleasedAccounting RELEASED = releasedAccounting();
    private static boolean initialized;

    private ECOOverloadCpuAccountingBridge() {
    }

    public static synchronized void initialize() {
        if (initialized || RELEASED == null && !CHECKPOINTS) {
            return;
        }

        ECOCraftingJobAttachmentRegistry.register(ATTACHMENT, context -> {
            if (!(context.cpu() instanceof ECOCraftingCPU cpu)) {
                return null;
            }
            var sink = cpu.getOutputClaimSink();
            return sink == null ? null : new Attachment(sink, context.craftingJobId());
        });
        initialized = true;
    }

    public interface Registration {
        boolean canDispatch();

        void registerAccepted(long amount);
    }

    public static Registration prepare(Object owner, IPatternDetails pattern, UUID jobId, @Nullable AEKey output) {
        return prepare(owner, pattern, jobId, output, null);
    }

    public static Registration prepare(
            Object owner,
            IPatternDetails pattern,
            UUID jobId,
            @Nullable AEKey output,
            @Nullable KeyCounter waiting
    ) {
        if (RELEASED != null) {
            return RELEASED.prepare(owner, pattern, jobId, output, waiting);
        }
        if (!PREPARE) {
            return ORDINARY;
        }
        return Loaded.prepare(owner, pattern, jobId, output, waiting);
    }

    // Keep AE2LT types out of the always-loaded CPU. An ordinary pattern can still conflict with pending outputs.
    private record Loaded(OverloadRegistration registration) implements Registration {
        static Registration prepare(
                Object owner,
                IPatternDetails pattern,
                UUID jobId,
                @Nullable AEKey output,
                @Nullable KeyCounter waiting
        ) {
            var registration = owner != null && waiting != null && PREPARE_WITH_WAITING
                    ? Ae2LtCraftingIntegration.prepareOverload(owner, pattern, jobId, output, waiting)
                    : Ae2LtCraftingIntegration.prepareOverload(owner, pattern, jobId, output);
            return new Loaded(registration);
        }

        @Override
        public boolean canDispatch() {
            return registration.canDispatch();
        }

        @Override
        public void registerAccepted(long amount) {
            if (!registration.registerAccepted(amount)) {
                throw new IllegalStateException("AE2LT rejected accepted-output accounting");
            }
        }
    }

    public static long strictMatch(Object owner, AEKey actual, long rawMatch, long exactWaiting) {
        if (RELEASED != null) {
            return RELEASED.strictMatch(owner, actual, rawMatch, exactWaiting);
        }
        return STRICT ? Ae2LtCraftingIntegration.strictOutputMatch(owner, actual, rawMatch, exactWaiting) : rawMatch;
    }

    public static long claim(
            ECOCraftingOutputClaimSink owner,
            UUID jobId,
            AEKey actual,
            long amount,
            Actionable mode
    ) {
        if (amount <= 0 || !CLAIM && RELEASED == null) {
            return 0;
        }

        BiFunction<GenericStack, Actionable, Long> receiver = (expected, action) -> {
            var request = new ECOCraftingOutputClaimRequest(jobId, expected.what(), actual, expected.amount(), action);
            return owner.claimCraftingOutput(request).claimedAmount();
        };
        return RELEASED != null
                ? RELEASED.claim(owner, jobId, actual, amount, mode, receiver)
                : Ae2LtCraftingIntegration.claimOverloadOutput(owner, jobId, actual, amount, mode, receiver);
    }

    /** Discards live state before replacing a checkpoint. The attachment restores the new job afterward. */
    public static void clear(Object owner) {
        if (RELEASED != null) {
            RELEASED.clear(owner);
        } else if (CLEAR) {
            Ae2LtCraftingIntegration.clearOverloadState(owner);
        }
    }

    private record Attachment(ECOCraftingOutputClaimSink owner, UUID jobId) implements ECOCraftingJobAttachment {
        @Override
        public ResourceLocation id() {
            return ATTACHMENT;
        }

        @Override
        public CompoundTag save(HolderLookup.Provider registries) {
            return RELEASED != null
                    ? RELEASED.save(owner, jobId, registries)
                    : Ae2LtCraftingIntegration.saveOverloadState(owner, jobId, registries);
        }

        @Override
        public void load(CompoundTag tag, HolderLookup.Provider registries) {
            if (RELEASED != null) {
                RELEASED.load(owner, jobId, tag, registries);
            } else {
                Ae2LtCraftingIntegration.loadOverloadState(owner, jobId, tag, registries);
            }
        }

        @Override
        public void clear(ECOCraftingJobResult result) {
            ECOOverloadCpuAccountingBridge.clear(owner);
        }
    }

    private static @Nullable Class<?> findApi() {
        try {
            return Class.forName(
                    "com.moakiee.ae2lt.api.crafting.Ae2LtCraftingIntegration",
                    false, ECOOverloadCpuAccountingBridge.class.getClassLoader()
            );
        } catch (ClassNotFoundException | LinkageError absent) {
            return null;
        }
    }

    private static @Nullable Class<?> registrationType() {
        if (API == null) {
            return null;
        }

        try {
            var type = OverloadRegistration.class;
            var allowed = type.getMethod("canDispatch");
            var accepted = type.getMethod("registerAccepted", long.class);
            if (allowed.getReturnType() == boolean.class && accepted.getReturnType() == boolean.class
                    && !Modifier.isStatic(allowed.getModifiers()) && !Modifier.isStatic(accepted.getModifiers())) {
                return type;
            }
        } catch (NoSuchMethodException | LinkageError unavailable) {
            return null;
        }
        return null;
    }

    private static boolean supports(String name, @Nullable Class<?> result, Class<?>... types) {
        if (API == null || result == null) {
            return false;
        }

        try {
            var method = API.getMethod(name, types);
            return Modifier.isStatic(method.getModifiers()) && method.getReturnType() == result;
        } catch (NoSuchMethodException | LinkageError unavailable) {
            return false;
        }
    }

    private static @Nullable ECOAe2LtReleasedAccounting releasedAccounting() {
        if (API == null || PREPARE && PREPARE_WITH_WAITING && STRICT && CHECKPOINTS) {
            return null;
        }
        try {
            return new ECOAe2LtReleasedAccounting();
        } catch (LinkageError unavailable) {
            return null;
        }
    }
}
