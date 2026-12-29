# 与 1.21.1 主线的对齐：1.20.1

## 2026-12-29 可选存储联动

以下两个模组均未找到 Forge 1.20.1 发布版。本版已移除对应的存储矩阵、外壳和配方。

- Data Energistics 涉及普通和 MEGA 数据矩阵。
- Applied Experienced 涉及普通、MEGA、Bigger AE2 量子和数字奇点经验矩阵。

下文保留此前的移植记录。

## 2026-12-12：冷却、水晶修复和闪电工作站

- Mekanism 加载时，100 mB 水产 100 mB 蒸汽，100 mB 钠产 100 mB 过热钠；未加载时水冷无副产物。
- ExtendedAE 1.4.21 的水晶修复器使用硬编码逻辑。盈能水晶块 → 损坏 → 开裂 → 有瑕三次升级分别为 80%、80%、5%，每次尝试完成消耗一颗盈能水晶；原有赛特斯石英路径保留。
- 闪电科技模块按 4 HV = 1 EHV 结算实际提取的闪电，取消只退已扣的实物。借用反应仓配方按 AE2LT 原目录筛选，保留材料匹配、FE 和闪电费用，不影响高级 AE 模块的原路线。

## 2026-12-12：恢复 Mekanism 制粉联动

已补回主线的 6 条粉碎机配方和 6 条富集仓配方。联动只要求 Mekanism，不需要 AppMek。铝、钨在富集仓的产量均为：1 个矿石出 2 粉、3 个粗矿出 4 粉、1 个粗矿块出 12 粉。

## 2026-12-08：21.3.1 正式版的发布增量

