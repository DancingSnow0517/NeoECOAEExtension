---
navigation:
  title: 集成工作站
  icon: neoecoae:integrated_working_station
  position: 2
  parent: neoecoae_intro/index.md
item_ids:
  - neoecoae:integrated_working_station
  - neoecoae:crystal_ingot
  - neoecoae:energized_superconductive_ingot
  - neoecoae:superconducting_processor
---

# 集成工作站

<BlockImage id="neoecoae:integrated_working_station" scale="2"></BlockImage>

有了[盈能水晶](energized_crystal.md)，下一步就是制作 <ItemLink id="neoecoae:integrated_working_station" />。ECO 的多数高级组件都要经过这台机器加工，包括三种多方块系统的控制器。

# 准备材料

<ItemGrid> 
<ItemIcon id="neoecoae:aluminum_alloy_dust" />
<ItemIcon id="neoecoae:aluminum_alloy_ingot" />
<ItemIcon id="neoecoae:crystal_ingot" />
<ItemIcon id="neoecoae:crystal_matrix" />
<ItemIcon id="neoecoae:energized_superconductive_ingot" />
<ItemIcon id="neoecoae:superconducting_processor_print" />
<ItemIcon id="neoecoae:superconducting_processor" />
</ItemGrid>

先手动制造少部分材料用于制作工作站

# 制作工作站

<RecipeFor id="neoecoae:integrated_working_station" />

# 使用工作站

放下工作站后，接入 ME 网络或使用外部电源供能。

工作站有 9 个物品输入槽，1 个 64,000 mB 的流体输入槽。

按配方输入材料，产出的成品可以启用自动导出。装入 <ItemLink id="ae2:speed_card" />可以缩短处理时间。

# 后续建造

接下来选择、制造并搭建下列多方块机器：
- <ItemImage id="neoecoae:storage_system_l4" scale="0.6" />[ECO存储系统](storage_system.md)，存储大量资源
- <ItemImage id="neoecoae:computation_system_l4" scale="0.6" />[ECO计算系统](computation_system.md)，多线程，高并行，支持**循环规划**
- <ItemImage id="neoecoae:crafting_system_l4" scale="0.6" />[ECO合成系统](crafting_system.md)，存储大量合成样板，快速执行合成配方
- <ItemImage id="neoecoae:integrated_working_station" scale="0.6" />[大型集成工作站](large_integrated_working_station.md)，为多模组提供高效率的配方加工能力
