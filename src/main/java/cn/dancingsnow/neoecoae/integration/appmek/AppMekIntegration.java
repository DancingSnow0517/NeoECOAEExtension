package cn.dancingsnow.neoecoae.integration.appmek;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.integration.EcoIntegration;
import cn.dancingsnow.neoecoae.api.integration.EcoIntegrationContext;
import cn.dancingsnow.neoecoae.api.integration.IEcoIntegration;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.storage.PrimaryEcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.client.color.EcoCellStateTintSource;
import cn.dancingsnow.neoecoae.content.NECreativeTabs;
import cn.dancingsnow.neoecoae.content.NETags;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.integration.common.EcoChemicalKeyBridge;
import cn.dancingsnow.neoecoae.integration.common.IntegrationCellHelpers;
import cn.dancingsnow.neoecoae.integration.common.IntegrationClientCellHelpers;
import cn.dancingsnow.neoecoae.registration.EcoCellTypeEntry;
import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumItemModelGenerator;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumRecipeProvider;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import me.ramidzkh.mekae2.ae2.MekanismKeyType;
import mekanism.api.chemical.ChemicalResource;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;
import org.jspecify.annotations.Nullable;

/**
 * Optional integration for Applied Mekanistics ({@code appmek}), registering the native ECO
 * Chemical channel ({@code neoecoae:chemical}), Chemical Matrix Housing, and L4/L6/L9 ECO
 * Chemical Storage Matrices with drive models, upgrades, and conditional recipes.
 */
@EcoIntegration(value = "appmek", priority = 100)
public final class AppMekIntegration implements IEcoIntegration {
    public static final int CHEMICAL_ACCENT_COLOR = 0xFF17B86D;
    public static final int CHEMICAL_MAX_TYPES = 25;

    private static @Nullable EcoCellTypeEntry<PrimaryEcoCellType> cellTypeChemical;
    private static @Nullable ItemEntry<Item> ecoChemicalCellHousing;
    private static @Nullable ItemEntry<EcoChemicalStorageCellItem> ecoChemicalCell16m;
    private static @Nullable ItemEntry<EcoChemicalStorageCellItem> ecoChemicalCell64m;
    private static @Nullable ItemEntry<EcoChemicalStorageCellItem> ecoChemicalCell256m;

    public static Supplier<PrimaryEcoCellType> chemicalCellType() {
        return Objects.requireNonNull(cellTypeChemical, "AppMekIntegration not initialized");
    }

    public static Supplier<? extends ItemLike> chemical256mCell() {
        return Objects.requireNonNull(ecoChemicalCell256m, "AppMekIntegration not initialized");
    }

    @Override
    public void registerCommon(EcoIntegrationContext context) {
        EcoCellTypeEntry<PrimaryEcoCellType> chemicalType = REGISTRUM
            .ecoCellType("chemical", MekanismKeyType.TYPE)
            .displayName(Component.translatable("cell_type.neoecoae.chemical"))
            .lang("Chemical")
            .maxTypes(CHEMICAL_MAX_TYPES)
            .accentColor(CHEMICAL_ACCENT_COLOR)
            .titleColor(CHEMICAL_ACCENT_COLOR)
            .iconTexture(NeoECOAE.id("textures/gui/storage/host/icon_chemical.png"))
            .register();
        cellTypeChemical = chemicalType;

        ItemEntry<Item> housing = REGISTRUM
            .item("eco_chemical_cell_housing", Item::new)
            .lang("ECO Storage Matrix Housing (Chemical)")
            .model(() -> (ctx, prov) -> prov.itemModelOutput.accept(
                ctx.get(),
                ItemModelUtils.plainModel(ModelTemplates.FLAT_ITEM.create(
                    ctx.get(),
                    TextureMapping.layer0(new Material(NeoECOAE.id("item/eco_cells/appmek/chemical_cell_housing"))),
                    prov.modelOutput
                ))
            ))
            .tabAddAfter(NECreativeTabs.MAIN_KEY, () -> StorageContent.ECO_FLUID_CELL_HOUSING)
            .register();
        ecoChemicalCellHousing = housing;

        ItemEntry<EcoChemicalStorageCellItem> cell16m = REGISTRUM
            .item("eco_chemical_storage_cell_16m", p -> new EcoChemicalStorageCellItem(p.rarity(Rarity.COMMON), NETiers.L4, chemicalType))
            .lang("ECO - LE4 Storage Matrix (Chemical)")
            .model(() -> chemicalCellModel("cell_light_l4"))
            .tabAddBefore(NECreativeTabs.MAIN_KEY, () -> StorageContent.ECO_INFINITE_ITEM_CELL)
            .register();
        ItemEntry<EcoChemicalStorageCellItem> cell64m = registerChemicalCell(
            "eco_chemical_storage_cell_64m",
            "ECO - LE6 Storage Matrix (Chemical)",
            NETiers.L6,
            chemicalType,
            "cell_light_l6",
            Rarity.RARE,
            () -> cell16m
        );
        ItemEntry<EcoChemicalStorageCellItem> cell256m = registerChemicalCell(
            "eco_chemical_storage_cell_256m",
            "ECO - LE9 Storage Matrix (Chemical)",
            NETiers.L9,
            chemicalType,
            "cell_light_l9",
            Rarity.EPIC,
            () -> cell64m
        );
        ecoChemicalCell16m = cell16m;
        ecoChemicalCell64m = cell64m;
        ecoChemicalCell256m = cell256m;

        IntegrationCellHelpers.registerCellUpgrades(
            context.modBus(),
            List.of(cell16m, cell64m, cell256m),
            false,
            true
        );

        EcoChemicalKeyBridge.registerMatcher((aeKey, resource) ->
            aeKey instanceof MekanismKey mekKey
                && resource instanceof ChemicalResource chemRes
                && !chemRes.isEmpty()
                && mekKey.toResource().equals(chemRes)
        );

        REGISTRUM.addDataGenerator(ProviderType.RECIPE, AppMekIntegration::generateRecipes);
    }

