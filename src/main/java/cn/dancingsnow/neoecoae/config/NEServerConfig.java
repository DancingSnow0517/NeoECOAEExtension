package cn.dancingsnow.neoecoae.config;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * Server-authoritative gameplay configuration, synchronized to joining clients via
 * {@code ModConfig.Type.SYNCED}.
 */
public final class NEServerConfig {
    public static final int PATTERN_BUS_SLOTS_PER_PAGE = 63;
    public static final int PATTERN_BUS_MIN_PAGES = 1;
    public static final int PATTERN_BUS_MAX_PAGES = 8;
    public static final int CRAFTING_WORKER_BASE_CRAFTS = 32;

    public enum ThermalDifficulty implements TranslatableEnum {
        NONE,
        EASY,
        MEDIUM;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("neoecoae.configuration.thermal_difficulty." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue CRAFTING_SYSTEM_MAX_LENGTH;
    public static final ModConfigSpec.IntValue COMPUTATION_SYSTEM_MAX_LENGTH;
    public static final ModConfigSpec.IntValue STORAGE_SYSTEM_MAX_LENGTH;

    public static final ModConfigSpec.IntValue STORAGE_OUTPUT_TRANSFER_INTERVAL_TICKS;
    public static final ModConfigSpec.LongValue STORAGE_OUTPUT_FLUSH_THRESHOLD;
    public static final ModConfigSpec.IntValue SMART_COOLING_REFILL_THRESHOLD_PERCENT;

    public static final ModConfigSpec.IntValue CRAFTING_PATTERN_BUS_PAGES;
    public static final ModConfigSpec.BooleanValue POST_CRAFTING_EVENT;

    public static final ModConfigSpec.EnumValue<ThermalDifficulty> LARGE_WORKSTATION_THERMAL_DIFFICULTY;
    public static final ModConfigSpec.BooleanValue LARGE_WORKSTATION_IGNORE_UPGRADE_CARDS;

    public static final ModConfigSpec.IntValue PLANNING_MAX_MILLIS;
    public static final ModConfigSpec.IntValue PLANNING_MAX_WORK;
    public static final ModConfigSpec.IntValue PLANNING_MAX_MEMORY_MIB;

    public static final ModConfigSpec.BooleanValue DEBUG_PLANNING;
    public static final ModConfigSpec.BooleanValue DEBUG_DISPATCH;
    public static final ModConfigSpec.BooleanValue DEBUG_STORAGE;

    static {
        BUILDER.push("structure");
        CRAFTING_SYSTEM_MAX_LENGTH = BUILDER
            .comment("Maximum allowed length of the crafting system multiblock, in blocks.")
            .defineInRange("craftingSystemMaxLength", 15, 5, 256);
        COMPUTATION_SYSTEM_MAX_LENGTH = BUILDER
            .comment("Maximum allowed length of the computation system multiblock, in blocks.")
            .defineInRange("computationSystemMaxLength", 15, 5, 256);
        STORAGE_SYSTEM_MAX_LENGTH = BUILDER
            .comment("Maximum allowed length of the storage system multiblock, in blocks.")
            .defineInRange("storageSystemMaxLength", 15, 4, 256);
        BUILDER.pop();

        BUILDER.push("storage");
        STORAGE_OUTPUT_TRANSFER_INTERVAL_TICKS = BUILDER
            .comment("Small-output transfer interval in ticks (1..20).")
            .defineInRange("outputTransferIntervalTicks", 1, 1, 20);
        STORAGE_OUTPUT_FLUSH_THRESHOLD = BUILDER
            .comment("Early flush threshold for queued storage outputs.")
            .defineInRange("outputFlushThreshold", 64L, 1L, Long.MAX_VALUE);
        SMART_COOLING_REFILL_THRESHOLD_PERCENT = BUILDER
            .comment("Smart cooling refill threshold percentage (1..100).")
            .defineInRange("smartCoolingRefillThresholdPercent", 100, 1, 100);
        BUILDER.pop();

        BUILDER.push("crafting");
        CRAFTING_PATTERN_BUS_PAGES = BUILDER
            .comment("Number of 63-slot pattern pages per ECO smart pattern bus.")
            .defineInRange("craftingPatternBusPages", 1, PATTERN_BUS_MIN_PAGES, PATTERN_BUS_MAX_PAGES);
        POST_CRAFTING_EVENT = BUILDER
            .comment("Whether to post vanilla ItemCraftedEvent on ECO crafting completion.")
            .define("postCraftingEvent", false);
        PLANNING_MAX_MILLIS = BUILDER
            .comment("Cooperative wall-clock budget in milliseconds per planning session.")
            .defineInRange("planningMaxMillis", 120_000, 1, 600_000);
        PLANNING_MAX_WORK = BUILDER
            .comment("Cooperative work-step budget per planning session.")
            .defineInRange("planningMaxWork", 50_000_000, 1, Integer.MAX_VALUE);
        PLANNING_MAX_MEMORY_MIB = BUILDER
            .comment("Estimated retained memory budget in MiB for cycle solving.")
            .defineInRange("planningMaxMemoryMiB", 64, 1, 4096);
        BUILDER.pop();

        BUILDER.push("workstation");
        LARGE_WORKSTATION_THERMAL_DIFFICULTY = BUILDER
            .comment("Thermal difficulty for the large integrated working station: NONE, EASY, or MEDIUM.")
            .worldRestart()
            .defineEnum("largeWorkstationThermalDifficulty", ThermalDifficulty.MEDIUM);
        LARGE_WORKSTATION_IGNORE_UPGRADE_CARDS = BUILDER
            .comment("Ignore upgrade card restrictions on the large integrated working station.")
            .worldRestart()
            .define("largeWorkstationIgnoreUpgradeCards", false);
        BUILDER.pop();

        BUILDER.push("debug");
        DEBUG_PLANNING = BUILDER
            .comment("Enable crafting planner diagnostic logging.")
            .translation("neoecoae.configuration.debug.planning")
            .define("planning", false);
        DEBUG_DISPATCH = BUILDER
            .comment("Enable crafting dispatch watchdog logging.")
            .translation("neoecoae.configuration.debug.dispatch")
            .define("dispatch", false);
        DEBUG_STORAGE = BUILDER
            .comment("Enable storage persistence and transfer logging.")
            .translation("neoecoae.configuration.debug.storage")
            .define("storage", false);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private NEServerConfig() {
    }

    public static int craftingSystemMaxLength() {
        return SPEC.isLoaded() ? CRAFTING_SYSTEM_MAX_LENGTH.get() : CRAFTING_SYSTEM_MAX_LENGTH.getDefault();
    }

    public static int computationSystemMaxLength() {
        return SPEC.isLoaded() ? COMPUTATION_SYSTEM_MAX_LENGTH.get() : COMPUTATION_SYSTEM_MAX_LENGTH.getDefault();
    }

    public static int storageSystemMaxLength() {
        return SPEC.isLoaded() ? STORAGE_SYSTEM_MAX_LENGTH.get() : STORAGE_SYSTEM_MAX_LENGTH.getDefault();
    }

    public static int patternBusPages() {
        return SPEC.isLoaded() ? CRAFTING_PATTERN_BUS_PAGES.get() : CRAFTING_PATTERN_BUS_PAGES.getDefault();
    }

    public static int patternBusSlotCount() {
        return PATTERN_BUS_SLOTS_PER_PAGE * patternBusPages();
    }

    public static ThermalDifficulty workstationThermalDifficulty() {
        return SPEC.isLoaded()
            ? LARGE_WORKSTATION_THERMAL_DIFFICULTY.get()
            : LARGE_WORKSTATION_THERMAL_DIFFICULTY.getDefault();
    }

    public static boolean workstationIgnoreUpgradeCards() {
        return SPEC.isLoaded()
            ? LARGE_WORKSTATION_IGNORE_UPGRADE_CARDS.get()
            : LARGE_WORKSTATION_IGNORE_UPGRADE_CARDS.getDefault();
    }

    public static int smartCoolingRefillThresholdPercent() {
        return SPEC.isLoaded()
            ? SMART_COOLING_REFILL_THRESHOLD_PERCENT.get()
            : SMART_COOLING_REFILL_THRESHOLD_PERCENT.getDefault();
    }

    public static int storageOutputTransferIntervalTicks() {
        return SPEC.isLoaded()
            ? STORAGE_OUTPUT_TRANSFER_INTERVAL_TICKS.get()
            : STORAGE_OUTPUT_TRANSFER_INTERVAL_TICKS.getDefault();
    }

    public static long storageOutputFlushThreshold() {
        return SPEC.isLoaded()
            ? STORAGE_OUTPUT_FLUSH_THRESHOLD.get()
            : STORAGE_OUTPUT_FLUSH_THRESHOLD.getDefault();
    }
}
