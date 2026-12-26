package cn.dancingsnow.neoecoae.multiblock;

import java.util.Objects;

/**
 * Semantic role tag for a slot inside a {@link StructureSpec}.
 */
public record SlotRole(String id) {
    public static final SlotRole CONTROLLER = new SlotRole("controller");
    public static final SlotRole CASING = new SlotRole("casing");
    public static final SlotRole INTERFACE = new SlotRole("interface");
    public static final SlotRole INPUT_HATCH = new SlotRole("input_hatch");
    public static final SlotRole OUTPUT_HATCH = new SlotRole("output_hatch");
    public static final SlotRole COOLING_MODULE = new SlotRole("cooling_module");
    public static final SlotRole NETWORK_SWITCH = new SlotRole("network_switch");
    public static final SlotRole DRIVE = new SlotRole("drive");
    public static final SlotRole ENERGY_CELL = new SlotRole("energy_cell");
    public static final SlotRole VENT = new SlotRole("vent");
    public static final SlotRole WORKER = new SlotRole("worker");
    public static final SlotRole PARALLEL_CORE = new SlotRole("parallel_core");
    public static final SlotRole PATTERN_BUS = new SlotRole("pattern_bus");
    public static final SlotRole THREADING_CORE = new SlotRole("threading_core");
    public static final SlotRole TRANSMITTER = new SlotRole("transmitter");

    public SlotRole {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("SlotRole id must not be blank");
        }
    }
}
