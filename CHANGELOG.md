# 更新日志

## v1.9.4
- 反馈页新增「打开酷安」入口（自动复制作者名，酷安里搜索「玩了个机儿」）

## v1.9.3
- 全新界面（参考 TenNet 设计）：浅灰底 + 大圆角卡片 + 状态卡 + 统计卡 + 底部胶囊导航
- 新增「设置」入口：开关式配置，不用再手改文件
- 配置改存应用内（SharedPreferences），模块通过 ContentProvider 读取 —— **不再需要 root 写文件**
- 新增「导出日志 / 反馈问题」页：一键复制报告、分享、跳转 GitHub Issue
- 统计卡显示支持场景数与拦截次数

## v1.5
- 新增：**支持 B站 小游戏**的激励广告（打开广告后立即退出也能领奖励）
- 原理：小游戏的奖励判定在 JS 层，事件 `RewardedVideoAdOnClose` 携带 `isEnded` 字段；模块把该字段强制改为 true
- 顺带：广告加载失败（`RewardedVideoAdOnError`）也会被改写成"正常关闭 + 已看完"
- 至此覆盖三类场景：开屏广告 / 小程序（小说·短剧）/ 小游戏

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
- 新增：配置文件 `/data/local/tmp/bili_unlockad.conf`
- 新增：日志落盘到应用私有目录
- 默认改为保守模式，降低风控风险

## v1.0
- 首个可用版本：翻转 `onAdDontReward` → `onAdReward`
