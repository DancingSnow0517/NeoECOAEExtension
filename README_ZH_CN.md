<p align="center"><img src="/images/logo.png" alt="Logo"></p>
<h1 align="center">Neo ECO AE Extension</h1>
<p align="center">ECO AE Extension for modern Minecraft versions NeoForge (1.21.1+).</p>
<h1 align="center">

[English](/README.md) | 简体中文 | [繁體中文](/README_ZH_HK.md) | [文言文](/README_LZH.md)

</h1>

## 概述

API 文档：[简体中文](docs/API_ZH_CN.md) · [English](docs/API.md)。

Neo Eco AE Extension 是 [Eco AE Extension](https://github.com/sddsd2332/NovaEngineering-ECOAEExtension)的高版本移植, 添加了来自[新星工程：世界](https://www.mcmod.cn/modpack/784.html)中的 MMCE 多方块结构。在获得原作者授权的前提下，本项目以 GNU 通用公共许可证第 3 版（GPLv3） 发布。

## Neo Eco AE Extension提供了什么?

Neo Eco AE Extension为 Applied Energistics 2引入了三种大型核心组件，将合成、存储与计算拆分为三个独立的多方块结构。 每种结构均包含三个等级，每一等级都相比前一级带来显著的性能提升。

此外，本模组还提供了一系列高性能组件，大幅提升自动化系统的易用性与操作舒适度，让你的自动化之旅如同呼吸一般简单。 ~~核电，轻而易举啊~~

AE2LT 的一次性外层神秘盘、`infinite_storage_cell` 大容量存储盘，以及 ExtendedAE Plus 的 BigInteger 存储盘仍按有限库存处理。无限来源不等于无限大小的单次网络调用：AE2 提取接口仍使用 `long`，超出该范围的需求由 ECO 的精确订单库存与分批提取处理；实际提交及提取仍经过 ME 网络。

## 26.1.2 的联动范围

| 类型 | 本分支的处理 |
| --- | --- |
| 核心 | 使用 26.1.2 的 AE2、LDLib2；规划算法库 Computatio 随 ECO 打包，不是另需安装的联动 Mod。 |
| 配方与界面 | JEI 支持工作站任务配方跳转；REI 保留过滤槽拖入；Jade 显示工作站状态。安装 Cloth Config 时才提供对应配置页，未安装仍使用 NeoForge 配置。 |
| 已有目标版本的附属 | 保留 ExtendedAE、AdvancedAE、Bigger AE2、Applied Flux、Omni Cells、Applied Replicatics 和 KubeJS 等既有接入。ExtendedAE Plus 按 26.1.2 的 1.6.3 接口编译，不套用 1.21.1 的 1.6.4.2 接口。 |
| MMCR | 对照 26.1.2 **0.2.4** 的输入托管和控制器快照实现；其他版本不启用这两个适配器。 |
| 未启用 | AE2LT 的 26.1.2 Alpha 没有时轮 CPU 或雷霆规划器所需接口。Thunderbolt Core、AE2 Pattern Disk、EMI、MEGA Cells、Mekanism / Applied Mekanistics、Applied Create、Applied Botanics、Ars Énergistique、Replication AE2 Bridge 等不使用 1.21.1 JAR 充当运行依赖。OmniSequence: Transfinite 的专用发配已移除；它与受支持的 Omni Cells 不是同一 Mod。 |

## 重要提示

Neo Eco AE Extension与Eco AE Extension之间仅存在经授权的移植关系，两者在项目层面不存在任何直接的隶属关系或依赖关系。
两个项目均由不同的开发团队独立维护与开发。

请不要将有关Neo Eco AE Extension的问题、Bug报告或技术支持请求提交至Eco AE Extension项目，否则相关问题将无法得到有效处理，并可能对Eco AE Extension团队的维护与开发工作造成不必要的干扰。

项目维护与开发信息:   
Eco AE Extension由**Hikari_Nova**领导开发   
Neo Eco AE Extension由**DancingSnow0517**领导开发
