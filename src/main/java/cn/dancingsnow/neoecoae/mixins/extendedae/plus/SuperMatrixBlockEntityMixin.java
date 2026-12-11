package cn.dancingsnow.neoecoae.mixins.extendedae.plus;

import appeng.api.networking.ticking.TickingRequest;
import cn.dancingsnow.neoecoae.integration.extendedaeplus.EAEPSuperMatrixWork;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixBlockEntity;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixCluster;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = SuperAssemblerMatrixBlockEntity.class, remap = false)
public abstract class SuperMatrixBlockEntityMixin implements EAEPSuperMatrixWork.Owner {
    @Unique private static final String NEOECOAE_WORK = "neoecoae:super_matrix_work";
    @Shadow private SuperAssemblerMatrixCluster superCluster;
    @Unique @Nullable private CompoundTag neoecoae$parkedWork;

    @Override public boolean neoecoae$hasParkedWork() { return neoecoae$parkedWork != null; }

    @Unique private SuperAssemblerMatrixBlockEntity neoecoae$self() {
        return (SuperAssemblerMatrixBlockEntity) (Object) this;
    }

    @Inject(method = "loadTag", at = @At("RETURN"))
    private void neoecoae$loadWork(CompoundTag tag, CallbackInfo ci) {
        // A live owner is authoritative. Never import a second snapshot into a running cluster.
        if (superCluster != null && superCluster.getCore() == neoecoae$self()) return;
        neoecoae$parkedWork = tag.contains(NEOECOAE_WORK, Tag.TAG_COMPOUND) ? tag.getCompound(NEOECOAE_WORK).copy() : null;
    }

    // EAEP overrides the Minecraft method: named in userdev, SRG in the release jar.
    @Inject(method = {"saveAdditional", "m_183515_"}, at = @At("RETURN"), require = 1, allow = 1)
    private void neoecoae$saveWork(CompoundTag tag, CallbackInfo ci) {
        var snapshot = neoecoae$parkedWork != null ? neoecoae$parkedWork.copy()
            : superCluster != null && superCluster.getCore() == neoecoae$self() ? EAEPSuperMatrixWork.save(superCluster) : null;
        if (snapshot == null) tag.remove(NEOECOAE_WORK);
        else tag.put(NEOECOAE_WORK, snapshot);
    }

    @Inject(method = "eap$setSuperMatrixCluster", at = @At("HEAD"))
    private void neoecoae$beforeDetach(SuperAssemblerMatrixCluster next, CallbackInfo ci) {
        // The first unloading part may be in another chunk. Capture at the core's detach, not at its onChunkUnloaded.
        if (next != superCluster && superCluster != null && superCluster.getCore() == neoecoae$self()
                && neoecoae$parkedWork == null && neoecoae$self().getLevel() instanceof ServerLevel) {
            neoecoae$parkedWork = EAEPSuperMatrixWork.save(superCluster);
        }
    }

    @Inject(method = "eap$setSuperMatrixCluster", at = @At("RETURN"))
    private void neoecoae$afterAttach(SuperAssemblerMatrixCluster next, CallbackInfo ci) {
        var self = neoecoae$self();
        if (next == null || next.getCore() != self || neoecoae$parkedWork == null
                || !(self.getLevel() instanceof ServerLevel level)) return;
        try {
            EAEPSuperMatrixWork.restore(next, neoecoae$parkedWork, level);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LoggerFactory.getLogger("neoecoae").warn("Cannot restore EAEP matrix at {}; keeping work parked", self.getBlockPos(), failure);
            return;
        }
        neoecoae$parkedWork = null;
        EAEPSuperMatrixWork.markDirty(self);
        self.wakeCoreNode();
    }

    @ModifyReturnValue(method = "getTickingRequest", at = @At("RETURN"))
    private TickingRequest neoecoae$resumeOnGridJoin(TickingRequest request) {
        // A node can acquire its (new) tick manager after wakeCoreNode has already returned.
        if (superCluster != null && superCluster.getCore() == neoecoae$self()
                && ((EAEPSuperMatrixWork.Pending) superCluster).neoecoae$hasPendingWork()) {
            return new TickingRequest(request.minTickRate(), request.maxTickRate(), false,
                request.canBeAlerted(), request.initialTickRate());
        }
        return request;
    }
}
