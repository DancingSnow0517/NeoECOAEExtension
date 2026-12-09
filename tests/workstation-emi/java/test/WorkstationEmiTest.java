package test;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.*;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEParts;
import appeng.integration.modules.emi.EmiEncodePatternHandler;
import appeng.integration.modules.emi.EmiStackHelper;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.parts.encoding.EncodingMode;
import appeng.parts.encoding.PatternEncodingTerminalPart;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.integration.emi.recipe.IntegrationWorkingStationEmiRecipe;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import com.moakiee.ae2lt.me.key.LightningKey;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

/** Opt-in client fixture. Uses a new singleplayer world and the normal EMI fill and AE2 encode packets. */
@Mod("workstation_emi_test")
public class WorkstationEmiTest {
    private final String world = "Workstation-EMI-" + UUID.randomUUID();
    private boolean started, filled;
    private int ticks;
    private BlockPos cable;
    private PatternEncodingTerminalPart terminal;
    private ECOLargeIntegratedWorkingStationInterfaceBlockEntity bus;
    private Future<ICraftingPlan> plan;
    private boolean opened, submitted, finished;
    private static final String COMPONENT = "ae2lt:overloaded_filter_component";
    private static final String RECIPE = "neoecoae:/large_workstation/ae2lt/lightning_assembly/overloaded_filter_component";

