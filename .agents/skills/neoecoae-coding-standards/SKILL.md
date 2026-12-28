---
name: neoecoae-coding-standards
description: 用于 NeoECOAE Forge 1.20.1 的开发、移植和审查，核对合成、库存、工作站、多方块、附属、界面与旧存档。其他版本使用各自工程约定。
---

# NeoECOAE Forge 1.20.1

## 开始工作

先读 AGENTS.md，检查分支、工作树、未跟踪文件和目标改动。调查保持只读。按当前 Forge 调用链检索同类实现、注册和验收入口。参考其他版本前先获取远端，保持移植基线与现有公开契约。核对 gradle.properties、build.gradle、porting/dependencies.lock.json 和实际 JAR，尤其是可选模组方法描述符与返回语义。

## 实现

- 使用 Java 17、Forge Capability、NBT、FriendlyByteBuf 及本版的菜单和 LDLib 适配。沿用 NeoECOAE.MOD_ID、NeoECOAE.id 和已有注册器。保持旧存档缺省值和精确数量，服务端加载路径隔离渲染类。
- Java 标识符、注释、日志、异常使用英文。基本类型与 String 显式声明，其他类型在推断不改变语义时用 var。分支和循环分行加大括号。遵循包级空值约定，显式标注可空位置。只整理触及的代码。
- 优先扩展已有规则类，方块实体采集状态并应用结果。第三方适配放 integration/<modid>/，共享逻辑放 integration/common/。优先使用公开回调，注入放 mixins/<modid>/，核对 ECOMixinLoadConfig 及 neoecoae.mixins.json 和独立兼容配置。
- 玩家文本使用翻译键，英文从数据生成源维护，中文写入语言 JSON。同步维护 guidebook/ 与公开 API 的中英文文档。

## 按调用链核对

- 规划从 ECOPlanningService 到 CraftingNetworkCompiler、ComponentPlanner、JointRouteOptimizer。分清首解、缩量探测、优化与取消。先保证整单可执行，再看样板优先级和成本。保留循环启动种子、替代品、工具耐久、返还物、字节预算与 PlannerAmount 精度。
- 发配核对 ECOCraftingCPULogic、ECOBatchExecutor、ECOCraftingOutputDelivery 和 ECOCpuInventoryReturn。保留 Thunderbolt 注入位置、GTM/GTL 按批电路和 AE2LT 订单归属。区分批次与份数，核对 Forge 服务器截止时间单位。
- 守恒按完整资源键逐项验证。取出量等于确认交付、确认退回、仍持有和未知冻结四部分之和。模拟不结算，明确拒绝保留所有权，部分接受只扣确认量。外部调用后异常、回执缺失或越界时保留证据并隔离，禁止自动重放、退款和掉落。核对取消、断网、换网、拆机、二次读档及超 long 数量。
- 大集成保留常规、AAE、EAE、AE2LT 四类。核对模块、配方来源、锁定批次、AE/FE、闪电、冷却液与副产物。检查断电、输出堵塞、补批和旧温度格式。结构终端仅显示提示，三类主机搭建窗口保持四行和右上角返回。增量搭建复核方向、镜像、占用、扣料、回滚和结构归属。
- 菜单操作由服务端复核玩家、距离、菜单、物理槽位与安装身份。核对分页乱序、隐藏槽、快速移动、重登和专服分端。

## 验证

通过 build-local.ps1 串行执行 compileJava、按需 runData 和 build。优先复用现有验收入口，仅针对可复现的风险增加验证。性能结论保留同负载前后数据和样本限制。分别说明编译、探针、成品 JAR、启动和游戏交互，跳过的测试不能计为通过。提交前检查 git diff --check 与实际差异，每阶段只提交相关文件，使用中文说明。
