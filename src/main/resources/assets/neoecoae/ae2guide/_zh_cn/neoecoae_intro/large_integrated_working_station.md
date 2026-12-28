---
navigation:
  title: 大型集成工作站
  icon: neoecoae:integrated_working_station
  position: 24
  parent: neoecoae_intro/index.md
item_ids:
  - neoecoae:large_integrated_working_station_casing
  - neoecoae:large_integrated_working_station_input_hatch
  - neoecoae:large_integrated_working_station_smart_cooling_module
  - neoecoae:large_integrated_working_station_output_hatch
  - neoecoae:large_integrated_working_station_interface
  - neoecoae:integrated_working_station_module_empty
---

# 大型集成工作站

# 什么是大型集成工作站

- 一个多方块结构的加工机器
- **效率极高**，能一次并行加工数万份配方
- 安装**升级模块**，可以加工其他 AE 附属模组的配方

# 大型集成工作站

结构必需的方块如下：

<ItemGrid>
<ItemIcon id="neoecoae:integrated_working_station" />
<ItemIcon id="neoecoae:large_integrated_working_station_casing" />
<ItemIcon id="neoecoae:large_integrated_working_station_interface" />
<ItemIcon id="neoecoae:large_integrated_working_station_input_hatch" />
<ItemIcon id="neoecoae:large_integrated_working_station_output_hatch" />
</ItemGrid>

> 收集材料时，可以配合JEI选择结构，按“+”编写样板，一键下单所需的所有方块

将方块按下图搭建，即可建成大型集成工作站

<Row>
<GameScene interactive={true} zoom="3">
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="1" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_output_hatch" x="0" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_interface" x="1" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_input_hatch" x="2" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="1" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="1" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="1" z="1"></Block>
</GameScene>
<GameScene interactive={true} zoom="3">
  <ImportStructure src="../scenes/big_worker.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
</GameScene>
</Row>

# 接入 ME 网络

<GameScene interactive={true} zoom="3">
  <ImportStructure src="../scenes/big_worker.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
  <BoxAnnotation min="0 1 3" max="2 2 2" color="#FFA7FF" thickness="0.06" />
  <BoxAnnotation min="0 1 1" max="2 2 0" color="#FFA7FF" thickness="0.06" />
  <BoxAnnotation min="1 0 2" max="2 1 1" color="#FFA7FF" thickness="0.06" />
</GameScene>

> 框线标注的位置均可连接 AE2 网络或输入 FE

# 存放处理样板

<BlockImage id="neoecoae:large_integrated_working_station_interface" scale="2"></BlockImage>

<ItemLink id="neoecoae:large_integrated_working_station_interface" />内存放样板，装入<ItemLink id="ae2:capacity_card" />后可存放更多

---

# 升级模块与兼容配方

![升级模块](../screenshots/working_station/upgrade_module.png)

主机界面右上角有一个**升级模块**槽，一台机器只能装一张。不同的卡解锁不同模组的配方

对应模组安装后，模块才会出现

> 装上模块后，控制器灯光、运行屏幕和界面电路会换成该模组的主题色
>
> 扩展 AE 模块可解锁电路切片机配方，包括需要流体的配方。
>
> 从左到右依次是扩展 AE、晶体科学、高级 AE 和常规外观

<GameScene interactive={true} fullWidth={true} zoom="2">
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="regular" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="4" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="advanced_ae" x="5" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="6" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="8" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="ae2cs" x="9" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="10" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="12" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="extendedae" x="13" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="14" y="1" z="1"></Block>
  <BlockAnnotation x="1" y="1" z="0" color="#878fa5">常规（未装模块或空白模块）</BlockAnnotation>
  <BlockAnnotation x="5" y="1" z="0" color="#b668d0">高级 AE</BlockAnnotation>
  <BlockAnnotation x="9" y="1" z="0" color="#7dcbe8">水晶科技</BlockAnnotation>
  <BlockAnnotation x="13" y="1" z="0" color="#45d9a0">扩展 AE</BlockAnnotation>
  <IsometricCamera yaw="185" pitch="20" />
</GameScene>

> 配置 `largeWorkstationIgnoreUpgradeCards` 默认 `false`。设为 `true` 并重新进入世界或重启服务器后，不装模块也能使用所有兼容配方。

---

# 提升工作效率

机器默认单批并行 256 份，加速后最高可达 262,144 份，加速必须借助**温度机制**

## 温度机制

![温度](../screenshots/computation/temperature.png)

开启**超频**并让机器持续运行，会升高机器的温度，进而提高挡位，加速运行，提高耗电

机器停止工作后，温度**自然冷却**

| 档位   |   需要的温度 |  单批并行上限 |
|------|--------:|--------:|
| 常规   |     无要求 |     256 |
| 4 温区 | ≥ 20 °C |  16,384 |
| 6 温区 | ≥ 50 °C |  65,536 |
| 9 温区 | ≥ 80 °C | 262,144 |

