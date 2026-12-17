# 跳广告拿奖励 v2.5.2-test

测试版：修 v2.5.1-test 偶尔奖励不结算。

## 调整

- 试玩广告关闭后，调用 `q.destroy()` 就**立即**清空 `t.mb`，不再等 destroy Promise 完成
  - 复现日志：17:36:07 OnClose，17:36:09 下一次 Show 仍复用同一条 `mbId ..._3`
  - 怀疑 destroy 尚未完成时下一次 show 复用了旧连接；旧 destroy 完成又把 `t.mb` 置空
- 保留 `q.destroy()` 正常收尾、`traceid` fallback、`q.mbId` guard

## 版本

- versionName：2.5.2-test
- versionCode：52
- SHA-256：`A2F59010360240F6979E055A789F1F1A1B95ABEECF92C72DC4FE25622ADBF714`
