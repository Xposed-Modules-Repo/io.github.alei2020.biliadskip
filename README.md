# 跳广告拿奖励（AdSkip）

自动跳过 **B站（哔哩哔哩）** 与 **微信小程序** 的开屏 / 激励视频 / 试玩广告，跳过广告照样拿到激励奖励，不用等倒计时。

适用于 B站 小说 / 短剧等小程序、以及微信小程序里的「看广告解锁 / 领奖励」场景。

> **更名说明**：v2.4 起由「B站跳广告奖励」更名为「跳广告拿奖励」。功能已从 B站 扩展到微信小程序（两个平台、5 类广告场景），原名只提 B站 不再准确；包名 `io.github.alei2020.biliadskip` 与英文标识 AdSkip 不变，可直接覆盖升级。

---

## 界面预览

| 设置页 | 运行日志 |
| --- | --- |
| ![设置页](https://cdn.jsdelivr.net/gh/Xposed-Modules-Repo/io.github.alei2020.biliadskip@main/screenshots/settings.jpg) | ![运行日志](https://cdn.jsdelivr.net/gh/Xposed-Modules-Repo/io.github.alei2020.biliadskip@main/screenshots/log.jpg) |

## 功能

| 功能 | 效果 |
|---|---|
| **B站 开屏广告** | 直接不显示，从图标点开就是主页 |
| **B站 激励广告** | 点开广告后立即返回，章节照样解锁（小程序 / 短剧 / **小游戏**） |
| **微信小程序 开屏** | 直接跳过 |
| **微信小程序 激励视频** | 点开 → 手动关闭 → 奖励到账（不用看完视频） |
| **微信小程序 试玩** | 自动（SDK 注入，点一下就到账） |
| **自动适配** | 运行时自动发现 B站 的奖励回调实现类，B站 升级一般不用改代码 |
| **可配置** | B站 支持保守 / 激进两种模式，可开关 |

## 原理

B站 没有使用任何第三方广告 SDK（穿山甲/优量汇/快手/AdMob 均无），全部自研。

### 激励广告

```
小程序 JS → BWARewardAbility → BWARewardHelper.showRewardedVideoAd()
          → IRewardAd（接口）
            → RewardAdListener 实现类（每个广告场景一个）
```

`RewardAdListener` 里有两个关键回调：

```java
void onAdDontReward(int duration, int progress, int reason, RewardAdInfo info);  // 没看完 → 不给奖
void onAdReward(int duration, int progress, RewardAdInfo info);                  // 看完  → 给奖
```

本模块把 **`onAdDontReward` 翻转成 `onAdReward`**，并吞掉原方法（避免内部状态被改回"未获得"），于是"提前退出"也被判定为看完了。

> 试过在监听器构造后直接调 `onAdReward`：日志显示成功但奖励不到账——因为关闭广告时 B站 会用 `onAdDontReward` 把状态覆盖回 false。所以必须在"未获得"这个回调本身动手。

### 开屏广告

开屏广告走的是**磁盘缓存**，不是接口：

```
/data/data/tv.danmaku.bili/files/splash2/splash.json     ← 广告清单
/data/data/tv.danmaku.bili/files/splash_top_view/        ← 素材缓存
```

模块在注入时（早于 B站 读取）把清单改写成空数组：

```json
{"max_time":0,"min_interval":0,"pull_interval":0,"show":[],"keep_ids":[]}
```

另有三层 hook 兜底：

| 层 | 目标 |
|---|---|
| 2 | `tv.danmaku.bili.splash.ad.core.SplashManager.a` → 返回 null |
| 3 | `tv.danmaku.bili.splash.shell.ColdSplashWrapper.a` → 返回 false |
| 4 | `kntr.srcs.app.splash.startup.SplashContainerFragment` → 挂上就摘掉 |

### 小游戏（v1.5 新增）

小游戏走的是另一条链路：`fasthybrid.game.engine.ability.impl.ad.BWARewardAbility`，
奖励判定在 JS 层，事件 `RewardedVideoAdOnClose` 携带 `isEnded` 字段。
模块把该字段强制改为 true，于是提前退出也算看完。

### 短剧 / 小说落地页（v2.1 新增）

这类广告不是视频，而是「跳转其他 App 体验 10 秒」的落地页，走独立 Activity：

```
RewardAdActivityWeb  ← 广告页
  └─ 字段 g1: IRewardAdDisplay（广告控制器）
       └─ close()  ← 正规关闭入口
```

**关键**：不能直接 `finish()` 掉页面（SDK 的关闭回调不会触发，页面会一直提示「请观看广告」）。
必须调用控制器的 `close()`，让 SDK 自己走关闭流程 → 回调 `onAdDontReward`（没看完）→ 模块翻转成 `onAdReward` → 章节解锁。

另外两个坑：

| 坑 | 现象 | 原因 |
| --- | --- | --- |
| 提前注入 `onAdClosed` | 提示「广告加载失败」 | 广告还没展示就被判定"已关闭"，SDK 取消加载 |
| 关闭太快（<1 秒） | 后续提示「展示失败，请稍后再试」 | 曝光时长不足，被广告平台判定无效曝光并短时限流 |

因此模块只在**确认广告已展示**（`onAdDisplayed`）之后才关闭，默认延迟 2000ms，可在设置里调整。

### 微信小程序（v2.2 新增）

微信小程序广告走微信**自研**的 mbAd 通道（不是第三方 SDK），奖励判定在 JS 层：

```
小程序 JS → 微信广告 SDK（WAGameAd.js）
          → 原生视频播放（native 渲染）
          → 关闭时原生发 mbAd_MbRewardAd_OnClose 事件
          → JS 读 data.isEnded 决定是否发奖
```

模块在 `AppBrandJsBridgeBinding.subscribeHandler`（native→JS 桥）处拦截：

| 场景 | 做法 |
|---|---|
| 开屏 | hook `AppBrandAdUI.onCreate` → finish |
| 激励视频 | 拦截 `mbAd_MbRewardAd_OnClose`，把 `data.isEnded` 强制为 `true` → 没看完也发奖 |
| 试玩 | 拦截广告 SDK 文本（`ps1.b3.h`），注入自动发奖代码 |

> 微信小程序广告是 native 渲染，无 Java UI 类可 hook，所以视频广告采用「手动关闭 → 强制 isEnded 发奖」的保守方案（不会自动关视频）。

### 不依赖混淆类名

奖励回调的实现类是混淆的（如 `fhp`、`nc8`、`p860`），升级就会变。模块做了两层：

1. 已知类名快速路径
2. **自动发现**：hook `ClassLoader.loadClass`，运行中一旦发现实现了 `RewardAdListener` 的类就立刻 hook

---

## 下载（国内建议用镜像）

直连 GitHub 在国内经常打不开，任选一条能用的：

| 通道 | 地址 |
| --- | --- |
| 直链（官方） | https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| 镜像 1 | https://ghfast.top/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| 镜像 2 | https://gh-proxy.com/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| LSPosed 仓库 | 在 LSPosed 管理器里搜「跳广告拿奖励」直接安装（最省事） |

以上链接都指向同一份 APK（约 65 KB），用哪个都行。

## 安装

1. 手机需已 root 并安装 **LSPosed**
2. 安装 `BiliAdSkip-v*.apk`
3. LSPosed 里启用模块，作用域勾 **`哔哩哔哩`（tv.danmaku.bili）** 和 **`微信`（com.tencent.mm）**
4. 重启手机（或软重启 zygote）

## 权限说明（重要）

模块 App 需要 **「所有文件访问权限」**（Android 11+）：

```
用于把设置写进 /sdcard/Android/media/tv.danmaku.bili/bili_unlockad.conf
B站 进程读取这份配置，才能让开关真正生效
```

首次在 App 里点「保存」时，会弹出引导，点「去授权」开启即可。不授权也能用默认配置，但改开关不会生效。

## 配置

可选配置文件：`/data/local/tmp/bili_unlockad.conf`

```ini
# 跳过开屏广告（1=跳过，0=保留）
splash_skip=1

# 激励广告：0=保守（广告手动退出，照样发奖，更安全）
#           1=激进（全自动：广告不播直接发奖，可能触发风控）
auto_reward=0

# 自动关闭广告页（已并入激进模式：auto_reward=1 即自动关闭）
auto_close=0

# 发奖延迟（毫秒，默认 2000）
#   越长越接近真实观看，不容易被广告平台限流；越短关得越快
#   建议 1500~2500
delay_ms=400

# 日志落盘到 /data/data/tv.danmaku.bili/files/bili_unlockad.log
log_file=1
```

改完强停 B站 重开即可生效（不需要重启手机）。

## 查看日志

```bash
adb shell su -c 'cat /data/data/tv.danmaku.bili/files/bili_unlockad.log'
```

正常应看到：

```
inject into tv.danmaku.bili mode=conservative splash_skip=true
splash cache 已清空（开屏广告素材失效）
splash hook ok: SplashManager
discovered impl: com.bilibili.lib.fasthybrid.ability.ui.iaa.BWARewardHelper$b
onAdDontReward -> reward (...BWARewardHelper$b)
```

---

## 兼容性

- 测试环境：B站 9.21.0（versionCode 9210300）/ Android 17 / LSPosed 2.2.1
- 微信 8.0.81（versionCode 3220）/ Android 17（小程序广告在 :appbrand 进程）
- B站 理论上适用于 9.x 系列，其他版本未验证；微信小程序广告走微信自研 mbAd 通道，理论上各小程序通用

## 作者

**玩了个机儿**（酷安同名）

GitHub：[@alei2020](https://github.com/alei2020)


## 反馈问题

遇到问题请到 **Issues** 反馈（两种入口都可以）：

- 展示页：https://github.com/alei2020/BiliAdSkip/issues/new/choose
- 模块仓库：https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/issues/new/choose
- 酷安：搜作者「玩了个机儿」，在动态下留言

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

- 仅供学习交流，请在 24 小时内删除
- 使用后可能触发 B站 风控，账号风险自行承担
- 请勿用于商业用途

## 许可证

MIT