    @Override
    public void registerClient(EcoIntegrationContext context) {
        IntegrationClientCellHelpers.registerDriveModels(
            context.modBus(),
            Map.of(
                NeoECOAE.id("eco_chemical_storage_cell_16m"), NeoECOAE.id("block/cell/storage_cell_l4_chemical"),
                NeoECOAE.id("eco_chemical_storage_cell_64m"), NeoECOAE.id("block/cell/storage_cell_l6_chemical"),
                NeoECOAE.id("eco_chemical_storage_cell_256m"), NeoECOAE.id("block/cell/storage_cell_l9_chemical")
            )
        );
    }

    private static ItemEntry<EcoChemicalStorageCellItem> registerChemicalCell(
        String id,
        String englishName,
        Supplier<EcoTierSpec> tier,
        Supplier<? extends KeyedEcoCellType> cellType,
        String lightTexture,
        Rarity rarity,
        Supplier<? extends ItemLike> anchor
    ) {
        return REGISTRUM
            .item(id, p -> new EcoChemicalStorageCellItem(p.rarity(rarity), tier, cellType))
            .lang(englishName)
            .model(() -> chemicalCellModel(lightTexture))
            .tabAddAfter(NECreativeTabs.MAIN_KEY, anchor)
            .register();
    }

    private static NonNullBiConsumer<DataGenContext<Item, EcoChemicalStorageCellItem>, RegistrumItemModelGenerator> chemicalCellModel(
        String lightTexture
    ) {
        return (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.tintedModel(
                ModelTemplates.THREE_LAYERED_ITEM.create(
                    ctx.get(),
                    TextureMapping.layered(
                        new Material(NeoECOAE.id("item/eco_cells/appmek/chemical_cell_housing")),
                        new Material(NeoECOAE.id("item/eco_cells/" + lightTexture)),
                        new Material(NeoECOAE.id("item/eco_cells/cell_status_light"))
                    ),
                    prov.modelOutput
                ),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                EcoCellStateTintSource.INSTANCE
            )
        );
    }

    private static void generateRecipes(RegistrumRecipeProvider prov) {
        if (ecoChemicalCellHousing == null
            || ecoChemicalCell16m == null
            || ecoChemicalCell64m == null
            || ecoChemicalCell256m == null) {
            return;
        }
        RecipeOutput appmekLoaded = prov.withConditions(new ModLoadedCondition("appmek"));

        prov.shaped(RecipeCategory.MISC, ecoChemicalCellHousing.get())
            .pattern("ABA")
            .pattern("B B")
            .pattern("CCC")
            .define('A', CoreItems.CRYSTAL_MATRIX)
            .define('B', Tags.Items.DUSTS_REDSTONE)
            .define('C', NETags.Items.BLACK_TUNGSTEN_ALLOY_INGOT)
            .unlockedBy("has_crystal_matrix", prov.has(CoreItems.CRYSTAL_MATRIX))
            .save(appmekLoaded, recipeKey("compat/appmek/crafting/eco_chemical_cell_housing"));

        cellAssemblyAndDisassembly(
            prov,
            appmekLoaded,
            ecoChemicalCell16m.get(),
            ecoChemicalCellHousing.get(),
            StorageContent.ECO_CELL_COMPONENT_16M,
            "eco_chemical_storage_cell_16m"
        );
        cellAssemblyAndDisassembly(
            prov,
            appmekLoaded,
            ecoChemicalCell64m.get(),
            ecoChemicalCellHousing.get(),
            StorageContent.ECO_CELL_COMPONENT_64M,
            "eco_chemical_storage_cell_64m"
        );
        cellAssemblyAndDisassembly(
            prov,
            appmekLoaded,
            ecoChemicalCell256m.get(),
            ecoChemicalCellHousing.get(),
            StorageContent.ECO_CELL_COMPONENT_256M,
            "eco_chemical_storage_cell_256m"
        );
    }

    private static void cellAssemblyAndDisassembly(
        RegistrumRecipeProvider prov,
        RecipeOutput conditionedOutput,
        Item cell,
        ItemLike housing,
        ItemLike component,
        String id
    ) {
        prov.shapeless(RecipeCategory.MISC, cell)
            .requires(housing)
            .requires(component)
            .unlockedBy("has_component", prov.has(component))
            .save(conditionedOutput, recipeKey("compat/appmek/cells/" + id));

        StorageCellDisassemblyRecipe disassembly = new StorageCellDisassemblyRecipe(
            cell,
            List.of(new ItemStackTemplate(housing.asItem()), new ItemStackTemplate(component.asItem()))
        );
        conditionedOutput.accept(recipeKey("compat/appmek/cells/disassembly/" + id), disassembly, null);
    }

    private static ResourceKey<Recipe<?>> recipeKey(String path) {
        return ResourceKey.create(Registries.RECIPE, NeoECOAE.id(path));
    }
}
