# AGENTS.md

本文件内容与[Contribute](Contribute.md)一致

## 开始之前

- 搜索已有 Issue 和 Pull Request，避免重复。
- 较大的功能、玩法调整、公开 API 变更或破坏性改动，先开 Issue 说明目标和方案。
- 任何新功能均必须交予策划进行审核。
- 项目介绍见 [README_ZH_CN.md](README_ZH_CN.md)，附属接入见 [中文 API](docs/API_ZH_CN.md) / [English API](docs/API.md)。
- `docs/` 只维护 API；不新增开发流程、机制介绍、性能报告或历史记录。
- 策划**必须知情**任何新玩法(参考两次预期之外的内容)
- 玩法内容维护在 `guidebook/`，版本更新维护在 `change/CHANGELOG.md`。

## 代码

- 提交前请审查每一处改动。只提交你能解释其作用、原因和影响的代码。
- 禁止提交未经本人审查的 AI 代码。使用 AI 辅助时，必须亲自阅读、修改并验证后再提交；不能把 AI 输出原样粘进 Pull Request。
- 不要提交你没有运行过的代码。至少完成本地编译；涉及行为变化时，补上对应测试或游戏内验证。
- 重点检查 AI 容易写错的地方。例如：物品、流体和能量是否守恒，数量是否被截断，服务端是否引用了客户端类，以及是否绕过了现有注册和数据生成。
- 第三方 Mixin 按 `mixins/<modid>/` 分包，加载管理统一在 `ECOMixinLoadConfig`。
- 集成类按照 `integration/<modid>/` 去存放
- 集成类涉及到共用代码需要存放到 `integration/common/`
- 性能优化相关需要[遵循循证软件工程](https://en.wikipedia.org/wiki/Empirical_software_engineering)、[帕累托最优](https://en.wikipedia.org/wiki/Pareto_efficiency)、[哈佛引用体系](https://en.wikipedia.org/wiki/Parenthetical_referencing)、[滚雪球文献检索法](https://www.wohlin.eu/ease14.pdf)等基本原则，并且需要留下基准与数据。而非只是“claude,帮我列出10个更好的算法”

## 提交与验证

- 一个 Pull Request 只解决一件事。不要把无关重构、格式化、依赖升级和功能改动混在一起。
- 小修复、翻译、文档勘误和明确的缺陷可以直接提交 Pull Request，并在说明里关联相关 Issue。
- 任何携带有 AI 共同提交和未经任何游戏内验证的 PR 都会被关闭
- 根据改动范围验证相关功能，需要附上相关说明
- 性能优化相关的需要附上相关数据对比，而不只是“我优化了xx”