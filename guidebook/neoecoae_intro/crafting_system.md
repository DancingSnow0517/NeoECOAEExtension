---
navigation:
  title: ECO Crafting System
  icon: neoecoae:crafting_system_l9
  position: 22
  parent: neoecoae_intro/index.md
item_ids:
  - neoecoae:crafting_system_l4
  - neoecoae:crafting_system_l6
  - neoecoae:crafting_system_l9
  - neoecoae:crafting_worker
  - neoecoae:crafting_pattern_bus
  - neoecoae:crafting_parallel_core_l4
  - neoecoae:crafting_parallel_core_l6
  - neoecoae:crafting_parallel_core_l9
  - neoecoae:crafting_interface
  - neoecoae:crafting_casing
  - neoecoae:crafting_vent
  - neoecoae:input_hatch
  - neoecoae:network_pull_card
  - neoecoae:output_hatch
  - neoecoae:crafting_network_switch
  - neoecoae:crafting_high_energy_network_switch
---

# ECO Crafting System

# What Is the ECO Crafting Subsystem

It is the multiblock equivalent of the <ItemLink id="ae2:molecular_assembler" /> and the <ItemLink id="ae2:pattern_provider" />, used to store and rapidly process crafting patterns.

Its **length is variable** and it comes in 3 tiers, so you can choose the build that suits you best.

It can be **overclocked**, reaching very high and even unlimited throughput.

It can **migrate every crafting pattern** in the network in one click.

# Choosing the Crafting Subsystem Tier

<Row>
  <BlockImage id="neoecoae:crafting_system_l4" scale="2"></BlockImage>
  <BlockImage id="neoecoae:crafting_system_l6" scale="2"></BlockImage>
  <BlockImage id="neoecoae:crafting_system_l9" scale="2"></BlockImage>
</Row>

The ECO Crafting Subsystem comes in three tiers, F4, F6 and F9, set by the tier of its **crafting subsystem controller**.

A higher-tier controller can accept lower-tier parallel cores, but a lower-tier controller **cannot** accept higher-tier parallel cores.

# Building the ECO Crafting Subsystem

Taking F9 as the example, the structure requires the following blocks:

<ItemGrid>
  <ItemIcon id="neoecoae:crafting_system_l9" />
  <ItemIcon id="neoecoae:crafting_interface" />
  <ItemIcon id="neoecoae:input_hatch" />
  <ItemIcon id="neoecoae:output_hatch" />
  <ItemIcon id="neoecoae:crafting_worker" />
  <ItemIcon id="neoecoae:crafting_pattern_bus" />
  <ItemIcon id="neoecoae:crafting_parallel_core_l9" />
  <ItemIcon id="neoecoae:crafting_vent" />
  <ItemIcon id="neoecoae:crafting_casing" />
</ItemGrid>

> When gathering materials, you can select the structure in JEI, press "+" to encode a pattern and order every required block in one go.

Build the blocks as shown below to complete the ECO Crafting Subsystem.

<Row>
<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/craft_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 4" color="#FFD700" thickness="0.04">
    Copy this section to extend the structure
  </BoxAnnotation>
</GameScene>
<GameScene zoom="1.5" interactive={true}>
  <ImportStructure src="../scenes/craft_max.nbt" />
  <IsometricCamera yaw="65" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 14" color="#FFD700" thickness="0.04">
  </BoxAnnotation>
</GameScene>
</Row>

You can use the [Multiblock Auto Builder](multiblock_builder.md) in the **controller** to build the structure automatically; it even supports mirrored builds.

- Each <ItemLink id="neoecoae:crafting_worker" /> gives the subsystem one work lane, which by default handles up to 32 of the same craft per batch

# Connecting to the ME Network

<BlockImage id="neoecoae:crafting_interface" scale="2"></BlockImage>

The subsystem connects to the ME network through the <ItemLink id="neoecoae:crafting_interface" />.

The <ItemLink id="neoecoae:crafting_interface" /> can also **rapidly transfer** crafting patterns from elsewhere in the network into the subsystem and manages them centrally.

---

# Overclock Acceleration

