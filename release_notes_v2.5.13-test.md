# 跳广告拿奖励 v2.5.13-test（修复新版脚本加载链）

## 根因

反编译新版微信（Tinker dex classes7）后确认：

- 新版游戏服务 `je.a` 的 `h0`（日志 `WAGameAppServiceWC.init`）直接：
  - `os1.f.f("wxa_library/android.js")`
  - `os1.f.f("wxa_library/NativeGlobal-WAGame.js")`
  - `ICommLibReader.n("WAGame.js")`
- `ICommLibReader.n(String)` 的具体实现是 `AbsReader.n()`，内部用 `a(str)` 读流，再 `os1.f.d()` 转字符串
- 旧模块只 hook 了：
  - `ps1.b3.h` 文本注入
  - `AssetReader.t` / `WxaCommLibRuntimeReader$PkgReader.t`（FD 绕过）
- 新版 WAGame.js / NativeGlobal-WAGame.js 不再经过这些旧入口，所以日志里只有 `injector hooked`，没有 `inject script`、`sdk patched`、`direct worker rewardedTime=1`、`WeAppRewardAd_Show`

这解释了为什么更新微信内部版本（或基础库）后突然失效。

## 本版

新增两条返回文本上的补丁：

- hook `os1.f.f(String):String` 后处理返回值
- hook `com.tencent.mm.plugin.appbrand.appcache.AbsReader.n(String):String` 后处理返回值
- 对拿到的 WAGame / WAGameAd / WAGameDirectGameWorker 文本调用 `patchAdSdk`
- 诊断日志新增：
  - `wxa asset read: ...`
  - `commlib text read: ...`
  - `wxa asset loader hooked: os1.f.f`
  - `commlib text reader hooked: AbsReader.n`

保留 v2.5.12 的 Worker 消息补丁和 v2.5.9 的直玩/激励视频逻辑。

## 版本

- 2.5.13-test / versionCode 63
