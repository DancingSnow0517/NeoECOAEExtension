package cn.dancingsnow.neoecoae.mixins.ae2.crafting;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import appeng.api.config.Actionable;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProcessingExecutionPattern;
import appeng.api.config.LockCraftingMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderTarget;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOPatternPushDiagnostics;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingTargetProvider;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Records successful targets and limits scaled offers to whole crafts on one side. */
// INVOKE injectors must have a strictly higher priority than MAE2 1.x's
// priority-1000 overwrite. Injection runs after method merging, against that transport.
@Mixin(value = PatternProviderLogic.class, remap = false, priority = 1100)
public abstract class PatternProviderDiagnosticsMixin implements ECOPatternPushDiagnostics, ECOProcessingTargetProvider {
    @Shadow @Final private PatternProviderLogicHost host;
    @Shadow @Final private List<GenericStack> sendList;
    @Shadow private Direction sendDirection;

    @Unique private final Set<Reason> neoecoae$rejectReasons = EnumSet.noneOf(Reason.class);
    @Unique private boolean neoecoae$observingPush;
    @Unique private boolean neoecoae$foundTarget;
    @Unique private BlockPos neoecoae$machinePos;
    @Unique private boolean neoecoae$machineAccepted;
    @Unique private Direction neoecoae$inventorySide;
    @Unique private Target neoecoae$processingTarget;
    @Unique private ECOProcessingExecutionPattern neoecoae$batch;

    @Override
    public Target neoecoae$getProcessingTarget() { return neoecoae$processingTarget; }

    @Override
    public void neoecoae$clearPushDiagnostics() {
        neoecoae$rejectReasons.clear();
        neoecoae$foundTarget = false;
    }

    @Override
    public Snapshot neoecoae$getPushDiagnostics() {
        var reasons = EnumSet.noneOf(Reason.class);
        reasons.addAll(neoecoae$rejectReasons);
        if (!sendList.isEmpty()) reasons.add(Reason.SEND_LIST_BUSY);
        var be = host.getBlockEntity();
        var level = be.getLevel();
        String location = (level == null ? "unknown" : level.dimension().location().toString())
            + "@" + be.getBlockPos().toShortString();
        return new Snapshot(location, reasons, sendList.size(),
            sendDirection == null ? "none" : sendDirection.getName());
    }

