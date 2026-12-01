# 更新日志

## v2.8
- **修复：激进模式不生效**（小游戏场景）
  - 原来只 hook 奖励回调的构造器，实例在模块加载前就创建好了，永远不触发
  - 现在直接拦截 `BWARewardAbility.e()` 的 `showRewardedVideoAd` 调用，
    立即向 JS 派发 `RewardedVideoAdOnClose{isEnded:true}`，广告不播放、奖励直接到账
  - 实测日志：`game intercept showRewardedVideoAd` → `game auto reward fired`
- **修复：拦截次数不显示**
  - 原来要用 root 读 B站 私有日志，普通用户永远拿不到
  - 改为模块把计数写到 `/sdcard/Android/media/tv.danmaku.bili/bili_stats.conf`
  - 应用用「所有文件访问权限」读取，设置页现在显示「开屏 / 激励 / 小游戏」明细
- **修复：配置读不到**（激进模式看起来没效果的根因之一）
  - Android 11+ 包可见性限制，B站 进程查不到模块的 ContentProvider
  - `/sdcard/Android/data/` 对任何应用（含"所有文件访问"）都禁止访问
  - 改为写 `/sdcard/Android/media/tv.danmaku.bili/bili_unlockad.conf`（不受限制）
  - App 首次保存会引导授权「所有文件访问权限」
- 新增：配置延迟重读（模块加载早期拿不到 Context 时，2 秒后自动重读一次）

## v2.0
- **全新界面**：卡片式布局（状态卡 / 统计卡 / 开关卡 / 底部胶囊导航）
- **新增设置页**：跳过开屏、激进模式、自动关广告页、日志开关、发奖延迟，全部可视化
- **配置不再需要 root**：配置存应用内，模块通过 ContentProvider 读取（/data/local/tmp 仍兼容）
- **新增一键反馈**：自动收集环境信息 + 日志，支持复制 / 分享 / 跳转 GitHub Issue / 打开酷安
- **新增应用图标**（5 个密度）与统计信息（支持场景数、拦截次数）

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