<ModularUI id="crafting_controller" preset="overclock" crop="2,65,52,69" scale="1.5" />

Increases the crafts per batch and the parallelism, at a much higher power cost.

| Tier | Base batch per slot | Overclocked batch per slot |
|----|--------|--------|
| F4 | 32     | 128    |
| F6 | 32     | 256    |
| F9 | 32     | 512    |

- **Batch per slot**: how many of the same craft one work lane can handle within a single batch

## Parallel Overflow Acceleration

<ModularUI id="crafting_controller" preset="parallel" crop="49,65,123,69" scale="1.25" />

While **overclocked**, once parallel capacity **exceeds** the batch limit of all slots, every **5%** of overflow adds one speed level, up to **9 levels**.

## Cooling System

- Enable **Active Cooling** on the controller screen and feed coolant into the <ItemLink id="neoecoae:input_hatch" /> to greatly reduce the power cost of overclocking
- Lower-tier coolants reduce the maximum acceleration level
- A full output hatch prevents further cooling
- Every craft consumes cooling points

| Default coolant                                                                 | Cooling points per 100 mB | Maximum overclock level |
|-----------------------------------------------------------------------|-----------------|------------|
| <ItemImage id="minecraft:water_bucket" scale="0.6" />Water                | 1500            | 2          |
| Liquid Sodium                                                                   | 5000            | 6          |
| <ItemImage id="neoecoae:cryotheum_solution_bucket" scale="0.6" />Cryotheum Solution | 12000           | 9          |

### Automatic Refills With a Network Pull Card

<RecipeFor id="neoecoae:network_pull_card" />

Insert the <ItemLink id="neoecoae:network_pull_card" /> into the <ItemLink id="neoecoae:input_hatch" /> to mark a fluid and draw it from the network automatically.

---

# F9 Crafting Subsystem Clusters

<Row>
  <BlockImage id="neoecoae:crafting_network_switch" scale="2"></BlockImage>
  <BlockImage id="neoecoae:crafting_high_energy_network_switch" scale="2"></BlockImage>
</Row>

- The <ItemLink id="neoecoae:crafting_network_switch" /> lets several **F9 controllers** form one cluster, boosting every statistic.
- **Grouping requirements**: same dimension, same online ME network, same logical frequency (1–4), at most **8 controllers** per group and at least 2.

<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/craft_network.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    Replace here
  </BoxAnnotation>
</GameScene>

| Installed module                                                           | Multiplier to cluster parallelism and crafting capacity | Extra cluster power draw |
|----------------------------------------------------------------|--------------------|--------------|
| <ItemLink id="neoecoae:crafting_network_switch" />             | Own capacity **x2**         | Own power draw **x4**   |
| <ItemLink id="neoecoae:crafting_high_energy_network_switch" /> | Own capacity **x8**         | Own power draw **x16**  |

- *Batch per slot* is fixed at 512x the number of subsystems, and *craft time* is fixed at **1 tick**, with power use multiplied accordingly
- All members **share** patterns, work lanes, the cooling pool and the overclock settings

---

## Virtual Crafting

<GameScene zoom="0.6" interactive={true}>
  <ImportStructure src="../scenes/craft_net_max.nbt" />
  <IsometricCamera yaw="125" pitch="10" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    Replace here
  </BoxAnnotation>
</GameScene>

When all of the following conditions are met, the whole crafting cluster enters **Virtual Crafting Mode**:

1. Gather **8 F9 controllers**, each built to the maximum length the configuration allows
2. Every subsystem has a <ItemLink id="neoecoae:crafting_high_energy_network_switch" /> installed
3. **Overclocking** and **Active Cooling** are enabled, and the coolant must support **level 9 overclock**

### Cluster Performance Under Virtual Crafting

- *Batch per slot* is fixed at **Unlimited**, and craft time is fixed at **1 tick**
- While working, the cluster consumes a fixed 10,000,000 AE/t
- While working, each work lane consumes a fixed **10,000 cooling points/t**

> Fast crafting systems still need the CPU to feed orders promptly; see [ECO Crafting System#Fast Dispatch](computation_system.md#fast-dispatch).
