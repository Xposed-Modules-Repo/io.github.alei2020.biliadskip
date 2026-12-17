# 跳广告拿奖励 v2.5.17-test

## 本版

只加基础库版本日志，不改任何 hook 逻辑：

- `AbsReader.n` 读取到 WAGame.js/WAGameAd.js 等候选脚本时，日志追加 reader 信息
- 预期日志类似：
  ```text
  commlib text read: WAGame.js reader=PkgReader[1688] [3.x.x]
  ```
- 用于确认实际使用的 commLib 版本是 1688 还是其他版本

## 版本

- 2.5.17-test / versionCode 67
