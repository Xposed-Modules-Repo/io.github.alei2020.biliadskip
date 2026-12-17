# 跳广告拿奖励 v2.5.11-test（广谱诊断广告新链路）

## 背景

- 微信内部版本从 671109424 升到 671109425 后，直玩广告不再 1 秒，关闭无“已获得奖励”
- v2.5.10 的 Java 直玩配置 hook 已安装，但日志中没有出现 `direct config rewardedTime`，说明没有找到对应 directGameInfo
- 广告能播放，但模块日志没有任何 `WeAppRewardAd_Show` / `OnClose` / `WAGame.js` patch，说明新版本广告链路换了入口或脚本

## 本版

只加诊断日志，不改奖励逻辑：

- `hookInjector` 记录所有注入脚本路径，查找新版本实际加载的广告脚本
- `hookBridge` 记录所有非 mbAd 的 `subscribeHandler` 事件类型和 payload
- `invokeCallbackHandler` 日志放宽到包含 reward / isEnded / isRewarded / DirectAd / ADOnCloseCallback / hostSettled
- 保留 v2.5.10 的 Java 直玩配置 hook 与 v2.5.9 逻辑

## 版本

- 2.5.11-test / versionCode 61
