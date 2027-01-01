---
navigation:
  title: ECO 计算系统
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

# ECO 计算系统

# 什么是 ECO 计算子系统

相当于多方块结构的<ItemLink id="ae2:crafting_unit" />，提供高额**并行**和**合成存储**

它的**长度可变**，拥有 3 种等级，用户可以选择最适合自己的建造

具有**多线程**能力，能同时处理多项合成任务，自动分配合成存储

具有**循环规划**的能力，允许材料同时作为生产过程中的原料和产物

具有**选择允许的请求来源**的能力，可设置是否响应玩家发起的请求和自动化设备发起的请求

具有**智能翻倍**的功能，按照样板单次多倍发送资源

# 选择计算子系统的等级

<Row>
  <BlockImage id="neoecoae:computation_system_l4" scale="2"></BlockImage>
  <BlockImage id="neoecoae:computation_system_l6" scale="2"></BlockImage>
  <BlockImage id="neoecoae:computation_system_l9" scale="2"></BlockImage>
</Row>

ECO 计算子系统 分为 C4、C6 和 C9 三个等级，由**计算子系统主机**的等级决定

高级别的主机可以搭配低级的部件，但低级别的主机**不可以**搭配高级的部件

# 建造 ECO 计算子系统

以 C9 级别为例，结构必需的方块如下：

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

> 收集材料时，可以配合JEI选择结构，按“+”编写样板，一键下单所需的所有方块

将方块按下图搭建，即可建成 ECO 计算子系统

<Row>
<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/comp_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 4" color="#FFD700" thickness="0.04">
    扩建时复制这块结构即可
  </BoxAnnotation>
</GameScene>
<GameScene zoom="1.5" interactive={true}>
  <ImportStructure src="../scenes/comp_max.nbt" />
  <IsometricCamera yaw="65" pitch="30" />
  <BoxAnnotation min="0 0 3" max="2 3 14" color="#FFD700" thickness="0.04">
  </BoxAnnotation>
</GameScene>
</Row>

可以使用**主机**里的[多方块搭建](multiblock_builder.md)功能，自动搭建结构，其甚至支持镜像建造

# 装入闪存晶阵

计算子系统必须装填 **ECO 闪存晶阵**，获得**合成存储**

高级子系统可以使用低级的闪存晶阵，但低级子系统**不可以**使用高级的闪存晶阵

<ItemGrid>
  <ItemIcon id="neoecoae:eco_computation_cell_l4" />
  <ItemIcon id="neoecoae:eco_computation_cell_l6" />
  <ItemIcon id="neoecoae:eco_computation_cell_l9" />
</ItemGrid>

# 接入 ME 网络

<BlockImage id="neoecoae:computation_interface" scale="2"></BlockImage>

子系统通过<ItemLink id="neoecoae:computation_interface" />连接 ME 网络

<ItemLink id="neoecoae:computation_interface" />还可以设置计算时忽略哪些物品的 NBT 差异

> 兼容的 **AE2LT / Thunderbolt** 规划器也能使用这些标记，无需切换规划器；ECO 规划器也会读取 AE2LT 过载样板自带的忽略 NBT 设置

---

# C9 计算子系统集群

<Row>
  <BlockImage id="neoecoae:computation_network_switch" scale="2"></BlockImage>
  <BlockImage id="neoecoae:computation_high_energy_network_switch" scale="2"></BlockImage>
</Row>

- <ItemLink id="neoecoae:computation_network_switch" />可令多台 **C9 主机**组成一个集群，提升各项性能。
- **组网条件**：同一维度、同一在线 ME 网络、相同逻辑频道（1～4），每组最多 **8 台**，至少 2 台

<GameScene zoom="2" interactive={true}>
  <ImportStructure src="../scenes/comp_network.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    在此替换
  </BoxAnnotation>
</GameScene>

