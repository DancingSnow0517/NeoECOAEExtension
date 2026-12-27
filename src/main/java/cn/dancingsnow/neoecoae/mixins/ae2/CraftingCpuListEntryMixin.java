package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.menu.me.crafting.CraftingStatusMenu;
import cn.dancingsnow.neoecoae.api.computation.EcoCraftingCpuEntryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CraftingStatusMenu.CraftingCpuListEntry.class)
public final class CraftingCpuListEntryMixin implements EcoCraftingCpuEntryAccess {
    @Unique
    private boolean neoecoae$ecoCpu;

    @Unique
    private @Nullable Identifier neoecoae$overlayTexture;

    @Override
    public boolean neoecoae$isEcoCpu() {
        return neoecoae$ecoCpu;
    }

    @Override
    public void neoecoae$setEcoCpu(boolean ecoCpu) {
        this.neoecoae$ecoCpu = ecoCpu;
    }

    @Override
    public @Nullable Identifier neoecoae$getOverlay() {
        return neoecoae$overlayTexture;
    }

    @Override
    public void neoecoae$setOverlay(@Nullable Identifier overlay) {
        this.neoecoae$overlayTexture = overlay;
    }

    @Inject(method = "readFromPacket", at = @At("RETURN"))
    private static void neoecoae$onReadFromPacket(
        RegistryFriendlyByteBuf buf,
        CallbackInfoReturnable<CraftingStatusMenu.CraftingCpuListEntry> cir
    ) {
        CraftingStatusMenu.CraftingCpuListEntry entry = cir.getReturnValue();
        EcoCraftingCpuEntryAccess access = EcoCraftingCpuEntryAccess.of(entry);
        String texture = buf.readUtf();
        access.neoecoae$setOverlay(texture.isEmpty() ? null : Identifier.tryParse(texture));
        access.neoecoae$setEcoCpu(buf.readBoolean());
    }

    @Inject(method = "writeToPacket", at = @At("RETURN"))
    private void neoecoae$onWriteToPacket(RegistryFriendlyByteBuf buf, CallbackInfo ci) {
        buf.writeUtf(neoecoae$overlayTexture != null ? neoecoae$overlayTexture.toString() : "");
        buf.writeBoolean(neoecoae$ecoCpu);
    }
}
