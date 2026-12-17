# 跳广告拿奖励 v2.5.18-test（直播广告处理）

## 现象

- 用户遇到的是微信视频号直播广告（截图：IM智己汽车，右上角“看 28 秒后获得奖励”）
- 点右上角 X 会弹出微信原生确认框：“未达到观看时长，离开直播将无法获得奖励。取消 / 离开”
- 这类广告不是 mbAd 视频/直玩广告，而是 `WAGameAd.js` / `WAAppAd.js` 里的 `openChannelsLive` / `private_openChannelsLive` 流程

## 本版

- 在 WAGameAd.js 的 `openChannelsLive` 包装中，检测到 `rewardTime`（广告调用）时：
  - 不调用原生 `_s("private_openChannelsLive", ...)`
  - 直接 `bs()` 成功回调
  - 伪造 `rewardedDuration:999999, feedbackInfo:[], closeType:1`
- WAAppAd.js 的 `By(...)` 包装做同样处理
- `invokeCallbackHandler` 兜底：
  - 原生 `private_openChannelsLive` 回调里如果有 `rewardedDuration`，强制改为 999999
- 保留 v2.5.17 的 `reader=PkgReader[版本]` 日志

## 实测结果

2026-12-17 19:02：

```text
commlib text read: WAGame.js reader=PkgReader[1688] [3.18.2]
live ad bypass patched path=WAGameAd.js api=_s
direct worker rewardedTime=1 patched path=WAGame.js
videoad OnClose forced isEnded=true
bili_wx_stats.conf: reward=10 total=10
```

用户反馈：“算是比较完美的版本了”。实际基础库为 commLib 1688 / WAVersion.json 3.18.2。

## 版本

- 2.5.18-test / versionCode 68
