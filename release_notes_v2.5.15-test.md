# 跳广告拿奖励 v2.5.15-test（任意 ClassLoader 兜底挂文本入口）

## 背景

- 用户澄清：广告能正常出来，只是不变 1 秒，关闭后不到账
- 我手动点“80 免费”也复现了：先后出现 30 秒直玩广告、28 秒 / 14 秒激励视频广告；模块日志没有任何 mbAd / 新脚本读取日志
- v2.5.14 的 `os1.f.f`、`AbsReader.n`、`WAGameAppServiceWC.init` 钩子都只在 app 主 classloader 安装，且都没被调用
- 怀疑新版基础库在独立 DexClassLoader / ClassLoader 里加载 WAGameAppService 相关类，`lp.classLoader` 上的钩子打不到

## 本版

- 新增 `ClassLoader.loadClass` 监视
- 只要任意 classloader 加载以下类，就按实际 Class 对象补挂：
  - `os1.f` → f(String):String 返回后 patch
  - `je.a` → h0 记录 WAGameAppServiceWC.init
  - `com.tencent.mm.plugin.appbrand.appcache.AbsReader` → n(String):String 返回后 patch
- 每个 Class 只挂一次，避免重复
- 文本入口日志会带上 classloader
- 保留 v2.5.14 顺序与全部旧逻辑

## 版本

- 2.5.15-test / versionCode 65
