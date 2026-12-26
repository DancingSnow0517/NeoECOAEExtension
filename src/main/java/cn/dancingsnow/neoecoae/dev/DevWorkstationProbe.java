package cn.dancingsnow.neoecoae.dev;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.LargeWorkstationThermal;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Read-only audit of one large integrated workstation. The workstation reports what it actually did each tick
 * (temperature settled, energy billed and paid, ticks skipped, coolant drained, time spent); the probe replays the
 * thermal and billing inputs through {@link WorkstationThermalSpec}, checks fluid conservation against the ME network,
 * and writes a CSV event log plus a Markdown summary. With no session running every hook is a single null check.
 */
public final class DevWorkstationProbe {
    private static final double TEMPERATURE_TOLERANCE = 1e-9;
    private static final double RELATIVE_TOLERANCE = 1e-9;
    private static final int MAX_LOGGED_FAILURES = 20;

    @Nullable
    private static volatile Session session;

    private DevWorkstationProbe() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(DevWorkstationProbe::serverTick);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> session = null);
    }

    // ------------------------------------------------------------------ hooks called by the workstation

    /** Returns a start timestamp while this workstation is audited, otherwise 0. */
    public static long start(Object workstation) {
        Session s = session;
        return s != null && s.target == workstation ? System.nanoTime() : 0;
    }

    public static void tickTime(Object workstation, boolean thermalTick, long start) {
        Session s = session;
        if (start == 0 || s == null || s.target != workstation) return;
        long elapsed = System.nanoTime() - start;
        (thermalTick ? s.thermalNanos : s.requestNanos).add(elapsed);
    }

    public static void manualThermal(
            Object workstation,
            LargeWorkstationThermal.State before,
            double load,
            double preheatFraction,
            double coolingRate,
            LargeWorkstationThermal.State after
    ) {
        Session s = session;
        if (s == null || s.target != workstation) return;
        s.continuity(before);
        s.checkLoad(load);
        var expected = s.spec.step(
                before.temperature(), before.overheated(), before.recoveryTicks(),
                load, preheatFraction, coolingRate
        );
        String inputs = String.format(
                Locale.ROOT, "load=%.0f preheat=%.4f rate=%g",
                load, preheatFraction, coolingRate
        );
        s.compareThermal("manual", before, after, expected, inputs, -1);
        s.lastAfter = after.temperature();
    }

    /**
     * @param regulated true when the thermostat tick was paid and applied; otherwise the passive step ran
     * @param coolant   coolant the workstation billed for the tick, or -1 when not regulated
     */
    public static void smartThermal(
            Object workstation,
            LargeWorkstationThermal.State before,
            double load,
            boolean regulated,
            double target,
            double coolingRate,
            int coolant,
            LargeWorkstationThermal.State after
    ) {
        Session s = session;
        if (s == null || s.target != workstation) return;
        s.continuity(before);
        s.checkLoad(load);
        var expected = regulated
                ? s.spec.regulate(
                        before.temperature(), before.overheated(), before.recoveryTicks(),
                        load, target, coolingRate
                )
                : s.spec.step(before.temperature(), before.overheated(), before.recoveryTicks(), load, 0, 0);
        String inputs = String.format(Locale.ROOT, "load=%.0f target=%.2f rate=%g", load, target, coolingRate);
        s.compareThermal(
                regulated ? "smart" : "smart-passive", before, after,
                expected, inputs, regulated ? coolant : -1
        );
        s.lastAfter = after.temperature();
    }

    /** One paid processing tick. AE figures are this tick's recipe share; FE figures are whole FE. */
    public static void processing(Object workstation, double temperature, double baseAE, double billedAE,
        double operatingPower, int smartCoolant, long baseFE, long billedFE, double requiredAE, double paidAE,
        double paidFE, long craftCount, long cap, long maxParallel, int parallelStep, long heatedCrafts) {
        Session s = session;
        if (s == null || s.target != workstation) return;
        double m = s.spec.energyMultiplier(temperature);
        s.speedBin(temperature)[0]++;
        if (baseAE > 0) {
            double ratio = billedAE / baseAE;
            s.check("energy-multiplier-ae", Math.abs(ratio / m - 1), RELATIVE_TOLERANCE,
                () -> String.format(Locale.ROOT, "T=%.4f billed/base=%.12f spec=%.12f", temperature, ratio, m));
        }
        if (baseFE > 0) {
            long expected = (long) Math.ceil(baseFE * m);
            s.check("energy-multiplier-fe", Math.abs(billedFE - expected), 0,
                () -> String.format(Locale.ROOT, "T=%.4f base=%d billed=%d spec=%d", temperature, baseFE, billedFE, expected));
        }
        if (operatingPower > 0) {
            double expected = s.spec.smartPower(smartCoolant);
            s.check("smart-operating-power", Math.abs(operatingPower - expected) / Math.max(1, expected), RELATIVE_TOLERANCE,
                () -> String.format(Locale.ROOT, "coolant=%d billed=%.3f spec=%.3f", smartCoolant, operatingPower, expected));
        }
        if (billedFE == 0) {
            s.check("energy-paid-equals-required", Math.abs(paidAE - requiredAE) / Math.max(1, requiredAE), 1e-6,
                () -> String.format(Locale.ROOT, "required=%.3f paid=%.3f", requiredAE, paidAE));
        }
        if (s.spec.medium()) {
            // Hysteresis may hold the previous step until the temperature passes the boundary by 0.5 K.
            int low = s.spec.rawParallelStep(temperature - 0.5);
            int high = s.spec.rawParallelStep(temperature + 0.5);
            s.check("parallel-step-vs-curve", parallelStep < low ? low - parallelStep : Math.max(0, parallelStep - high), 0,
                () -> String.format(Locale.ROOT, "T=%.4f step=%d allowed=%d..%d curve=%.4f", temperature, parallelStep, low, high,
                    s.spec.parallelCurve(temperature)));
            long expectedCap = Math.max(1, (long) Math.floor(maxParallel * s.spec.parallelMultiplier(parallelStep)));
            s.check("parallel-cap", Math.abs(cap - expectedCap), 0,
                () -> String.format(Locale.ROOT, "max=%d step=%d cap=%d spec=%d", maxParallel, parallelStep, cap, expectedCap));
        }
        s.craftsSinceThermal += heatedCrafts;
        s.totalBaseAE += baseAE;
        s.totalBilledAE += billedAE + operatingPower;
        s.totalPaidAE += paidAE;
        s.totalPaidFE += paidFE;
        s.processingTicks++;
        s.maxCraftCount = Math.max(s.maxCraftCount, craftCount);
        if (craftCount > cap) s.aboveCapTicks++;
        s.row(String.format(Locale.ROOT, "processing,%.6f,,,,,,,,,%.3f,%.3f,%.9f,%.9f,%d,%d,%.3f,%.3f,%.3f,%d,%d,",
            temperature, baseAE, billedAE, baseAE > 0 ? billedAE / baseAE : 1, m, baseFE, billedFE,
            requiredAE, paidAE, paidFE, craftCount, cap));
    }

    /** A processing tick skipped by the overheat speed penalty. */
    public static void speedSkip(Object workstation, double temperature) {
        Session s = session;
        if (s == null || s.target != workstation) return;
        s.speedBin(temperature)[1]++;
        s.row(String.format(Locale.ROOT, "speed-skip,%.6f,,,,,,,,,,,,,,,,,,,,", temperature));
    }

    /** Coolant actually drained from the workstation's input tank. */
    public static void coolant(Object workstation, Fluid fluid, int amount) {
        Session s = session;
        if (s == null || s.target != workstation) return;
        if (s.trackedFluid == null) s.trackedFluid = fluid;
        if (s.trackedFluid == fluid) s.drainedSinceSample += amount;
        s.totalDrained += amount;
    }

    // ------------------------------------------------------------------ session

    private static final class Session {
        final ECOLargeIntegratedWorkingStationBlockEntity target;
        final ServerLevel level;
        final CommandSourceStack source;
        final WorkstationThermalSpec spec = WorkstationThermalSpec.current();
        final long startTick;
        final long endTick;
        final StringBuilder csv = new StringBuilder(
            "tick,event,T_before,T_after,T_spec,T_error,overheated,overheated_spec,inputs,coolant,coolant_spec,"
                + "baseAE,billedAE,ratio,m_spec,baseFE,billedFE,requiredAE,paidAE,paidFE,craftCount,cap,fluid_error\n");
        final Map<String, long[]> checks = new LinkedHashMap<>();
        final Map<String, Double> maxError = new LinkedHashMap<>();
        final List<String> failures = new ArrayList<>();
        final TreeMap<Integer, long[]> speed = new TreeMap<>();
        final LongList requestNanos = new LongList();
        final LongList thermalNanos = new LongList();
        double lastAfter = Double.NaN;
        long craftsSinceThermal;
        @Nullable Fluid trackedFluid;
        long drainedSinceSample;
        long totalDrained;
        long lastFluidTotal = -1;
        double totalBaseAE, totalBilledAE, totalPaidAE, totalPaidFE;
        long processingTicks, aboveCapTicks, maxCraftCount;
        double minTemperature = Double.MAX_VALUE, maxTemperature = -Double.MAX_VALUE;

        Session(ECOLargeIntegratedWorkingStationBlockEntity target, ServerLevel level, CommandSourceStack source, int seconds) {
            this.target = target;
            this.level = level;
            this.source = source;
            this.startTick = level.getGameTime();
            this.endTick = startTick + seconds * 20L;
        }

        void row(String body) {
            csv.append(level.getGameTime()).append(',').append(body).append('\n');
        }

        void check(String name, double error, double tolerance, java.util.function.Supplier<String> detail) {
            long[] c = checks.computeIfAbsent(name, k -> new long[2]);
            c[0]++;
            maxError.merge(name, error, Math::max);
            if (!(error <= tolerance)) {
                c[1]++;
                if (failures.size() < MAX_LOGGED_FAILURES) failures.add("tick " + level.getGameTime() + " " + name + ": " + detail.get());
            }
        }

        long[] speedBin(double temperature) {
            return speed.computeIfAbsent((int) Math.floor(temperature), k -> new long[2]);
        }

        /** The heat load must follow the crafts worked since the previous thermal tick. */
        void checkLoad(double load) {
            long crafts = craftsSinceThermal;
            craftsSinceThermal = 0;
            double expected = spec.processingLoad(crafts);
            check("processing-load", Math.abs(load - expected), 1e-12,
                () -> String.format(Locale.ROOT, "crafts=%d load=%.9f spec=%.9f", crafts, load, expected));
        }

        /** Each tick must start from the temperature the previous tick applied; anything else wrote it elsewhere. */
        void continuity(LargeWorkstationThermal.State before) {
            minTemperature = Math.min(minTemperature, before.temperature());
            maxTemperature = Math.max(maxTemperature, before.temperature());
            if (Double.isNaN(lastAfter)) return;
            double gap = Math.abs(before.temperature() - lastAfter);
            check("temperature-continuity", gap, 0,
                () -> String.format(Locale.ROOT, "previous after=%.9f this before=%.9f", lastAfter, before.temperature()));
        }

        void compareThermal(String event, LargeWorkstationThermal.State before, LargeWorkstationThermal.State after,
            WorkstationThermalSpec.Outcome expected, String inputs, int coolant) {
            double error = Math.abs(after.temperature() - expected.temperature());
            check("temperature-step-" + event, error, TEMPERATURE_TOLERANCE,
                () -> String.format(Locale.ROOT, "before=%.9f actual=%.9f spec=%.9f %s", before.temperature(),
                    after.temperature(), expected.temperature(), inputs));
            check("overheat-latch", after.overheated() == expected.overheated() ? 0 : 1, 0,
                () -> String.format(Locale.ROOT, "before=%.6f actual=%b spec=%b", before.temperature(), after.overheated(), expected.overheated()));
            if (coolant >= 0) {
                check("smart-coolant", Math.abs(coolant - expected.coolant()), 0,
                    () -> String.format(Locale.ROOT, "T=%.6f billed=%d spec=%d %s", before.temperature(), coolant, expected.coolant(), inputs));
            }
            row(String.format(Locale.ROOT, "%s,%.9f,%.9f,%.9f,%.3e,%b,%b,%s,%s,%s,,,,,,,,,,,,", event, before.temperature(),
                after.temperature(), expected.temperature(), error, after.overheated(), expected.overheated(),
                inputs.replace(',', ';'), coolant >= 0 ? Integer.toString(coolant) : "",
                coolant >= 0 ? Integer.toString(expected.coolant()) : ""));
        }

        /** Coolant held by the network and the workstation's tanks only falls by what the workstation drained. */
        void sampleFluid() {
            if (trackedFluid == null) return;
            long total = 0;
            var grid = target.getMainNode().getGrid();
            if (grid != null) {
                total += grid.getStorageService().getInventory().extract(AEFluidKey.of(trackedFluid), Long.MAX_VALUE,
                    Actionable.SIMULATE, IActionSource.empty());
            }
            var cluster = target.getCluster();
            if (cluster != null) {
                Set<FluidTank> tanks = Collections.newSetFromMap(new IdentityHashMap<>());
                if (cluster.getInputHatch() != null) tanks.add(cluster.getInputHatch().tank);
                if (cluster.getSmartCoolingController() != null) tanks.add(cluster.getSmartCoolingController().tank);
                for (FluidTank tank : tanks) {
                    if (tank.getFluid().getFluid() == trackedFluid) total += tank.getFluidAmount();
                }
            }
            long held = total;
            if (lastFluidTotal >= 0) {
                long drop = lastFluidTotal - held;
                long drained = drainedSinceSample;
                long previous = lastFluidTotal;
                check("coolant-conservation", Math.abs(drop - drained), 0,
                    () -> String.format(Locale.ROOT, "held %d -> %d (drop %d) but drained %d", previous, held, drop, drained));
                if (drop != drained) row(String.format(Locale.ROOT, "fluid,,,,,,,,,,,,,,,,,,,,,%d", drop - drained));
            }
            lastFluidTotal = total;
            drainedSinceSample = 0;
        }
    }

    /** Growable primitive buffer for per-tick timings. */
    private static final class LongList {
        long[] values = new long[1024];
        int size;

        void add(long value) {
            if (size == values.length) values = Arrays.copyOf(values, size * 2);
            values[size++] = value;
        }

        String summary() {
            if (size == 0) return "no samples";
            long[] sorted = Arrays.copyOf(values, size);
            Arrays.sort(sorted);
            double mean = Arrays.stream(sorted).average().orElse(0);
            return String.format(Locale.ROOT, "n=%d mean=%.1f µs p50=%.1f µs p99=%.1f µs max=%.1f µs", size, mean / 1000,
                sorted[size / 2] / 1000.0, sorted[Math.min(size - 1, (int) (size * 0.99))] / 1000.0, sorted[size - 1] / 1000.0);
        }
    }

    private static void serverTick(ServerTickEvent.Post event) {
        Session s = session;
        if (s == null) return;
        if (s.target.isRemoved()) {
            session = null;
            s.source.sendFailure(Component.literal("Thermal audit stopped: the workstation was removed"));
            return;
        }
        s.sampleFluid();
        if (s.level.getGameTime() >= s.endTick) finish(event.getServer(), s);
    }

    // ------------------------------------------------------------------ commands and report

    static void commands(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("thermal").then(argument("seconds", integer(1, 3600))
            .executes(context -> start(context, null))
            .then(argument("pos", BlockPosArgument.blockPos())
                .executes(context -> start(context, BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        root.then(literal("thermal_stop").executes(context -> {
            Session s = session;
            if (s == null) {
                context.getSource().sendFailure(Component.literal("No thermal audit is running"));
                return 0;
            }
            finish(context.getSource().getServer(), s);
            return 1;
        }));
        root.then(literal("thermal_status").executes(context -> {
            Session s = session;
            context.getSource().sendSuccess(() -> Component.literal(s == null ? "No thermal audit is running"
                : String.format(Locale.ROOT, "Auditing %s: %d / %d s, %d processing ticks", s.target.getBlockPos().toShortString(),
                    (s.level.getGameTime() - s.startTick) / 20, (s.endTick - s.startTick) / 20, s.processingTicks)), false);
            return 1;
        }));
    }

    private static int start(CommandContext<CommandSourceStack> context, @Nullable BlockPos pos) throws CommandSyntaxException {
        var source = context.getSource();
        if (session != null) {
            source.sendFailure(Component.literal("A thermal audit is already running; /neodev thermal_status or thermal_stop"));
            return 0;
        }
        if (pos == null) {
            var hit = source.getPlayerOrException().pick(6, 0, false);
            if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
                source.sendFailure(Component.literal("Look at a large integrated working station, or append x y z"));
                return 0;
            }
            pos = block.getBlockPos();
        }
        ServerLevel level = source.getLevel();
        ECOLargeIntegratedWorkingStationBlockEntity target = null;
        for (BlockPos candidate : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 1, 2))) {
            if (level.getBlockEntity(candidate) instanceof ECOLargeIntegratedWorkingStationBlockEntity controller
                && controller.getCluster() != null) {
                target = controller;
                break;
            }
        }
        if (target == null) {
            source.sendFailure(Component.literal("No formed large integrated working station within 2 blocks of " + pos.toShortString()));
            return 0;
        }
        int seconds = getInteger(context, "seconds");
        Session s = new Session(target, level, source, seconds);
        session = s;
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
            "Auditing workstation at %s for %d s (difficulty %s)", s.target.getBlockPos().toShortString(), seconds,
            LargeWorkstationThermal.difficulty())).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static void finish(MinecraftServer server, Session s) {
        session = null;
        String report = summary(s);
        String csv = s.csv.toString();
        Path directory = server.getWorldPath(LevelResource.ROOT).resolve("neoecoae-dev-reports");
        String base = "thermal-" + UUID.randomUUID();
        long failed = s.checks.values().stream().mapToLong(c -> c[1]).sum();
        long checked = s.checks.values().stream().mapToLong(c -> c[0]).sum();
        s.source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "Thermal audit: %d checks, %d failed",
            checked, failed)).withStyle(failed == 0 ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        for (String failure : s.failures.subList(0, Math.min(5, s.failures.size()))) {
            s.source.sendFailure(Component.literal(failure));
        }
        Util.ioPool().execute(() -> {
            try {
                Files.createDirectories(directory);
                Path md = directory.resolve(base + ".md");
                Files.writeString(md, report, StandardCharsets.UTF_8);
                Files.writeString(directory.resolve(base + ".csv"), csv, StandardCharsets.UTF_8);
                server.execute(() -> s.source.sendSuccess(() -> Component.literal("Thermal audit report: " + md.toAbsolutePath()), false));
            } catch (IOException e) {
                server.execute(() -> s.source.sendFailure(Component.literal("Could not write thermal audit report: " + e)));
            }
        });
    }

    private static String summary(Session s) {
        StringBuilder out = new StringBuilder();
        long ticks = s.level.getGameTime() - s.startTick;
        out.append("# Large workstation thermal audit\n\n");
        out.append(String.format(Locale.ROOT, "- Workstation: %s, difficulty %s, latch %.2f K%n", s.target.getBlockPos().toShortString(),
            LargeWorkstationThermal.difficulty(), s.spec.latch));
        out.append(String.format(Locale.ROOT, "- Duration: %d ticks; temperature range %.3f–%.3f K%n", ticks,
            s.minTemperature == Double.MAX_VALUE ? Double.NaN : s.minTemperature,
            s.maxTemperature == -Double.MAX_VALUE ? Double.NaN : s.maxTemperature));
        out.append(String.format(Locale.ROOT, "- Paid processing ticks: %d; largest batch %d; ticks with a batch above the current cap: %d%n",
            s.processingTicks, s.maxCraftCount, s.aboveCapTicks));
        out.append(String.format(Locale.ROOT, "- Energy: recipe base %.0f AE, billed %.0f AE (incl. smart operating power), paid %.0f AE + %.0f FE%n",
            s.totalBaseAE, s.totalBilledAE, s.totalPaidAE, s.totalPaidFE));
        out.append(String.format(Locale.ROOT, "- Coolant drained: %d mB (%s)%n%n", s.totalDrained,
            s.trackedFluid == null ? "none" : BuiltInRegistries.FLUID.getKey(s.trackedFluid)));

        out.append("## Checks against the independent formula restatement\n\n| Check | Samples | Failed | Max error |\n| --- | ---: | ---: | ---: |\n");
        s.checks.forEach((name, c) -> out.append(String.format(Locale.ROOT, "| %s | %d | %d | %.3e |%n",
            name, c[0], c[1], s.maxError.getOrDefault(name, 0.0))));
        if (s.checks.isEmpty()) out.append("| (no events: is the workstation formed and ticking?) | 0 | 0 | |\n");
        if (!s.failures.isEmpty()) {
            out.append("\n### First failures\n\n");
            s.failures.forEach(f -> out.append("- ").append(f).append('\n'));
        }

        out.append("\n## Speed penalty (paid ÷ (paid + skipped) per 1 K bin)\n\n| Bin (K) | Paid | Skipped | Observed | Spec at bin centre |\n| ---: | ---: | ---: | ---: | ---: |\n");
        s.speed.forEach((bin, c) -> {
            long total = c[0] + c[1];
            out.append(String.format(Locale.ROOT, "| %d | %d | %d | %.3f | %.3f |%n", bin, c[0], c[1],
                total == 0 ? Double.NaN : (double) c[0] / total, s.spec.speed(bin + 0.5)));
        });

        out.append("\n## Server-thread cost of this workstation\n\n");
        out.append("- AE2 tickingRequest: ").append(s.requestNanos.summary()).append('\n');
        out.append("- Thermal tick: ").append(s.thermalNanos.summary()).append('\n');
        out.append("\nTimings include the probe's own bookkeeping for the hooked events and are an upper bound.\n");
        return out.toString();
    }
}
