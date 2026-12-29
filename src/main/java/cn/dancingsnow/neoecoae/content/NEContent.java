package cn.dancingsnow.neoecoae.content;

import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.core.CoreBlocks;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.core.CoreTools;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.data.lang.NELangData;
import cn.dancingsnow.neoecoae.data.recipe.NERecipeData;
import cn.dancingsnow.neoecoae.data.worldgen.NEWorldgen;
import net.neoforged.bus.api.IEventBus;

/**
 * Coordinates game registry creation and subsystem Registrum content initialization.
 */
public final class NEContent {
    private NEContent() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(NERegistries::onNewRegistry);
        modBus.addListener(WorkstationContent::onCommonSetup);
        modBus.addListener(StorageContent::onCommonSetup);
        modBus.addListener(CraftingContent::onCommonSetup);
        modBus.addListener(CraftingContent::onRegisterCapabilities);
        modBus.addListener(ComputationContent::onRegisterCapabilities);
        NECreativeTabs.init();
        NEMenus.register(modBus);
        NETags.init();
        NETiers.init();
        NEDataComponents.init();
        NERecipes.init();
        CoreBlocks.init();
        CoreItems.init();
        CoreTools.init();
        CoreFluids.init();
        WorkstationContent.init();
        StorageContent.init();
        CraftingContent.init();
        ComputationContent.init();
        NEWorldgen.init();
        NELangData.init();
        NERecipeData.init();
    }
}
