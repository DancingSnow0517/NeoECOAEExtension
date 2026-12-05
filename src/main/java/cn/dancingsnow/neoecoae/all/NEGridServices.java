package cn.dancingsnow.neoecoae.all;

import appeng.api.networking.GridServices;
import cn.dancingsnow.neoecoae.api.IECOPatternStorageService;
import cn.dancingsnow.neoecoae.grid.pattern.PatternCatalog;

public class NEGridServices {
    public static void register() {
        GridServices.register(IECOPatternStorageService.class, PatternCatalog.class);
        GridServices.register(
            cn.dancingsnow.neoecoae.integration.biggerae2.BiggerAE2SingularityPowerService.class,
            cn.dancingsnow.neoecoae.integration.biggerae2.BiggerAE2SingularityPowerService.class);
    }
}
