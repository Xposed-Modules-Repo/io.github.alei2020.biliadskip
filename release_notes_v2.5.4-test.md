# 跳广告拿奖励 v2.5.4-test

测试版：回退 v2.5.2 的立即清空 t.mb，修复后续广告不再显示。

## 背景

v2.5.3 日志（17:51 首次奖励成功后）：

- 17:51:09 Show
- 17:51:18 OnClose forced（成功率 1/1）
- 之后到 17:55 只有 RecreateReq / EnvConnect / Create / OnLoad
- 没有再出现 WeAppRewardAd_Show，`bili_wx_stats total=1`

判断为 v2.5.2 的“destroy 后立即清空 t.mb”把后续广告流打断。

## 调整

- 试玩广告关闭后调用 `q.destroy()`，然后在 destroy Promise 完成后置空 `t.mb`（回到 v2.5.1 策略）
- 保留 v2.5.3 的微信防检测：
  - 隐藏本模块包
  - 绕过微信 Xposed 栈检测
  - 随机 JS guard 属性名
  - 不再落盘 SDK 文本

## 版本

- versionName：2.5.4-test
- versionCode：54
- SHA-256：`DF14E05E01FEC0EF80244E536E4746DA5996963A209AF0F48B2AA8EA4E26B2A3`
