package cn.dancingsnow.neoecoae.mixins.compat.mmcr;

import cn.howxu.mmcr.internal.tile.MachineControllerBlockEntity;
import cn.howxu.mmcr.internal.tile.MachineControllerRuntime;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MachineControllerBlockEntity.class, remap = false)
public interface MachineControllerAccessor {
    @Accessor("runtime")
    MachineControllerRuntime neoecoae$getRuntime();

    @Accessor("restoringFactoryRuntime")
    boolean neoecoae$isRestoringFactoryRuntime();

    @Accessor("pendingFactoryRuntimeInput")
    ValueInput neoecoae$getPendingFactoryRuntimeInput();

    @Accessor("pendingCraftingRuntimeInput")
    ValueInput neoecoae$getPendingCraftingRuntimeInput();

}
