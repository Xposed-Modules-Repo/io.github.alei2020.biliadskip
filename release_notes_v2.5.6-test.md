# 跳广告拿奖励 v2.5.6-test（诊断直玩广告）

## 目的

确认“领不到奖励”时到底是普通激励视频还是直玩广告（DirectAd）走了不同回调。

## 现状证据

- v2.5.5 去掉 `q.destroy()` 软重启后，日志里没有再出现 `WeAppRewardAd_Show`
- 之前 v2.5.4 画面里出现的“暂未获得奖励 是否继续玩”弹窗来自 `WAGameAd.js` 的 DirectAd（直玩广告）流程
- 当前模块只拦截 `mbAd_*` 桥事件，直玩广告可能走别的回调

## 本版

- 恢复 v2.5.4 的 `q.destroy()` → Promise 完成后清空 `t.mb`
- 保留 WxStealth、随机 JS guard、停止 SDK 转储
- 增加诊断日志：
  - `subscribeHandler` 里非 `mbAd_`、名称含 ad/direct 的桥事件
  - `invokeCallbackHandler` 里含 direct / isRewarded / isEnded 的回调 payload
- 不改广告奖励逻辑

## 版本

- 2.5.6-test / versionCode 56
