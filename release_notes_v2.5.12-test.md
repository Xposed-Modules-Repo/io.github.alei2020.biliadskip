# 跳广告拿奖励 v2.5.12-test（Java 层 Worker 消息补丁）

## 背景

- 微信内部版本 671109425 后，v2.5.11 诊断日志仍没有 `inject script` 和新广告事件
- v2.5.10 的 AppBrandInitConfig hook 也没有找到 directGameInfo
- 旧版 WAGame.js 通过 `updateWxConfigInfo` 把 `directGameInfo` 发给 DirectGame Worker；该消息在 Java 层经过 WorkerContainer 的 `postMsgToWorker`

## 本版

在 Java 层直接改发往 Worker 的消息：

- hook `com.tencent.mm.plugin.appbrand.wa.postMsgToWorker`
- 字符串参数包含 `directGameInfo` 时，把其中的 `"rewardedTime":N` 改成 1
- 保留 v2.5.11 的诊断日志、v2.5.10 AppBrandInitConfig hook 和普通激励视频逻辑

## 版本

- 2.5.12-test / versionCode 62
