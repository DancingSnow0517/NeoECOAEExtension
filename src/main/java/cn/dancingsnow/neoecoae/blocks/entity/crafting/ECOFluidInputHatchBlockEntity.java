package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.networking.security.IActionSource;
import appeng.api.util.IConfigManager;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.helpers.InterfaceLogic;
import appeng.helpers.InterfaceLogicHost;
import appeng.helpers.externalstorage.GenericStackInv;
import appeng.menu.ISubMenu;
import appeng.menu.locator.MenuHostLocator;
import appeng.util.ConfigManager;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.gui.common.FluidHatchUI;
import cn.dancingsnow.neoecoae.menu.FluidHatchStockAmount;
import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.calculator.NECraftingClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import cn.dancingsnow.neoecoae.util.ECOLongFluidResourceHandler;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import java.util.List;

public class ECOFluidInputHatchBlockEntity extends NEBlockEntity<NECraftingCluster, ECOFluidInputHatchBlockEntity>
    implements IUpgradeableObject, InterfaceLogicHost {

    private static final int CAPACITY = 16_000;
    private final ECOLongFluidResourceHandler storage = new ECOLongFluidResourceHandler(
        () -> hasNetworkPullCard() ? Long.MAX_VALUE : CAPACITY, () -> {
            setChanged();
            markForUpdate();
        });
    private final FluidTank addonView;
    private final IUpgradeInventory upgrades;
    private FluidStack markedFluid = FluidStack.EMPTY;
    private long targetAmount = CAPACITY;
    private GenericStackInv stockAmountConfig;
    private final IConfigManager stockMenuConfigManager = new ConfigManager(this::saveChanges);

    public ECOFluidInputHatchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, NECraftingClusterCalculator::new);
        upgrades = UpgradeInventories.forMachine(blockState.getBlock(), 1, this::saveChanges);
        addonView = new ECOFluidTankView(storage);
    }

    ECOLongFluidResourceHandler getInternalFluidHandler() { return storage; }

    public ResourceHandler<FluidResource> getFluidResourceHandler() { return storage; }

    /** Stable addon handler view. Its int-sized quantities saturate at {@link Integer#MAX_VALUE}. */
    public FluidTank getFluidTankHandler() { return addonView; }

    /** Exact amount in mB, including stock above the handler's int-sized view. */
    public long getStoredFluidAmount() { return storage.getAmountAsLong(0); }

    private final AdjacentFluidHandlers adjacentFluid = new AdjacentFluidHandlers();

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        if (hasNetworkPullCard()) {
            if (level.getGameTime() % 20 == 0 && getMainNode().isActive()) {
                var grid = getMainNode().getGrid();
                if (grid != null) FluidHatchNetworkPull.sync(storage,
                    markedFluid.isEmpty() ? null : ECOKeyFactory.fluid(markedFluid), targetAmount,
                    grid.getStorageService().getInventory(), grid.getEnergyService(), IActionSource.ofMachine(this));
            }
            return;
        }
        if (getStoredFluidAmount() >= CAPACITY) return;
        int space = CAPACITY - storage.getAmountAsInt(0);
        for (Direction face : Direction.values()) {
            ResourceHandler<FluidResource> sourceHandler = adjacentFluid.get(server, pos, face);
            if (sourceHandler != null) {
                try (Transaction transaction = Transaction.openRoot()) {
                    int moved = ResourceHandlerUtil.move(sourceHandler, storage, fluid -> true, space, transaction);
                    if (moved > 0) {
                        transaction.commit();
                        return;
                    }
                }
            }
        }
    }

    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        return FluidHatchUI.createInputHatchUI(holder, this);
    }

    @Override
    public IUpgradeInventory getUpgrades() { return upgrades; }

    public boolean hasNetworkPullCard() { return upgrades.getInstalledUpgrades(NEItems.NETWORK_PULL_CARD) > 0; }
    public FluidStack getMarkedFluid() { return markedFluid.copy(); }
    public long getTargetAmount() { return targetAmount; }

    public void setMarkedFluid(FluidStack fluid) {
        markedFluid = fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(1);
        saveChanges();
    }

    public void setTargetAmount(long amount) {
        if (amount < 0) return;
        targetAmount = amount;
        saveChanges();
    }

    public boolean canPlayerUse(Player player) {
        return level != null && !isRemoved() && player.level() == level
            && level.getBlockEntity(worldPosition) == this && player.blockPosition().distSqr(worldPosition) <= 64;
    }

    @Override public BlockEntity getBlockEntity() { return this; }
    @Override public IConfigManager getConfigManager() { return stockMenuConfigManager; }
    @Override public GenericStackInv getConfig() {
        if (stockAmountConfig == null) stockAmountConfig = FluidHatchStockAmount.configuration(this);
        return stockAmountConfig;
    }
    @Override public ItemStack getMainMenuIcon() { return new ItemStack(getBlockState().getBlock()); }
    @Override public int getPriority() { return 0; }
    @Override public void setPriority(int value) {}

    // InterfaceLogicHost is required by AE2's stock submenu, but this machine has no ME interface logic.
    @Override public InterfaceLogic getInterfaceLogic() {
        throw new UnsupportedOperationException("The fluid hatch only hosts the stock amount submenu");
    }
    @Override public GenericStackInv getStorage() {
        throw new UnsupportedOperationException("Use the hatch's long fluid tank");
    }
    @Override public void openMenu(Player player, MenuHostLocator locator) {
        if (player instanceof ServerPlayer serverPlayer && canPlayerUse(player)) BlockUIMenuType.openUI(serverPlayer, worldPosition);
    }
    @Override public void returnToMainMenu(Player player, ISubMenu subMenu) {
        if (player.containerMenu == subMenu) openMenu(player, subMenu.getLocator());
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (var upgrade : upgrades) drops.add(upgrade);
    }

    @Override
    public void clearContent() {
        super.clearContent();
        upgrades.clear();
        if (getStoredFluidAmount() > 0) {
            try (var transaction = Transaction.openRoot()) {
                storage.extractLong(storage.getResource(0), getStoredFluidAmount(), transaction);
                transaction.commit();
            }
        }
    }

    @Override
    public void saveAdditional(ValueOutput data) {
        super.saveAdditional(data);
        storage.serialize(data);
        upgrades.writeToNBT(data, "upgrades");
        data.store("markedFluid", FluidStack.OPTIONAL_CODEC, markedFluid);
        data.putLong("targetAmount", targetAmount);
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        var marked = ECOLongFluidResourceHandler.readOptionalFluid(input, "markedFluid");
        long target = input.keySet().contains("targetAmount")
            ? input.getLong("targetAmount").orElseThrow(() -> new IllegalArgumentException("Invalid targetAmount"))
            : CAPACITY;
        storage.deserialize(input);
        upgrades.readFromNBT(input, "upgrades");
        markedFluid = marked;
        targetAmount = Math.max(0, target);
    }
}
