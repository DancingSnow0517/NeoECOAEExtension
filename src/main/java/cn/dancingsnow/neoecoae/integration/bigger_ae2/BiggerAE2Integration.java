package cn.dancingsnow.neoecoae.integration.bigger_ae2;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRUM;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.integration.EcoIntegration;
import cn.dancingsnow.neoecoae.api.integration.EcoIntegrationContext;
import cn.dancingsnow.neoecoae.api.integration.IEcoIntegration;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.storage.SingularityEcoCellType;
import cn.dancingsnow.neoecoae.client.color.EcoCellStateTintSource;
import cn.dancingsnow.neoecoae.content.NECreativeTabs;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.integration.appmek.AppMekIntegration;
import cn.dancingsnow.neoecoae.integration.common.IntegrationCellHelpers;
import cn.dancingsnow.neoecoae.integration.common.IntegrationClientCellHelpers;
import cn.dancingsnow.neoecoae.registration.EcoCellTypeEntry;
import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumItemModelGenerator;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelTemplate;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

/**
 * Optional integration for Bigger AE2 ({@code bigger_ae2}), adding L6 Quantum and L9 Digital
 * Singularity ECO Storage Matrices for every loaded Bigger AE2 channel.
 */
@EcoIntegration("bigger_ae2")
public final class BiggerAE2Integration implements IEcoIntegration {
    @Override
    public void registerCommon(EcoIntegrationContext context) {
        List<ItemEntry<BiggerAE2StorageCellItem>> quantumFuzzyCells = new ArrayList<>();
        List<ItemEntry<BiggerAE2StorageCellItem>> quantumNonFuzzyCells = new ArrayList<>();
        List<ItemEntry<BiggerAE2StorageCellItem>> singularityFuzzyCells = new ArrayList<>();
        List<ItemEntry<BiggerAE2StorageCellItem>> singularityNonFuzzyCells = new ArrayList<>();

        for (BiggerAE2Channel channel : BiggerAE2Channel.values()) {
            if (!channel.isAvailable(context::isModLoaded)) {
                continue;
            }
            Supplier<? extends KeyedEcoCellType> quantumCellType = switch (channel) {
                case ITEM -> StorageContent.CELL_TYPE_ITEM;
                case FLUID -> StorageContent.CELL_TYPE_FLUID;
                case CHEMICAL -> AppMekIntegration.chemicalCellType();
                default -> {
                    String qTypeId = channel.quantumFallbackCellTypeId();
                    yield REGISTRUM
                        .ecoCellType(qTypeId, channel.keyTypeSupplier())
                        .displayName(Component.translatable("cell_type.neoecoae." + qTypeId))
                        .lang(channel.englishQuantumFallbackTypeName())
                        .maxTypes(channel.typeLimit())
                        .accentColor(channel.accentColor())
                        .titleColor(channel.titleColor())
                        .iconTexture(channel.iconTexture())
                        .register();
                }
            };

            String sTypeId = channel.singularityCellTypeId();
            EcoCellTypeEntry<SingularityEcoCellType> singularityCellType = REGISTRUM
                .ecoSingularityCellType(sTypeId, channel.keyTypeSupplier())
                .displayName(Component.translatable("cell_type.neoecoae." + sTypeId))
                .lang(channel.englishSingularityTypeName())
                .maxTypes(channel.typeLimit())
                .accentColor(channel.accentColor())
                .titleColor(channel.titleColor())
                .iconTexture(channel.iconTexture())
                .register();

            boolean insertBeforeInfinite = switch (channel) {
                case ITEM, FLUID, CHEMICAL -> false;
                default -> true;
            };
            Supplier<? extends ItemLike> anchor = switch (channel) {
                case ITEM -> () -> StorageContent.ECO_ITEM_CELL_256M;
                case FLUID -> () -> StorageContent.ECO_FLUID_CELL_256M;
                case CHEMICAL -> AppMekIntegration.chemical256mCell();
                default -> () -> StorageContent.ECO_INFINITE_ITEM_CELL;
            };

            var quantumBuilder = REGISTRUM
                .item(channel.cellId(false), p -> new BiggerAE2StorageCellItem(p, channel, false, quantumCellType))
                .lang(channel.englishCellName(false))
                .model(() -> quantumCellModel(channel.id()));
            ItemEntry<BiggerAE2StorageCellItem> quantum = (insertBeforeInfinite
                ? quantumBuilder.tabAddBefore(NECreativeTabs.MAIN_KEY, anchor)
                : quantumBuilder.tabAddAfter(NECreativeTabs.MAIN_KEY, anchor))
                .register();

            var singularityBuilder = REGISTRUM
                .item(channel.cellId(true), p -> new BiggerAE2StorageCellItem(p, channel, true, singularityCellType))
                .lang(channel.englishCellName(true))
                .model(() -> singularityCellModel(channel.id()));
            ItemEntry<BiggerAE2StorageCellItem> singularity = (insertBeforeInfinite
                ? singularityBuilder.tabAddBefore(NECreativeTabs.MAIN_KEY, anchor)
                : singularityBuilder.tabAddAfter(NECreativeTabs.MAIN_KEY, anchor))
                .register();

            if (channel.supportsFuzzy()) {
                quantumFuzzyCells.add(quantum);
                singularityFuzzyCells.add(singularity);
            } else {
                quantumNonFuzzyCells.add(quantum);
                singularityNonFuzzyCells.add(singularity);
            }
        }

        IntegrationCellHelpers.registerCellUpgrades(context.modBus(), quantumFuzzyCells, true, true);
        IntegrationCellHelpers.registerCellUpgrades(context.modBus(), quantumNonFuzzyCells, false, true);
        IntegrationCellHelpers.registerCellUpgrades(context.modBus(), singularityFuzzyCells, true, false);
        IntegrationCellHelpers.registerCellUpgrades(context.modBus(), singularityNonFuzzyCells, false, false);
    }

