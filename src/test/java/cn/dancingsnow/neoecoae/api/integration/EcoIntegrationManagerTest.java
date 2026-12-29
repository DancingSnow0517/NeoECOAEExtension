package cn.dancingsnow.neoecoae.api.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.integration.bigger_ae2.BiggerAE2Integration;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class EcoIntegrationManagerTest {

    @Test
    void selectsOnlyIntegrationsWhoseRequiredModsAreAllLoadedInPriorityOrder() {
        var low = new EcoIntegrationManager.Descriptor("mod_a", List.of(), 0, "com.example.Low");
        var high = new EcoIntegrationManager.Descriptor("mod_a", List.of(), 10, "com.example.High");
        var multi = new EcoIntegrationManager.Descriptor("mod_a", List.of("mod_b"), 5, "com.example.Multi");
        var missing = new EcoIntegrationManager.Descriptor("mod_missing", List.of(), 100, "com.example.Missing");

        Set<String> loadedOnlyA = Set.of("mod_a");
        List<EcoIntegrationManager.Descriptor> selectedA =
            EcoIntegrationManager.selectEligible(List.of(low, high, multi, missing), loadedOnlyA::contains);
        assertEquals(List.of(high, low), selectedA);

        Set<String> loadedAB = Set.of("mod_a", "mod_b");
        List<EcoIntegrationManager.Descriptor> selectedAB =
            EcoIntegrationManager.selectEligible(List.of(low, high, multi, missing), loadedAB::contains);
        assertEquals(List.of(high, multi, low), selectedAB);
    }

    @Test
    void discoversBiggerAe2IntegrationAnnotationWithoutActivatingWhenModAbsent(MinecraftServer server) {
        EcoIntegrationManager.INSTANCE.discover();
        List<EcoIntegrationManager.Descriptor> discovered = EcoIntegrationManager.INSTANCE.discoveredDescriptors();
        assertTrue(
            discovered.stream().anyMatch(d ->
                "bigger_ae2".equals(d.primaryModId())
                    && BiggerAE2Integration.class.getName().equals(d.className())
            ),
            "Expected @EcoIntegration(\"bigger_ae2\") on BiggerAE2Integration to be discovered"
        );
        if (EcoIntegrationManager.isModLoaded("bigger_ae2")) {
            assertTrue(
                EcoIntegrationManager.INSTANCE.activeCommonIntegrations()
                    .contains(BiggerAE2Integration.class.getName()),
                "BiggerAE2Integration must activate when bigger_ae2 is loaded"
            );
            assertTrue(NERegistries.ECO_CELL_TYPE.containsKey(NeoECOAE.id("bigger_ae2_item")));
            assertTrue(NERegistries.ECO_CELL_TYPE.containsKey(NeoECOAE.id("bigger_ae2_fluid")));
            assertTrue(BuiltInRegistries.ITEM.containsKey(NeoECOAE.id("eco_quantum_item_storage_cell")));
            assertTrue(BuiltInRegistries.ITEM.containsKey(NeoECOAE.id("eco_quantum_fluid_storage_cell")));
            assertTrue(BuiltInRegistries.ITEM.containsKey(NeoECOAE.id("eco_digital_singularity_item_storage_cell")));
            assertTrue(BuiltInRegistries.ITEM.containsKey(NeoECOAE.id("eco_digital_singularity_fluid_storage_cell")));
        } else {
            assertFalse(
                EcoIntegrationManager.INSTANCE.activeCommonIntegrations()
                    .contains(BiggerAE2Integration.class.getName()),
                "BiggerAE2Integration must not activate when bigger_ae2 is absent"
            );
        }
    }
}
