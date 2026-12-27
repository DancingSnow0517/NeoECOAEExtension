package cn.dancingsnow.neoecoae.integration.ae2;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.integration.modules.igtooltip.TooltipIds;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import cn.dancingsnow.neoecoae.block.EcoEntityBlock;

/**
 * Attaches AE2's built-in igtooltip client body providers ({@link GridNodeStateDataProvider} and
 * {@link PowerStorageDataProvider}) to {@link EcoEntityBlock}.
 *
 * <p>Server-side data is already supplied automatically by AE2's own {@link AEBaseBlockEntity}
 * registration; avoiding {@code registerBlockEntityBaseClasses} prevents AE2's
 * {@code BaseClass.isSuperclassOf} check from suppressing AE2's own {@code AEBaseEntityBlock} entry.
 */
public final class EcoAETooltipProvider implements TooltipProvider {
    @Override
    public void registerClient(ClientRegistration registration) {
        registration.addBlockEntityBody(
            AEBaseBlockEntity.class,
            EcoEntityBlock.class,
            TooltipIds.POWER_STORAGE,
            new PowerStorageDataProvider()
        );
        registration.addBlockEntityBody(
            AEBaseBlockEntity.class,
            EcoEntityBlock.class,
            TooltipIds.GRID_NODE_STATE,
            new GridNodeStateDataProvider()
        );
    }
}