    public WorkstationEmiTest() {
        if (Boolean.getBoolean("workstation.emi.test")) {
            NeoForge.EVENT_BUS.addListener(this::clientTick);
            NeoForge.EVENT_BUS.addListener(this::serverTick);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @SuppressWarnings("unchecked")
    private void clientTick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!started && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            started = true;
            var settings = new LevelSettings(world, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(42L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions(), mc.screen);
        }
        if (!started || filled || !(mc.screen instanceof AbstractContainerScreen<?> screen)
                || !(screen.getMenu() instanceof PatternEncodingTermMenu menu) || menu.getMode() != EncodingMode.PROCESSING) return;
        var recipe = EmiApi.getRecipeManager().getRecipe(ResourceLocation.parse(RECIPE));
        if (recipe == null) return; // EMI reloads recipes asynchronously after joining.
        var ordinary = new IntegratedWorkingStationRecipe(List.of(SizedIngredient.of(Items.IRON_INGOT, 3)),
            SizedFluidIngredient.of(Fluids.WATER, 750), new ItemStack(Items.GOLD_INGOT, 2), FluidStack.EMPTY, 1);
        var control = new IntegrationWorkingStationEmiRecipe(new RecipeHolder<>(ResourceLocation.parse("test:control"), ordinary));
        require(EmiStackHelper.ofInputs(control).equals(List.of(List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 3)),
            List.of(new GenericStack(AEFluidKey.of(Fluids.WATER), 750)))), "Ordinary item/fluid inputs changed");
        require(EmiStackHelper.ofOutputs(control).equals(List.of(new GenericStack(AEItemKey.of(Items.GOLD_INGOT), 2))), "Ordinary output changed");
        for (var key : List.of(LightningKey.HIGH_VOLTAGE, LightningKey.EXTREME_HIGH_VOLTAGE)) {
            var stack = new GenericStack(key, 4);
            require(stack.equals(EmiStackHelper.toGenericStack(EmiStackHelper.toEmiStack(stack).copy())), "Voltage round trip failed");
        }
        var handler = new EmiEncodePatternHandler<>(PatternEncodingTermMenu.class);
        var encodingScreen = (AbstractContainerScreen<PatternEncodingTermMenu>) screen;
        var context = new EmiCraftContext<>(encodingScreen, handler.getInventory(encodingScreen), EmiCraftContext.Type.FILL_BUTTON);
        require(handler.craft(recipe, context), "AE2 refused EMI fill");
        menu.encode();
        filled = true;
        System.out.println("WORKSTATION TEST: ordinary items/fluids and both voltage tiers passed; sent fill and encode");
    }

    private static ItemStack item(String id) {
        var stack = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDefaultInstance();
        require(!stack.isEmpty(), "Missing item " + id);
        return stack;
    }

    private void block(ServerLevel level, BlockPos pos, String id, Direction front) {
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
        require(!state.isAir(), "Missing block " + id);
        if (front != null) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
        level.setBlockAndUpdate(pos, state);
    }

    private void setup(ServerLevel level, ServerPlayer player) {
        var base = player.blockPosition().offset(0, 2, 0);
        player.teleportTo(base.getX()+1.5, base.getY()+1, base.getZ()+4.5);
        for (int x=0; x<3; x++) for (int y=0; y<2; y++) for (int z=0; z<2; z++) {
            String part = "large_integrated_working_station_casing";
            Direction front = null;
            if (y == 0 && z == 1) {
                part = "large_integrated_working_station_" + List.of("output_hatch", "interface", "input_hatch").get(x);
                if (x == 1) front = Direction.SOUTH;
            } else if (x == 1 && y == 1 && z == 0) {
                part = "integrated_working_station";
                front = Direction.NORTH;
            }
            block(level, base.offset(x,y,z), "neoecoae:"+part, front);
        }
        cable = base.offset(1,0,2);
        PartHelper.setPart(level, cable, null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        terminal = PartHelper.setPart(level, cable, Direction.SOUTH, player, AEParts.PATTERN_ENCODING_TERMINAL.get());
        block(level, cable.east(), "ae2:creative_energy_cell", null);
        block(level, cable.west(), "ae2:1k_crafting_storage", null);
        block(level, cable.above(), "ae2:drive", null);
        var drive = (DriveBlockEntity)level.getBlockEntity(cable.above());
        drive.getInternalInventory().setItemDirect(0, item("ae2:item_storage_cell_1k"));
        drive.getInternalInventory().setItemDirect(1, item("ae2lt:bulk_lightning_storage_component"));
        terminal.getLogic().setMode(EncodingMode.PROCESSING);
        terminal.getLogic().getBlankPatternInv().setItemDirect(0, item("ae2:blank_pattern"));
        bus = (ECOLargeIntegratedWorkingStationInterfaceBlockEntity)level.getBlockEntity(base.offset(1,0,1));
    }

    private void serverTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (finished || !server.getWorldData().getLevelName().equals(world) || server.getPlayerList().getPlayers().isEmpty()) return;
        var player = server.getPlayerList().getPlayers().getFirst();
        var level = server.overworld();
        ticks++;
        if (ticks == 10) setup(level, player);
        if (ticks < 60) return;
        require(ticks < 2400, "Timed out: opened=" + opened + ", filled=" + filled + ", plan=" + plan + ", submitted=" + submitted);
        var station = (ECOLargeIntegratedWorkingStationBlockEntity)level.getBlockEntity(cable.offset(0,1,-2));
        if (!opened) {
            require(station.isFormed(), "Workstation did not form");
            station.getModuleInventory().setStackInSlot(0, item("neoecoae:integrated_working_station_module_aelt"));
            require(MenuOpener.open(PatternEncodingTermMenu.TYPE, player, MenuLocators.forPart(terminal)), "Terminal did not open");
            opened = true;
            return;
        }
        var grid = bus.getMainNode().getGrid();
        var storage = grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player, terminal);
        var output = AEItemKey.of(item(COMPONENT));
        if (plan == null) {
            if (bus.getPatternSlotInventory().getStackInSlot(0).isEmpty()) {
                var inventory = terminal.getLogic().getEncodedPatternInv();
                var encoded = inventory.getStackInSlot(0);
                if (encoded.isEmpty()) return;
                var pattern = PatternDetailsHelper.decodePattern(encoded, level);
                var totals = new KeyCounter();
                for (var input : pattern.getInputs()) {
                    var stack = input.getPossibleInputs()[0];
                    totals.add(stack.what(), stack.amount() * input.getMultiplier());
                }
                require(totals.size() == 4 && totals.get(LightningKey.EXTREME_HIGH_VOLTAGE) == 4, "Encoded pattern lacks native 4 EHV: " + totals);
                for (var entry : totals) {
                    long qty = entry.getLongValue();
                    require(storage.insert(entry.getKey(), qty, Actionable.MODULATE, source) == qty, "Failed to stock " + entry.getKey());
                }
                require(bus.getPatternSlotInventory().insertItem(0, encoded.copy(), false).isEmpty(),
                    "Workstation pattern slot rejected freshly encoded pattern");
                inventory.setItemDirect(0, ItemStack.EMPTY);
                System.out.println("WORKSTATION TEST: encoded native 4 EHV; finite grid stocked with exactly one recipe");
                return;
            }
            if (!grid.getCraftingService().isCraftable(output)
                    || grid.getStorageService().getCachedInventory().get(LightningKey.EXTREME_HIGH_VOLTAGE) != 4) return;
            require(storage.getAvailableStacks().get(LightningKey.EXTREME_HIGH_VOLTAGE) == 4, "Wrong initial EHV balance");
            require(storage.getAvailableStacks().get(output) == 0, "Output already stocked");
            plan = grid.getCraftingService().beginCraftingCalculation(level, () -> source, output, 1, CalculationStrategy.REPORT_MISSING_ITEMS);
            System.out.println("WORKSTATION TEST: workstation advertises component; requesting one");
        } else if (!submitted && plan.isDone()) {
            try {
                var job = plan.get();
                require(!job.simulation(), "Missing inputs: " + job.missingItems().keySet()
                    + ", available: " + storage.getAvailableStacks().keySet());
                var result = grid.getCraftingService().submitJob(job, null, null, true, source);
                require(result.successful(), "Job rejected: " + result.errorCode());
                submitted = true;
            } catch (Exception ex) {
                throw new AssertionError(ex);
            }
        } else if (submitted && storage.getAvailableStacks().get(output) == 1) {
            require(storage.getAvailableStacks().get(LightningKey.EXTREME_HIGH_VOLTAGE) == 0, "Job did not consume 4 EHV");
            System.out.println("WORKSTATION TEST PASS: one component delivered, EHV 4 -> 0");
            finished = true;
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().stop());
        }
    }
}