| 安装模块                                                              | 为**集群**提供线程、并行、存储的倍率 | 为**集群**附加耗电量 |
|-------------------------------------------------------------------|----------------------|--------------|
| <ItemLink id="neoecoae:computation_network_switch" />             | 自身能力**x2**           | 自身耗电**x4**   |
| <ItemLink id="neoecoae:computation_high_energy_network_switch" /> | 自身能力**x8**           | 自身耗电**x16**  |

---

## 极限模式

<GameScene zoom="0.6" interactive={true}>
  <ImportStructure src="../scenes/comp_net_max.nbt" />
  <IsometricCamera yaw="125" pitch="10" />
  <BoxAnnotation min="0 1 0" max="1 2 1" color="#FFD700" thickness="0.04">
    在此替换
  </BoxAnnotation>
</GameScene>

同时满足以下条件时，整个计算集群获得极限容量：

1. 同一集群拥有 8 台**C9 计算子系统**，每台都达到配置允许的最大长度
2. 子系统全部安装<ItemLink id="neoecoae:computation_high_energy_network_switch" />
3. 所有驱动器都装有<ItemLink id="neoecoae:eco_computation_cell_l9" />

### 极限模式下集群的性能

| 项目     | 极限模式上限                                   |
|--------|------------------------------------------|
| CPU 存储 | 9,223,372,036,854,775,807 字节（有符号 64 位上限） |
| 线程数    | 2,147,483,647（有符号 32 位上限）                |
| 并行数    | 2,147,483,647（有符号 32 位上限）                |

---

# 规划模式与实用功能

![控制开关](../screenshots/computation/controls.png)

## 深度规划

- **默认（快速规划）**：每种材料固定走一条样板路线，不回溯其他配方或使用替代输入，和AE本体一致
- **深度规划模式**：在主机界面手动开启。可搜索替代路线、考虑替代输入及容器和工具返还，并显示完整诊断与估算提示；适合复杂配方，但可能耗时更长

同一 ME 网络内，同频率的合成主机和计算主机共用深度规划开关。各频率分别记住最后一次手动设置，切换频率或重进存档不会改写其他频率的选择。

终端下单时，如果还没有选定 CPU，系统会按请求来源和自动选择 CPU 的优先级确定规划频率。可以将不同频率的计算主机分别设为仅玩家和仅机器，让手动订单和自动订单使用不同的规划模式。

## 循环规划

遇到晶种自增殖类配方时，**循环规划模式**即可求解循环，并保留下一次合成需要的启动种子

如果库存里的中间材料足够整单使用，ECO 会直接取用，跳过为它补货的循环。即使成品有无限库存，主动下单仍会按要求生产新的成品。

## 快速派单

与原版 AE2 的平滑派单不同，只要当前配方有足够的材料且供应器能接收，ECO CPU 就会持续优先派发该配方，减少 [ECO 合成系统](crafting_system.md) 高速工作核心的等待时间

# 合成图

- 在**合成CPU**界面左侧，可以点击按钮查看当前项目的**材料树**
- 右键合成树中的物料可查看哪些样板产出或消耗它。左栏选择样板，右栏查看单次输入、输出和执行次数。两栏可分别滚动。
- 右键递归模块或顶部的循环标题，从第一步沿着“产物 → 依赖项”读到最后一步，↩ 表示绕回起点。右键加工步骤可查看本层。想查某张样板时，从**样板列表**中选中它，再点**追踪循环链**。
- 点击链中的任一步，预览取下该样板后的变化。绿色标记表示取下它可让当前模块无环。若仍有环，点**追踪剩余环**可继续试排除其他样板，点**重置预览**恢复。预览不会取走样板，断环后仍要核对库存和目标配方。
- 库存已经截断循环时，右键相关物料也能追踪结构上的循环。图内编号只在本张图中有效，与导出日志的 P 编号分别生成。
- 点击供应器坐标可复制坐标并在对应维度高亮 15 秒。位置记录于生成合成图时，同一样板可能有多个供应器。
