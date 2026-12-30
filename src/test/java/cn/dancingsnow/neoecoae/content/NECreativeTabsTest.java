package cn.dancingsnow.neoecoae.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.NeoECOAE;
import dev.anvilcraft.lib.v2.registrum.util.CreativeTabSection;
import dev.anvilcraft.lib.v2.registrum.util.CreativeTabSections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class NECreativeTabsTest {
    @Test
    void mainAndSearchTabsRebuildCleanlyWithSixOrderedSections(MinecraftServer server) {
        // Trigger full vanilla + modded tab rebuild twice (including SEARCH) to ensure zero duplicate crashes or layout drift.
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, server.registryAccess());
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, true, server.registryAccess());

        CreativeModeTab mainTab = NECreativeTabs.MAIN.get();
        CreativeModeTab searchTab = BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(CreativeModeTabs.SEARCH);

        Identifier mainTabId = NECreativeTabs.MAIN.getId();
        Identifier searchTabId = CreativeModeTabs.SEARCH.identifier();
        assertTrue(CreativeTabSections.hasSections(mainTabId), "Main creative tab must declare sections");
        assertFalse(CreativeTabSections.hasSections(searchTabId), "Search tab must never record section layouts");

        List<Item> firstItems = mainTab.getDisplayItems().stream().map(ItemStack::getItem).toList();
        CreativeTabSections.arrange(mainTabId, mainTab.getDisplayItems(), false);
        List<CreativeTabSections.PlacedSection> firstPlaced = CreativeTabSections.placedSections(mainTabId);

        // Rebuild again directly and confirm idempotent item order and section boundaries.
        CreativeModeTab.ItemDisplayParameters params = new CreativeModeTab.ItemDisplayParameters(
            FeatureFlags.DEFAULT_FLAGS,
            true,
            server.registryAccess()
        );
        mainTab.buildContents(params);
        searchTab.buildContents(params);

        List<Item> secondItems = mainTab.getDisplayItems().stream().map(ItemStack::getItem).toList();
        assertEquals(firstItems, secondItems, "Repeated creative tab rebuilds must be idempotent");

        Set<Item> displayed = new LinkedHashSet<>();
        for (Item item : secondItems) {
            assertTrue(
                displayed.add(item),
                "Duplicate item in creative tab: " + BuiltInRegistries.ITEM.getKey(item)
            );
        }

        List<Identifier> missing = BuiltInRegistries.ITEM.entrySet().stream()
            .filter(e -> NeoECOAE.MOD_ID.equals(e.getKey().identifier().getNamespace()))
            .filter(e -> !displayed.contains(e.getValue()))
            .map(e -> e.getKey().identifier())
            .sorted()
            .toList();
        assertEquals(List.of(), missing, "Every registered neoecoae item must appear in the sectioned creative tab");

        List<ItemStack> arranged = List.copyOf(CreativeTabSections.arrange(mainTabId, mainTab.getDisplayItems(), false));
        List<CreativeTabSections.PlacedSection> secondPlaced = CreativeTabSections.placedSections(mainTabId);
        assertEquals(firstPlaced, secondPlaced, "Placed sections must remain identical across rebuilds");

        List<CreativeTabSection> expectedSections = List.of(
            NECreativeTabs.MATERIALS,
            NECreativeTabs.WORKSTATION,
            NECreativeTabs.STORAGE,
            NECreativeTabs.CRAFTING,
            NECreativeTabs.COMPUTATION,
            NECreativeTabs.TOOLS
        );
        assertEquals(
            expectedSections,
            secondPlaced.stream().map(CreativeTabSections.PlacedSection::section).toList(),
            "Expected all 6 creative tab sections in declared order"
        );

        // Verify section contents: shared storage components in MATERIALS, hosts first in each multiblock subsystem,
        // Network Pull Card in CRAFTING, smithing templates in TOOLS, and optional integration items inside STORAGE.
        List<Identifier> materialsItemIds = sectionItemIds(arranged, secondPlaced, 0);
        List<Identifier> workstationItemIds = sectionItemIds(arranged, secondPlaced, 1);
        List<Identifier> storageItemIds = sectionItemIds(arranged, secondPlaced, 2);
        List<Identifier> craftingItemIds = sectionItemIds(arranged, secondPlaced, 3);
        List<Identifier> computationItemIds = sectionItemIds(arranged, secondPlaced, 4);
        List<Identifier> toolsItemIds = sectionItemIds(arranged, secondPlaced, 5);

        for (String componentId : List.of(
            "eco_cell_component_16m",
            "eco_cell_component_64m",
            "eco_cell_component_256m",
            "eco_infinite_cell_component"
        )) {
            assertTrue(
                materialsItemIds.contains(NeoECOAE.id(componentId)),
                componentId + " must appear inside the MATERIALS section"
            );
        }

        assertEquals(NeoECOAE.id("integrated_working_station"), workstationItemIds.getFirst());
        assertEquals(
            List.of(NeoECOAE.id("storage_system_l4"), NeoECOAE.id("storage_system_l6"), NeoECOAE.id("storage_system_l9")),
            storageItemIds.subList(0, 3)
        );
        assertEquals(
            List.of(NeoECOAE.id("crafting_system_l4"), NeoECOAE.id("crafting_system_l6"), NeoECOAE.id("crafting_system_l9")),
            craftingItemIds.subList(0, 3)
        );
        assertEquals(
            List.of(NeoECOAE.id("computation_system_l4"), NeoECOAE.id("computation_system_l6"), NeoECOAE.id("computation_system_l9")),
            computationItemIds.subList(0, 3)
        );
        assertTrue(
            craftingItemIds.contains(NeoECOAE.id("network_pull_card")),
            "network_pull_card must appear inside the CRAFTING section"
        );
        assertTrue(
            toolsItemIds.contains(NeoECOAE.id("aluminum_alloy_upgrade_smithing_template")),
            "aluminum_alloy_upgrade_smithing_template must appear inside the TOOLS section"
        );
        assertTrue(
            toolsItemIds.contains(NeoECOAE.id("black_tungsten_alloy_upgrade_smithing_template")),
            "black_tungsten_alloy_upgrade_smithing_template must appear inside the TOOLS section"
        );

        for (String optionalId : List.of(
            "eco_chemical_cell_housing",
            "eco_chemical_storage_cell_16m",
            "eco_quantum_item_storage_cell",
            "eco_digital_singularity_item_storage_cell"
        )) {
            Identifier id = NeoECOAE.id(optionalId);
            if (BuiltInRegistries.ITEM.containsKey(id)) {
                assertTrue(
                    storageItemIds.contains(id),
                    "Optional integration item " + id + " must appear inside the STORAGE section"
                );
            }
        }
    }

    private static List<Identifier> sectionItemIds(
        List<ItemStack> arranged,
        List<CreativeTabSections.PlacedSection> placed,
        int sectionIndex
    ) {
        int start = placed.get(sectionIndex).itemIndex();
        int end = sectionIndex + 1 < placed.size() ? placed.get(sectionIndex + 1).itemIndex() : arranged.size();
        return arranged.subList(start, end).stream()
            .filter(stack -> !stack.isEmpty())
            .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()))
            .toList();
    }
}
