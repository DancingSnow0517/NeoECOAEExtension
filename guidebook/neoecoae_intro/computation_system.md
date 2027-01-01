---
navigation:
  title: ECO Computation System
  icon: neoecoae:computation_system_l9
  position: 21
  parent: neoecoae_intro/index.md
item_ids:
  - neoecoae:computation_system_l4
  - neoecoae:computation_system_l6
  - neoecoae:computation_system_l9
  - neoecoae:computation_drive
  - neoecoae:computation_transmitter
  - neoecoae:computation_threading_core_l4
  - neoecoae:computation_threading_core_l6
  - neoecoae:computation_threading_core_l9
  - neoecoae:computation_parallel_core_l4
  - neoecoae:computation_parallel_core_l6
  - neoecoae:computation_parallel_core_l9
  - neoecoae:computation_cooling_controller_l4
  - neoecoae:computation_cooling_controller_l6
  - neoecoae:computation_cooling_controller_l9
  - neoecoae:computation_interface
  - neoecoae:computation_casing
  - neoecoae:eco_computation_cell_l4
  - neoecoae:eco_computation_cell_l6
  - neoecoae:eco_computation_cell_l9
  - neoecoae:computation_network_switch
  - neoecoae:computation_high_energy_network_switch
---

# ECO Computation System

# What Is the ECO Computation Subsystem

It is the multiblock equivalent of the <ItemLink id="ae2:crafting_unit" />, providing a large amount of **parallelism** and **crafting storage**.

Its **length is variable** and it comes in 3 tiers, so you can choose the build that suits you best.

It has **multithreading**, handling several crafting jobs at once and allocating crafting storage automatically.

It supports **cycle planning**, allowing a material to be both an ingredient and a product of the same process.

It can **choose which request sources to accept**, letting you decide whether to respond to requests from players, from automation, or both.

It has **smart doubling**, sending resources for a pattern in multiples at once.

# Choosing the Computation Subsystem Tier

<Row>
  <BlockImage id="neoecoae:computation_system_l4" scale="2"></BlockImage>
  <BlockImage id="neoecoae:computation_system_l6" scale="2"></BlockImage>
  <BlockImage id="neoecoae:computation_system_l9" scale="2"></BlockImage>
</Row>

The ECO Computation Subsystem comes in three tiers, C4, C6 and C9, set by the tier of its **computation subsystem controller**.

A higher-tier controller can accept lower-tier parts, but a lower-tier controller **cannot** accept higher-tier parts.

# Building the ECO Computation Subsystem

Taking C9 as the example, the structure requires the following blocks:

<ItemGrid>
  <ItemIcon id="neoecoae:computation_system_l9" />
  <ItemIcon id="neoecoae:computation_interface" />
  <ItemIcon id="neoecoae:computation_drive" />
  <ItemIcon id="neoecoae:computation_transmitter" />
  <ItemIcon id="neoecoae:computation_threading_core_l9" />
  <ItemIcon id="neoecoae:computation_parallel_core_l9" />
  <ItemIcon id="neoecoae:computation_cooling_controller_l9" />
  <ItemIcon id="neoecoae:computation_casing" />
</ItemGrid>

> When gathering materials, you can select the structure in JEI, press "+" to encode a pattern and order every required block in one go.

Build the blocks as shown below to complete the ECO Computation Subsystem.

<Row>
<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/comp_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 4" color="#FFD700" thickness="0.04">
    Copy this section to extend the structure
  </BoxAnnotation>
</GameScene>
<GameScene zoom="1.5" interactive={true}>
  <ImportStructure src="../scenes/comp_max.nbt" />
  <IsometricCamera yaw="65" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 14" color="#FFD700" thickness="0.04">
  </BoxAnnotation>
</GameScene>
</Row>

You can use the [Multiblock Auto Builder](multiblock_builder.md) in the **controller** to build the structure automatically; it even supports mirrored builds.

# Installing Flash Arrays

The computation subsystem must be loaded with **ECO flash arrays** to gain **crafting storage**.

A higher-tier subsystem can use lower-tier flash arrays, but a lower-tier subsystem **cannot** use higher-tier flash arrays.

<ItemGrid>
  <ItemIcon id="neoecoae:eco_computation_cell_l4" />
  <ItemIcon id="neoecoae:eco_computation_cell_l6" />
  <ItemIcon id="neoecoae:eco_computation_cell_l9" />
</ItemGrid>

# Connecting to the ME Network

<BlockImage id="neoecoae:computation_interface" scale="2"></BlockImage>

The subsystem connects to the ME network through the <ItemLink id="neoecoae:computation_interface" />.