    @Override
    public void registerClient(EcoIntegrationContext context) {
        Map<Identifier, Identifier> driveModels = new LinkedHashMap<>();
        for (BiggerAE2Channel channel : BiggerAE2Channel.values()) {
            if (!channel.isAvailable(context::isModLoaded)) {
                continue;
            }
            driveModels.put(NeoECOAE.id(channel.cellId(false)), channel.driveModelId(false));
            driveModels.put(NeoECOAE.id(channel.cellId(true)), channel.driveModelId(true));
        }
        IntegrationClientCellHelpers.registerDriveModels(context.modBus(), driveModels);
    }

    private static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> quantumCellModel(
        String channelId
    ) {
        return (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.tintedModel(
                ModelTemplates.THREE_LAYERED_ITEM.create(
                    ctx.get(),
                    TextureMapping.layered(
                        new Material(NeoECOAE.id("item/eco_cells/bigger_ae2/quantum_" + channelId + "_cell_housing")),
                        new Material(NeoECOAE.id("item/eco_cells/cell_light_l6")),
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

    private static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> singularityCellModel(
        String channelId
    ) {
        TextureSlot layer3 = TextureSlot.create("layer3");
        ModelTemplate fourLayered = new ModelTemplate(
            Optional.of(Identifier.withDefaultNamespace("item/generated")),
            Optional.empty(),
            TextureSlot.LAYER0,
            TextureSlot.LAYER1,
            TextureSlot.LAYER2,
            layer3
        );
        return (ctx, prov) -> prov.itemModelOutput.accept(
            ctx.get(),
            ItemModelUtils.tintedModel(
                fourLayered.create(
                    ctx.get(),
                    new TextureMapping()
                        .put(TextureSlot.LAYER0, new Material(NeoECOAE.id("item/eco_cells/bigger_ae2/digital_singularity_" + channelId + "_cell_housing")))
                        .put(TextureSlot.LAYER1, new Material(NeoECOAE.id("item/eco_cells/cell_light_l9")))
                        .put(TextureSlot.LAYER2, new Material(NeoECOAE.id("item/eco_cells/cell_status_light")))
                        .put(layer3, new Material(NeoECOAE.id("item/eco_cells/bigger_ae2/digital_singularity_cell_layer"))),
                    prov.modelOutput
                ),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                ItemModelUtils.constantTint(0xFFFFFFFF),
                EcoCellStateTintSource.INSTANCE,
                ItemModelUtils.constantTint(0xFFFFFFFF)
            )
        );
    }
}
