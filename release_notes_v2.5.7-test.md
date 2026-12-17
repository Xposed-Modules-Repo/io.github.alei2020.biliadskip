# 跳广告拿奖励 v2.5.7-test（直玩广告 DirectAd 补丁）

## 背景

v2.5.6 诊断结果：

- 18:59:59 出现过一次标准激励视频：`WeAppRewardAd_Show` → 19:00:04 `OnClose forced isEnded=true`
- 游戏里 260 宝石档位从 `0/3` 变成 `1/3`，标准激励视频路径会把广告计入游戏进度
- 之后大量尝试没有 Show/OnClose；失败的是 `WAGameAd.js` 的 DirectAd（直玩广告）流程
- DirectAd 走 `directAd/event`，宿主在收到 `DirectAdViewExposeAfterCountdown` / `DirectAdPlayReached` 时才 `_settleReward()`

## 本版改动

1. 在广告 SDK 的 DirectAd 倒计时中，让第一次 tick 直接走完成分支：
   - 广告游戏立即 `DirectAdPlayReached`
   - 宿主 DirectAd 管理器据此结算奖励
2. 宿主 DirectAd 管理器在收到 `DirectAdViewExpose` 时提前调用 `_settleReward()` 兜底
3. 诊断日志收窄到 DirectAd / hostSettled / ADOnCloseCallback
4. 保留 v2.5.6 的 destroy→完成后清空、WxStealth、随机 JS guard、停止 SDK 转储

## 版本

- 2.5.7-test / versionCode 57