以 [21.3.1 正式版](https://github.com/DancingSnow0517/NeoECOAEExtension/releases/tag/21.3.1)（`ed8e6ddb6`）及 [21.3.0 → 21.3.1 差异](https://github.com/DancingSnow0517/NeoECOAEExtension/compare/21.3.0...21.3.1) 对照 Forge **20.5.11 开发版**。这是增量对齐，不是用主线替换 1.20.1 工程或更改历史移植基线。

| 联动 | Forge 1.20.1 的证据与处理 |
| --- | --- |
| [Thunderbolt Core 2.0.5](https://github.com/AE2-Lightning-Tech-Reborn/Thunderbolt-Core-Reborn/releases/tag/1.20.1-2.0.5) + [AE2LT 2.1.4](https://github.com/AE2-Lightning-Tech-Reborn/AE2-Lightning-Tech-Reborn/releases/tag/1.20.1-2.1.4) | 锁定的 Forge JAR 有 `CraftingPlanningEngines.register`、时轮池/单 CPU 及 `trySubmitJob`。两者同时安装才注册 **私有** 引擎 `neoecoae:planner`（优先级 800）；时轮使用与其他外部 CPU 相同的计划准入。物质扭曲矩阵的 `getBatchCapacity` / `pushBatch` 快速路径已存在，不再注册第二次。 |
| [ModernFix](https://modrinth.com/mod/modernfix/version/bN1zN6sT) | Forge 5.28.9 的按需模型表也会对 `replaceAll` 警告。冷却控制器与工作站现在只按已注册方块的成型状态键读写模型；正常 Forge 同样适用，不需要链接 ModernFix 类。 |
| AdvancedAE / ExtendedAE / ExtendedAE Plus | Forge 已锁定 `1.3.6` / `1.4.21`（`expatternprovider`）/ `1.6.3`。保留 AdvancedAE 的 CPU 准入，Plus 超级装配矩阵和 AE2LT 矩阵共用现有的单份输入核验；不引入主线专有模块。 |
| JEI / EMI、Jade / Cloth Config | 保留 Forge 的已有入口：工作站任务按实际配方 ID 响应 JEI 键位；两种配方查看器保留冷却结构预览；温度提示及配置沿用现有集成。没有把它们改成必装。 |
| [MMCR Refoxed](https://modrinth.com/mod/modular-machinery-community-refoxed/versions) | 主线适配的是 `0.2.1` 的 `cn.howxu.mmcr` 托管输入和控制器进度。官方版本表未列 Forge 1.20.1；不引入其类、Mixin 或依赖。名称相近的 Community Edition Reborn 不是同一 API。 |
| [AE2 Pattern Disk](https://modrinth.com/mod/ae2-pattern-disk/versions)、[Applied Generators](https://modrinth.com/mod/applied-generators/versions) | 两个项目的官方版本表都未列 Forge 1.20.1。不添加样板盘矩阵、对应注入或发电工作站卡，也不为未注册物品生成资源。 |
| [Replication AE2 Bridge](https://modrinth.com/mod/replication-ae2-bridge/version/toLttViz) | 有 Forge 版，但 `2.1.0.0.3` 的 `MatterItemsStorage` 使用 `AEItemKey` 表示物质，不提供主线专盘要查的 `rep_ae2_bridge:matter` 键类型。不要添加 `eco_rep_matter_cell_*` 或与另一模组 Applied Replicatics 的 `apprep:m` 混用。 |
| [OmniSequence: Transfinite](https://github.com/AyaYumi/OmniSequence-Transfinite/tree/1.20.1-forge) | 有 Forge 分支。此发布**移除**的是 ECO 对 Omni 私有刷出入口和版本下限的依赖，不是移除通用扩展 API。Forge 保留 `registerPostAccounting` → CPU 结算后回调，不新增 Omni 专用调用。 |
| 其他可选存储、工作站资源 | 保留 Forge 已有条件注册和配方 ID。数据/魔力矩阵和已有工作站卡的模型、配方不再依赖生成时安装对应 Mod。Data Energistics 原有条件存储资源不等于主线的工作站模块；本次不新增模块类型。 |

**天枢的发布限制：注册不等于可选。** Thunderbolt 仅允许提供节点选择自己声明的私有算法。Forge AE2LT 2.1.4 的控制器用单算法构造器，端口只提供 `ThunderboltV2PlanningEngine.ID`，因此安装这两个正式包也不会在天枢菜单里看到 ECO。AE2LT 的 [Forge 提交 d833e634](https://github.com/AE2-Lightning-Tech-Reborn/AE2-Lightning-Tech-Reborn/commit/d833e634) 才把 ECO 加入天枢提供列表并同步端口选择；核对时该改动不在已发布的 2.1.4 JAR 中。本次不把 ECO 强行注册成公共算法，不修改第三方 JAR。此限制与时轮接受普通 ECO DAG、矩阵批量发配是三条不同的路径。

通用修复还包括按已成型线程核心数判断算力集群是否满长，以及从 AE2 终端进入 ECO 状态页时不发送中间关屏包。工作区已有的单路线与有序样板规划、合成树、工作站温控、退料状态和附属 API 沿用本版实现。

**本次验证：**

- Java 17 离线 `build` 和重混淆打包通过。正式 JAR 中的 13 个模型和 14 个带 Forge 加载条件的配方均保留原资源 ID、内容一致且没有重复条目；未新增必装依赖。
- `runData` 使用隔离的运行、构建及生成目录。默认 `datagen`（无 AE2LT）和 `combined`（含 AE2LT / Thunderbolt）均通过，两边核对的 64 个英文名称一致。单独 `lightning` 配置不能用于全量数据生成：现有 `EAERecipes.init` 需要 ExtendedAE 的 `CircuitCutterRecipeBuilder`。这是数据生成的依赖，不是游戏启动结果。
- `combined` 仍能看到已发布 AE2LT 尝试查找旧可选 Mixin 目标 `NELightningTransformEvents` 的警告；不据此宣称 AE2LT 的历史反向联动均已验证。
- 未启动客户端或专服，未在存档中验证时轮提交与拒绝、ModernFix 开启按需烘焙时的模型、终端往返光标或实际成型长度。

## 历史调查（2026-11-11，不作为当前缺口清单）

本文件记录 Forge 1.20.1 版相对 1.21.1 主线的差异，分为特殊（不对齐）、落后（要补）、领先（主线没有）三类。主线的总表在 `NeoECOAEExtension-1.21.1/docs/ALIGNMENT_ZH_CN.md`。

- 调查日期：2026-11-11
- 本版基线：`5add91e6`（分支 `1.20.1`，20.5.7）
- 主线基线：`2e494131`
- 调查方法：文件清单、标识符计数、行数和提交标题对照。同名文件没有逐行比对，没有运行构建或游戏。
- 路径均相对于 `src/main/java/cn/dancingsnow/neoecoae/`。

**水位**：已同步到主线 11-10，只差 11-11 当天的提交。轻量合成模式（`12f0bdac`）对应主线 `ec35bf8f` 和 `7c7acbd4`，已对齐。大型工作站方块实体基本对齐，缺的三个方法见落后第 6 条。

## 特殊（不对齐）

| 项 | 位置 |
| --- | --- |
| Forge 兼容层：NBT、配方、网络、同步、菜单 | `platform/`（约 110 个文件） |
| UI 用 LDLib1 加移植的 JSON 布局运行时，主线用 LDLib2 | `platform/ui/NEUiJsonBridge.java`、`platform/ui/runtime/`、`gui/ldlib/` |
| 存储持久化用按盘 UUID 的 SavedData，主线用 `ECOStorageChunkPersistence` | `storage/persistence/ECOCellSavedData.java`、`StorageCatalogSavedData`、`Legacy2042*` |
| 物品数据用 NBT，主线用 DataComponents | `platform/nbt/NECellNbt.java`、`NEItemData.java` |
| GTCEu / GTL 联动 | `compat/gregtech/`、`mixins/compat/gregtech/`、`storage/transfer/GTLFastInfinityTransfer.java`、`recipe/profile/`、`config/RecipeProfileConfig.java` |
| KubeJS 6 的写法，主线是 Schema 写法 | `integration/kubejs/schema/` |
| Forge 渲染修补（Embeddium、区块重建） | `client/rendering/EmbeddiumFixedGeometry.java`、`mixins/minecraft/client/ChunkRebuildTaskMixin.java` |
| 工作站模型适配 Forge 图集 | `SpriteSourcesAccessor`（`f50999a3`） |
| Forge 通过 Gradle 和 JAR 的 `MixinConfigs` 注册配置 | `build.gradle` 注册配置，`mixins/ECOMixinLoadConfig.java` 集中管理注入条件 |
| 诊断探针、移植验证工具 | `client/diagnostics/`、`platform/diagnostics/`、`tools/`、`validation/`、`src/acceptance/` |

主线有 Useless Mod、OmniSequence、AE2 Pattern Disk、MekEnergistics 联动，本版没有。这些模组是否有 1.20.1 版未核实；有的话应移到落后。

## 落后（主线有，本版要补）

### 规划与执行

1. **清理冗余规划实现**（主线 `9fa1d04b`）。本版仍保留 `crafting/planner/cycle/UnsupportedCycleSolver`、`growth/SinglePatternGrowthCycleSolver`、`result/{CycleResourceLedger,OwnershipEvent,OwnershipReplayHarness,PrimitiveOwnershipState,ReferenceOwnershipLedger}`、`solve/CandidateAttemptStatus`。
2. **统一计划准入、统一规划结构快照**（主线 `ac366d29`、`1572c494`）。缺 `crafting/planner/ECOPlanningImprovements.java`、`crafting/execution/ECOCraftingPlanUpdater.java`。
3. **修复批量发配并优化供能动画**（主线 `2e494131`）。`ECOBatchAdmission` 缺 `StopReason` / `TRANSPORT_LIMIT`；`ECOProcessingPatternDispatcher`、`ECOAe2LtDirectDispatch` 比主线各少约 100 行。
4. **忽略 NBT 的处理样板与 Thunderbolt 规划桥**（主线 `c7ab9bc1`）。缺 `crafting/ECOComponentInsensitiveProcessingPattern.java`、`compat/thunderbolt/ECOThunderboltPlanningBridge.java`、`mixins/ae2/crafting/PatternDetailsComponentPolicyMixin`、`mixins/compat/thunderbolt/` 下三个 mixin。
5. **合成卡与 ME Requester 自动下单**（主线 `f3b572b8`，部分移植）。已有 `MERequesterPlanningMixin`，缺 `crafting/planner/ECOAutoCraftingPlanning`、`mixins/ae2/crafting/MultiCraftingTrackerMixin`、`crafting/execution/ECOCpuInventoryReturn`。

### 附属扩展 API

6. **扩展注册、特性、多方块、供能、工作站模块**。缺 `api/extension/{ECOAddonApi,ECOExtensionRegistry}`、`api/capability/ECOFeature`、`api/multiblock/{ECOMachineKind,ECOMultiblockDefinitions,ECOMultiblockParts,ECOMultiblockRequirement(s)}`、`api/power/{ECOPowerProfiles,ECOPowerRole}`、`api/workstation/{ECOWorkstationModules,ECOWorkstationRecipeAdapters}`。本版的 `recipe/LargeWorkstationRecipeAdapters` 是旧形态。工作站方块实体缺 `getInstalledModuleDescription`、`getInstalledModuleId`、`createAutoBuildButton`。`docs/API.md` 缺“Addon extension registration”“KubeJS large integrated workstation recipes”“Confirmation reports”三节。
7. **存储盘配置与优先级接口**（主线 `0b756492`、`2754cc6c`）。缺 `api/storage/{ECOStorageCellPriorities,IECOConfigurableCellDrive,IECOConfigurableCellHost,IECOCellWorkbenchDrive,ECOStorageChannelDisplays,INativeMEStorageRestrictedItem}`、`blocks/entity/storage/StorageCellWorkbench`、`gui/storage/StorageCellPriorityUI`、两个 `CellWorkbench*Mixin`。
8. **合成状态与 CPU 列表**。缺 `api/ECOCpuTierGlyph`（主线 `2c9f30ab`）、`api/me/menu/{ECOCpuListPage,ECOCpuListPageHost,ECOBulkMarkerMenu}`、`CpuSelectionListPagingMixin`、`client/rendering/ProviderLocationHighlight`、`compat/ae2lt/ECOAe2LtCpuStatus`（主线 `54f69e83`）。

### 存储

9. **存储缓存类**。缺 `storage/{ECOStorageListingCache,StorageChangeLog,StorageThresholdCache,StorageWatcherScope,StorageReturnBudget,DeferredCellPersistence}` 及对应 mixin。本版走的是另一套优化（`NetworkStoragePerformanceMixin`、`TerminalSnapshotCounterMixin`，`1fd8f0e1` 到 `94ff0ebe`），是否等价未核实，其中一部分可能因持久化格式不同而属于特殊。
10. **修复存储同步和持久化**（主线 `9ea8a6b4`）。可能只部分适用，需要逐段比对 `ECOStorageInfiniteRestore`、`ECOInfiniteStorageData`。

### 联动与配方

11. **Jade**。主线有 `integration/jade/`（9 个文件），本版没有；Jade 有 1.20.1 版。
12. **Data Energistics 工作站模块**。缺 `recipe/DataWorkstationRecipes` 和物品 `INTEGRATED_WORKING_STATION_MODULE_DATA_ENERGISTICS`，而本版 `mods.toml` 已声明该模组。Applied Generators 模块同样缺失，该模组是否有 1.20.1 版未核实。
13. **其他联动缺口**：`mixins/compat/fluxnetworks/ServerFluxNetworkMixin`、`mixins/compat/appbot/BotaniaForgeCapabilitiesMixin`、`integration/ae2lt/WorkstationLightningInputs`、`data/recipe/MekanismRecipes`，以及大型集成工作站的 KubeJS schema。

### 工具、测试、文档

14. **开发工具**。缺 `config/DevToolsConfig`、`dev/` 下的压测与网络分析（`/neodev keybench`、`/neodev start`），以及 16 个 `tooltip.neoecoae.dev.*` 语言键。
15. **单元测试**。`6202dc1e` 删除了 `src/test` 和 junit 依赖，只剩 `src/acceptance` 的 3 个游戏内验收入口。主线有 430 个测试文件。
16. **语言键**。`en_us` 比主线少 44 个键：除开发工具外还有 `gui.neoecoae.workstation.module*`、`gui.neoecoae.large_integrated_working_station.*`、`storage.migration.blocked.*` 等。其他语言未比较。
17. **配置键名**。主线是 `infiniteMigrationKeysPerTick`，本版是 `infiniteMigrationMaxKeysPerTick`。改名时要兼容旧键。
18. **指南**。缺 `guidebook/neoecoae_intro/multiblock_builder.md` 及中文页；本版用结构终端流程（见领先），是否补这一页取决于两种做法的取舍。

## 领先（本版有，主线没有）

| 项 | 位置 | 备注 |
| --- | --- | --- |
| 结构终端物品与建造预览服务 | `items/StructureTerminalItem.java`、`multiblock/StructureTerminal*`、`multiblock/preview/` | 主线用 `MultiblockBuilderUI`，需要定哪个为准 |
| 合成状态暂停、强制开始、CPU 控制 | `api/ECOCraftingStatusSuspension.java`、`api/me/menu/ECOCraftingCpuControl.java`、`CraftingStatusSuspensionMixin`、`CraftConfirmForceStartMixin` | 只按文件名确认 |
| 存储盘拆解、ExtendedAE 电路切片机配方适配 | `recipe/StorageCellDisassemblyRecipe.java`、`recipe/LargeWorkstationRecipeAdapters.java` | |
| 删除旧版 LE4/6/9 大宗物品矩阵 | `c0ddb0b1` | 主线仍有 `ECO_BULK_ITEM_CELL_16M/64M/256M` |
| Mekanism 牛奶灌注联动、隐藏彩蛋配方 | `integration/mekanism/MilkInfusion*`、`integration/xei/HiddenEasterEggRecipes.java` | |
| 网络增量传输与提交反馈 | `network/{StateDelta,BoundedData,CraftSubmissionPacketFeedback}.java` | 只按文件名确认 |
| 工作站样板接口的界面美术与按钮 | `client/gui/widget/WorkstationInterface*`、`client/gui/workstation/WorkstationInterfaceArtwork` | 可能只是 LDLib1 的替代实现 |
| 精确数量与 GTL 规划的说明文档 | `docs/EXACT_QUANTITY_ARITHMETIC_ZH_CN.md` 等 | |

## 未核实

- 规划、执行、存储、界面下的同名文件没有逐行比对，可能还有未发现的行为差异。
- 语言只比较了 `en_us`；指南只比较了文件路径；`src/generated` 的 datagen 产物没有比较。
- CHANGELOG 未发布段没有逐条对照。
- `build.gradle` 的依赖没有完整比对。
