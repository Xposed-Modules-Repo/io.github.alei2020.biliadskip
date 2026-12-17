# 跳广告拿奖励 v2.5.1-test

测试版，先验证「我弹无虚发」试玩广告奖励是否恢复。

## 调整

- 试玩广告跳过逻辑恢复 `q.destroy()`：
  - v2.5 去掉 `q.destroy()` 后，用户反馈软重启测试「我弹无虚发」时奖励不结算
  - 本版在 close/reward 之后重新调用 `q.destroy()`
- destroy 完成后把 `t.mb` 置空：
  - 保留“跳过之后连接必须清理”的修复，避免 v2.5 之前的「再次点广告没反应」
  - 只有 `t.mb` 仍指向当前 `q` 时才置空，避免影响新连接
- 去重键继续使用 `traceid` 优先，缺失时一次性 id 兜底

## 版本

- versionName：2.5.1-test
- versionCode：51
- SHA-256：`49F4372FEE3D174C1FCC00A399F86B5C863B0C87D4D61D2B179510BF2A73E044`
