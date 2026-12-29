package cn.dancingsnow.neoecoae.integration.ae2;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.crafting.pattern.AESmithingTablePattern;
import appeng.crafting.pattern.AEStonecuttingPattern;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderTarget;
import appeng.me.service.CraftingService;
import appeng.parts.AEBasePart;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingTargetProvider.Target;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOPatternWrappers;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationPatternProvider;
import cn.dancingsnow.neoecoae.grid.crafting.planner.report.snapshot.CraftingGraphSnapshot.ProviderLocation;
import cn.dancingsnow.neoecoae.grid.storage.bulk.ECOBulkConversionPattern;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import cn.dancingsnow.neoecoae.integration.gregtech.ECOGregTechMachineStatus;
import cn.dancingsnow.neoecoae.mixins.ae2.accessor.PatternProviderLogicAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** User-triggered lookup of pattern providers and their configured destinations without loading chunks. */
public final class ECOProviderActions {
    public static final String OPEN_ADJACENT_MACHINE = "neoecoae:open_adjacent_machine";

    private ECOProviderActions() {}

    public interface MachineMenu {
        void neoecoae$openAdjacentMachine();
    }

    public static List<Source> find(Collection<IPatternDetails> patterns, CraftingService crafting) {
        var sources = new LinkedHashMap<String, Source>();
        for (var pattern : patterns) {
            for (var key : providerKeys(pattern, ECOPatternWrappers.unwrap(pattern))) {
                addProviders(sources, crafting, key);
            }
        }
        return List.copyOf(sources.values());
    }

    private static List<IPatternDetails> providerKeys(IPatternDetails pattern, @Nullable IPatternDetails physical) {
        return physical != null && physical != pattern ? List.of(pattern, physical) : List.of(pattern);
    }

    private static void addProviders(Map<String, Source> sources, CraftingService crafting, IPatternDetails pattern) {
        for (var provider : crafting.getProviders(pattern)) {
            Source source;
            try { source = locate(provider); }
            catch (RuntimeException | LinkageError unsupported) { continue; }
            if (source != null) sources.putIfAbsent(source.id(), source);
        }
    }

    public static List<Target> adjacentMachines(Object candidate) {
        if (!(candidate instanceof PatternProviderLogicHost host)) return List.of();
        var blockEntity = host.getBlockEntity();
        if (blockEntity.isRemoved() || !(blockEntity.getLevel() instanceof ServerLevel level)
                || !level.hasChunkAt(blockEntity.getBlockPos())) return List.of();
        var targets = new ArrayList<Target>();
        try {
            for (var side : ((PatternProviderLogicAccessor) host.getLogic()).neoecoae$getActiveSides()) {
                var pos = blockEntity.getBlockPos().relative(side);
                if (!level.hasChunkAt(pos)) continue;
                var machine = level.getBlockEntity(pos);
                if (machine == null || machine.isRemoved() || machine instanceof PatternProviderLogicHost) continue;
                var inputSide = side.getOpposite();
                try {
                    var craftingMachine = ICraftingMachine.of(level, pos, inputSide, machine);
                    if ((craftingMachine != null && craftingMachine.acceptsPlans())
                            || PatternProviderTarget.get(level, pos, machine, inputSide, IActionSource.empty()) != null) {
                        targets.add(new Target(level.dimension().location(), pos));
                    }
                } catch (RuntimeException | LinkageError unsupported) {
                    continue;
                }
            }
        } catch (RuntimeException | LinkageError unsupported) {
            return List.copyOf(targets);
        }
        return List.copyOf(targets);
    }

    public static Function<IPatternDetails, @Nullable AEItemKey> workstationIcons(@Nullable ICraftingService service) {
        var providers = new GraphProviders(service);
        return pattern -> providers.describe(pattern, true).icon();
    }

    public record GraphProviderInfo(@Nullable AEItemKey icon, List<ProviderLocation> locations) {}

    /** Cache only for one report. A provider can advertise many patterns, including wrapped ones. */
    public static final class GraphProviders {
        private final @Nullable CraftingService crafting;
        private final Map<ICraftingProvider, Optional<AEItemKey>> icons = new IdentityHashMap<>();
        private final Map<ICraftingProvider, Optional<ProviderLocation>> locations = new IdentityHashMap<>();

