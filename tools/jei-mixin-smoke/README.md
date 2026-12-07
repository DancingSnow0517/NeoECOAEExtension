# JEI 配方界面 Mixin 验证

在 Java 17 下对所选 JEI 正式 JAR 应用生产代码中的配方高度和数量装饰 Mixin，再以 `-Xverify:all` 加载转换后的类。不需要启动游戏。

使用项目默认 JEI：

```powershell
.\build-local.ps1 -GradleArguments @('-I', 'tools/jei-mixin-smoke/verify.init.gradle', 'verifyJeiLayoutMixins', '--console=plain')
```

使用崩溃报告中的 JEI 15.74.0.232：

```powershell
.\build-local.ps1 -GradleArguments @('-I', 'tools/jei-mixin-smoke/verify.init.gradle', 'verifyJeiLayoutMixins', '-PjeiVersion=15.74.0.232', '--console=plain')
```

验证 JEI 15.75 的数量装饰兼容：

```powershell
.\build-local.ps1 -GradleArguments @('-I', 'tools/jei-mixin-smoke/verify.init.gradle', 'verifyJeiLayoutMixins', '-PjeiVersion=15.75.0.244', '--console=plain')
```

JEI 15.75 应输出三条 `JEI_MIXIN_VERIFIED`；没有装饰器的旧版应输出两条。转换后的类位于 `build/jei-mixin-smoke/<JEI 版本>/`。该检查覆盖真实 Mixin 应用和 JVM 类验证；游戏内显示仍需单独验证。