    @WrapMethod(method = "pushPattern")
    private boolean neoecoae$observePush(IPatternDetails pattern, KeyCounter[] inputs,
            Operation<Boolean> original) {
        var previousBatch = neoecoae$batch;
        neoecoae$batch = pattern instanceof ECOProcessingExecutionPattern scaled ? scaled : null;
        if (neoecoae$batch != null) {
            pattern = neoecoae$batch.patternForPush();
        }
        neoecoae$processingTarget = null;
        neoecoae$machineAccepted = false;
        neoecoae$observingPush = NEConfig.ecoDispatchWatchdogDebug;
        if (neoecoae$observingPush) neoecoae$clearPushDiagnostics();
        try {
            boolean accepted = original.call(pattern, inputs);
            if (accepted) neoecoae$processingTarget = neoecoae$selectedTarget();
            if (neoecoae$observingPush && accepted) neoecoae$rejectReasons.clear();
            else if (neoecoae$observingPush && neoecoae$rejectReasons.isEmpty()) {
                neoecoae$rejectReasons.add(neoecoae$foundTarget ? Reason.UNKNOWN : Reason.NO_EXTERNAL_TARGET);
            }
            return accepted;
        } finally {
            neoecoae$batch = previousBatch;
            neoecoae$observingPush = false;
            neoecoae$machinePos = null;
            neoecoae$inventorySide = null;
        }
    }

    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"))
    private boolean neoecoae$observeSendList(List<?> list, Operation<Boolean> original) {
        boolean empty = original.call(list);
        if (neoecoae$observingPush && list == sendList && !empty) neoecoae$rejectReasons.add(Reason.SEND_LIST_BUSY);
        return empty;
    }

    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target =
        "Lappeng/api/networking/IManagedGridNode;isActive()Z"))
    private boolean neoecoae$observeActive(IManagedGridNode node, Operation<Boolean> original) {
        boolean active = original.call(node);
        if (neoecoae$observingPush && !active) neoecoae$rejectReasons.add(Reason.NODE_INACTIVE);
        return active;
    }

    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target =
        "Ljava/util/List;contains(Ljava/lang/Object;)Z"))
    private boolean neoecoae$observePattern(List<?> patterns, Object pattern, Operation<Boolean> original) {
        boolean present = original.call(patterns, pattern);
        if (neoecoae$observingPush && !present) neoecoae$rejectReasons.add(Reason.PATTERN_MISSING);
        return present;
    }

    @Inject(method = "getCraftingLockedReason", at = @At("RETURN"))
    private void neoecoae$observeLock(CallbackInfoReturnable<LockCraftingMode> cir) {
        if (neoecoae$observingPush && cir.getReturnValue() != LockCraftingMode.NONE) {
            neoecoae$rejectReasons.add(Reason.CRAFTING_LOCKED);
        }
    }

    @Inject(method = "findAdapter", at = @At("RETURN"))
    private void neoecoae$observeTarget(Direction side, CallbackInfoReturnable<PatternProviderTarget> cir) {
        if (neoecoae$observingPush && cir.getReturnValue() != null) neoecoae$foundTarget = true;
    }

    // AE2 gathers all adapters before round-robin selection, then clears sendDirection during delivery.
    @Inject(method = "pushPattern", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
        target = "Lappeng/helpers/patternprovider/PatternProviderLogic;sendDirection:Lnet/minecraft/core/Direction;",
        shift = At.Shift.AFTER), require = 0)
    private void neoecoae$selectedInventory(CallbackInfoReturnable<Boolean> cir) {
        neoecoae$inventorySide = sendDirection;
    }

    @Unique
    private Target neoecoae$selectedTarget() {
        var be = host.getBlockEntity();
        var level = be.getLevel();
        if (neoecoae$machineAccepted) {
            return level == null || neoecoae$machinePos == null ? null
                : new Target(level.dimension().location(), neoecoae$machinePos);
        }
        if (neoecoae$inventorySide == null) return null;
        // MAE2 1.x writes the tunnel destination before sendDirection and the output cache afterwards.
        try {
            if (ProcessingReflection.field(this, "sendPos") instanceof BlockPos remote) {
                Object cache = ProcessingReflection.field(this, "cache");
                Object api = ProcessingReflection.field(cache, "cache");
                if (ProcessingReflection.field(api, "level") instanceof ServerLevel outputLevel
                        && remote.equals(ProcessingReflection.field(api, "fromPos"))) {
                    return new Target(outputLevel.dimension().location(), remote);
                }
                return null;
            }
        } catch (IllegalStateException | SecurityException unavailable) {
            // A failed optional lookup must not turn an accepted push into a failed dispatch.
            return null;
        }
        return level == null ? null : new Target(level.dimension().location(),
            be.getBlockPos().relative(neoecoae$inventorySide));
    }

    // The lookup position can be at a tunnel output, independent of the face passed to pushPattern.
    @ModifyArg(method = "pushPattern", at = @At(value = "INVOKE", target =
        "Lappeng/api/implementations/blockentities/ICraftingMachine;of(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/entity/BlockEntity;)Lappeng/api/implementations/blockentities/ICraftingMachine;"),
        index = 1, require = 0)
    private BlockPos neoecoae$machineLookup(BlockPos pos) {
        neoecoae$machinePos = pos;
        return pos;
    }

    @WrapOperation(method = "adapterAcceptsAll", at = @At(value = "INVOKE", target =
        "Lappeng/helpers/patternprovider/PatternProviderTarget;insert(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;)J"))
    private long neoecoae$observeSimulation(PatternProviderTarget target, AEKey key, long amount,
            Actionable mode, Operation<Long> original) {
        long inserted = original.call(target, key, amount, mode);
        if (neoecoae$batch != null && mode == Actionable.SIMULATE) {
            neoecoae$batch.observeSimulation(amount, inserted);
        }
        return inserted;
    }

    @WrapMethod(method = "adapterAcceptsAll")
    private boolean neoecoae$checkInputs(
            PatternProviderTarget target,
            KeyCounter[] inputs,
            Operation<Boolean> original
    ) {
        var batch = neoecoae$batch;
        boolean accepted = batch == null
                ? original.call(target, inputs)
                : batch.simulateTarget(inputs, ordered -> original.call(target, ordered));

        if (neoecoae$observingPush && !accepted) {
            neoecoae$rejectReasons.add(Reason.TARGET_REJECTED_INPUT);
        }
        return accepted;
    }

    @WrapOperation(method = "pushPattern", require = 0, at = @At(value = "INVOKE", target =
        "Lappeng/api/implementations/blockentities/ICraftingMachine;pushPattern(Lappeng/api/crafting/IPatternDetails;[Lappeng/api/stacks/KeyCounter;Lnet/minecraft/core/Direction;)Z"))
    private boolean neoecoae$observeMachine(ICraftingMachine machine, IPatternDetails pattern,
            KeyCounter[] inputs, Direction side, Operation<Boolean> original) {
        boolean accepted = original.call(machine, pattern, inputs, side);
        neoecoae$machineAccepted = accepted;
        if (!accepted && neoecoae$batch != null) {
            neoecoae$batch.recordMachineRejection();
        }
        if (neoecoae$observingPush) {
            neoecoae$foundTarget = true;
            if (!accepted) neoecoae$rejectReasons.add(Reason.MACHINE_REJECTED);
        }
        return accepted;
    }

    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target =
        "Lappeng/helpers/patternprovider/PatternProviderTarget;containsPatternInput(Ljava/util/Set;)Z"))
    private boolean neoecoae$observeBlocking(PatternProviderTarget target, Set<AEKey> inputs,
            Operation<Boolean> original) {
        boolean blocked = original.call(target, inputs);
        if (neoecoae$observingPush && blocked) neoecoae$rejectReasons.add(Reason.BLOCKING_MODE);
        return blocked;
    }

    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target =
        "Lappeng/api/crafting/IPatternDetails;supportsPushInputsToExternalInventory()Z"))
    private boolean neoecoae$observeExternalSupport(IPatternDetails pattern, Operation<Boolean> original) {
        boolean supported = original.call(pattern);
        if (neoecoae$observingPush && !supported) neoecoae$rejectReasons.add(Reason.EXTERNAL_INPUT_UNSUPPORTED);
        return supported;
    }
}
