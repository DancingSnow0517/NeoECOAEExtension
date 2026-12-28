package cn.dancingsnow.neoecoae.mixins.ae2.accessor;

import appeng.menu.AEBaseMenu;
import appeng.menu.guisync.DataSynchronization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AEBaseMenu.class, remap = false)
public interface AEBaseMenuAccessor {
    @org.spongepowered.asm.mixin.Mutable
    @Accessor("blockEntity")
    void neoecoae$setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity controller);

    @Accessor("dataSync")
    DataSynchronization neoecoae$getDataSync();
}
