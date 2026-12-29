# NeoECOAE API 接入指南

[English](API.md) · [源码接口](../src/main/java/cn/dancingsnow/neoecoae/api) · [发布记录](releases/20.5.2.md)

本文面向附属模组作者，适用于 **Minecraft 1.20.1 / Forge / Java 17**。组织方式参考 1.21.1 main 的 `6dfbee3a`，接口、示例与限制按本分支源码核对。模组版本以 [gradle.properties](../gradle.properties) 的 `mod_version` 为准，依赖以 [build.gradle](../build.gradle) 和 [mods.toml](../src/main/resources/META-INF/mods.toml) 为准。请使用与目标 JAR 同一修订的文档。

## 接入与兼容边界

API 随完整模组 JAR 分发，没有独立的 `-api` 产物。本分支没有配置 Maven 发布目标；可在已配置 Forge 47、AE2 15 和 Java 17 的附属项目中引用本地 JAR。当前构建使用 Forge 47.4.28、AE2 15.4.11、LDLib 1.0.52.a 和 GuideME 20.1.15；这些是构建版本，实际允许范围见 `mods.toml`。

```groovy
dependencies {
    modCompileOnly files("libs/neoecoae-20.5.2.jar")
    // 本工程使用的 Legacy ModDevGradle 环境；其他构建插件使用各自的开发运行配置。
    modRuntimeOnly files("libs/neoecoae-20.5.2.jar")
}
```

示例版本替换为实际测试的版本。`modCompileOnly/modRuntimeOnly` 使用本工程的 Legacy ModDevGradle 模组依赖配置，其他构建插件需使用相应的重映射方式。已通过其他方式安装时省略运行依赖；不要把完整 NeoECOAE 再打包进附属 JAR。在附属的 `META-INF/mods.toml` 中声明依赖：

```toml
[[dependencies.examplemod]]
modId = "neoecoae"
mandatory = true
versionRange = "[20.5.2]"
ordering = "AFTER"
side = "BOTH"
```

替换 `examplemod` 与版本范围。可选接入使用 `mandatory = false`，并在确认模组存在后才加载引用 ECO 类型的兼容类。可选依赖声明本身不隔离 Java 类链接。许可证见 [LICENSE](../LICENSE)。

