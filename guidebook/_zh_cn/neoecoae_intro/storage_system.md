---
navigation:
  title: ECO 存储系统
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

# ECO 存储子系统

# 什么是 ECO 存储子系统

相当于多方块结构的<ItemLink id="ae2:drive" />，用于存储大量资源。

它的**长度可变**，拥有 3 种等级，用户可以选择最适合自己的建造

# 选择存储子系统的等级

<Row>
  <BlockImage id="neoecoae:storage_system_l4" scale="2"></BlockImage>
  <BlockImage id="neoecoae:storage_system_l6" scale="2"></BlockImage>
  <BlockImage id="neoecoae:storage_system_l9" scale="2"></BlockImage>
</Row>

ECO 存储子系统 分为 L4、L6 和 L9 三个等级，由**存储子系统主机**的等级决定

高级别的主机可以搭配低级的能量元件，但低级别的主机**不可以**搭配高级的能量元件

# 建造 ECO 存储子系统

以 L9 级别为例，结构必需的方块如下：

<ItemGrid>
  <ItemIcon id="neoecoae:storage_system_l9" />
  <ItemIcon id="neoecoae:eco_drive" />
  <ItemIcon id="neoecoae:energy_cell_l9" />
  <ItemIcon id="neoecoae:storage_interface" />
  <ItemIcon id="neoecoae:storage_vent" />
  <ItemIcon id="neoecoae:storage_casing" />
</ItemGrid>

> 收集材料时，可以配合JEI选择结构，按“+”编写样板，一键计算并制造所需的所有方块

将方块按下图搭建，即可建成 ECO 存储子系统

<Row>
<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/store_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 4" color="#FFD700" thickness="0.04">
    扩建时复制这块结构即可
  </BoxAnnotation>
</GameScene>
<GameScene zoom="1.5" interactive={true}>
  <ImportStructure src="../scenes/store_max.nbt" />
  <IsometricCamera yaw="65" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 14" color="#FFD700" thickness="0.04">
  </BoxAnnotation>
</GameScene>
</Row>

可以使用**主机**里的[多方块搭建](multiblock_builder.md)功能，自动搭建结构，其甚至支持镜像建造。

# 装入存储矩阵

存储子系统**无法使用**常规的存储元件，必须使用 **ECO 存储矩阵**

高级子系统可以使用低级的存储矩阵，但低级子系统**不可以**使用高级的存储矩阵

<ItemGrid>
  <ItemIcon id="neoecoae:eco_item_storage_cell_16m" />
  <ItemIcon id="neoecoae:eco_item_storage_cell_64m" />
  <ItemIcon id="neoecoae:eco_item_storage_cell_256m" />
  <ItemIcon id="neoecoae:eco_fluid_storage_cell_16m" />
  <ItemIcon id="neoecoae:eco_fluid_storage_cell_64m" />
  <ItemIcon id="neoecoae:eco_fluid_storage_cell_256m" />
</ItemGrid>

安装 AE2 Omni Cells、AE2 闪电科技、AppFlux 等模组后，还可以使用[兼容存储矩阵](compat_storage_matrices.md)存放更多资源类型。

# 接入 ME 网络

<BlockImage id="neoecoae:storage_interface" scale="2"></BlockImage>

子系统通过<ItemLink id="neoecoae:storage_interface" />连接 ME 网络

<ItemLink id="neoecoae:storage_interface" />还可以将网络其他地方的资源**快速转移**入子系统

**快速转移**可以标记过滤，手持物品点击即可标记，按住Shift可以标记手持容器内的物品

# 无限存储模式

<ItemImage id="neoecoae:eco_infinite_cell_component" scale="2" />

在发展的后期阶段可以获得可无限存储的存储子系统：
1. 搭建 L9 存储子系统，每台都达到配置允许的最大长度。
2. 在主机放入 64 个 <ItemLink id="neoecoae:eco_infinite_cell_component" />
3. 放入 12 个 L9 级别的空置的常规**存储矩阵**（不包括大宗盘、数字奇点盘和无限资源盘）

成型后，必须维持成形条件，否则退出无限存储模式


# 大宗压缩存储（Bigger AE2）

<ItemGrid>
  <ItemIcon id="neoecoae:eco_digital_singularity_item_storage_cell" />
  <ItemIcon id="neoecoae:eco_mega_upgrade_card" />
</ItemGrid>

ECO 数字奇点物品存储矩阵需要安装 Bigger AE2，默认支持 5 类资源，安装由 MEGA Cells 联动提供的 ECO 大宗扩展卡后为 25 类。

在主机标记面板或元件工作台配置标记后，启用对应链的压缩与转换，使得材料同时以块、锭、粒的形态存在于网络中，且一种材料的多种压缩形态仅占用 1 个资源种类

同一资源压缩链不能在其他矩阵重复标记。