The <ItemLink id="neoecoae:computation_interface" /> can also set which item NBT differences to ignore while planning.

> Compatible **AE2LT / Thunderbolt** planners can use these marks without switching planners; the ECO planner also reads the ignore-NBT settings built into AE2LT overload patterns.

---

# C9 Computation Subsystem Clusters

<Row>
  <BlockImage id="neoecoae:computation_network_switch" scale="2"></BlockImage>
  <BlockImage id="neoecoae:computation_high_energy_network_switch" scale="2"></BlockImage>
</Row>

- The <ItemLink id="neoecoae:computation_network_switch" /> lets several **C9 controllers** form one cluster, boosting every statistic.
- **Grouping requirements**: same dimension, same online ME network, same logical frequency (1–4), at most **8 controllers** per group and at least 2.

<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/comp_network.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    Replace here
  </BoxAnnotation>
</GameScene>

| Installed module | Multiplier to cluster threads, parallelism and storage | Extra cluster power draw |
|-------------------------------------------------------------------|----------------------|--------------|
| <ItemLink id="neoecoae:computation_network_switch" />             | Own capacity **x2**           | Own power draw **x4**   |
| <ItemLink id="neoecoae:computation_high_energy_network_switch" /> | Own capacity **x8**           | Own power draw **x16**  |

---

## Ultimate Mode

<GameScene zoom="0.6" interactive={true}>
  <ImportStructure src="../scenes/comp_net_max.nbt" />
  <IsometricCamera yaw="125" pitch="10" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    Replace here
  </BoxAnnotation>
</GameScene>

When all of the following conditions are met, the whole computation cluster gains ultimate capacity:

1. One cluster holds 8 **C9 computation subsystems**, each built to the maximum length the configuration allows
2. Every subsystem has a <ItemLink id="neoecoae:computation_high_energy_network_switch" /> installed
3. Every drive holds a <ItemLink id="neoecoae:eco_computation_cell_l9" />

### Cluster Performance in Ultimate Mode

| Stat     | Ultimate Mode Cap                                   |
|--------|------------------------------------------|
| CPU storage | 9,223,372,036,854,775,807 bytes (signed 64-bit maximum) |
| Threads    | 2,147,483,647 (signed 32-bit maximum)                |
| Parallelism    | 2,147,483,647 (signed 32-bit maximum)                |

---

# Planning Modes and Utility Features

![Control switches](../screenshots/computation/controls.png)

## Deep Planning

- **Default (fast planning)**: each material always follows one fixed pattern route, without backtracking to other recipes or using substitute inputs, matching base AE2
- **Deep Planning Mode**: enabled manually on the controller screen. It can search alternative routes, consider substitute inputs plus container and tool returns, and shows full diagnostics and estimates; suited to complex recipes, but may take longer

Crafting and computation controllers on the same ME network share the Deep Planning switch within each frequency. Each frequency remembers its last manual setting when you switch frequencies or reload the world.

When a terminal starts planning before a CPU is selected, it uses the request source and automatic CPU priorities to choose a frequency. Set one frequency to Players Only and another to Machines Only to use different modes for manual and automated orders.

## Cycle Planning

For seed self-multiplication recipes, **Cycle Planning** solves the loop and retains the startup seeds needed for the next craft.

When stored ingredients cover the entire order, ECO can use them directly and skip the loop that would replenish them. A crafting request still produces new items even if the requested product has unlimited stock.

## Fast Dispatch

Unlike base AE2's smoothed dispatch, as long as the current recipe has enough materials and a provider can accept it, the ECO CPU keeps dispatching that recipe first, reducing idle time for the high-speed workers of the [ECO Crafting System](crafting_system.md).

# Crafting Graph

- On the left side of the **crafting CPU** screen, a button opens the **material tree** of the current job.
- Right-click a material to see which patterns make or use it. Select a pattern on the left to inspect its inputs and outputs per craft and the craft count on the right. Scroll each column independently.
- Right-click a recursive module or its heading to follow a loop from product to dependency. The last arrow ↩ returns to the first step. Right-click a processing step to inspect its layer. To follow a specific pattern, select it under **Patterns** and choose **Trace loop**.
- Select a step to preview removing its pattern. A green marker means that removing it would clear all loops in this module. Use **Trace remaining** to exclude it and follow a remaining loop, or **Reset** to start over. The preview leaves patterns in place. Check stock and target recipes before making changes.
- If stock bypasses a loop, right-click a member material to inspect the structural loop. Graph numbers are local to the snapshot and are assigned separately from the P numbers in an exported log.
- Click coordinates to copy them and highlight the provider in its dimension for 15 seconds. The graph lists providers found when it was built. Several may offer the same pattern.