可通过 `ECOAddonApi.VERSION` 和 `supports(feature)` 检查附属契约。使用本 Forge 分支的实际签名并固定所测试的版本；1.21.1 的 JAR 不可互换。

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
| 工作站配方、固定模块 | [工作站配方与模块](#工作站配方与模块) |
| 主机面板外观 | [IECOTier](../src/main/java/cn/dancingsnow/neoecoae/api/IECOTier.java)、[IHostPanelTextureProvider](../src/main/java/cn/dancingsnow/neoecoae/api/IHostPanelTextureProvider.java)；见[面板与模型](#面板与模型) |

## 合成流体仓

[ECOFluidInputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidInputHatchBlockEntity.java) 与 [ECOFluidOutputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidOutputHatchBlockEntity.java) 提供 `public FluidTank getFluidTankHandler()`，返回 Forge 的 `net.minecraftforge.fluids.capability.templates.FluidTank`。输入仓另提供 `public long getStoredFluidAmount()`，以 mB 返回存量。

本分支两种仓均使用 16,000 mB 的 int 容量储罐；输入仓的 long 返回类型不意味着超 int 存储能力。`tank` 字段仍为 `FluidTank`，不提供 1.21.1 的 `LongFluidTank` 或双字段描述符兼容层。新附属通过 getter 访问，不替换储罐引用。

普通管道集成查询 `blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, side)`，并遵循 `LazyOptional` 失效生命周期。输出仓对外能力仅允许抽取；不要用 getter 绕过限制。处理器操作遵循下文服务器线程、模拟/执行和实际接收量规则。

## 线程、注册与资源所有权

规划入口先读取库存快照，因此在所属服务器线程调用。提交、供应器接收、存储变更和产物认领也在服务器线程执行。调用方在开始计算和提交前检查玩家/机器的网络访问权限；底层接口不代替鉴权。

规划返回 `Future`：后续 tick 检查 `isDone()`，完成后才 `get()`，消费前清除持有的请求引用，确保只提交一次。菜单关闭、机器移除或网络失效时取消请求。处理取消、`ExecutionException`、中断与执行器队列满时的 `RejectedExecutionException`；不要在 tick 中阻塞等待。

注册通常在初始化阶段完成一次，跨世界保留。需要撤销的监听器/策略保留原实例，注册项使用附属自己的稳定 ID。描述与探测回调只读；样板语义回调可在规划线程执行，不读写世界或移动资源。客户端模型注册在模型烘焙前完成，公共入口不能提前加载客户端专用类。

所有数量采用对应 AEKey 的计量单位。模拟不改变物资；实际操作按返回的已接收量移交所有权。保留拒收部分，不能根据请求量、预览量或进度显示直接扣减物资。

## 规划与提交

附属可将已经算出的计划交给 `ECOCraftingGraphPlan`。目标数量、库存、缺料和样板执行次数使用 `BigInteger`；每个 `Step` 的输入、输出为**单次执行**的数量。`snapshot()` 只构建只读展示快照，不执行规划、预留或提交。客户端可调用 `ECOCraftingGraphClient.open(parent, snapshot, plannerLabel)` 打开 ECO 合成树并设置首页的来源标签；快照不可展示时返回 `false`，调用方应保留自己的后备入口。独立界面由调用方负责传输快照；内置 Thunderbolt 确认页兼容复用 ECO 的版本化报告同步。

右键样板菜单从 `PatternNode` 读取单次配方。循环内部连线 `CYCLE_INTERNAL` 通过 `viaPatternId()` 指向形成依赖的样板，值为 `-1` 时只能按组件查看。供应器位置来自生成快照时的网络，单独提供 `ECOCraftingGraphPlan.Step` 时没有供应器身份信息。收发两端需使用相同版本的图数据格式，持久化读取兼容版本 1～4。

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

| 选项 | 约定 |
| --- | --- |
| `cyclePlanningEnabled` | 开启后，先保留启动种子，再尝试用库存满足中间材料的合计需求。无环计划通过验证后，结构循环标记为 `NOT_REQUIRED`。未通过时仍交给循环求解器。成品按下单数量新增生产。 |
| `ignorePatternSubstitutions` | 兼容旧 API 名称的默认规划开关，默认开启；true 对应无额外标记的默认规划，false 对应界面的深度规划模式；每种材料固定一个样板，不回溯路线、不计替代或返还；计入实际副产物，仅从已选样板补全一次副产物生产路线，非循环材料最多补算一次。开启循环时使用固定路线的循环求解，关闭时须由捕获库存和经验证的产物分配闭合。已标记加工输入按物品 ID 匹配，不切换完整规划 |
| `fuzzyPlanningItemIds` | 对指定物品忽略 NBT 规划，实际输入仍须通过样板校验 |
| `planningLogEnabled` | 旧兼容字段；日志由全局 Calculating 调试配置控制 |

`ECOPlannerOptions.from(settings)` 捕获当前选项；`from(null)` 开启轻量合成、关闭循环规划，模糊集合为空。共享网络设置的修改仍须鉴权。使用带动作来源的 `neoecoae$hasComputationHost(source)` 检查玩家/自动任务资格。

合成主机和计算主机共用 `ECOCraftingNetworkSettings` 的以下静态方法。每次调用都传入当前网格。网格为空或合成服务未实现 ECO 设置接口时，按下表回退。

| 方法 | 行为 |
| --- | --- |
| `liteCraftingMode(grid, localValue)` | 读取网络共享的轻量合成模式，无法取得网络设置时使用主机保存的值。返回 `false` 表示界面上的深度规划开关已开启。 |
| `substitutionPatternCount(grid)` | 返回支持替代的样板数量，同一样板只计一次。无法取得网络设置时返回零。 |
| `tryToggleLiteCraftingMode(grid)` | 调用前须检查交互权限。返回 `true` 表示网络已处理切换，与切换后的模式无关。仅在返回 `false` 时由调用方翻转主机本地值。 |

两类主机各自持久化 `liteCraftingMode`。网络模式尚未初始化时，首台接入的主机提供已保存的值。后续接入的主机采用网络当前值。切换网络模式会同步到同一网格内所有逻辑频道的两类主机。

`REPORT_MISSING_ITEMS` 保留原请求及完整缺料报告；`CRAFT_LESS` 可能返回较小数量，读取 `plan.finalOutput().amount()`。非空计划可能只是模拟报告，不能直接提交。通过 [ECOCraftingPlanDiagnostics](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOCraftingPlanDiagnostics.java) 或 [ECOPlanningResultRegistry.find](../src/main/java/cn/dancingsnow/neoecoae/api/me/planning/ECOPlanningResultRegistry.java) 读取状态、`exactMissingItems()`、`theoreticalBytes()` 与 `trace().diagnostics()`；提交前检查 `resolveContract(...).executable()`。不假定每份计划都有阶段 `executionPlan()`。

`withSubmissionAlias` 只在同步提交回调期间绑定元数据；保持同一计划的执行身份，不复制或缩放任务向量来复用元数据。该注册表有容量与有效期限制，不用于持久化。

### 精确父订单

`ECOBigOrderRequest` 接受正 `BigInteger`，当前上限为 1024 位十进制数字。使用上例的 `submitBigOrder`，显式目标必须是合格 ECO CPU 或网络公布的空闲 ECO 占位 CPU。普通 AE2 CPU 不解释父订单载体。

`request.submit(callback)` 在同步回调中把请求绑定到同一个载体对象。不能另取 `carrier()` 延后提交、复制载体或异步调用回调。载体的 long 数量是受限视图，不是精确总量。`fromPlanningResult` 从 long 计划投影读取数量，超 long 总量必须直接构造请求。

父订单按新库存规划有界子段。[ECOBigOrderPlanner.begin](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOBigOrderPlanner.java) 仅探测单个子段，不自行创建父订单。[ECOBigOrderAdmission.allows](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderAdmission.java) 检查诊断与强制模式准入；强制模式不生成材料，也不接受未知/不支持的路线。通过 `ECOCraftingProgressView.bigOrder()` 读取父订单状态与精确进度。

确认菜单的完整精确计划路径与分段父订单 API 各有提交合同；不要从菜单内部适配器自行拼装父订单。

## 任务事件、附件与调度

| 能力 | 注册与约定 |
| --- | --- |
| 生命周期 | `ECOCraftingLifecycle.register(listener)`；用同实例 `unregister`。回调为 `onJobStarted`、`onPatternDispatched`、`onJobFinished` |
| 持久化附件 | `ECOCraftingJobAttachmentRegistry.register(id, factory)`；实现 [ECOCraftingJobAttachment](../src/main/java/cn/dancingsnow/neoecoae/api/me/attachment/ECOCraftingJobAttachment.java) 的 `id()`、`save()`、`load(CompoundTag)`、`clear(result)`，每任务独立实例 |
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

只声明 FastPath 能力可调用 `ECOParallelCraftingProviders.registerFastPath(type, factory)`，不占用普通并行槽。门面按直接实现、已注册的 FastPath 工厂、兼具 FastPath 的并行适配器顺序解析；普通 `prepare` 也可使用内置 ExtendedAE Plus 桥。需要派单优先级或单次订单 ID 回调时，使用 `ECOFastPathFacade.registerProvider`。

FastPath true 表示整批接收；false 或普通异常保证未接收，可由 CPU 回滚。如果是否接收已不确定，抛出 [ECOIndeterminateBatchException](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOIndeterminateBatchException.java)，停止任务核对，不能先退款再重试。供应器不自行扣减或退款 CPU 的输入与能量。

外部 CPU 使用 `ECOFastPathFacade.prepare(...)` 与一次性的 `PreparedBatch.submit(energyAccount)`。准备/提交在同一服务器 tick；物资在门面扣账前仍归 CPU 库存。返回 true 后仅按门面总量记账一次，之后记账失败不能重放已经接收的批次。`EnergyAccount` 的 `commit()` 不抛异常，无法退回网络的能量保存在 CPU 持久化余额。`prepareAllocated` 用于已分配输入，所有权不同，使用前阅读门面 Javadoc。自行实现发配的外部 CPU 用 `ECOFastPathFacade.isBlocked(provider)` 读取供应器的阻挡模式，用 `ECOBatchDispatchContext.isNormalRecipe()` 判断单份配方是否不含耐久或可复用输入状态。

产物在 ECO CPU 记账前就已就绪的供应器，可在通用初始化阶段调用 `ECOParallelCraftingProviders.registerPostAccounting(providerClass, flush)`。ECO CPU 完成一次已接收发配的记账后调用该回调；回调只交付供应器已持有的产物，不再次执行配方，网络拒收的部分留在供应器内按原有路径重试。回调异常会被隔离，不回滚已记的账。

[EcoFastpathHost](../src/main/java/cn/dancingsnow/neoecoae/api/fastpath/EcoFastpathHost.java) 是另外的 inspect/submit 协议，需要通过实际接入获取实现，不提供全局能力查询，也不替代 CPU 事务。

## 产物、进度与机器诊断

[ECOCraftingOutputClaimSink.claimCraftingOutput](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputClaimSink.java) 接收 `ECOCraftingOutputClaimRequest(jobId, expected, actual, amount, mode)`，统一完成任务身份、预期需求、实际产物路由与记账。预期 Key 和实际 Key 可以不同。

生产者只从物理缓存移除返回的 `claimedAmount()`，未认领部分保留。查看 `deliveredToRequester()`、`deliveredToNetwork()`、`storedInCpu()` 区分去向；已认领部分不能再从另一条路径交付。`SIMULATE` 不交付物资。

| 入口 | 责任 |
| --- | --- |
| [ECOCraftingOutputRouter](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputRouter.java) | 按任务 ID 向 CPU 路由产物 |
| [ECOJobOutputReceiver](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOJobOutputReceiver.java) | 接收 Worker 产物与多余产物 |
| [ECOVirtualCraftingCompletionSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/completion/ECOVirtualCraftingCompletionSink.java) | 接受虚拟完成次数，不等于整个任务结束 |
| [ECOCraftingProgressSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressSink.java) | 报告已完成工作，不交付资源 |
| [ECOCraftingProgressView](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressView.java) | 读取进度、耗时、各 Key 类型工作量及可选父订单进度 |

产物路径已经记录完成量时，不再重复报告进度。本分支没有可注册的机器状态读取器；供应器可通过 [ECOProcessingTargetProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingTargetProvider.java) 提供加工目标。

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

可写节点服务实现 [IECOPatternStorage](../src/main/java/cn/dancingsnow/neoecoae/api/IECOPatternStorage.java)，`KnownUnique` 方法仅供已证明无重复的调用使用。目录宿主通过 [PatternStorageHost](../src/main/java/cn/dancingsnow/neoecoae/api/PatternStorageHost.java)、[AuxiliaryPatternHolder](../src/main/java/cn/dancingsnow/neoecoae/api/AuxiliaryPatternHolder.java) 提供真实槽位、修订号与稳定内容顺序。本分支的宿主接口没有 `allowsPatternMigrationSource()` 迁移来源授权方法。

ECO 目录宿主无需实现 AE2 的 `PatternContainer` 即可参与索引。在 [PatternCatalog.PatternLocation](../src/main/java/cn/dancingsnow/neoecoae/grid/pattern/PatternCatalog.java) 中，`bus()` 返回 ECO 宿主，`physicalSlot()` 标识对应的物理槽位。对于未实现 ECO 宿主接口的外部 AE2 容器，`bus()` 返回 null，`eco()` 为 false。使用终端功能前请检查 `container()`，仅参与目录索引的宿主会返回 null。若同一对象实现两个接口，两个访问器均返回该对象。原有的 `PatternLocation(PatternContainer, int)` 构造器仍可使用。

样板目录和符合迁移来源条件的宿主均从 `getPatternSlotInventory()` 的第 0 槽开始，按 `getPatternSlotCount()` 确定有效范围。有效槽数最少为 0，最多为实际库存大小。缩小范围会保留隐藏槽中的物品。即使有效槽数为 0，宿主仍可独立提供辅助容器的内容、修订号和可用空间。

附属样板总线若使用自有库存，应在服务端线程更新库存后、通知预览界面前调用 `IECOPatternStorageService.onPatternSlotsChanged`。传入批次开始前的修订号和所有变动的物理槽位，布局或有效槽数变化时传 `{-1}`。样板目录也会核对非内置宿主的修订号和有效槽数作为兜底。

外部候选通过 owner UUID 认领；所有退出路径释放认领，源槽清空后删除候选。扫描未 ready 不阻止处理已发现候选；拓扑变化后丢弃旧槽位引用。

## 存储盘与精确数量

终端精确数量源可以实现 `crafting.display.terminal.SparseExactAmountSource`，只报告普通 long 列表无法准确表达的资源；`neoecoae$exceptionalAmount(key)` 返回 `null` 表示普通列表已准确表达该资源，或资源当前不可见。稀疏查询与普通列表必须使用相同的过滤、访问和恢复锁规则。结合 `StorageListingDelta` 时，版本必须覆盖精确数量变化，即使 long 投影保持不变。已有 `ExactAmountSource` 与 `CombinedExactAmountSource` 实现继续有效；后者新增的三参数枚举重载允许可信的普通数量使用原始 long 回调，默认仍调用原有精确回调。

`ECOStorageCells.register(IECOCellHandler)` 注册盘处理器；`getCellInventory(stack, saveProvider)` 可能返回 null。宿主更换盘或卸载时调用 `releaseCellInventory`，处理器按实际所有权保存并释放状态。[IECOStorageCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCell.java) 为库存契约，[IECOStorageCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCellItem.java) / [IBasicECOCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IBasicECOCellItem.java) 提供物品能力。

`ICellHost` 的安装参数为恰好一张有效盘，移除参数为 null；`ItemStack.EMPTY` 不是移除请求。先查询 `isItemValid/canExtractCell`，调用 void 的 `setCellStack` 后重读槽位确认，再转移源/旧盘。不要直接修改 `getCellStack()` 返回的活栈。[IECOStoragePriorityHost.setStoragePriority](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStoragePriorityHost.java) 在服务端保存并刷新挂载。

附属驱动器挂载存储盘时，请使用 [`StoragePriority.mountPriority(hostPriority, cellPriority)`](../src/main/java/cn/dancingsnow/neoecoae/api/storage/StoragePriority.java)。该方法将主机优先级与单盘的有符号偏移量相加，超出 `int` 范围时取对应的上下限。主机优先级为 `Integer.MAX_VALUE` 时，偏移量 `0` 保持该值。无限存储视图调用布尔重载并传入 `false`，此时得到 `Integer.MAX_VALUE - 1`。已弃用的 `gui.storage.StoragePriority` 保留为二进制兼容入口，转调上述 API。

`ECOBigIntegerStorage.insert(storage, key, amount, mode, source)` 返回**已插入数量**，剩余量为提供量减去返回值。long 范围使用普通 AE2 插入；超 long 时优先精确库存，否则仅尝试一段 `Long.MAX_VALUE`，不会自动循环搬完。精确实现返回值必须在 0 与提供量之间。`extract(...)` 返回实际提取量，优先调用 `extractBigInteger`；默认实现只执行至多 `Long.MAX_VALUE` 的普通提取，不保证一次取完。

| 可选能力 | 条件 |
| --- | --- |
| [IECOStorageMigrationCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageMigrationCell.java) | 无损枚举、清空、模拟、持久化与恢复均实现后才参与迁移；超 long 库存还需实现精确数量读取和插入 |
| [IECOBulkMarkableCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkMarkableCellItem.java) | 开启压缩标记 UI，不注册库存后端 |
| [IECOBulkDisplayCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkDisplayCell.java) | 提供完整压缩链与实际生效的显示截止等级 |

本分支没有 `INativeMEStorageRestrictedItem` 通用插入限制接口；具体盘的原版 ME 驱动器兼容以其实际实现为准。无限盘仍须具备完整迁移实现与明确资格。

### 单盘优先级

每台主机持有一个 [ECOStorageCellPriorities](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageCellPriorities.java) 实例。调用方应在所属服务端线程上处理请求，先校验玩家的菜单或等效请求上下文。只提供当前属于该主机的驱动器，排除仅供展示的条目。两端读取时都可能多次调用 `canConfigure`，请保持该判断无副作用。客户端只检查本地可判断的条件。服务端应检查结构是否成型、玩家所在世界、交互距离，并执行宿主定义的额外玩家或网络权限规则。

`resolve()` 检查宿主交互权限、驱动器归属与位置、本次安装的 UUID 和盘的可配置状态。[IECOConfigurableCellDrive.canExtractCell()](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellDrive.java) 判断盘能否取出，玩家权限由宿主提供的判断条件校验。直接调用 `setConfiguredCellPriority()` 时，调用方必须先确认有权修改。

- `getSelectedTarget()` 直接返回保存的目标，不做校验。该目标可能已经失效，不能作为授权凭证。`getPriority()` 和 `getSelectedPriority()` 都会重新解析目标，失败时返回零。零也是合法的优先级。
- 在服务端，`select()` 解析失败会清除该玩家的选择。`setPriority()` 和 `changePriority()` 各自重新解析传入的目标，无需预先选中。解析失败时保留原选择，成功时先选中目标再写入。按增量调整时，结果限制在 `int` 范围内。
- 客户端忽略上述三项操作。主机不再需要某位玩家的选择时，调用 `clear(player)` 清除该玩家的记录。

### 已安装存储盘的工作台

在放置于世界中的控制器方块实体上实现 [IECOConfigurableCellHost](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellHost.java)，将 `StorageHostUI.CellActions.openConfiguration` 接到 `openCellConfiguration`。四参数构造器和 `CellActions.NONE` 均不提供此操作。在所属服务端线程上，调用方应先校验当前菜单或等效的请求上下文。默认方法要求玩家与控制器处于同一世界且光标为空。若主机使用 LDLib 方块界面以外的菜单，请覆盖 `returnToCellWorkbenchHost`。

工作台可能在两端多次调用 `canPlayerInteract(player)`，请保持该判断无副作用。内置主机检查玩家所在世界、控制器方块类型，以及玩家到控制器中心的距离是否在 8 格以内。客户端只检查本地可判断的条件。最终决定由服务端作出，附属定义的额外玩家或网络权限规则也必须在服务端执行。

`getStorageDrivesForIntegration()` 只返回当前属于该主机的驱动器，排除仅供展示的条目。打开时，服务端检查结构是否成型、宿主是否允许交互、驱动器归属、本次安装的 UUID 和盘的可配置状态。工作台还会核对查看者，并在服务端确认仍为原物品栈。[IECOCellWorkbenchDrive.canExtractCell()](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOCellWorkbenchDrive.java) 判断盘能否取出，玩家权限需单独校验。获准进入工作台的玩家可以按工作台规则配置和取盘，当前没有只读模式。

## 工作站配方与模块

[LargeWorkstationRecipes](../src/main/java/cn/dancingsnow/neoecoae/recipe/LargeWorkstationRecipes.java) 的 `getAll(level)` 返回展示代表，`getGroups(level)/getGroup(level, id)` 提供配方组，`getAvailable(level, LargeWorkstationModule)` 返回当前模块可执行的变体。组的 `availableVariants(module)` 保留各来源的原始批量与费用；`findScaled` 返回的实际变体 ID 用于保存任务。展示代表不代替执行权限，也不能将大批量配方缩为任意小批量。

[LargeWorkstationRecipe](../src/main/java/cn/dancingsnow/neoecoae/recipe/LargeWorkstationRecipe.java) 保留源 ID/类型、输入输出、加工时间与 AE/FE 成本，`processing(ticks, feEnergy, feAlternative)` 描述来源配方的时间/FE 合同。`energy()` 为 AE 预算；AE 与 FE 均非零且非 alternative 时同时支付，alternative 时二选一，FE-only 的 AE 设零。当前 20.5.2 修订中，大型集成工作站实际新批次固定为 1 tick；JEI/EMI 继续展示来源时间，吞吐由并行数量决定。来源时间不能用作运行进度时长。

### Forge 附属扩展

使用 `api.extension.ECOAddonApi.supports(feature)` 检查能力。注册项使用附属自己的资源 ID，优先级高的先匹配，同级按 ID 排序。请在两端初始化时注册一致的业务规则，模型在客户端烘焙前声明。

- `ECOWorkstationRecipeAdapters` 按原配方类型查找适配器，返回值必须保留配方 ID 和类型。新增适配限常规、AdvancedAE、ExtendedAE 和 AE2LT。注册或注销适配器、模块卡后，下次查找会重建索引。已接受的批次沿用锁定的费用和产出。
- `ECOWorkstationModules` 可为以上三种联动来源指定专用卡。卡物品须独立，常规配方始终可用。用 `group.upgradeCards()` 查询展示卡片，用 `LargeWorkstationRecipes.findForModule` 按主机实际安装的卡匹配。原枚举和存档方块状态保持兼容。
- `ECOPowerProfiles` 提供包含存储盘消耗的完整待机功耗，返回空值则继续匹配。更新已加载主机时调用 `refreshIdlePower()`。`IECOTier.supportsFeature` 分别控制网络交换、虚拟合成、无限存储主机和存储盘能力。
- `ECOMultiblockDefinitions` 提供搭建定义。`ECOMultiblockParts` 和 `ECOMultiblockRequirements` 参与结构校验。有业务行为的核心仍须提供兼容的方块实体、朝向和等级。用 `ECOMultiblockReplacement.begin` 开启替换会话并在结束时关闭。
- `IECOComputationCellItem` 和 `ECOComputationCells` 描述计算晶阵的等级和容量。`ECOComputationModels` 可按主机方块和等级注册线缆，动态模型还需调用 `registerAdditionalModel`。
- `ECOStorageChannelDisplays` 提供别名、名称、顺序、颜色、图标和色带。图标与色带使用 8×8 纹理。`INativeMEStorageRestrictedItem` 可按物品栈限制原生 ME 箱和驱动器的插入。

大型工作站使用 `getTemperatureKelvin()` 读取开尔文；旧 `getTemperature()` 保留 0–100 刻度。智能冷却控制器使用 `getTargetTemperatureKelvin()` 和 `setTargetTemperature(double)` 读写开尔文；原整数读写方法仍按旧百分比工作。

### 自定义工作站冷却

`CoolingRecipeBuilder.workstationCoolingRate(double)` 和 `workstationParallelism(int)` 对应 JSON 的 `workstation_cooling_rate` 与 `workstation_parallelism`，也可用 KubeJS 同名驼峰方法。速率单位为 100 mB/t 下的 K/s，MEDIUM 按温差缩放。并行上限仅用于 NONE 模式的主动冷却超频批次。正等级的默认值按 0、2、6、9 档线性插值，超过 9 档沿用第 9 档默认值。省略或填零使用默认值。过热恢复使用 `data/neoecoae/tags/fluids/workstation_recovery_coolants.json`，默认含凛冰溶液，仍需有效配方。虚拟合成的冷却液注册独立生效。

## 内置档位数值

档位数值回调收到内置档位和默认 [ECOTierValues](../src/main/java/cn/dancingsnow/neoecoae/api/ECOTierValues.java)，返回完整替换值（可用 `withCpuThreads` 等改单项），返回 null 交给下一个回调。可替换合成并行、超频并行、计算并行、线程数、闪存晶阵字节数和部件默认待机功耗；存储盘容量与储电方块容量在物品/方块实体创建时固定，不在此列。必须在 setup 阶段于两端注册，且结果只依赖参数：线程数决定线程核心的 CPU 槽位，已加载的核心不随之改变，调小后超出的已存任务不会恢复。`ECOTier.getDefaultValues()` 返回内置原值。自定义 `IECOTier` 直接实现对应 getter，不经过此回调。

## 多方块分阶段替换

在服务端线程、改动任何方块前调用 `ECOMultiblockReplacement.begin(level, hostPos, targetFootprint, 100)`。传入完整的目标结构坐标，包括复用的部件。会话会自动加上主机和旧集群成员，拒绝区块未加载或范围重叠的请求，临时保持相关区块加载，并解除旧集群而不清除成型外观。ECO 仅在会话覆盖坐标暂停内置主机和结构重算，其他机器仍可正常建造和运行。

跨 tick 保存返回的 `Session`，每步调用 `session.replace(pos, expectedState, displayState)`；返回 `false` 时先处理失败，不要推进进度。API 原样写入传入的状态，方块移除/放置回调仍正常执行；附属负责给新方块选定 `formed`、朝向和可见性，并同步自有渲染字段。会话不是区域保护，不阻止玩家改动，也不负责转移库存或任务、扣料或退款。自定义主机 tick、外观覆写和计算器应先检查 `ECOMultiblockReplacement.isActive(level, pos)`，包括 `super.updateState(...)` 之后自行写外观的地方。不要为会话手动设置主机的 `buildInProgress`。

最后一步后调用 `session.close()`，解除预留并从当前位置的主机发起一次重建。超时（1–1200 个服务端 tick）同样会关闭会话；异步调度的迁移步骤继续前先用 `session.isOpen()` 检查。关闭不会回滚方块；若结构不完整，仍加载且未加入集群的 ECO 部件会刷新为未成型外观。停服或维度卸载会清理运行时会话；需要重启续跑时，由附属保存迁移进度和资源归属，恢复写入之前重新开启会话。

## 面板与模型

在自身坐标托管独立合成接口的方块实体可实现 `CraftingPatternMenuHost`。菜单解码、有效性校验和预览同步共用同一个接口实例。服务端应提供不可变的布局键，原槽位地址失效时更新它。使用 `BlockUIMenuType.openCraftingPatternInterface(player, delegate)` 打开接口菜单。

主机子类可覆盖 `getCraftingControllerPanelState` 或 `getComputationControllerPanelState` 描述面板成员。`isCraftingPanelVirtualMode` 和 `getVirtualCraftingBlockedNotice` 分别影响合成容量显示和阻塞提示。内置驱动器通过 `ICellHost.getBuiltInCellForDisplay` 提供只读盘图标。存储主机可覆盖 `hasBuiltInInfiniteComponents` 将无限组件槽设为只读。

存储主机子类可覆盖 `ECOStorageSystemBlockEntity#getBuiltInInfiniteComponentCount()` 声明固定的内置数量。正数替代实体槽用于组件准入判断和只读显示；返回 64 即满足组件要求，不会生成物品。客户端和服务端必须返回相同数量。返回 0 保留原有实体槽，硬盘和存储域仍按原规则校验。

不落世界的内置存储驱动器可在所属主机加载且成型时计入无限模式。`getBuiltInCellForDisplay` 必须返回实际安装的盘堆栈而非副本，并禁止取出。内置盘必须始终为空，且通过原有档位和空盘检查；它不会挂载为普通库存，也不会参与旧盘迁移。

在 Forge 注册事件中，将自定义档位与盘类型注册到 [NERegistries.Keys](../src/main/java/cn/dancingsnow/neoecoae/all/NERegistries.java) 对应同步注册表中，以两端相同 ID 注册。实现 `IECOTier` 的必需参数，组件兼容用 `supportsComponentTier`。此接口没有 `supportsFeature` 或建造定义重载。注册表在初始化后才可用，不在静态初始化中读取。

`IECOTier.getPanelTierName()` 提供名称，`getHostMarkerTexture()` 提供标记，`getPanelAtlas(String)` 为当前档位替换完整图集。返回 null 使用默认外观。图集优先级：档位 → 本分支 UI 兼容层的全局 `ui-eco` provider → 原图。替换图保持原尺寸与裁剪布局。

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

`ECOCellModels.register`、`ECOComputationModels.registerCellModel/registerCableModel` 在客户端注册模型。物品延迟注册使用 `Supplier<? extends Item>`；线缆注册签名为 `(IECOTier, ResourceLocation normalModel, ResourceLocation formedModel)`。本分支没有按宿主方块的线缆注册重载、动态模型 provider 或 `registerAdditionalModel` 入口。额外模型使用 Forge 客户端模型事件注册。面板 provider 只更换图片，不改变按钮或业务语义。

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

本分支的专项记录：[ECO CPU 提交反馈排查](diagnostics/ECO_CPU_SUBMISSION_INVESTIGATION_ZH_CN.md)、[GTLCore 样板供应器兼容](compatibility/GTLCore_PATTERN_PROVIDER_ZH_CN.md)。其中的验证结论仅对应记录时的版本和环境，不代表任意整合包均已验收。

`isFePreferred()` 读取控制器保存的供能优先级，`togglePowerPriority()` 仅在所属服务器线程切换。付款先使用优先能源，缺口按 AE2 配置汇率由另一种补足；独立 AE/FE 预算相加，alternative 配方在接单时选择一项预算。切换优先级不重新定价已接批次。`NEIntegratedWorkingStationCluster.getInputHatch()` 仍返回下层普通输入仓，`getSmartCoolingController()` 返回主机正后方的可选上层控制器。两者可以同时存在，调用方均须保留判空。
