# 更新日志

## v1.4
- 新增：跳过开屏广告（清空 splash.json 缓存 + 三层 hook 兜底）
- 实测：开屏广告渲染次数归零，仅保留系统启动画面（2~3 秒白屏）

## v1.3
- 新增：摘除 SplashContainerFragment（开屏页）
- 修复：`Member.getReturnType()` 编译错误

## v1.2
- 新增：`SplashManager` / `ColdSplashWrapper` 拦截（对冷启动无效，保留作兜底）

## v1.1
- 新增：自动发现 `RewardAdListener` 实现类，不再依赖混淆类名（B站 升级免维护）
- 新增：配置文件 `/data/local/tmp/bili_unlockad.conf`（保守/激进模式、发奖延迟、日志开关）
- 新增：日志落盘到应用私有目录
- 默认改为保守模式（只翻转"未看完不给奖"），降低风控风险

## v1.0
- 首个可用版本：翻转 `onAdDontReward` → `onAdReward`，跳过 B站 激励广告并照常发奖