## 预热系统

![预热](../screenshots/computation/preheat.png)

不想靠加工慢慢升温，可以右键超频按钮开关**预热系统**，持续消耗电能，维持机器处于高温区

## 冷却系统

温度达到 100 °C 会过热停机，甚至需要**凛冰溶液**强制冷却，所以长时间满负载工作时需要主动冷却

- 在主机界面打开**主动冷却**后，机器会持续消耗冷却液以降温，直至最低温度
- 缺少冷却液或输出仓已满时，主动冷却不生效
- 使用有副产物的冷却液时，需及时导出输出仓的废液

| 冷却液  |   每秒降温 | 副产物                   |
|------|-------:|-----------------------|
| 水    | 0.1 °C | 装有 Mekanism 时产生蒸汽，否则无 |
| 液态钠  | 0.3 °C | 过热钠（Mekanism）         |
| 凛冰溶液 | 0.6 °C | 无                     |

冷却液越强，降温越快，但也可能把温度压制过低，降低运行速度

## 智能冷却控制器

<ItemLink id="neoecoae:large_integrated_working_station_smart_cooling_module" />可以自动调整机器的温度，使机器恒定工作在某一温区

<Row>
<GameScene interactive={true} zoom="3">
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="1" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="1" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:smart_cooling="true" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_output_hatch" p:formed="true" x="0" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_interface" p:formed="true" x="1" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_input_hatch" p:formed="true" x="2" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_smart_cooling_module" p:formed="true" p:facing="south" x="1" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="1"></Block>
  <IsometricCamera yaw="45" pitch="30" />
  <BlockAnnotation x="1" y="1" z="1" color="#66bb6a" />
</GameScene>
![冷却控制器](../screenshots/computation/cool_control.png)
</Row>

- **恒温控制**：温度过低时，开始消耗**电量**自动加热；温度过高时，消耗**冷却液**自动冷却
- **自动调用 ME 网络中的冷却液**：从 JEI/EMI 拖入流体，在**冷却液缓存**区的标记槽指定冷却液

> 面板不带玩家背包；可先在主手持有流体容器，再打开模块并右键标记槽

---

# 常见问题

| 现象             | 原因与处理                                                      |
|----------------|------------------------------------------------------------|
| 放好方块但没有成型      | 检查结构是否正确，或改用自动搭建                                           |
| 开了超频仍只有 256 并行 | 温度还没到 20 °C；让机器持续运行，或右键超频按钮预热                              |
| 降温后任务只用 256 并行 | 开启超频使温度升回原档位门槛后自动恢复                                        |
| 开着冷却温度仍在上升     | 产热大于冷却；换更强的冷却液，或检查液量与输出仓                                   |
| 换了凛冰后温度一直降、掉档  | 冷却超过产热；改用较弱的冷却液，或使用智能冷却控制器                                 |
| 任务提示升级卡不匹配     | 在工作站主机装入该配方支持的升级卡；若 ME 网络读不到样板，检查结构是否成型以及样板的材料、产物和批量是否匹配配方 |
| 过热恢复进度不增长或归零   | 确认输入的是恢复用冷却液（默认凛冰溶液），主动冷却开启，输出仓畅通，期间不要中断或重载                          |

> 一切温度问题都可以通过安装<ItemLink id="neoecoae:large_integrated_working_station_smart_cooling_module" />解决

---

## 温度难度：MEDIUM、EASY 与 NONE

> 这些东西比较深邃

服务器配置 `largeWorkstationThermalDifficulty` 决定温度机制的难度，可选 `NONE` / `EASY` / `MEDIUM`，默认 **MEDIUM**，修改后重新进入世界或重启服务器。`NONE` 关闭整个温度机制，见下一节。上文和下文的升温、冷却、过热与智能冷却数值均为 **EASY** 规则；MEDIUM 在此基础上有以下差别：

|      | EASY                                | MEDIUM（默认）                                                                      |
|------|-------------------------------------|---------------------------------------------------------------------------------|
| 过热停机 | 373.15 K（100 °C）                    | **398.15 K（125 °C）**                                                            |
| 主动冷却 | 固定速率：水 / 钠 / 凛冰每秒 0.1 / 0.3 / 0.6 K | 随温度变化：每秒降温 = 固定速率 × (温度 − 273.15) / 85，在 358.15 K 时与 EASY 相同，越热降得越快             |
| 过热惩罚 | 无                                   | 超过 **358.15 K（85 °C）** 进入过热区                                                    |
| 智能冷却 | 固定 100000 AE/t，至少 300 mB/t          | 按实际带走的热量计费，见下文                                                                  |
| 加工产热 | 有加工就按满负载产热，与份数无关                    | **按份数线性计算**：负载 = 本 tick 加工份数 ÷ 291,271，最多 100%；9 档塞满 262,144 份时为 90%，256 份几乎不发热 |

