# 跳广告拿奖励 v2.5.3-test

测试版：加入微信侧防检测，包含 v2.5.1 的奖励结算修复和 v2.5.2 的快速连点修复。

## 防检测改动

- 微信包列表隐藏
  - 在微信所有进程 hook `ApplicationPackageManager`
  - 过滤 `queryIntentActivities` / `getInstalledPackages` / `getInstalledApplications`
  - 对 `getPackageInfo` / `getApplicationInfo` 查询本模块包名时抛 `NameNotFoundException`
- 微信 Xposed 堆栈检测绕过
  - hook 微信 8.0.81 的 `com.tencent.mm.app.k3.a(StackTraceElement[])`，固定返回 `false`
  - 对应 WeKit 的「禁止微信检测 Xposed」实现
- 试玩跳过 JS 不再使用 `__biliWxPlayable` 固定全局变量，改为随机属性名
- 不再把 `WAGameAd.js` / `WAAppAd.js` 落盘到 `/sdcard/Android/media/com.tencent.mm/bili_unlockad_sdk_*`

## 参考

- WeKit 的 `PreventXposedDetection.kt`、`HideModuleFromAppList.kt`
- 微信官方《激励广告反作弊》：游戏端可开启服务端验证（SSV），专门防“直接跳过广告获取奖励”
  - 若群友遇到的是开启了 SSV 的小游戏，客户端防检测无法伪造微信服务端回调；该情况需要游戏自身判定，不是 LSPosed 检测

## 版本

- versionName：2.5.3-test
- versionCode：53
- SHA-256：`43B5127C6EA8F1390BBACE9AC81768A1AAEC142F3ADB13AEDB8EE5F8D99DAA7B`
