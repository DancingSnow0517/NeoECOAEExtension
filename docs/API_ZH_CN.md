# NeoECOAE API 接入指南

[English](API.md) · [项目介绍](../README_ZH_CN.md) · [源码接口](../src/main/java/cn/dancingsnow/neoecoae/api)

本文面向附属模组作者，适用于当前 **Minecraft 1.21.1 / NeoForge / Java 21** 分支。模组版本以 [gradle.properties](../gradle.properties) 的 `mod_version` 为准，依赖和发布配置以 [build.gradle](../build.gradle) 为准。请使用与目标 JAR 同一修订的文档。

## 接入与兼容边界

API 随完整模组 JAR 分发，没有独立的 `-api` 产物。构建配置的 Maven 发布目标为本地 `repo/`，没有声明公共 Maven 服务。以下配置用于已经配置 NeoForge、AE2 和 Java 21 的附属项目；示例版本必须替换为实际测试的版本：

```groovy
dependencies {
    compileOnly files("libs/neoecoae-21.2.11.jar")
    localRuntime files("libs/neoecoae-21.2.11.jar")
}
```

`localRuntime` 用于 ModDevGradle 开发运行；已通过其他方式安装时省略。不要把完整 NeoECOAE 再打包进附属 JAR。在附属的 `neoforge.mods.toml` 中声明依赖：

```toml
[[dependencies.examplemod]]
modId = "neoecoae"
type = "required"
versionRange = "[21.2.11]"
ordering = "AFTER"
side = "BOTH"
```

替换 `examplemod` 与版本范围。可选接入使用 `type = "optional"`，并在确认模组存在后才加载引用 ECO 类型的兼容类。可选依赖声明本身不隔离 Java 类链接。许可证见 [LICENSE](../LICENSE)。

[ECOAddonApi](../src/main/java/cn/dancingsnow/neoecoae/api/extension/ECOAddonApi.java) 的 `VERSION` 当前为 1，`supports(feature)` 仅查询下文列出的附属扩展能力，不是整个合成 API 的版本探针。这些扩展契约在同一 Minecraft/加载器分支的同一 API 大版本内保留已有签名，通过重载/default 方法增加能力；跨 Minecraft 版本不能交换 JAR。其他 `public` 类不自动获得这一兼容承诺。

[ECOPlanningService](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOPlanningService.java) 是本文使用的公开规划入口，但位于实现包，应固定模组版本。求解器、Worker、CPU 内部状态和存档引擎不作为附属扩展入口。已弃用的 `api.me.ECOCraftingCPU`、`ECOCraftingCPULogic`、`ExecutingCraftingJob` 仅保留已有二进制/Mixin 目标，新接入不要创建或继承这些类型。

## 入口索引

