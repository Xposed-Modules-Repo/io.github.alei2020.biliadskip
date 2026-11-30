# B站跳广告奖励（BiliAdSkip）

LSPosed 模块：自动跳过 **B站（哔哩哔哩）** 的**开屏广告**；**激励视频广告**点开即退也能拿到奖励。

> 适用于 B站 小说 / 短剧等小程序里的「看广告解锁章节」场景。

---

## 功能

| 功能 | 效果 |
|---|---|
| 开屏广告 | 直接不显示，从图标点开就是主页 |
| 激励广告 | 点开广告后立即返回，章节照样解锁（小程序 / 短剧 / **小游戏**） |
| 自动适配 | 运行时自动发现 B站 的奖励回调实现类，B站 升级一般不用改代码 |
| 可配置 | 保守 / 激进两种模式，可开关 |

## 安装

1. 手机已 root + 装好 **LSPosed**
2. 在 LSPosed 管理器的**模块仓库**里搜「B站跳广告奖励」，或直接下载下方 APK
3. LSPosed 中启用模块，作用域只勾 **哔哩哔哩（tv.danmaku.bili）**
4. 重启手机（或软重启 zygote）

### 下载

最新版在官方仓库的 Release 里：

**https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases**

## 原理

B站 没有使用任何第三方广告 SDK，全部自研。

**激励广告**：`RewardAdListener` 里有两个回调 `onAdDontReward`（没看完→不给奖）和 `onAdReward`（看完→给奖）。模块把前者翻转成后者，并吞掉原方法，于是"提前退出"也被判定为看完了。

**开屏广告**：走的是磁盘缓存 `files/splash2/splash.json`，模块在注入时把它改写成空清单，另有三层 hook 兜底。

### 小游戏（v1.5）

小游戏走另一条链路 `fasthybrid.game.engine.ability.impl.ad.BWARewardAbility`，
奖励判定在 JS 层，事件 `RewardedVideoAdOnClose` 带 `isEnded` 字段，模块把它强制改成 true。

## 配置

配置文件：`/data/local/tmp/bili_unlockad.conf`

```ini
splash_skip=1     # 跳过开屏
auto_reward=0     # 0=保守（推荐） 1=激进（连点都不用点）
auto_close=0      # 激进模式下自动关广告页
delay_ms=400
log_file=1
```

## 兼容性

- 测试环境：B站 9.21.0 / Android 17 / LSPosed 2.2.1
- 理论上适用于 B站 9.x 系列

## 源码

**https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip**

## 作者

**玩了个机儿**（酷安同名） · [@alei2020](https://github.com/alei2020)


## 反馈问题

遇到问题请到 **Issues** 反馈（两种入口都可以）：

- 展示页：https://github.com/alei2020/BiliAdSkip/issues/new/choose
- 模块仓库：https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/issues/new/choose

提交时请附上：

| 信息 | 怎么获取 |
|---|---|
| B站 版本号 | B站 → 我的 → 设置 → 关于 |
| 模块版本 | LSPosed 模块列表里显示 |
| 系统/root 环境 | Android 版本 + Magisk/KernelSU + LSPosed 版本 |
| 具体现象 | 点了什么、出现什么、期望是什么 |
| 模块日志 | 见下方获取方法 |

### 获取日志

**电脑（推荐）**

```bash
adb shell su -c 'cat /data/data/tv.danmaku.bili/files/bili_unlockad.log'
```

**手机**

用 MT 管理器等支持 root 的文件管理器，打开：

```
/data/data/tv.danmaku.bili/files/bili_unlockad.log
```

把最后 50 行贴进 issue 就行，日志里没有隐私信息。

### 提交前自查

1. 模块在 LSPosed 里已启用
2. 作用域**只勾了**「哔哩哔哩」（勾多了没意义）
3. 改完作用域或换模块版本后**重启过手机**
4. 日志里有 `inject into tv.danmaku.bili`（说明注入成功）

## 免责声明

仅供学习交流，请在 24 小时内删除。使用后可能触发 B站 风控，账号风险自行承担。

## 许可证

MIT