# 跳广告拿奖励（AdSkip）

> 当前正式版：**v2.5.31 / versionCode 82**。本版本修复了 v2.5.30 微信跳广告回归，保留抖音 Lynx / 原生适配和美化后的贡献者名单。

## 使用许可

本项目源码仅供个人学习、研究、测试和非商业用途使用。**禁止商业用途**，包括但不限于售卖 APK、付费分发/安装、付费代刷、商业产品集成、广告变现等。商业使用需取得版权持有人的书面许可。完整条款见 [LICENSE](LICENSE)。

此前已按 MIT License 发布的 v2.5.28 及更早版本，其既有的 MIT 授权继续有效；本非商业许可适用于后续版本及当前 `main` 源码。

自动跳过 **B站（哔哩哔哩）**、**微信小程序 / 小游戏** 与 **抖音小游戏** 的开屏、激励视频、试玩、直播和浏览型广告；跳过广告照样拿奖励。

![version](https://img.shields.io/badge/version-v2.5.31-ff69b4)
![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84)
![LSPosed](https://img.shields.io/badge/LSPosed-root%20required-4a90e2)

[下载 APK](https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk) · [版本核对与安装](版本核对与安装.md) · [更新日志](CHANGELOG.md) · [问题反馈](#反馈)

<p align="center">
  <img src="https://cdn.jsdelivr.net/gh/Xposed-Modules-Repo/io.github.alei2020.biliadskip@main/screenshots/banner-v2.5.26.png" alt="跳广告拿奖励 v2.5.26" width="100%">
</p>

## 支持场景

| 平台 | 场景 | 效果 |
|---|---|---|
| B站 | 开屏广告 | 直接跳过 |
| B站 | 激励视频 / 短剧 / 小说 / 小游戏 | 点开即退也能拿奖励 |
| 微信 | 小程序 / 小游戏开屏 | 自动跳过 |
| 微信 | 普通激励视频 | 关闭广告后照样发奖（建议等 3~5 秒） |
| 微信 | 直玩广告 | 倒计时改为 1 秒 |
| 微信 | 视频号直播广告 | 跳过直播间，直接成功回调发奖（v2.5.18） |
| 微信 | 浏览型激励广告（读秒） | `WAAppAd` / `WAGameAd` 浏览时长压为 0（v2.5.22） |
| 抖音 | 小游戏 / 小程序激励视频 | 直接跳过并回调完成、发奖（41.8.0 实测） |

> 微信风控较严格：普通激励视频建议点开后 **3~5 秒**再关闭，不要连续快速点广告。

> 「激进模式」只影响 B站；微信和抖音使用各自固定逻辑，不受这个开关控制。

> 部分小游戏会使用自身的广告完成时长或服务端校验；这类限制不属于通用模块的广告跳过逻辑，具体以游戏实际行为为准。

## 界面预览

| 设置页 | 信息卡 |
| --- | --- |
| ![设置页](https://cdn.jsdelivr.net/gh/Xposed-Modules-Repo/io.github.alei2020.biliadskip@main/screenshots/settings-v2.5.26.png) | ![信息卡](https://cdn.jsdelivr.net/gh/Xposed-Modules-Repo/io.github.alei2020.biliadskip@main/screenshots/info-v2.5.26.png) |

## 当前实测环境

| 项目 | 版本 |
|---|---|
| 模块 | v2.5.31（versionCode 82） |
| B站 | 9.21.0（9.23.x 尚未实测） |
| 微信 | 8.0.81 / versionCode 3240 |
| 抖音 | 41.8.0 / versionCode 410800（小游戏实测） |
| 小程序基础库 | commLib 1688 / WAVersion 3.18.2 |
| 系统 / 框架 | Android 17 / LSPosed 2.2.1 |

微信官方 Android 64 位安装包：

https://dldir1v6.qq.com/weixin/android/weixin8081android3240_0x28005131_arm64_1.apk

> 官网 Android 32 位仍是旧版 8.0.42，不要使用。v2.5.18 已适配微信 Tinker 热更新后的真实 `DelegateLastClassLoader`。

完整核对步骤见 **[版本核对与安装.md](版本核对与安装.md)**：用 MT 查看微信 versionCode=3240，确认 commLib 目录存在 `_1123949441_1688.wxapkg`。

## 下载与安装

**下载：**

- LSPosed 仓库（latest）：https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk
- 镜像：`https://ghfast.top/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk`
- 镜像：`https://gh-proxy.com/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk`

**安装：**

1. 手机已 root（KernelSU / Magisk / APatch），并安装、启用 LSPosed
2. 安装 APK，LSPosed 中启用 **跳广告拿奖励**
3. 作用域勾选 **哔哩哔哩**、**微信** 和 **抖音**
4. 强停 B站 / 微信 / 抖音，或重启手机一次

应用内更新：设置页 → 检查更新；支持 GitHub 拉取更新和加 QQ 群更新两种方式。

## 权限说明

| 权限 | 用途 |
|---|---|
| root | 运行 LSPosed；读取 B站私有日志；把配置复制到 `/data/local/tmp/bili_unlockad.conf`；设置页强停微信 |
| 所有文件访问权限 | 写入 B站 / 微信的媒体目录配置；读取心跳、统计和日志；导出完整日志 |

Android 11+ 下，模块 App 需要“所有文件访问权限”才能访问其他 App 的 `/sdcard/Android/media/<包名>/` 目录。**Xposed hook 注入本身不依赖这个权限**，但保存设置、显示状态、读取统计和导出日志需要它。

未授权时可能出现：状态卡显示“还没检测到运行”、日志为空/读取失败、设置保存不了。详细说明见 [版本核对与安装.md](版本核对与安装.md)。

## v2.5.31 更新摘要

- 抖音小游戏默认优先走原生 / Lynx 奖励 Fragment，新增瞬时跳过和 15 秒回退 watchdog
- 适配抖音 41.8.0 Lynx 的 `iI(int,int,int)` 完成方法，兼容旧版 `fI`
- 修复原生 `bI` / Lynx 方法缺失时卡住的问题，方法不可用时安全回退
- 修复 `forceBooleanFields`、事件回调和奖励状态字段，提升拿奖励成功率
- 修复微信 `replaceAll` 组引用异常和部分版本类名探测失败
- 抖音日志继续镜像到导出目录，导出日志新增 B站 / 微信 / 抖音版本号
- 感谢贡献者 **RemnantCloudGodofWar（WHYCF）** 对抖音 Lynx / 原生适配和微信兼容性修复的贡献
- APP 内设置页新增美化后的贡献者卡片，仅列出作者与核心贡献者
- 回滚 v2.5.30 中未通过微信真机验证的 WxHook 改动，恢复 v2.5.28 的微信逻辑

完整记录见 [CHANGELOG.md](CHANGELOG.md) 与 [release_notes_v2.5.31.md](release_notes_v2.5.31.md)。

## 常见问题

### 模块界面显示“还没检测到运行” / 日志为空

先授权模块 App 的 **root** 和 **所有文件访问权限**，再确认 LSPosed 作用域包含 B站 + 微信；强停 B站/微信或重启后打开一次广告，再重新导出日志。

导出日志中的“微信版本: 未安装/读取失败”属于 Android 11+ 包可见性误报，不代表微信没安装。

### 显示已生效，但点广告没奖励

1. LSPosed 中只启用本模块，作用域勾选 **哔哩哔哩 + 微信**
2. 强停微信/B站或重启手机
3. 仍无效时覆盖安装官方微信 8.0.81，并重启手机
4. 导出完整日志发到反馈群

### B站 9.23.0 可以用吗？

v2.5.31 实测 B站 9.21.0；9.23.x 尚未实测。遇到失效请导出日志，反馈 B站版本、模块版本、手机系统和 root 环境。

## 反馈

- QQ 反馈群：**1009764004**
- [模块仓库 Issues](https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/issues)
- [作者仓库 Issues](https://github.com/alei2020/BiliAdSkip/issues)

提交日志前请确认已授权 root 和所有文件访问权限；App 内「导出日志 / 反馈问题」可以一次导出 B站 + 微信日志。

## 文档

- [版本核对与安装](版本核对与安装.md)
- [更新日志](CHANGELOG.md)
- [v2.5.31 发布说明](release_notes_v2.5.31.md)

## 致谢

本项目参考或使用了以下开源项目和作者的思路 / 代码：

- **[NukeApp-OSS](https://github.com/dartcv/NukeApp-OSS)**：抖音小游戏奖励广告跳过思路，以及 `AdApiServiceImpl` 奖励回调拦截实现（本项目参考了从 NukeApp-OSS 提取的「激励视频跳过」模块）。
- **DouX（`com.shijiuyyds.doux`）作者**：抖音原生 / Lynx 奖励广告 Fragment 适配与关闭回调思路。
- **LSPosed / Xposed API**：模块运行框架与 Hook API。
- **RemnantCloudGodofWar（WHYCF）**：抖音 Lynx `iI` / 原生 Fragment 适配、DouX watchdog 与微信兼容性修复贡献。
- 感谢提供微信浏览型激励广告倒计时修复思路的用户。

以上项目仅作为技术参考；本项目不包含它们的收费 / 授权、评论、下载、消息、MCP 等其它功能。

## 作者

**玩了个机儿**（酷安同名）

GitHub：[@alei2020](https://github.com/alei2020)

## 免责声明

- 本项目为个人学习、技术研究和本机体验优化工具，非商业、非官方，与腾讯、微信、哔哩哔哩、酷安及其关联公司无任何关联。
- 仅涉及本机广告跳过和激励领取流程，不涉及付费内容破解、数据窃取、攻击、商业代刷、批量刷奖励或绕过平台风控。
- 使用后可能违反相关平台的用户协议或广告规则，导致账号被限流、功能限制、活动资格取消或封禁；账号和平台风险自行承担。
- 请勿用于商业售卖、付费代刷、批量操作、恶意分发或其他不当用途。
- 本项目按“现状”提供，不构成任何明示或默示担保；作者不对使用或分发产生的直接或间接损失承担责任。
- 不同地区的法律和平台规则不同，具体问题请咨询当地专业律师；请在确认所在地规则后再使用或传播。

## 许可证

MIT