| 需求 | 入口 |
| --- | --- |
| 规划、网络选项 | [ECOPlanningService](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOPlanningService.java)、[ECOPlannerRequester](../src/main/java/cn/dancingsnow/neoecoae/api/me/planning/ECOPlannerRequester.java)、[ECOCraftingNetworkSettings](../src/main/java/cn/dancingsnow/neoecoae/api/me/network/ECOCraftingNetworkSettings.java) |
| 精确父订单 | [ECOBigOrderRequest](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderRequest.java)、[ECOBigOrderAdmission](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderAdmission.java) |
| 任务事件、附件、暂停策略 | [ECOCraftingLifecycle](../src/main/java/cn/dancingsnow/neoecoae/api/me/lifecycle/ECOCraftingLifecycle.java)、[ECOCraftingJobAttachmentRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/attachment/ECOCraftingJobAttachmentRegistry.java)、[ECOCraftingDispatchPolicyRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/dispatch/ECOCraftingDispatchPolicyRegistry.java) |
| 普通并行、FastPath | [ECOParallelCraftingProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOParallelCraftingProvider.java)、[ECOFastPathDispatchProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOFastPathDispatchProvider.java)、[ECOFastPathFacade](../src/main/java/cn/dancingsnow/neoecoae/api/me/ECOFastPathFacade.java) |
| 产物、虚拟完成、进度 | [ECOCraftingOutputClaimSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputClaimSink.java)、[ECOVirtualCraftingCompletionSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/completion/ECOVirtualCraftingCompletionSink.java)、[ECOCraftingProgressView](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressView.java) |
| 样板语义、执行授权、导入 | [ECOPatternSemanticsRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOPatternSemanticsRegistry.java)、[ECOExecutionOptimizationRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOExecutionOptimizationRegistry.java)、[IECOPatternStorageService](../src/main/java/cn/dancingsnow/neoecoae/api/IECOPatternStorageService.java) |
| 存储盘、槽位、精确插入 | [ECOStorageCells](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageCells.java)、[ICellHost](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ICellHost.java)、[ECOBigIntegerStorage](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOBigIntegerStorage.java) |
| 档位、结构、工作站 | [附属扩展注册](#附属扩展注册) |
| 主机面板外观 | [IECOTier](../src/main/java/cn/dancingsnow/neoecoae/api/IECOTier.java)、[IHostPanelTextureProvider](../src/main/java/cn/dancingsnow/neoecoae/api/IHostPanelTextureProvider.java)；见[面板与模型](#面板与模型) |

## 合成流体仓

[ECOFluidInputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidInputHatchBlockEntity.java) 与 [ECOFluidOutputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidOutputHatchBlockEntity.java) 提供稳定的 `public FluidTank getFluidTankHandler()`。新附属用该方法接入面板或流体处理器；在同一 Minecraft/加载器分支中保留此方法的名称、参数和返回类型。输入仓另提供 `public long getStoredFluidAmount()`，以 mB 返回精确存量；普通处理器的 int 数量视图在 `Integer.MAX_VALUE` 饱和，不能据此覆盖精确存量。

修复 #143 后，输入仓同时保留 21.2.10 的 `tank: FluidTank` 与 21.2.11 的 `tank: LongFluidTank` 字节码读取入口，二者引用同一个储罐。旧描述符由兼容父类提供，不是附属继承入口。字段仅用于兼容已有二进制；读取后可按处理器规则操作储罐，不支持直接替换任一字段引用。新增 getter 本身不能修复旧 JAR，因此两个字段入口会继续保留。输出仓的旧 `tank: FluidTank` 字段也保留。

处理器访问与数量读取遵循下文的服务器线程、模拟/执行和实际接收量规则。输出仓对外注册的流体能力仍为只允许抽取；第三方模组查询能力时应使用 NeoForge capability，而非用 getter 绕过该限制。

## 线程、注册与资源所有权

JEI 多方块转移处理器使用 `IRecipeTransferContext`，仅在客户端且 JEI 存在时加载。实际样板编码完成或失败后回传转移结果，预检不发送完成通知。JEI 19.70.0.467 仍要求声明六参数 `transferRecipe`，但处理器不接受此入口的调用。

规划入口先读取库存快照，因此在所属服务器线程调用。提交、供应器接收、存储变更和产物认领也在服务器线程执行。调用方在开始计算和提交前检查玩家/机器的网络访问权限；底层接口不代替鉴权。

规划返回 `Future`：后续 tick 检查 `isDone()`，完成后才 `get()`，消费前清除持有的请求引用，确保只提交一次。菜单关闭、机器移除或网络失效时取消请求。处理取消、`ExecutionException`、中断与执行器队列满时的 `RejectedExecutionException`；不要在 tick 中阻塞等待。

注册通常在初始化阶段完成一次，跨世界保留。需要撤销的监听器/策略保留原实例，注册项使用附属自己的稳定 ID。描述与探测回调只读；样板语义回调可在规划线程执行，不读写世界或移动资源。客户端模型注册在模型烘焙前完成，公共入口不能提前加载客户端专用类。

所有数量采用对应 AEKey 的计量单位。模拟不改变物资；实际操作按返回的已接收量移交所有权。保留拒收部分，不能根据请求量、预览量或进度显示直接扣减物资。

## 规划与提交

以下示例展示明确选择 ECO、验证结果和提交精确父订单的调用边界。调用方负责权限、请求生命周期与 CPU 选择。

```java
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.*;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderRequest;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ECOPlanningService;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.PlanningStatus;
import net.minecraft.server.level.ServerLevel;

import java.math.BigInteger;
import java.util.Objects;
import java.util.concurrent.Future;

public final class EcoApiExample {
    public static Future<ICraftingPlan> begin(ServerLevel level, IGrid grid,
                                              IActionSource source, AEKey goal, long amount) {
        if (!level.getServer().isSameThread()) {
            throw new IllegalStateException("Server thread required");
        }
        if (amount <= 0) throw new IllegalArgumentException("Positive amount required");
        var settings = ECOCraftingNetworkSettings.of(grid);
        if (settings == null || !settings.neoecoae$isFastPlannerEnabled()
                || !settings.neoecoae$hasComputationHost(source)) {
            throw new IllegalStateException("No eligible ECO computation host");
        }
        return ECOPlanningService.begin(level, grid, source, goal, amount,
                CalculationStrategy.REPORT_MISSING_ITEMS, ECOPlannerOptions.from(settings));
    }

    // Call once on the server thread after the Future completes and access is rechecked.
    public static ICraftingSubmitResult submit(IGrid grid, IActionSource source,
                                               ICraftingRequester requester, ICraftingCPU target, ICraftingPlan plan) {
        var result = plan instanceof ECOCraftingPlanDiagnostics bridge
                ? bridge.neoecoae$getPlanningResult() : null;
        if (result == null) result = ECOPlanningResultRegistry.find(plan);
        if (result == null || plan.simulation() || result.status() != PlanningStatus.SUCCESS) {
            throw new IllegalArgumentException("An executable ECO plan is required");
        }
        var contract = ECOPlanningResultRegistry.resolveContract(plan, result);
        if (contract == null || !contract.executable()) {
            throw new IllegalArgumentException("Missing execution contract");
        }
        return ECOPlanningResultRegistry.withSubmissionAlias(plan, result,
                () -> grid.getCraftingService().submitJob(plan, requester, target, false, source));
    }

    // ecoTarget must be an eligible ECO CPU or its idle ECO placeholder.
    public static ICraftingSubmitResult submitBigOrder(IGrid grid, IActionSource source,
                                                       ICraftingRequester requester, ICraftingCPU ecoTarget, AEKey goal,
                                                       BigInteger amount, ECOPlannerOptions options) {
        Objects.requireNonNull(ecoTarget, "Select an ECO CPU");
        return new ECOBigOrderRequest(goal, amount, false, options).submit(
                carrier -> grid.getCraftingService().submitJob(
                        carrier, requester, ecoTarget, false, source));
    }
}
```

`begin` 返回后，在服务器 tick 消费完成的 Future，再调用 `submit`，并检查 `ICraftingSubmitResult.successful()`。快照后库存、容量和网络拓扑仍可能改变。普通提交的 `target == null` 允许服务选择 CPU，`requester == null` 表示独立任务。

直接调用 `ECOPlanningService.begin` 不经过 AE2 的服务入口。若要保留 AE2 服务链，使用 `new ECOPlannerRequester(originalRequester, options)` 包装 `ICraftingSimulationRequester`，再调用 `beginCraftingCalculation`。其他规划器提前返回的 Future 不会被 ECO 取消或替换；未标记的第三方请求不会仅因网络开关开启就全部改用 ECO。

内置兼容入口为 AE2 合成卡（包括复用 `MultiCraftingTracker` 的附属）和 ME Requester 自动订单显式选择 ECO 规划：请求节点须在线、启用快速规划，且存在接受该动作来源的 ECO 运算主机。循环、替代和模糊选项使用下单时的网络设置；不满足条件时保留原计算入口。

| 选项 | 约定 |
| --- | --- |
| `cyclePlanningEnabled` | 允许不可避开的循环组件进入求解 |
| `ignorePatternSubstitutions` | 兼容旧 API 名称的默认规划开关，默认开启；true 对应无额外标记的默认规划，false 对应界面的深度规划模式；每种材料固定一个样板，不回溯路线、不计替代；明确一对一原样返还的编码输入只保留周转量，不复用状态已变或无法逐槽确认的返还；计入实际副产物，仅从已选样板补全一次副产物生产路线，非循环材料最多补算一次。开启循环时使用固定路线的循环求解，关闭时须由捕获库存和经验证的产物分配闭合。已标记加工输入按物品 ID 匹配，不切换完整规划 |
| `fuzzyPlanningItemIds` | 对指定物品忽略组件规划，实际输入仍须通过样板校验 |
| `planningLogEnabled` | 旧兼容字段；日志由全局 Calculating 调试配置控制 |

`ECOPlannerOptions.from(settings)` 捕获当前选项；`from(null)` 开启轻量合成、关闭循环规划，模糊集合为空。共享网络设置的修改仍须鉴权。使用带动作来源的 `neoecoae$hasComputationHost(source)` 检查玩家/自动任务资格。

`REPORT_MISSING_ITEMS` 保留原请求及完整缺料报告；`CRAFT_LESS` 可能返回较小数量，读取 `plan.finalOutput().amount()`。非空计划可能只是模拟报告，不能直接提交。通过 [ECOCraftingPlanDiagnostics](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOCraftingPlanDiagnostics.java) 或 [ECOPlanningResultRegistry.find](../src/main/java/cn/dancingsnow/neoecoae/api/me/planning/ECOPlanningResultRegistry.java) 读取状态、`exactMissingItems()`、`theoreticalBytes()` 与 `trace().diagnostics()`；提交前检查 `resolveContract(...).executable()`。不假定每份计划都有阶段 `executionPlan()`。

`withSubmissionAlias` 只在同步提交回调期间绑定元数据；保持同一计划的执行身份，不复制或缩放任务向量来复用元数据。该注册表有容量与有效期限制，不用于持久化。

`ECOPlanningService.begin` 仍返回 `Future<ICraftingPlan>`。候选方案保留在请求内部，有限优化结束后只完成一次；已返回的确认结果不会被后台候选替换。附属继续通过 Future 的完成与取消合同管理请求。

精确材料与配方次数使用 [PlannerAmount](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/amount/PlannerAmount.java)：小数量使用 long，中间层使用带独立符号的 U128 幅值，超出 128 位后自动使用 BigInteger。U128 的有限范围为 `0` 至 `2^128-1`，不代表无限供应，也不是精确订单的总量上限。读取 `exactUsedItems()`、`exactEmittedItems()`、`exactMissingItems()` 与 `exactPatternTimes()`，需要 BigInteger 时调用 `toBigInteger()`；不得用 AE2 的有界 long 投影覆盖精确账本。

### 确认菜单报告

附属可将已经算出的计划交给 `ECOCraftingGraphPlan`。目标数量、库存、缺料和样板执行次数使用 `BigInteger`；每个 `Step` 的输入、输出为**单次执行**的数量。`snapshot()` 只构建只读展示快照，不执行规划、预留或提交。客户端可调用 `ECOCraftingGraphClient.open(parent, snapshot, plannerLabel)` 打开 ECO 合成树并设置首页的来源标签；快照不可展示时返回 `false`，调用方应保留自己的后备入口。独立界面由调用方负责传输快照；内置 Thunderbolt 确认页兼容复用 ECO 的版本化报告同步。

[ECOCraftConfirmMenuMode](../src/main/java/cn/dancingsnow/neoecoae/api/me/menu/ECOCraftConfirmMenuMode.java) 区分材料就绪 `neoecoae$diagnosticsReady()` 与图就绪 `neoecoae$graphReady()`。`neoecoae$hasByteEstimate()` 表示已有字节估算，`neoecoae$hasCompleteByteEstimate()` 才表示完整估算。自定义界面按对应就绪状态启用操作，不把部分估算显示为完整成本。

材料与图属于同一个 `neoecoae$getDisplayedPlanRevision()`。材料阶段由 `neoecoae$setMaterialReport(version, report, cycles)` 接收，完整图由 `neoecoae$setDiagnostics(version, graph, cycles)` 接收。提交前使用 `neoecoae$lockDisplayedPlan(revision)` 核对已显示的版本。拒绝时可通过 `neoecoae$getPlanRejection()` 获取重新规划或重新确认的提示翻译键。负版本号仅用于原生计划。`neoecoae$getReportSyncFailure()` 的 1、2 分别表示材料、图同步失败。

[CraftingGraphSnapshot](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/report/snapshot/CraftingGraphSnapshot.java) 的 `materialReport()` 只提供材料阶段的数据。完整图中 `CycleGroup.recursion()` 提供初始库存和有界的精确检查点；`RecursionLayer` 的投入、库存和配方次数均使用 PlannerAmount，`folded` 表示折叠了重复步骤。`Recursion.complete()` 也可描述补足缺料后的条件执行过程，不代替提交合同的可执行判定。报告线协议现为 7，服务器与客户端必须使用匹配协议。

服务端分多个 tick 序列化菜单报告字段，只有大页生成后独立的字节数组在后台压缩。传输结束前，不要修改已提交的图和循环列表。客户端仍按完整版本接收结果；请使用就绪标志，不要假设报告在下一个 tick 就已到达。

### 精确父订单

`ECOBigOrderRequest` 接受正 `BigInteger`，当前上限为 1024 位十进制数字。使用上例的 `submitBigOrder`，显式目标必须是合格 ECO CPU 或网络公布的空闲 ECO 占位 CPU。普通 AE2 CPU 不解释父订单载体。

`request.submit(callback)` 在同步回调中把请求绑定到同一个载体对象。不能另取 `carrier()` 延后提交、复制载体或异步调用回调。载体的 long 数量是受限视图，不是精确总量。`fromPlanningResult` 从 long 计划投影读取数量，超 long 总量必须直接构造请求。

`ECOBigOrderAdmission.allows` 接收的 `PlanningStatus` 和 `ECOPlanningResult` 是规划器实现类型，直接调用这些重载时请固定模组版本。使用明确的目标和精确数量构造并提交 `ECOBigOrderRequest` 不需要这两个类型。

父订单按新库存规划有界子段。[ECOBigOrderPlanner.begin](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOBigOrderPlanner.java) 仅探测单个子段，不自行创建父订单。[ECOBigOrderAdmission.allows](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderAdmission.java) 检查诊断与强制模式准入；强制模式不生成材料，也不接受未知/不支持的路线。通过 `ECOCraftingProgressView.bigOrder()` 读取父订单状态与精确进度。

确认菜单的完整精确计划路径与分段父订单 API 各有提交合同；不要从菜单内部适配器自行拼装父订单。

## 任务事件、附件与调度

| 能力 | 注册与约定 |
| --- | --- |
| 生命周期 | `ECOCraftingLifecycle.register(listener)`；用同实例 `unregister`。回调为 `onJobStarted`、`onPatternDispatched`、`onJobFinished` |
| 持久化附件 | `ECOCraftingJobAttachmentRegistry.register(id, factory)`；实现 [ECOCraftingJobAttachment](../src/main/java/cn/dancingsnow/neoecoae/api/me/attachment/ECOCraftingJobAttachment.java) 的 `id/save/load/clear`，每任务独立实例 |
| 发配策略 | `ECOCraftingDispatchPolicyRegistry.register(policy)`；实现 `mayTick(cpu)`、`isProviderAvailable(cpu, provider)`，用同实例撤销 |

发配事件表示供应器已经接收，精确次数读取 `exactDispatchedCrafts()`，不是完工通知。监听器异常会被隔离；回调只观察，不再次扣输入、推样板或修改任务。

附件 ID 必须唯一且与工厂返回对象一致。ECO 管理保存、载入和清理；未绑定历史数据保留供恢复，不能因工厂异常丢弃物资。

所有发配策略均须放行。默认供应器检查包含 `isBusy()`；策略异常拒绝当前操作。策略暂停不能修改已接收批次的所有权或重新交付其输入。

## 供应器与 FastPath

普通 AE2 样板供应器继续实现 `ICraftingProvider`。需要整批并行时，实现 `ECOParallelCraftingProvider`：

- `eco$getAvailableParallelSlots()` 返回实时可用并行槽位。
- `eco$pushPatternBatch(pattern, inputTotal, craftCount, jobId)` 中输入是整批总量；`jobId` 可空。
- 完整接收才返回 true，false 保证输入不变，不能部分接收后返回 false。

外部类通过 [ECOParallelCraftingProviders.register(providerClass, adapter)](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOParallelCraftingProviders.java) 接入，适配器返回能力或 null。适配器不能缓存过期容量；重叠类型没有优先级承诺。

FastPath 使用独立的 `ECOFastPathDispatchProvider`：

| 阶段 | 约定 |
| --- | --- |
| `eco$prepareFastPath(context)` | 只读探测；不支持返回 null，否则返回正 long 容量与提交回调 |
| `ECOBatchDispatchContext.inputs()` | 单次执行输入 |
| `Batch.inputTotal/outputTotal/remainingTotal` | 整批总量，不能修改用于回滚的集合 |
| `supportsExactInputs`、`exactInputTotal` | 显式启用精确输入，不向旧供应器截断 |
| `eco$prepareExactFastPath(context, requested)` | 独立精确次数能力，默认不支持 |

按样板计算容量的外部供应器可在通用初始化时调用 `ECOParallelCraftingProviders.registerFastPath(providerClass, adapter)`。适配器在准备阶段查询实时容量，注册独立于普通并行槽位。`ECOFastPathFacade` 依次解析直接实现、独立 FastPath 适配器、兼有 FastPath 的普通并行适配器、内置桥。原生 AE2 和 AdvancedAE CPU 优先使用 FastPath 或普通并行入口。开启智能翻倍后，符合条件的 AE2 处理样板也可通过非阻挡模式的普通样板供应器批量发配。`ECOBatchCapacityProvider` 为旧兼容入口。

FastPath true 表示整批接收；false 或普通异常保证未接收，可由 CPU 回滚。如果是否接收已不确定，抛出 [ECOIndeterminateBatchException](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOIndeterminateBatchException.java)，停止任务核对，不能先退款再重试。供应器不自行扣减或退款 CPU 的输入与能量。

外部 CPU 使用 `ECOFastPathFacade.prepare(...)` 与一次性的 `PreparedBatch.submit(energyAccount)`。准备/提交在同一服务器 tick；物资在门面扣账前仍归 CPU 库存。返回 true 后仅按门面总量记账一次，之后记账失败不能重放已经接收的批次。`EnergyAccount` 的 `commit()` 不抛异常，无法退回网络的能量保存在 CPU 持久化余额。`prepareAllocated` 用于已分配输入，所有权不同，使用前阅读门面 Javadoc。自行实现发配的外部 CPU 用 `ECOFastPathFacade.isBlocked(provider)` 读取供应器的阻挡模式，用 `ECOBatchDispatchContext.isNormalRecipe()` 判断单份配方是否不含耐久或可复用输入状态。

附属可通过 `ECOFastPathFacade.prepareStatefulCalculator` 验证自带的可复用输入模型，缓存与重载代数由 ECO 管理。`ECOParallelCraftingProviders.registerFastPath` 的任务感知重载同时注册单份发配入口，该入口接收当前订单 UUID。

产物在 ECO CPU 记账前就已就绪的供应器，可在通用初始化阶段调用 `ECOParallelCraftingProviders.registerPostAccounting(providerClass, flush)`。ECO CPU 完成一次已接收发配的记账后调用该回调；回调只交付供应器已持有的产物，不再次执行配方，网络拒收的部分留在供应器内按原有路径重试。回调异常会被隔离，不回滚已记的账。

外部 CPU 在通用初始化阶段通过 `ECOExternalCrafting.register` 注册计划准入、显式大订单目标及取消和恢复回调。产物与普通 AE2 机器一样经网络存储返回。`ECOExecutionRuntime.forExternalCpu` 和 `restoreExternalCpu` 按任务 ID 读取外部账本的剩余份数，账本仍由调用方维护。

[EcoFastpathHost](../src/main/java/cn/dancingsnow/neoecoae/api/fastpath/EcoFastpathHost.java) 是另外的 inspect/submit 协议，需要通过实际接入获取实现，不提供全局能力查询，也不替代 CPU 事务。

## 产物、进度与机器诊断

[ECOCraftingOutputClaimSink.claimCraftingOutput](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputClaimSink.java) 接收 `ECOCraftingOutputClaimRequest(jobId, expected, actual, amount, mode)`，统一完成任务身份、预期需求、实际产物路由与记账。预期 Key 和实际 Key 可以不同。

生产者只从物理缓存移除返回的 `claimedAmount()`，未认领部分保留。查看 `deliveredToRequester()`、`deliveredToNetwork()`、`storedInCpu()` 区分去向；已认领部分不能再从另一条路径交付。`SIMULATE` 不交付物资。

最终产物先交付请求方；明确拒收的余量尝试退回 ME 网络，网络也拒收的部分保留在 CPU 重试。只有实际交付的数量推进最终产物进度；剩余配方与等待回收的产物清空后才通知任务完成。请求方或网络抛出异常时，以 `FINAL_OUTPUT_DELIVERY_UNCERTAIN` 暂停任务并持久化诊断，停止自动交付，避免重复发送接收量不明的产物。

产物认领也遵守同键循环回流预留，只交付尚欠的最终产物数量。超产部分保留在 CPU，任务结束后按普通库存返还；替代产物的交付标记不会因超产而永久阻止任务结束。

| 入口 | 责任 |
| --- | --- |
| [ECOVirtualCraftingCompletionSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/completion/ECOVirtualCraftingCompletionSink.java) | 接受虚拟完成次数，不等于整个任务结束 |
| [ECOCraftingProgressSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressSink.java) | 报告已完成工作，不交付资源 |
| [ECOCraftingProgressView](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressView.java) | 读取进度、耗时、各 Key 类型工作量及可选父订单进度 |
| [ECOProcessingStatusRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingStatusRegistry.java) | 以稳定 ID 注册 [ECOProcessingStatusReader](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingStatusReader.java)，撤销用 `unregister(id)` |

产物路径已经记录完成量时，不再重复报告进度。机器状态读取器只报告观察结果，不加载区块或推动机器执行；供应器可通过 [ECOProcessingTargetProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingTargetProvider.java) 提供加工目标。

[ECOVirtualCraftingCoolantRegistry.register(fluidId)](../src/main/java/cn/dancingsnow/neoecoae/api/me/cooling/ECOVirtualCraftingCoolantRegistry.java) 扩展虚拟合成流体允许列表。还须提供合格的 `neoecoae:cooling` 配方并满足冷却、结构与供能条件。注册可重复；`unregister` 仅移除自定义条目，内置条目保留。该表为进程级状态，不写入存档。

## 样板语义与导入

标准样板仅需 AE2 `IPatternDetails`。特殊语义通过 `ECOPatternSemanticsRegistry.register(id, priority, adapter)` 注册 [ECOPatternSemanticAdapter](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOPatternSemanticAdapter.java)：

- 回调基于通用解析结果补充语义，保留同一个物理样板实例。
- 无法准确分析时返回 `ECOPatternSemantics.unsupported(...)`；不能编造可执行结果。
- 高优先级先匹配，同级按 ID 字典序，只使用首个匹配项；分析失败不会降级到宽松适配器。
- 归一化输入/反馈使用精确数量；实际输入仍须满足样板的 `IInput.isValid`。

执行优化另由 `ECOExecutionOptimizationRegistry` 授权。`VERIFIED_ASSEMBLER` 不将任意加工样板变成虚拟合成。包装样板实现 [ECOPatternWrappers.Wrapper](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOPatternWrappers.java)，或注册明确的 contract/accessor，不猜测委托方法名。语义/优化注册改变会撤销相关缓存与旧凭证，初始化后避免在计算中途改动。

导入编码物品时，从同一网络取得 `grid.getService(IECOPatternStorageService.class)`，用编码物品、对应解析结果和 `AEItemKey.of(encoded)` 构造 [ECOPreparedPattern](../src/main/java/cn/dancingsnow/neoecoae/api/ECOPreparedPattern.java)，调用 `insertPreparedPatternReporting`。

| 返回结果 | 所有权 |
| --- | --- |
| `INSERTED` | 按 [ECOPatternInsertion](../src/main/java/cn/dancingsnow/neoecoae/api/ECOPatternInsertion.java) 报告完成源物品转移 |
| `ALREADY_PRESENT` | 已存在配方，不代表源物品被接收 |
| `NO_SPACE` | 保留源物品，容量变化后重试 |
| `INCOMPATIBLE/NO_TARGET` | 保留源物品，报告无兼容目标 |

保存为真实样板物品时不返还空白；容器吸收配方时 `consumedSource()` 为 true，必须交付 `blankReplacement()` 后才清空源槽。部分完成的转移保存事务状态，避免重复插入或返还。

可写节点服务实现 [IECOPatternStorage](../src/main/java/cn/dancingsnow/neoecoae/api/IECOPatternStorage.java)，`KnownUnique` 方法仅供已证明无重复的调用使用。目录宿主通过 [PatternStorageHost](../src/main/java/cn/dancingsnow/neoecoae/api/PatternStorageHost.java)、[AuxiliaryPatternHolder](../src/main/java/cn/dancingsnow/neoecoae/api/AuxiliaryPatternHolder.java) 提供真实槽位、修订号与稳定内容顺序。可选 `allowsPatternMigrationSource()` 显式允许宿主作为迁移来源。

附属样板总线若使用自有库存，应在服务端线程更新库存后、通知预览界面前调用 `IECOPatternStorageService.onPatternSlotsChanged`。传入批次开始前的修订号和所有变动的物理槽位；槽位布局变化时传 `{-1}`。样板目录也会核对非内置宿主的修订号作为兜底。

外部候选通过 owner UUID 认领；所有退出路径释放认领，源槽清空后删除候选。扫描未 ready 不阻止处理已发现候选；拓扑变化后丢弃旧槽位引用。

## 存储盘与精确数量

增量列表读者同时记录 `StorageListingVersion.neoecoae$listingVersion()` 和 `neoecoae$listingIdentity()`。默认 identity 为源对象自身；委托库存、过滤视图或版本纪元改变时应更换 identity，无法安全版本化时返回 `UNKNOWN`。`StorageListingDelta` 保留原有只传 Key 的回调，该回调允许已报告部分 Key 后返回 false；新增的 `ObjLongConsumer<AEKey>` 重载报告非负的绝对列表数量（零表示删除），无法提供完整增量时必须在调用任何回调前返回 false。默认桥会暂存旧回调的 Key，原生实现可覆盖该重载以避免临时集合；这些游标不改变 AEKey 的内容相等语义。

`ECOExactInventory.debitTransferred(key, accepted)` 扣除外部已确认接收的数量，先记账再通知观察者，通知失败不会回滚已交付资源；本地可回滚的预留继续使用 `debit(Map)`。空闲 ECO CPU 分批返还保留库存，存储异常或非法接收量会停止自动返还并保存诊断；附属不得向仍持有资源或报告永久错误的 CPU 提交新任务。

`ECOExactInventory.quantity(key)`、`snapshotQuantities()`、`debitQuantities(Map)` 和 `restoreQuantities(Map)` 直接使用 PlannerAmount，避免热路径反复转换；原有 BigInteger 入口继续保留。两组入口共享同一账本，`list` 中的 long 数量仅用于 AE2 兼容访问。

终端精确数量源可以实现 `crafting.display.terminal.SparseExactAmountSource`，只报告普通 long 列表无法准确表达的资源；`neoecoae$exceptionalAmount(key)` 返回 `null` 表示普通列表已准确表达该资源，或资源当前不可见。稀疏查询与普通列表必须使用相同的过滤、访问和恢复锁规则。结合 `StorageListingDelta` 时，版本必须覆盖精确数量变化，即使 long 投影保持不变。已有 `ExactAmountSource` 与 `CombinedExactAmountSource` 实现继续有效；后者新增的三参数枚举重载允许可信的普通数量使用原始 long 回调，默认仍调用原有精确回调。

`ECOStorageCells.register(IECOCellHandler)` 注册盘处理器；`getCellInventory(stack, saveProvider)` 可能返回 null。宿主更换盘或卸载时调用 `releaseCellInventory`，处理器按实际所有权保存并释放状态。[IECOStorageCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCell.java) 为库存契约，[IECOStorageCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCellItem.java) / [IBasicECOCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IBasicECOCellItem.java) 提供物品能力。

`ICellHost` 的安装参数为恰好一张有效盘，移除参数为 null；`ItemStack.EMPTY` 不是移除请求。先查询 `isItemValid/canExtractCell`，调用 void 的 `setCellStack` 后重读槽位确认，再转移源/旧盘。不要直接修改 `getCellStack()` 返回的活栈。[IECOStoragePriorityHost.setStoragePriority](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStoragePriorityHost.java) 在服务端保存并刷新挂载。

附属驱动器可实现 [IECOConfigurableCellDrive](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellDrive.java)，无需继承 ECO 方块实体。`getCellInteractionId()` 标识一次安装，换盘或重新加载时更新，并同步到 `StorageHostUI.CellEntry.atDrive(position, stack, reason, interactionId)`。`setConfiguredCellPriority` 必须保存、同步设置并刷新受影响的 AE2 挂载；有效挂载优先级使用 [`StoragePriority.mountPriority(hostPriority, cellPriority)`](../src/main/java/cn/dancingsnow/neoecoae/api/storage/StoragePriority.java)，按有符号 int 饱和相加。旧 `gui.storage.StoragePriority` 保留为二进制兼容入口，转调此 API。

要复用已安装盘的「配置」工作台，主机方块实体实现 [IECOConfigurableCellHost](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellHost.java)，`getCellWorkbenchBlockEntity()` 返回自身，`getStorageDrivesForIntegration()` 仅返回当前所属驱动器；驱动器实现 [IECOCellWorkbenchDrive](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOCellWorkbenchDrive.java)，复用上述优先级接口和 `ICellHost`。`getCellInventory()` 返回当前挂载的库存，`getCellStack()` 必须返回同一活栈；`reloadCellConfiguration()` 保存内容、重建处理器并刷新挂载，不得更换活栈或安装 UUID。

将 `CellActions.openConfiguration` 绑定为 `(pos, id) -> openCellConfiguration(player, pos, id)`，在所属服务器线程调用。共享 locator 与工作台负责检查主机身份、世界、结构、权限、驱动器归属、安装 UUID、单张盘及迁移锁；附属仍需实现 `isFormed/canPlayerInteract` 的实际规则。配置直接写入已安装盘，取盘确认移除成功后才转交鼠标；默认返回 LDLib 方块界面，其他菜单重写 `returnToCellWorkbenchHost(ServerPlayer)`。无需继承内置主机、驱动器或复制工作台。

每台主机保存一个 [ECOStorageCellPriorities](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageCellPriorities.java)，传入当前所属驱动器的 supplier 和权限 predicate；predicate 应检查同一世界、结构形成、距离及玩家/网络权限。每次读写都会重新检查归属、位置、安装 UUID、移除状态、可取出性和盘的迁移/无限成员锁定。服务端操作在所属服务器线程执行。内置主机的 `getConfigurableCellDrives()` 同样返回此接口，原 `getStorageDrivesForIntegration()` 签名保留。

在每次创建菜单时建立 [StorageCellPriorityUI](../src/main/java/cn/dancingsnow/neoecoae/gui/storage/StorageCellPriorityUI.java)，它封装客户端目标、服务端按玩家选择和菜单 RPC，无需附属复制这些逻辑：

```java
var priority = new StorageCellPriorityUI(player, cellPriorities);
var config = baseConfig.withCellActions(priority.withActions(baseConfig.cellActions()));
var root = StorageHostUI.create(config, this::getTier, this::getBlockState);
root.addChild(priority.window()); // 客户端和服务端都添加到同一位置
```

`withActions` 保留其余四个仓格动作，只替换 `openPriority`。`StorageHostUI.Config` 的 19 参数兼容构造器使用 `CellActions.NONE`，五个动作均为空；可用 `withCellActions` 显式启用。自定义网络/菜单也可复用 `ECOStorageCellPriorities` 的 `select/getSelectedPriority/setPriority/changePriority`，菜单结束后可用 `clear(player)` 清除选择。

`ECOBigIntegerStorage.insert(storage, key, amount, mode, source)` 返回**已插入数量**，剩余量为提供量减去返回值。long 范围使用普通 AE2 插入；超 long 时优先精确库存，否则仅尝试一段 `Long.MAX_VALUE`，不会自动循环搬完。精确实现返回值必须在 0 与提供量之间。

| 可选能力 | 条件 |
| --- | --- |
| [IECOStorageMigrationCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageMigrationCell.java) | 可靠判空与旧回执的只读核对；原迁移方法保留二进制兼容 |
| [IECOBulkMarkableCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkMarkableCellItem.java) | 开启压缩标记 UI，不注册库存后端 |
| [IECOBulkDisplayCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkDisplayCell.java) | 提供完整压缩链与实际生效的显示截止等级 |
| [INativeMEStorageRestrictedItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/INativeMEStorageRestrictedItem.java) | 默认禁止原版 ME 驱动器/箱子插入；false 仅继续原校验，不保证接受 |

无限模式由主机判定，不是盘的物品状态。主机调用 `IECOCellHandler.isEmptyInfiniteCandidate` 判空时，不得认领原生库存，也不得分配或提升盘身份；无法确认盘内库存时返回 false。`onCellInstalled` 只用于实际装入或加载，可在该事件中维护后端自身的库存所有权。无限域不迁移盘内容；缓存的域视图可被撤销，撤销后不提供普通、精确或增量库存。

原版插入限制不清理已有盘，不影响其他 Mod 的驱动器，也不提供 ECO 后端。盘要计入无限模式，必须明确符合资格并能可靠地只读判空。

## 附属扩展注册

以下功能名由 `ECOAddonApi.supports(name)` 查询：

| 功能名 | 入口 | 能力 |
| --- | --- | --- |
| `power_profiles` | [ECOPowerProfiles](../src/main/java/cn/dancingsnow/neoecoae/api/power/ECOPowerProfiles.java) | 主机、部件与盘的待机功耗 |
| `multiblock_definitions` | [ECOMultiblockDefinitions](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockDefinitions.java) | 按主机类别选择建造定义 |
| `multiblock_parts` | [ECOMultiblockParts](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockParts.java) | 角色、驱动器上下排与排序 |
| `multiblock_requirements` | [ECOMultiblockRequirements](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockRequirements.java) | 结构槽位的合法替代部件 |
| `multiblock_replacement` | [ECOMultiblockReplacement](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockReplacement.java) | 跨 tick 逐格替换真实方块，期间不重新成型 |
| `computation_cells` | [ECOComputationCells](../src/main/java/cn/dancingsnow/neoecoae/api/computation/ECOComputationCells.java) | 独立晶阵与按栈容量 |
| `host_cable_models` | [ECOComputationModels](../src/main/java/cn/dancingsnow/neoecoae/api/ECOComputationModels.java) | 按档位、宿主提供模型 |
| `tier_features` | [IECOTier.supportsFeature](../src/main/java/cn/dancingsnow/neoecoae/api/IECOTier.java) | 交换机、虚拟合成与无限存储资格 |
| `tier_values` | [ECOTierValueProfiles](../src/main/java/cn/dancingsnow/neoecoae/api/ECOTierValueProfiles.java) | 替换内置 L4/L6/L9 档位数值 |
| `storage_channel_displays` | [ECOStorageChannelDisplays](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageChannelDisplays.java) | 存储通道名称、图标与别名 |
| `native_me_storage_restrictions` | [INativeMEStorageRestrictedItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/INativeMEStorageRestrictedItem.java) | 原版 ME 驱动器、ME 箱子插入限制 |
| `workstation_adapters` | [ECOWorkstationRecipeAdapters](../src/main/java/cn/dancingsnow/neoecoae/api/workstation/ECOWorkstationRecipeAdapters.java) | 外部配方完整转换 |
| `workstation_modules` | [ECOWorkstationModules](../src/main/java/cn/dancingsnow/neoecoae/api/workstation/ECOWorkstationModules.java) | 升级卡、源类型与外观 |

[ECOExtensionRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/extension/ECOExtensionRegistry.java) 按优先级降序、ID 字典序解析，重复 ID 抛异常；替换自己的条目先撤销再注册。`entries()` 为不可变快照，成功注册/撤销递增 `revision()`。此排序规则不自动适用于所有历史注册器，例如普通并行适配器。

功耗回调返回完整 AE/t，零有效，负数/NaN/无穷大无效。缩放原值使用 `context.defaultPower()`，状态变化可调用 `NEBlockEntity.refreshIdlePower()`。此接口只控制待机功耗。

档位数值回调收到内置档位和默认 [ECOTierValues](../src/main/java/cn/dancingsnow/neoecoae/api/ECOTierValues.java)，返回完整替换值（可用 `withCpuThreads` 等改单项），返回 null 交给下一个回调。可替换合成并行、超频并行、计算并行、线程数、闪存晶阵字节数和部件默认待机功耗；存储盘容量与储电方块容量在物品/方块实体创建时固定，不在此列。必须在 setup 阶段于两端注册，且结果只依赖参数：线程数决定线程核心的 CPU 槽位，已加载的核心不随之改变，调小后超出的已存任务不会恢复。`ECOTier.getDefaultValues()` 返回内置原值。自定义 `IECOTier` 直接实现对应 getter，不经过此回调。

结构定义按注册器、`IECOTier.getBuildDefinition(kind)`、内置定义回落；`kind` 区分计算/合成/存储。实际成型通过 `NEBlockEntity.registerCalculatorFactory(type, factory)` 注入计算器，仅注册建造预览不提供成型逻辑。[ECOMultiblockRequirement](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockRequirement.java) 描述默认建造态与候选态，候选在旋转/镜像时一同变换，放置前重新检查。`Context.level` 可空，不可据此强制加载世界。

部件角色用于识别与排序，不自行创建执行后端；对应核心、驱动器仍须使用兼容实体/计算器。`IECOComputationCellItem` 按实际栈返回非负字节容量，外部 Item 可注册适配器，不按 Item 缓存动态容量。`IECOTier.supportsFeature(ECOFeature)` 声明高级资格，不能绕过结构、材料或恢复要求。

`ECOStorageChannelDisplays.Display` 的别名只合并展示通道，不合并不同 AEKey 的真实库存。名称/颜色/纹理随服务端快照发送，统计保持精确数量。图标与色条为独立 8×8 图，色条两端保留边框。
### 多方块分阶段替换

在服务端线程、改动任何方块前调用 `ECOMultiblockReplacement.begin(level, hostPos, targetFootprint, 100)`。传入完整的目标结构坐标，包括复用的部件。会话会自动加上主机和旧集群成员，拒绝区块未加载或范围重叠的请求，临时保持相关区块加载，并解除旧集群而不清除成型外观。ECO 仅在会话覆盖坐标暂停内置主机和结构重算，其他机器仍可正常建造和运行。

跨 tick 保存返回的 `Session`，每步调用 `session.replace(pos, expectedState, displayState)`；返回 `false` 时先处理失败，不要推进进度。API 原样写入传入的状态，方块移除/放置回调仍正常执行；附属负责给新方块选定 `formed`、朝向和可见性，并同步自有渲染字段。会话不是区域保护，不阻止玩家改动，也不负责转移库存或任务、扣料或退款。自定义主机 tick、外观覆写和计算器应先检查 `ECOMultiblockReplacement.isActive(level, pos)`，包括 `super.updateState(...)` 之后自行写外观的地方。不要为会话手动设置主机的 `buildInProgress`。

最后一步后调用 `session.close()`，解除预留并从当前位置的主机发起一次重建。超时（1–1200 个服务端 tick）同样会关闭会话；异步调度的迁移步骤继续前先用 `session.isOpen()` 检查。关闭不会回滚方块；若结构不完整，仍加载且未加入集群的 ECO 部件会刷新为未成型外观。停服或维度卸载会清理运行时会话；需要重启续跑时，由附属保存迁移进度和资源归属，恢复写入之前重新开启会话。

### 工作站配方与模块

`ECOLargeIntegratedWorkingStationBlockEntity.getCluster()` 在结构拆除或断开时返回 `null`，附属调用必须保留判空。旧公开方法 `getSelectedTierText/getTemperatureText/getEnergyText/getRecipeText/returnStoredInputs` 自 21.2.15 标记为弃用，仍保留原签名和行为，未计划移除。新面板使用 `getCoolingTierText/getTemperatureKelvin/getAECurrentPower/getAEMaxPower/getTask` 等对应数据入口。自 21.3.1 起工作站温度以开尔文计算（空闲下限 273.15 K；过热锁定在 EASY 为 373.15 K、MEDIUM 为 398.15 K，可通过 `LargeWorkstationThermal.overheatTemperature()` 读取）：`getTemperatureKelvin()` 直接返回开尔文；`getTemperature()` 标记为弃用，仍为附属二进制兼容返回 0–100 刻度，100 对应当前难度的过热锁定温度。`ECOLargeIntegratedWorkingStationInputHatchBlockEntity.getTargetTemperature()/setTargetTemperature(double)` 同样改用开尔文。`returnStoredInputs` 暂无通用替代，仅供所属服务器线程恢复旧批次，拒收后仍须保留未退回资源。

`ECOWorkstationRecipeAdapters.register(id, priority, sourceRecipeType, adapter)` 转换外部配方，保留源 ID/类型、输入输出、加工时间、AE/FE 与额外资源。不能准确表达时使该配方停用，不丢弃成本。`LargeWorkstationRecipe.processing(ticks, feEnergy, feAlternative)` 明确时间/FE 合同；`energy()` 是 AE 预算，两项非零且非 alternative 时同时支付，alternative 时二选一，FE-only 的 AE 设零。

`isFePreferred()` 读取控制器保存的供能优先级，`togglePowerPriority()` 仅在所属服务器线程切换。付款先使用优先能源，缺口按 AE2 配置汇率由另一种补足；独立 AE/FE 预算相加，alternative 配方在接单时选择一项预算。切换优先级不重新定价已接批次。`NEIntegratedWorkingStationCluster.getInputHatch()` 仍返回下层普通输入仓，`getSmartCoolingController()` 返回主机正后方的可选上层控制器。两者可以同时存在，调用方均须保留判空。

`ECOWorkstationModules.Module` 提供稳定 ID、升级卡、源类型、名称与可选外观。用 `getInstalledModuleId/getInstalledModuleDescription` 读取真实身份，不用旧枚举的 `OTHER` 区分自定义模块。图标 15×15、芯片图 28×28，模型按北向提供完整控制器外观。

[LargeWorkstationRecipes](../src/main/java/cn/dancingsnow/neoecoae/recipe/LargeWorkstationRecipes.java) 的 `getAll` 返回展示代表，`getGroups/getGroup` 提供组，`getAvailable(level, moduleId)` 返回卡片合法变体。`availableVariants(moduleId)` 保留原始批量与费用；`findScaled` 的实际变体 ID 用于保存任务。展示代表不能代替执行权限或将大批量配方缩为任意小批量。适配器、模块与配方/标签重载会使相关缓存失效。

### 大型集成工作站冷却液

使用 `neoecoae:cooling` 配方，`max_overclock` 须为正整数。普通输入仓和智能冷却控制器都按流体或标签匹配。同一流体匹配多个配方时优先采用最高档位，同档沿用配方顺序。

| 可选字段 | 单位和作用 |
| --- | --- |
| `workstation_cooling_rate` | 每刻循环 100 mB 时的基础降温速率，单位 K/s。MEDIUM 仍按温差缩放。 |
| `workstation_parallelism` | NONE 模式下同时开启超频与主动冷却时的单批并行上限，取正整数。 |

任一字段省略或为 0 时，该项按档位线性插值。基准点为 0 档（0 K/s、256）、2 档（0.1、16,384）、6 档（0.3、65,536）和 9 档（0.6、262,144）。超过 9 档时默认沿用 9 档数值。0 档只用于插值。温度模式的并行档位仍由温度决定。

例如，8 档配方的默认值为 0.5 K/s 和 196,608 并行。可通过 `CoolingRecipe.builder().workstationCoolingRate(0.45).workstationParallelism(131072)` 单独设置。KubeJS 的 `neoecoae.cooling` 也支持上述字段。

默认仅凛冰溶液能解除过热锁定。要指定其他恢复用冷却液，可将具有有效冷却配方的流体 ID 添加到 `data/neoecoae/tags/fluid/workstation_recovery_coolants.json`。恢复要求连续成功冷却 300 刻。虚拟合成的冷却液注册表独立生效。

### KubeJS 大型集成工作站配方

安装 KubeJS 后，在 `kubejs/server_scripts/` 中使用以下接口添加仅供大型集成工作站执行的原生配方：

```js
ServerEvents.recipes(event => {
    event.recipes.neoecoae.large_integrated_working_station(10000)
        .require('2x minecraft:iron_ingot')
        .require('minecraft:redstone')
        .requireFluid(Fluid.of('minecraft:water', 1000))
        .itemOutput('minecraft:gold_ingot')
        .fluidOutput(Fluid.of('minecraft:lava', 250))
        .processingTicks(100)
        .id('kubejs:large_workstation/example')
})
```

首个参数 `energy` 是单份配方的 AE 总能耗，范围为 `0..2147483647`；链式 `.energy(value)` 可覆盖它。`.require(...)` 追加带数量的物品原料，支持物品标签，最多 12 项；`.requireFluid(...)` 设置一种流体原料，再次调用会替换。`.itemOutput(...)` 和 `.fluidOutput(...)` 分别设置一种物品和一种流体产物。未设置的输入或产物可省略，配方应具有有效输入和产物。

也支持位置参数 `(energy, inputItems, inputFluid, itemOutput, fluidOutput)`，以及末尾追加 `processingTicks` 的六参数形式。`processingTicks` 为正整数，默认 100，用于 JEI/EMI 展示原始加工时间；当前大型工作站运行时每批固定为 1 tick。输入、能耗和产物沿用原生配方规则，重载服务器脚本后生效。原有 `integrated_working_station` 接口保持不变。

## 面板与模型

在自身坐标托管独立合成接口的方块实体可实现 `CraftingPatternMenuHost`。菜单解码、有效性校验和预览同步共用同一个接口实例。服务端应提供不可变的布局键，原槽位地址失效时更新它。使用 `CraftingPatternMenu.openInterface` 打开接口菜单。

主机子类可覆盖 `getCraftingControllerPanelState` 或 `getComputationControllerPanelState` 描述面板成员。`isCraftingPanelVirtualMode` 和 `getVirtualCraftingBlockedNotice` 分别影响合成容量显示和阻塞提示。内置驱动器通过 `ICellHost.getBuiltInCellForDisplay` 提供只读盘图标。存储主机可覆盖 `hasBuiltInInfiniteComponents` 将无限组件槽设为只读。

存储主机子类可覆盖 `ECOStorageSystemBlockEntity#getBuiltInInfiniteComponentCount()` 声明固定的内置数量。正数替代实体槽用于组件准入判断和只读显示；返回 64 即满足组件要求，不会生成物品。客户端和服务端必须返回相同数量。返回 0 保留原有实体槽，硬盘和存储域仍按原规则校验。

不落世界的内置存储驱动器可在所属主机加载且成型时计入无限模式。`getBuiltInCellForDisplay` 必须返回实际安装的盘堆栈而非副本，并禁止取出。内置盘必须始终为空，且通过原有档位和空盘检查；它不会挂载为普通库存，也不会参与旧盘迁移。

自定义档位与盘类型在 [NERegistries.Keys](../src/main/java/cn/dancingsnow/neoecoae/all/NERegistries.java) 对应同步注册表中，以两端相同 ID 注册。实现 `IECOTier` 的必需参数；组件兼容用 `supportsComponentTier`，高级能力用 `supportsFeature`。

`IECOTier.getPanelTierName()` 提供名称，`getHostMarkerTexture()` 提供标记，`getPanelAtlas(String)` 为当前档位替换完整图集。返回 null 使用默认外观。图集优先级：档位 → 全局 LDLib2 `ui-eco` provider → 原图。替换图保持原尺寸与裁剪布局。

`IECOTier.getCraftConfirmCpuTierGlyph()` 为终端合成确认页提供独立的 13×18 CPU 档位角标，默认返回 null，不绘制角标，旧附属无需新增实现。独立图片可返回 `new ECOCpuTierGlyph(ResourceLocation.parse("addon:textures/gui/tier/l1.png"))`；图集使用五参数构造器 `(texture, u, v, textureWidth, textureHeight)`，裁剪固定为 13×18。内置 L4/L6/L9 沿用 `crafting_widgets.png` 中 `(0,0)/(13,0)/(26,0)` 的数字。此接口与 `getCPUOverlayTexture()` 的 10×10 花纹独立，不自动使用档位名称兜底。菜单同步 `ECO_TIER` 注册表 ID，-1 表示无 ECO CPU；附属的 `getTier() == 0` 也可正常显示自己的角标。

`IECOTier.getCraftingStatusCpuTierGlyph()` 为正在合成的 CPU 状态页（`ComputationCpuStatusPanel`）提供独立角标，复用上述 `ECOCpuTierGlyph` 构造器和 13×18 裁剪区域，替换 ECO 标记中的 O。默认返回 null，附属档位继续显示 `getPanelTierName()`，内置 L4/L6/L9 保留原有数字。状态页同步所选 CPU 的 `ECO_TIER` 注册表 ID，在客户端解析档位并调用此接口，因此 `getTier() == 0` 的已注册附属档位也可提供角标；无 ECO CPU 或无法解析档位时不绘制自定义角标。此接口与 `getCraftConfirmCpuTierGlyph()` 独立，不自动复用确认页角标。

`StorageHostActionUI.Config` 保留 21.2.13/21.2.14 的 13 参数构造器，旧附属 JAR 可继续链接。该重载的 `definition` 默认 supplier 返回 null，保留建造操作与材料预览；要提供结构场景预览，使用 14 参数构造器，在 `previewPlan` 后传入 `Supplier<MultiBlockDefinition>`。

| atlas 参数（不带 `ui-eco:`） | 默认文件（`assets/neoecoae/textures/guis/`） |
| --- | --- |
| `Computation-BACKGROUND_ATLAS` | `eco_cpu_controller.png` |
| `Computation-WIDGETS_ATLAS` | `cpu_widget.png` |
| `Storage-CONTROLLER_ATLAS` | `storage/storage_controller.png` |
| `Storage-ATLAS` | `storage/storage_widget.png` |
| `Crafting-CONTROLLER_ATLAS` | `crafting_controller.png` |
| `Crafting-WIDGETS_ATLAS` | `crafting_widgets.png` |

方块实现 `IHostPanelTextureProvider.getPanelTexture(BlockState, Part)` 提供成员/徽章/标记。五参数重载追加 `index, active, hovered`，用于状态灯与按钮；默认委托两参数方法。读取真实放置态，返回 null 按状态回落。

| Part | 独立纹理布局 |
| --- | --- |
| `COMPUTATION_UPPER` | 10×5 |
| `COMPUTATION_CORE/COMPUTATION_LOWER` | 10×6 |
| `STORAGE_TIER/COMPUTATION_TIER/CRAFTING_TIER` | 13×18 |
| `STORAGE_MARKER/COMPUTATION_MARKER/CRAFTING_MARKER` | 13×16，上下两个 13×8 |
| `COMPUTATION_STATUS` | 12×12 |
| `COMPUTATION_SWITCH/CRAFTING_MODE` | 15×26 |

状态灯 index 0～5 为连接、替代、循环、快速规划、普通交换机、高能交换机；`hovered` 恒 false。高能状态使用原蓝色列 5，粉色状态使用列 4。计算开关 0～2 为替代、循环、快速规划；合成按钮 0～1 为主动冷却、超频，`active/hovered` 选择对应状态图。

自行创建 [StorageHostUI](../src/main/java/cn/dancingsnow/neoecoae/gui/storage/StorageHostUI.java) 等面板时，使用接收 `Supplier<IECOTier>` 和 `Supplier<BlockState>` 的重载；服务器捕获放置态纹理并同步到客户端。旧工厂签名保留。

`FluidHatchUI.createInputHatchUI(holder, host)` 使用实际放置方块的 `getDescriptionId()` 作为标题翻译键，附属的输入仓子类会显示自己的方块名称；网络拉取与普通模式使用同一标题。旧 `createFluidHatchUI` 的显式标题参数保持可用。

`ECOCellModels.register`、`ECOComputationModels.registerCellModel/registerCableModel` 在客户端注册模型。线缆支持 `(tier, hostBlock)` 专用条目；动态模型提供器返回的额外模型须在烘焙前用 `registerAdditionalModel` 声明。面板 provider 只更换图片，不改变按钮或业务语义。

### 工作站染色色板

附属可以复用大型集成工作站的屏幕和灯光遮罩，不必复制遮罩或编写 Java 注册代码。在附属自己的 `assets/minecraft/atlases/blocks.json` 添加 `neoecoae:workstation_palette` 来源。Minecraft 会合并各资源包中此文件的来源列表，附属只需要声明自己的色板：

```json
{
  "sources": [
    {
      "type": "neoecoae:workstation_palette",
      "palettes": {
        "addon:amber": "addon:block/workstation/colormap/amber"
      }
    }
  ]
}
```

示例中的值读取 `assets/addon/textures/block/workstation/colormap/amber.png`。提供一张单行 PNG，至少包含七个色样，依次为屏幕暗色、中间色、亮色，灯光暗层、亮层，以及工作时暗层、亮层各自的高亮帧。

键决定生成 sprite 的命名空间和目录。`addon:amber` 的前缀为 `addon:block/working_station/controller_formed/colored/amber/`。屏幕追加 `controller_formed_screen_on/dark`、`controller_formed_screen_on/middle` 或 `controller_formed_screen_on/light`；非工作灯光追加 `controller_formed_light/dark` 或 `controller_formed_light/light`；工作动画灯光追加 `controller_formed_light/dark_working` 或 `controller_formed_light/light_working`。模型纹理值直接使用拼好的 sprite ID，不加 `textures/` 或 `.png`。

`normal` 等短键仍使用 `neoecoae` 命名空间，与色板图片所属命名空间无关。在生成 sprite 对应的纹理路径提供实体 PNG 时，优先使用该 PNG。

## 接入诊断

[ECOCraftingServiceDiagnostics.neoecoae$describeCpuSelection](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOCraftingServiceDiagnostics.java) 查询 CPU 资格，[ECOPatternPushDiagnostics.neoecoae$getPushDiagnostics](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOPatternPushDiagnostics.java) 查询最近推送失败。诊断只读，不授权重放、退款或跳过校验。

报告兼容问题时保留实际 JAR/依赖版本、动作来源、请求选项、规划状态、提交结果与供应器接收/交付日志。签名和契约测试验证调用关系；真实机器的事务、资源外观与整合包联动需要实际运行验证。
