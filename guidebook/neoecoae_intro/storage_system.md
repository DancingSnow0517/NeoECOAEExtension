---
navigation:
  title: ECO Storage System
  icon: neoecoae:storage_system_l9
  position: 20
  parent: neoecoae_intro/index.md
item_ids:
  - neoecoae:storage_system_l4
  - neoecoae:storage_system_l6
  - neoecoae:storage_system_l9
  - neoecoae:eco_drive
  - neoecoae:storage_interface
  - neoecoae:storage_casing
  - neoecoae:storage_vent
  - neoecoae:energy_cell_l4
  - neoecoae:energy_cell_l6
  - neoecoae:energy_cell_l9
  - neoecoae:eco_item_storage_cell_16m
  - neoecoae:eco_item_storage_cell_64m
  - neoecoae:eco_item_storage_cell_256m
  - neoecoae:eco_fluid_storage_cell_16m
  - neoecoae:eco_fluid_storage_cell_64m
  - neoecoae:eco_fluid_storage_cell_256m
  - neoecoae:eco_mega_long_bulk_cell
  - neoecoae:eco_mega_upgrade_card
  - neoecoae:eco_infinite_cell_component
---

# ECO Storage Subsystem

# What Is the ECO Storage Subsystem

It is the multiblock equivalent of the <ItemLink id="ae2:drive" />, used to store large amounts of resources.

Its **length is variable** and it comes in 3 tiers, so you can choose the build that suits you best.

# Choosing the Storage Subsystem Tier

<Row>
  <BlockImage id="neoecoae:storage_system_l4" scale="2"></BlockImage>
  <BlockImage id="neoecoae:storage_system_l6" scale="2"></BlockImage>
  <BlockImage id="neoecoae:storage_system_l9" scale="2"></BlockImage>
</Row>

The ECO Storage Subsystem comes in three tiers, L4, L6 and L9, set by the tier of its **storage subsystem controller**.

A higher-tier controller can accept lower-tier energy components, but a lower-tier controller **cannot** accept higher-tier energy components.

# Building the ECO Storage Subsystem

Taking L9 as the example, the structure requires the following blocks:

<ItemGrid>
  <ItemIcon id="neoecoae:storage_system_l9" />
  <ItemIcon id="neoecoae:storage_interface" />
  <ItemIcon id="neoecoae:eco_drive" />
  <ItemIcon id="neoecoae:energy_cell_l9" />
  <ItemIcon id="neoecoae:storage_vent" />
  <ItemIcon id="neoecoae:storage_casing" />
</ItemGrid>

> When gathering materials, you can select the structure in JEI, press "+" to encode a pattern and order every required block in one go.

Build the blocks as shown below to complete the ECO Storage Subsystem.

<Row>
<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/store_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 4" color="#FFD700" thickness="0.04">
    Copy this section to extend the structure
  </BoxAnnotation>
</GameScene>
<GameScene zoom="1.5" interactive={true}>
  <ImportStructure src="../scenes/store_max.nbt" />
  <IsometricCamera yaw="65" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 14" color="#FFD700" thickness="0.04">
  </BoxAnnotation>
</GameScene>
</Row>

You can use the [Multiblock Auto Builder](multiblock_builder.md) in the **controller** to build the structure automatically; it even supports mirrored builds.

# Installing Storage Matrices

The storage subsystem **cannot use** ordinary storage cells; it requires **ECO storage matrices**.

A higher-tier subsystem can use lower-tier storage matrices, but a lower-tier subsystem **cannot** use higher-tier storage matrices.

<ItemGrid>
  <ItemIcon id="neoecoae:eco_item_storage_cell_16m" />
  <ItemIcon id="neoecoae:eco_item_storage_cell_64m" />
  <ItemIcon id="neoecoae:eco_item_storage_cell_256m" />
  <ItemIcon id="neoecoae:eco_fluid_storage_cell_16m" />
  <ItemIcon id="neoecoae:eco_fluid_storage_cell_64m" />
  <ItemIcon id="neoecoae:eco_fluid_storage_cell_256m" />
</ItemGrid>

With AE2 Omni Cells, AE2 Lightning Tech, AppFlux and similar mods installed, the matching storage matrices become available.

With an empty cursor, right-click an installed matrix in the controller to adjust priority. Matrices that support the AE2 Cell Workbench also let you configure partitions and upgrades in place. Reopen the configuration from the controller after replacing a matrix.

# Connecting to the ME Network

<BlockImage id="neoecoae:storage_interface" scale="2"></BlockImage>

The subsystem connects to the ME network through the <ItemLink id="neoecoae:storage_interface" />.

The <ItemLink id="neoecoae:storage_interface" /> can also **rapidly transfer** resources from elsewhere in the network into the subsystem.

**Rapid transfer** can be filtered by marking. Click while holding an item to mark it, or hold Shift to mark the items inside the container you are holding.

# Infinite Storage Mode

<ItemImage id="neoecoae:eco_infinite_cell_component" scale="2" />

In the later stages of progression you can obtain a storage subsystem with infinite capacity:
1. Build an L9 storage subsystem
2. Insert 64 <ItemLink id="neoecoae:eco_infinite_cell_component" /> into the controller
3. Insert 12 empty, ordinary L9 **storage matrices** (bulk, digital singularity and infinite resource matrices do not count)

Once formed, the forming conditions must be maintained, otherwise infinite storage mode is lost.