        public GraphProviders(@Nullable ICraftingService service) {
            crafting = service instanceof CraftingService ae ? ae : null;
        }

        public GraphProviderInfo describe(IPatternDetails pattern, boolean workstation) {
            var physical = ECOPatternWrappers.unwrap(pattern);
            var positions = new LinkedHashSet<ProviderLocation>();
            AEItemKey icon = null;
            if (crafting != null) {
                // AE2 shares a round-robin iterator with dispatch. Always finish a full rotation.
                for (var key : providerKeys(pattern, physical)) {
                    Iterable<ICraftingProvider> candidates;
                    try {
                        candidates = crafting.getProviders(key);
                    } catch (RuntimeException | LinkageError unavailable) {
                        // Rejected candidates can contain malformed third-party keys.
                        continue;
                    }
                    for (var provider : candidates) {
                        locations.computeIfAbsent(provider, GraphProviders::location).ifPresent(positions::add);
                        if (workstation && icon == null) {
                            icon = icons.computeIfAbsent(provider, ECOProviderActions::workstationIcon).orElse(null);
                        }
                    }
                }
            }
            if (workstation && icon == null) {
                icon = defaultIcon(physical);
            }
            return new GraphProviderInfo(icon, List.copyOf(positions));
        }

        private static Optional<ProviderLocation> location(ICraftingProvider provider) {
            try {
                var source = locate(provider);
                // Direct providers such as the ECO pattern bus do not necessarily expose a provider menu.
                var host = source != null ? source.blockEntity()
                    : provider instanceof BlockEntity ? provider : member(provider, "host");
                if (host instanceof BlockEntity be && !be.isRemoved() && be.getLevel() instanceof ServerLevel level) {
                    return Optional.of(new ProviderLocation(level.dimension().location(), be.getBlockPos().immutable(),
                        source == null ? null : source.side()));
                }
            } catch (RuntimeException | LinkageError unsupported) {
                // A third-party provider without a usable location still contributes its recipe.
            }
            return Optional.empty();
        }
    }

    private static @Nullable AEItemKey defaultIcon(@Nullable IPatternDetails physical) {
        if (physical instanceof AECraftingPattern) return AEItemKey.of(Items.CRAFTING_TABLE);
        if (physical instanceof AESmithingTablePattern) return AEItemKey.of(Items.SMITHING_TABLE);
        if (physical instanceof AEStonecuttingPattern) return AEItemKey.of(Items.STONECUTTER);
        if (physical instanceof ECOBulkConversionPattern) return AEItemKey.of(NEBlocks.ECO_DRIVE.asStack());
        return null;
    }

