# 跳广告拿奖励 v2.5.16-test（对真实 Application ClassLoader 重新装钩）

## 关键发现

- v2.5.15 日志里的 `cl=...` 显示模块拿到的 classloader 是：
  `dalvik.system.PathClassLoader[DexPathList[[zip file ".../base.apk"], ...]]`
- 但系统日志显示 WeChat appbrand 进程实际加载的是：
  `/data/data/com.tencent.mm/tinker/patch-43cd965a/dex/tinker_classN.apk!classes9.dex / classes13.dex / classes17.dex`
- 说明微信热更新后实际运行的类是 TinkerClassLoader 里的补丁类；LSPosed 先给到的是 base PathClassLoader。
- 旧模块所有 hook 都挂在 base 类上，热更新后的 Tinker 类没有被 hook，因此：
  - 广告正常显示
  - 但不 1 秒
  - 关闭不到账
  - 旧钩子全部没有运行日志

## 本版

- 在 wx appbrand 进程 hook `android.app.Application.attach` / `onCreate`
- 在 Application 创建时取真实 `getClassLoader()`
- 如果真实 ClassLoader 与 base 不同，日志输出 `active app classloader=...`，并用真实 loader 再执行一遍 `WxHook.hook`
- 额外保留 v2.5.15 的 ClassLoader.loadClass 监视和文本入口兜底

## 实测结果

2026-12-17 18:21 日志确认：

```text
active app classloader=dalvik.system.DelegateLastClassLoader
wxa asset read: wxa_library/NativeGlobal-WAGame.js
commlib text read: WAGame.js
direct worker rewardedTime=1 patched path=WAGame.js
commlib text read: WAGameDirectGameWorker.js
sdk patched path=WAGameAd.js ox=pE reward=Kj close=UQ delta=868
```

说明真实运行的 classloader 是 Tinker patch 的 `DelegateLastClassLoader`，重装后所有旧入口已命中。

## 版本

- 2.5.16-test / versionCode 66
