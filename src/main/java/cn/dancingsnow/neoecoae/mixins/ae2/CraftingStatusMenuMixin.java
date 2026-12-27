package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.menu.me.crafting.CraftingStatusMenu;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.computation.EcoCraftingCpuEntryAccess;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CraftingStatusMenu.class)
public final class CraftingStatusMenuMixin {
    @Unique
    private static final Identifier OVERLAY_L4 = NeoECOAE.id("textures/gui/computation/cpu_overlay/l4.png");
    @Unique
    private static final Identifier OVERLAY_L6 = NeoECOAE.id("textures/gui/computation/cpu_overlay/l6.png");
    @Unique
    private static final Identifier OVERLAY_L9 = NeoECOAE.id("textures/gui/computation/cpu_overlay/l9.png");

    @WrapOperation(
        method = "createCpuList",
        at = @At(value = "INVOKE", target = "Ljava/util/ArrayList;add(Ljava/lang/Object;)Z")
    )
    private boolean neoecoae$tagEcoCpuEntry(
        ArrayList<Object> instance,
        Object element,
        Operation<Boolean> original,
        @Local ICraftingCPU cpu
    ) {
        if (element instanceof CraftingStatusMenu.CraftingCpuListEntry entry) {
            EcoCraftingCpuEntryAccess access = EcoCraftingCpuEntryAccess.of(entry);
            if (cpu instanceof EcoCraftingCpu ecoCpu) {
                access.neoecoae$setEcoCpu(true);
                int tierLevel = ecoCpu.host().hostTierLevel();
                Identifier overlay = tierLevel >= 3 ? OVERLAY_L9 : (tierLevel >= 2 ? OVERLAY_L6 : OVERLAY_L4);
                access.neoecoae$setOverlay(overlay);
            } else {
                access.neoecoae$setEcoCpu(false);
                access.neoecoae$setOverlay(null);
            }
        }
        return original.call(instance, element);
    }
}
