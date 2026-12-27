---
navigation:
  title: ECO 合成系统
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

# ECO 合成系统

# 什么是 ECO 合成子系统

相当于多方块结构的<ItemLink id="ae2:molecular_assembler" />和<ItemLink id="ae2:pattern_provider" />，用于存放和高速处理合成样板

它的**长度可变**，拥有 3 种等级，用户可以选择最适合自己的建造

可以被**超频**，拥有极高甚至无限的吞吐量

可以**一键迁移**网络中的合成样板

# 选择合成子系统的等级

<Row>
  <BlockImage id="neoecoae:crafting_system_l4" scale="2"></BlockImage>
  <BlockImage id="neoecoae:crafting_system_l6" scale="2"></BlockImage>
  <BlockImage id="neoecoae:crafting_system_l9" scale="2"></BlockImage>
</Row>

ECO 合成子系统 分为 F4、F6 和 F9 三个等级，由**合成子系统主机**的等级决定

高级别的主机可以搭配低级的并行核心，但低级别的主机**不可以**搭配高级的并行核心

# 建造 ECO 合成子系统

以 F9 级别为例，结构必需的方块如下：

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

> 收集材料时，可以配合JEI选择结构，按“+”编写样板，一键下单所需的所有方块

将方块按下图搭建，即可建成 ECO 合成子系统

<Row>
<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/craft_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 4" color="#FFD700" thickness="0.04">
    扩建时复制这块结构即可
  </BoxAnnotation>
</GameScene>
<GameScene zoom="1.5" interactive={true}>
  <ImportStructure src="../scenes/craft_max.nbt" />
  <IsometricCamera yaw="65" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 14" color="#FFD700" thickness="0.04">
  </BoxAnnotation>
</GameScene>
</Row>

可以使用**主机**里的[多方块搭建](multiblock_builder.md)功能，自动搭建结构，其甚至支持镜像建造

- 每个<ItemLink id="neoecoae:crafting_worker" />为子系统提供一条工作通道，默认一批次处理同种合成最多 32 次

# 接入 ME 网络

<BlockImage id="neoecoae:crafting_interface" scale="2"></BlockImage>

子系统通过<ItemLink id="neoecoae:crafting_interface" />连接 ME 网络

<ItemLink id="neoecoae:crafting_interface" />还可以将网络其他地方的合成样板**快速转移**入子系统，并负责统一管理

---

# 超频加速

<ModularUI id="crafting_controller" preset="overclock" crop="2,65,52,69" scale="1.5" />

提升单次合成数量和并行量，大幅增加耗电量

| 等级 | 基础单槽批量 | 超频单槽批量 |
|----|--------|--------|
| F4 | 32     | 128    |
| F6 | 32     | 256    |
| F9 | 32     | 512    |

- **单槽批量**：决定一条工作通道在同一批次内，最多处理同种合成多少次

## 并行溢出加速

<ModularUI id="crafting_controller" preset="parallel" crop="49,65,123,69" scale="1.25" />

**超频**时，当并行能力**超过**所有槽位的批量上限时，每溢出 **5%** 提高 1 倍速度，最高超频 **9 倍**

## 冷却系统

- 在主机界面开启**主动冷却**，向 <ItemLink id="neoecoae:input_hatch" /> 输入冷却液，可大幅降低超频模式下的耗电量
- 低等级的冷却液会降低超频加速的倍数上限
- 输出仓满时无法继续冷却
- 每次合成消耗冷却值

| 默认冷却液                                                                 | 每 100 mB 提供的冷却值 | 最高支持超频加速倍率 |
|-----------------------------------------------------------------------|-----------------|------------|
| <ItemImage id="minecraft:water_bucket" scale="0.6" />水                | 1500            | 2          |
| 液态钠                                                                   | 5000            | 6          |
| <ItemImage id="neoecoae:cryotheum_solution_bucket" scale="0.6" />凛冰溶液 | 12000           | 9          |

### 使用网络拉取卡自动补液

<RecipeFor id="neoecoae:network_pull_card" />

将 <ItemLink id="neoecoae:network_pull_card" /> 插入 <ItemLink id="neoecoae:input_hatch" />，可以标记并自动从网络取用液体

---

# F9 合成子系统集群

<Row>
  <BlockImage id="neoecoae:crafting_network_switch" scale="2"></BlockImage>
  <BlockImage id="neoecoae:crafting_high_energy_network_switch" scale="2"></BlockImage>
</Row>

- <ItemLink id="neoecoae:crafting_network_switch" />可令多台 **F9 主机**组成一个集群，提升各项性能。
- **组网条件**：同一维度、同一在线 ME 网络、相同逻辑频道（1～4），每组最多 **8 台**，至少 2 台

<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/craft_network.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    在此替换
  </BoxAnnotation>
</GameScene>

| 安装模块                                                           | 为**集群**提供并行能力、合成能力 | 为**集群**附加耗电量 |
|----------------------------------------------------------------|--------------------|--------------|
| <ItemLink id="neoecoae:crafting_network_switch" />             | 自身能力**x2**         | 自身耗电**x4**   |
| <ItemLink id="neoecoae:crafting_high_energy_network_switch" /> | 自身能力**x8**         | 自身耗电**x16**  |

- *单槽批量*固定为 512x子系统数量，*合成耗时*固定为 **1 tick**，耗电量相应倍增
- 所有成员**共享**样板、合成通道、冷却池和超频设置

---

## 虚拟合成

<GameScene zoom="0.6" interactive={true}>
  <ImportStructure src="../scenes/craft_net_max.nbt" />
  <IsometricCamera yaw="125" pitch="10" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    在此替换
  </BoxAnnotation>
</GameScene>

同时满足下面的条件，整个合成集群进入**虚拟合成模式**：

1. 凑齐 **8 台 F9 主机**，每台都达到配置允许的最大长度
2. 子系统全部安装<ItemLink id="neoecoae:crafting_high_energy_network_switch" />
3. 开启**超频**和**主动冷却**，冷却液需支持**9 级超频**

### 虚拟合成下集群的性能

- *单槽批量*固定为**无限**，合成耗时固定为 **1 tick**
- 工作时固定消耗 10,000,000 AE/t
- 每条工作通道工作时固定消耗 **10,000 冷却值/t**

> 高速合成系统同样需要 CPU 及时喂单，派单机制见 [ECO 合成系统#快速派单](computation_system.md#快速派单)。
