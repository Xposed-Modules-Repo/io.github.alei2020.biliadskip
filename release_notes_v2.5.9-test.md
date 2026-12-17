# 跳广告拿奖励 v2.5.9-test

## v2.5.8 为什么没修好

- v2.5.8 日志里没有 `WAGameDirectGameWorker.js` 的 `fd bypass`，也没有 direct countdown patched
- 该 worker 不是通过 AssetReader 读取，而是 WAGame.js 里：
  ```js
  u.createWXLibWorker("WAGameDirectGameWorker.js", ...)
  ```
  交给 WeChat 原生加载，当前 JS Reader 钩子拦截不到它的内容
- v2.5.8 仍然只有普通激励视频命中（6 次 Show/OnClose）；直玩广告仍失败

## v2.5.9 方案

改为从宿主侧缩短直玩广告时长：

- 把 `WAGame.js` 加入 SDK 候选
- 在它向 DirectGame Worker 下发 `updateWxConfigInfo` 之前注入：
  ```js
  try {
    var _wt = r?.appLaunchInfo?.referrerInfo?.privateExtraData?.directGameInfo?.fromInfo;
    if (_wt) _wt.rewardedTime = 1;
  } catch (_e) {}
  ```
- Worker 收到的 `rewardedTime` 变为 1 秒，DirectAd 倒计时阈值随之缩短，自动产生 `DirectAdPlayReached` / 结算
- 保留普通激励视频、WxStealth、随机 JS guard、停止 SDK 转储

## 实测结果（2026-12-16 19:31）

- 用户实测通过：部分直玩广告 1 秒结束并提示已获得奖励，关闭后到账；未变 1 秒的普通激励视频关闭后也能到账
- 日志：`direct worker rewardedTime=1 patched path=WAGame.js` 连续命中
- `bili_wx_stats.conf` reward=4 total=4（仅普通激励视频 OnClose 计数；直玩 1 秒路径不计入）
- 两条路径已覆盖：DirectAd worker 倒计时 + 普通激励视频 OnClose

## 版本

- 2.5.9-test / versionCode 59
