# 跳广告拿奖励（AdSkip）

LSPosed 模块：自动跳过 **B站（哔哩哔哩）** 与 **微信小程序** 的开屏 / 激励视频 / 试玩广告；跳过广告照样拿奖励。

> 更名说明：v2.4 起由「B站跳广告奖励」更名为「跳广告拿奖励」。功能已从 B站 扩展到微信小程序，旧名不再准确；包名 `io.github.alei2020.biliadskip` 与英文标识 AdSkip 不变。

---

## 功能

| 功能 | 效果 |
|---|---|
| B站 开屏广告 | 直接不显示，从图标点开就是主页 |
| B站 激励广告 | 点开广告后立即返回，章节照样解锁（小程序 / 短剧 / **小游戏**） |
| 微信小程序 开屏 | 自动跳过 |
| 微信小程序 激励视频 | 点开 → 手动关闭 → 奖励到账（不用看完） |
| 微信小程序 试玩 | 自动发奖（点一下就到账） |
| 自动适配 | 运行时自动发现 B站 奖励回调实现类，升级一般不用改代码 |
| 可配置 | B站 支持保守 / 激进两种模式，可开关 |

## 安装

1. 手机已 root + 装好 **LSPosed**
2. 在 LSPosed 管理器的**模块仓库**里搜「跳广告拿奖励」，或直接下载下方 APK
3. LSPosed 中启用模块，作用域勾选 **哔哩哔哩（tv.danmaku.bili）** + **微信（com.tencent.mm）**（会显示推荐应用徽章）
4. 软重启 zygote 或重启手机

### 下载

最新版在官方仓库的 Release 里：

**https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases**

国内镜像：
- https://ghfast.top/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk
- https://gh-proxy.com/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk

## 原理

### B站
B站 没有使用任何第三方广告 SDK，全部自研。

**激励广告**：`RewardAdListener` 里有两个回调 `onAdDontReward`（没看完→不给奖）和 `onAdReward`（看完→给奖）。模块把前者翻转成后者，并吞掉原方法，于是"提前退出"也被判定为看完了。

**开屏广告**：走的是磁盘缓存 `files/splash2/splash.json`，模块在注入时把它改写成空清单，另有三层 hook 兜底。

**小游戏（v1.5）**：走 `fasthybrid.game.engine.ability.impl.ad.BWARewardAbility`，奖励判定在 JS 层，事件 `RewardedVideoAdOnClose` 带 `isEnded` 字段，模块把它强制改成 true。

### 微信小程序（v2.4）
微信小程序广告走微信自研 mbAd 通道，奖励判定在 JS 层：
- 开屏：hook `AppBrandAdUI.onCreate` 直接 finish
- 激励视频：拦截 `mbAd_MbRewardAd_OnClose` 桥事件，把 `data.isEnded` 强制为 true
- 试玩：拦截广告 SDK 文本注入自动发奖
- 微信视频广告为 native 渲染，采用保守方案（手动关闭 → 发奖），不自动关视频

## 配置

配置文件：`/data/local/tmp/bili_unlockad.conf`（B站设置界面也会写到 media 目录）

```ini
splash_skip=1     # 跳过开屏
auto_reward=0     # 0=保守（推荐） 1=激进（B站）
auto_close=0      # 激进模式下自动关广告页
delay_ms=2000
log_file=1
```

## 兼容性

- 测试环境：B站 9.21.0 / 微信 8.0.81（3220）/ Android 17 / LSPosed 2.2.1
- 微信小程序广告由微信统一提供，各小程序通用

## 源码

**https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip**

## 作者

**玩了个机儿**（酷安同名） · [@alei2020](https://github.com/alei2020)

## 反馈问题

遇到问题请到 **Issues** 反馈：

- 展示页：https://github.com/alei2020/BiliAdSkip/issues/new/choose
- 模块仓库：https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/issues/new/choose

提交时请附上：
- B站 / 微信 版本号
- 模块版本
- 系统/root 环境
- 具体现象
- 模块日志：`adb shell su -c 'cat /data/data/tv.danmaku.bili/files/bili_unlockad.log'`（B站）
  或 `/sdcard/Android/media/com.tencent.mm/bili_unlockad_wx.log`（微信）

### 提交前自查

1. 模块在 LSPosed 里已启用
2. 作用域勾选「哔哩哔哩」和「微信」
3. 改完作用域或换模块版本后**重启过手机 / 软重启**
4. 日志里有 `inject into ...`（说明注入成功）

## 免责声明

仅供学习交流，请在 24 小时内删除。使用后可能触发 B站 / 微信 风控，账号风险自行承担。

## 许可证

MIT
