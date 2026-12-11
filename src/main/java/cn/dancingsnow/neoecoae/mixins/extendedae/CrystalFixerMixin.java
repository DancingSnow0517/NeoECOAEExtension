package cn.dancingsnow.neoecoae.mixins.extendedae;

import appeng.core.definitions.AEItems;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import cn.dancingsnow.neoecoae.all.NETags;
import cn.dancingsnow.neoecoae.integration.extendedae.EnergizedCrystalRepair;
import com.glodblock.github.extendedae.common.tileentities.TileCrystalFixer;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TileCrystalFixer.class, remap = false)
public abstract class CrystalFixerMixin {
    @Shadow @Final private AppEngInternalInventory inv;
    @Shadow private int progress;
    @Shadow private long userPower(int amount) { throw new AssertionError(); }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lappeng/util/inv/AppEngInternalInventory;setFilter(Lappeng/util/inv/filter/IAEItemFilter;)V"), index = 0)
    private IAEItemFilter neoecoae$allowEnergizedFuel(IAEItemFilter original) {
        return new EnergizedCrystalRepair.FuelFilter(original);
    }

    @Inject(method = "doWork", at = @At(value = "INVOKE",
        target = "Lcom/glodblock/github/extendedae/common/tileentities/TileCrystalFixer;needGrowth(Lnet/minecraft/world/level/block/state/BlockState;)Z"), cancellable = true)
    private void neoecoae$repair(int ticks, CallbackInfoReturnable<Boolean> result,
                                 @Local BlockPos pos, @Local BlockState state, @Local RandomSource random) {
        var fuel = inv.getStackInSlot(0);
        if (!fuel.is(NETags.Items.ENERGIZED_CRYSTAL)) return;
        var step = EnergizedCrystalRepair.forBlock(state);
        if (step == null) {
            if (fuel.is(AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED.asItem())) return;
            progress = 0;
            result.setReturnValue(false);
            return;
        }
        // Keep the machine's power, tick scheduling and persisted progress. Unlike certus,
        // an ECO attempt spends one fuel at completion, whether or not the upgrade succeeds.
        if (userPower(ticks * 50) > 0) {
            progress += random.nextInt(5);
            if (progress >= 100) {
                progress = 0;
                if (inv.extractItem(0, 1, false).is(NETags.Items.ENERGIZED_CRYSTAL)) {
                    var upgraded = step.roll(random);
                    if (upgraded != null) ((TileCrystalFixer) (Object) this).getLevel().setBlockAndUpdate(pos, upgraded);
                }
            }
        }
        result.setReturnValue(true);
    }
}
