# 跳广告拿奖励 v2.5.8-test

## 为什么 v2.5.7 仍有失败

v2.5.7 的直玩补丁没有命中：

- 日志里多次出现：
  - `direct countdown pattern missing path=WAGameAd.js`
  - `direct host expose pattern missing path=WAGameAd.js`
- 普通激励视频正常：19:07–19:09 共 6 次 `WeAppRewardAd_Show` → `OnClose forced isEnded=true`
- Android 的直玩广告 UI 实际由 `WAGameDirectGameWorker.js` 实现；此前模块的 SDK 候选名单没有这个文件（文件名不含 ad），也没有对没有 `PLAYABLE_FIRST_FRAME_READY` 的脚本执行直玩补丁

## v2.5.8 改动

- SDK 候选加入：
  - `WAGameDirectGameWorker.js`
  - `WAPCAdapterAppIndex.js`
  - `WAPCAdapterGameIndex.js`
- 直玩补丁独立于 `PLAYABLE_FIRST_FRAME_READY` 执行：
  - `WAGameDirectGameWorker.js` 的 DirectAd 倒计时第一次 tick 强制完成
  - 宿主 `DirectAdViewExpose` 提前 `_settleReward()`
- 普通激励视频逻辑保持：`isEnded`、reward、close、destroy→Promise 后清空 `t.mb`
- 保留 WxStealth、随机 JS guard、停止 SDK 转储

## 版本

- 2.5.8-test / versionCode 58
