# 跳广告拿奖励 v2.5.5-test

测试版：彻底去掉试玩跳过后的 `q.destroy()` / `t.mb` 清理，解决后续广告不再显示。

## 背景

v2.5.4 软重启后的实测日志：

- 18:40:04 OnClose forced
- 18:40:15 WeAppRewardAd_Show
- 18:40:25 OnClose forced
- 之后多次 `sdk patched` / Create / OnLoad，但没有新的 `WeAppRewardAd_Show`
- 表现：偶尔命中一次，大部分尝试没有奖励

`q.destroy()` 无论立即清空还是 Promise 后清空，都会破坏广告 SDK 的可复用 mb 连接。本次完全不做 destroy。

## 调整

- 试玩跳过只执行：
  - `t.isEnded = true`
  - `reward.call(this, 0, true)`
  - `close.call(this)`
- 不再调用 `q.destroy()`，不再改 `t.mb`
- 保留：
  - 随机 JS guard 属性
  - 微信包列表隐藏
  - Xposed 栈检测绕过
  - 停止 SDK 转储

## 版本

- versionName：2.5.5-test
- versionCode：55
- SHA-256：`3F4EC8F72CE39F6604B18DB2AE0F39D77F75F4B6C9134BDE891FFB0A93BFF9D9`
