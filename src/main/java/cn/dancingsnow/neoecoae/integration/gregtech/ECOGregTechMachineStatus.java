package cn.dancingsnow.neoecoae.integration.gregtech;

import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingStatusReader;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingStatusRegistry;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingTargetProvider;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingTargetProvider.Target;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOFxProcessingStatus;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.Machine;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.State;
import cn.dancingsnow.neoecoae.integration.ae2.ECOProviderActions;
import cn.dancingsnow.neoecoae.integration.common.processing.AssemblerMatrixProcessingStatus;
import cn.dancingsnow.neoecoae.integration.mekanism.processing.MekanismProcessingStatus;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.slf4j.LoggerFactory;

/** Shared processing survey. Only load the GT reader when the optional mod is installed. */
public final class ECOGregTechMachineStatus {
    private static final AssemblerMatrixProcessingStatus MATRIX = new AssemblerMatrixProcessingStatus();
    private static final boolean HAS_GT = ModList.get().isLoaded("gtceu")
            && ECOGregTechMachineStatus.class.getClassLoader()
                    .getResource("com/gregtechceu/gtceu/api/machine/IMachineBlockEntity.class") != null;
    private static final List<ECOProcessingStatusReader> BUILTINS = builtins();
    private static final Set<Class<?>> FAILED_READERS = ConcurrentHashMap.newKeySet();

    private ECOGregTechMachineStatus() {}

    private static List<ECOProcessingStatusReader> builtins() {
        var readers = new ArrayList<ECOProcessingStatusReader>();
        readers.add(new ECOFxProcessingStatus());
        readers.add(MATRIX);
        readers.add(new MekanismProcessingStatus());
        if (HAS_GT) {
            readers.add(new GregTechProcessingStatus());
        }
        return List.copyOf(readers);
    }

    public static @Nullable Object machine(BlockEntity blockEntity) {
        return HAS_GT ? GregTechProcessingStatus.machine(blockEntity) : null;
    }

    public static @Nullable Object recipeMachine(BlockEntity blockEntity) {
        try {
            return HAS_GT ? GregTechProcessingStatus.recipeMachine(blockEntity) : null;
        } catch (RuntimeException | LinkageError unsupported) {
            return null;
        }
    }

    public static @Nullable BlockEntity holder(Object machine) {
        try {
            return HAS_GT ? GregTechProcessingStatus.holder(machine) : null;
        } catch (RuntimeException | LinkageError unsupported) {
            return null;
        }
    }

    public static List<Target> targets(ICraftingProvider provider) {
        Object current = provider;
        for (int depth = 0; current != null && depth < 8; depth++) {
            if (current instanceof ECOProcessingTargetProvider traced) {
                var target = traced.neoecoae$getProcessingTarget();
                return target == null ? List.of() : List.of(target);
            }
            if (HAS_GT && GregTechProcessingStatus.isBuffer(current)) {
                var holder = holder(current);
                if (holder == null || holder.getLevel() == null) {
                    return List.of();
                }
                return List.of(new Target(holder.getLevel().dimension().location(), holder.getBlockPos()));
            }
            var next = ECOProviderActions.providerLogic(current);
            if (next == current) {
                break;
            }
            current = next;
        }

        // Matrix providers own their executor cluster.
        if (provider instanceof BlockEntity machine && machine.getLevel() != null && MATRIX.supports(machine)) {
            return List.of(new Target(machine.getLevel().dimension().location(), machine.getBlockPos()));
        }
        return List.of();
    }

    /** Incremental traversal. Completion has no machine-count limit, the caller budgets each step. */
    public static final class Scan {
        private final ArrayDeque<Target> pending = new ArrayDeque<>();
        private final HashSet<Target> visited = new HashSet<>();
        private final LinkedHashMap<String, Machine> machines = new LinkedHashMap<>();
        private final LinkedHashSet<Target> machineTargets = new LinkedHashSet<>();
        private final AEKey output;
        private final UUID jobId;

        public Scan(Iterable<Target> roots, AEKey output) {
            this(roots, output, null);
        }

        public Scan(Iterable<Target> roots, AEKey output, UUID jobId) {
            for (var root : roots) {
                pending.add(root);
            }
            this.output = output;
            this.jobId = jobId;
        }

        public boolean complete() {
            return pending.isEmpty();
        }

        public List<Machine> machines() {
            return new ArrayList<>(machines.values());
        }

        public List<Target> machineTargets() {
            return List.copyOf(machineTargets);
        }

        public void addRoot(Target target) {
            if (!visited.contains(target)) {
                pending.addLast(target);
            }
        }

        /** One step visits at most one coordinate, including duplicate and unavailable coordinates. */
        public void step(Level context) {
            if (pending.isEmpty() || context == null || context.isClientSide || context.getServer() == null) {
                return;
            }
            var target = pending.removeFirst();
            if (!visited.add(target)) {
                return;
            }
            var level = context.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, target.dimension()));
            if (level == null || !level.hasChunkAt(target.position())) {
                machines.put(location(target), unavailable(target));
                return;
            }
            var be = level.getBlockEntity(target.position());
            if (be == null || be.isRemoved()) {
                return;
            }

            var contextInfo = new ECOProcessingStatusReader.Context(output, jobId);
            for (var reader : ECOProcessingStatusRegistry.readers()) {
                if (read(reader, be, target, contextInfo)) {
                    return;
                }
            }
            if (be instanceof ECOLargeIntegratedWorkingStationBlockEntity workstation) {
                machineTargets.add(target);
                machines.put(location(target), workstation.getProcessingStatus(output));
                return;
            }
            for (var reader : BUILTINS) {
                if (read(reader, be, target, contextInfo)) {
                    return;
                }
            }
        }

        private boolean read(
                ECOProcessingStatusReader reader,
                BlockEntity machine,
                Target target,
                ECOProcessingStatusReader.Context context
        ) {
            try {
                if (!reader.supports(machine)) {
                    return false;
                }
                accept(target, reader.read(machine, context));
                return true;
            } catch (RuntimeException | LinkageError incompatible) {
                if (FAILED_READERS.add(reader.getClass())) {
                    LoggerFactory.getLogger("neoecoae").warn(
                            "Processing reader {} could not observe {}. Crafting is unaffected.",
                            reader.getClass().getName(), target, incompatible
                    );
                }
                return false;
            }
        }

        private void accept(Target target, ECOProcessingStatusReader.Observation observation) {
            if (observation.sample() != null) {
                machineTargets.add(target);
                machines.put(location(target), observation.sample());
            }
            for (var link : observation.links()) {
                addRoot(link);
            }
        }
    }

    private static String location(Target target) {
        return target.dimension() + " [" + target.position().toShortString() + "]";
    }

    private static Machine unavailable(Target target) {
        return new Machine(
                Component.translatable("gui.neoecoae.processing.machine"), location(target), "",
                0, 0, 0, State.UNAVAILABLE, Component.translatable("gui.neoecoae.processing.unloaded")
        );
    }
}
