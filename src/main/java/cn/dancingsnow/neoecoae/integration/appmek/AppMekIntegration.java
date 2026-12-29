package cn.dancingsnow.neoecoae.integration.appmek;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.ECOCellModels;
import cn.dancingsnow.neoecoae.api.integration.Integration;
import cn.dancingsnow.neoecoae.integration.OptionalCellUpgrades;

import java.util.List;

@Integration("appmek")
public class AppMekIntegration {

    public void apply() {
        NEAppMekCellTypes.register();
        NEAppMekItems.register();
        ECOCellModels.register(NEAppMekItems.ECO_CHEMICAL_CELL_16M, NeoECOAE.id("block/cell/storage_cell_l4_chemical"));
        ECOCellModels.register(NEAppMekItems.ECO_CHEMICAL_CELL_64M, NeoECOAE.id("block/cell/storage_cell_l6_chemical"));
        ECOCellModels.register(NEAppMekItems.ECO_CHEMICAL_CELL_256M, NeoECOAE.id("block/cell/storage_cell_l9_chemical"));

        OptionalCellUpgrades.register(NeoECOAE.MOD_BUS, List.of(
                NEAppMekItems.ECO_CHEMICAL_CELL_16M,
                NEAppMekItems.ECO_CHEMICAL_CELL_64M,
                NEAppMekItems.ECO_CHEMICAL_CELL_256M
        ));
    }
}
