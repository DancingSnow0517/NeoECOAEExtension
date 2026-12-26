package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.me.storage.NetworkStorage;
import cn.dancingsnow.neoecoae.util.EcoCreativeExtractionFilter;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Scoped hook on {@link NetworkStorage#extract} so {@link EcoCreativeExtractionFilter} can inspect
 * physical mount inventories individually when an ECO Storage Interface ignores creative input.
 */
@Mixin(value = NetworkStorage.class, remap = false)
public abstract class NetworkStorageMixin {
    @WrapOperation(
        method = "extract",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/api/storage/MEStorage;extract(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;Lappeng/api/networking/security/IActionSource;)J"
        )
    )
    private long neoecoae$filterCreativeInput(
        MEStorage storage,
        AEKey key,
        long amount,
        Actionable mode,
        IActionSource source,
        Operation<Long> original
    ) {
        if (!EcoCreativeExtractionFilter.isActive()) {
            return original.call(storage, key, amount, mode, source);
        }
        return EcoCreativeExtractionFilter.extractSource(
            storage,
            key,
            mode,
            () -> original.call(storage, key, amount, mode, source)
        );
    }
}
