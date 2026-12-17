# 跳广告拿奖励 v2.5.10-test

## 背景

2026-12-17 用户从微信内做了小版本热更新，APK 版本仍是 8.0.81 / 3240，但微信内部版本从 `671109424` 变成 `671109425`。

更新后：

- 模块的 `ps1.b3.h`、bridge、reader 锚点仍正常
- 日志里不再出现 `direct worker rewardedTime=1 patched path=WAGame.js`
- 广告正常播放，但直玩广告不再 1 秒结束，关闭后没有“已获得奖励”

## 本版

在 Java 层直接改直玩广告启动配置，不再只依赖 WAGame.js 文本补丁：

- hook `AppBrandInitConfigWC` 构造完成
- 读取 `referrer.F` 的 `g`（privateExtraData）和 `f`（extraData）JSON
- 若包含 `directGameInfo`，把 `directGameInfo.fromInfo.rewardedTime` 改成 1 秒
- 保留 v2.5.9 的 WAGame.js 文本补丁和普通激励视频逻辑
- 保留 WxStealth、随机 JS guard、停止 SDK 转储

## 版本

- 2.5.10-test / versionCode 60