    public static @Nullable AEItemKey patternTypeIcon(IPatternDetails pattern) {
        try {
            var physical = ECOPatternWrappers.unwrap(pattern);
            var definition = (physical == null ? pattern : physical).getDefinition();
            return definition == null ? null : AEItemKey.of(definition.getItem());
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static Optional<AEItemKey> workstationIcon(ICraftingProvider provider) {
        try {
            if (provider instanceof PatternContainer container)
                return Optional.ofNullable(container.getTerminalGroup().icon());
            if (!(provider instanceof PatternProviderLogic logic)) return Optional.empty();
            var accessor = (PatternProviderLogicAccessor) logic;
            var host = accessor.neoecoae$getHost();
            var blockEntity = host.getBlockEntity();
            var level = blockEntity.getLevel();
            if (level == null) return Optional.empty();
            if (logic instanceof LargeWorkstationPatternProvider) {
                return Optional.ofNullable(AEItemKey.of(NEBlocks.INTEGRATED_WORKING_STATION.asStack()));
            }
            if (!(host instanceof Nameable nameable) || !nameable.hasCustomName()) {
                var icon = logic.getTerminalGroup().icon();
                return host.getTerminalIcon().equals(icon) ? Optional.empty() : Optional.ofNullable(icon);
            }
            AEItemKey machine = null;
            for (var side : accessor.neoecoae$getActiveSides()) {
                var pos = blockEntity.getBlockPos().relative(side);
                if (!level.hasChunkAt(pos)) continue;
                var group = PatternContainerGroup.fromMachine(level, pos, side.getOpposite());
                if (group == null || group.icon() == null) continue;
                if (machine != null && !machine.equals(group.icon())) return Optional.empty();
                machine = group.icon();
            }
            return Optional.ofNullable(machine);
        } catch (RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    public static List<Source> findMachines(List<Target> targets, Level context) {
        if (context == null || context.isClientSide || context.getServer() == null) return List.of();
        var machines = new LinkedHashMap<String, Source>();
        for (var target : targets) {
            var level = context.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, target.dimension()));
            if (level == null || !level.hasChunkAt(target.position())) continue;
            var be = level.getBlockEntity(target.position());
            if (be == null || be.isRemoved()) continue;
            var machine = ECOGregTechMachineStatus.recipeMachine(be);
            if (machine == null) {
                continue;
            }
            var source = new Source(machine, be, null, be.getBlockState().getBlock().getName());
            machines.putIfAbsent(source.id(), source);
        }
        return List.copyOf(machines.values());
    }

    static Source locate(ICraftingProvider provider) {
        Object current = provider;
        for (int depth = 0; current != null && depth < 8; depth++) {
            var holder = ECOGregTechMachineStatus.holder(current);
            if (holder != null && holder.getLevel() != null) {
                return new Source(current, holder, null, holder.getBlockState().getBlock().getName());
            }
            Object host = current;
            if (current instanceof PatternProviderLogicAccessor access) {
                host = access.neoecoae$getHost();
            } else if (!(current instanceof PatternProviderLogicHost)) {
                host = member(current, "host");
            }
            if (host instanceof PatternProviderLogicHost patternHost) {
                var be = patternHost.getBlockEntity();
                return be.getLevel() == null ? null : new Source(patternHost, be,
                    host instanceof AEBasePart part ? part.getSide() : null,
                    patternHost.getTerminalIcon().getDisplayName());
            }
            var next = providerLogic(current);
            if (next == current) {
                break;
            }
            current = next;
        }
        return null;
    }

    public record Source(Object host, BlockEntity blockEntity, Direction side, Component name) {
        public String id() {
            return blockEntity.getLevel().dimension().location() + "@" + blockEntity.getBlockPos().asLong() + ":" + side;
        }

        public CompoundTag describe() {
            var tag = new CompoundTag();
            tag.putString("id", id());
            tag.putString("name", Component.Serializer.toJson(name));
            tag.putString("dimension", blockEntity.getLevel().dimension().location().toString());
            tag.putLong("position", blockEntity.getBlockPos().asLong());
            if (side != null) tag.putString("side", side.getName());
            return tag;
        }

        public boolean open(ServerPlayer player) {
            if (!available(player)) return false;
            if (host instanceof PatternProviderLogicHost patternHost) {
                var previous = player.containerMenu;
                patternHost.openMenu(player, new ECORemoteProviderLocator(blockEntity, side));
                return previous != player.containerMenu;
            }
            return ECORemoteMachineUI.open(blockEntity, host, player);
        }

        public boolean openMachine(ServerPlayer player) {
            return available(player) && ECOGregTechMachineStatus.recipeMachine(blockEntity) == host
                    && ECORemoteMachineUI.open(blockEntity, host, player);
        }

        private boolean available(ServerPlayer player) {
            var level = blockEntity.getLevel();
            return level != null && level == player.level() && level.hasChunkAt(blockEntity.getBlockPos())
                && !blockEntity.isRemoved() && level.getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && level.mayInteract(player, blockEntity.getBlockPos());
        }
    }

    /** Some addon wrappers expose getLogic without implementing AE2's host interface. */
    public static @Nullable Object providerLogic(Object provider) {
        if (provider instanceof PatternProviderLogicHost host) {
            return host.getLogic();
        }
        return member(provider, "getLogic");
    }

    private static Object member(Object object, String name) {
        try {
            var method = ProcessingReflection.publicNoArgMethod(object.getClass(), name);
            if (method != null && (method.canAccess(object) || method.trySetAccessible())) {
                return method.invoke(object);
            }
            return ProcessingReflection.field(object, name);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unsupported) {
            return null;
        }
    }
}