**过热区。** 温度从 358.15 K 升向 398.15 K 时，三项惩罚逐步加重：

- **耗电**：配方的 AE 与 FE 消耗乘以 `e^(7413 × (1/358.15 − 1/温度))`。100 °C 时约 ×2.3，109 °C 时约 ×3.7，125 °C 时为 ×8。FE 部分按原账本算出后乘以倍率并向上取整。
- **速度**：线性降低，到停机线时只剩 40%；被跳过的 tick 既不推进也不产生加工热。
- **并行上限**：按耗电倍率的 −2/3 次方降低（`并行 = 耗电倍率^(−2/3)`），每 5% 一档；刚过 85 °C 时掉得最快，越往后越平，停机线时为 25%，即 9 档 262,144 降到 65,536，运行中实际最低 30%。只影响新接的单和补批，正在加工的批次不会缩小。

过热区内的加工产热还带有随温度起伏的波动，它只影响温度变化，不影响耗电。配合越热降得越快的冷却，手动控温时温度会停在不同的平衡点上，同样的负载与冷却液，从不同温度出发可能稳定在完全不同的位置，偶尔越过某个温度后会被推向更高的平衡点甚至停机。主机温度卡片会显示当前的耗电倍率、速度与并行比例。

**MEDIUM 的智能冷却。** 恒温或加热时不消耗冷却液；需要降温时，冷却液用量为 `300 × 需要带走的热量 ÷ 当前温度下每 100 mB 的冷却量`，目标越接近 273.15 K、负载越高，用量越大；运行电费为 `100000 AE × (冷却液用量 ÷ 300)²`。模块加热按手动预热的价格计费。目标设在过热区内时，配方照样按过热区规则受罚。

## 关闭温度机制：冷却液模式

将 `largeWorkstationThermalDifficulty` 设为 `NONE` 并重新进入世界或重启服务器后，工作站改用**冷却液模式**：不需要升温，也不会过热，并行上限直接由冷却液等级决定。

| 冷却液                |  单批并行上限 |
|--------------------|--------:|
| 无冷却液，或未同时开启超频与主动冷却 |     256 |
| 水                  |  16,384 |
| 钠                  |  65,536 |
| 凛冰溶液               | 262,144 |

需要**超频**与**主动冷却**同时开启。超频批次每实际推进一个加工 tick 消耗 100 mB 冷却液（智能冷却控制器为 300 mB），空闲、缺电和暂停时不消耗。冷却液不足、等级低于批次要求或副产物堵塞时暂停，材料和进度保留。高等级冷却液可以维持低档位的批次。

切换模式不会丢弃已有批次。关闭期间保存的温度与过热状态仍会保留，重新开启温度机制后恢复检查，已过热的机器仍需完成过热恢复。

## 加工时间与能源

- **加工时间。** 当前新接收批次统一按 **1 tick** 实际加工，并行数量决定同时处理的份数，每份配方总费用不变。JEI / EMI 仍显示来源配方换算后的时间作为参考，不代表当前工作站的实际耗时；来源时间的 200 tick 上限及各联动的时间基准不再限制新批次的加工速度。翻倍样板同比增加材料与费用，新批次仍按 1 tick 加工。等待输出不再扣加工能量；缺能量或冷却条件时保留进度。更新前已经接收的旧任务保留原来的加工时间、费用与已付进度，不在任务中途重新定价。
- **供能优先级。** 界面左侧按钮在“AE 优先、FE 补足”和“FE 优先、AE 补足”间切换。AE 来自 ME 电网；FE 可由顶部四个接口直接输入，或在安装 Applied Flux 时从 ME 库存提取。缺口按 AE2 当前换算设置补足，开关不会修改已接订单的价格或已付进度。
- **高级 AE 反应仓**可按所选优先级使用 AE 或 FE；有两项独立能量成本的配方仍需支付两项合计。
- 预热和智能调温也使用同一供能优先级；闪电等额外资源不能用能量代替。

JEI / EMI 配方下方显示耗能、加工时间和额外需要；装有 Applied Flux 时 FE 配方显示 FE，否则显示等价 AE。

## 管理指令与自定义冷却液

管理员用 `/neoecoae workstation` 查看当前设置。在后面加 `temperature none`、`temperature easy` 或 `temperature medium` 切换温控难度。用 `ignore_upgrade_cards true` 忽略升级卡限制，`ignore_upgrade_cards false` 恢复限制。指令保存成功后立即生效，手动修改配置后请重新进入世界或重启服务器。

冷却配方可指定 `workstation_cooling_rate`（每刻循环 100 mB 时的基础降温速率，单位 K/s）和 `workstation_parallelism`（NONE 模式下开启超频和主动冷却时的单批并行上限）。未填写时按等级插值。恢复用冷却液由 `#neoecoae:workstation_recovery_coolants` 流体标签指定，需要有效冷却配方并连续冷却 15 秒。
