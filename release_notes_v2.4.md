# 跳广告拿奖励 v2.4

## 更名说明

**「B站跳广告奖励」→「跳广告拿奖励」**（英文标识 AdSkip、包名 `io.github.alei2020.biliadskip` 不变，可直接覆盖升级）

原因：从 v2.4 开始，模块功能范围已从 **B站** 扩展到 **微信小程序**（2 个平台、5 类广告场景）。旧名只提了 B站，会让人误以为只支持 B站，也说不清核心能力；新名「跳广告拿奖励」一眼就能看懂做什么——跳过广告，照样拿奖励。

## 本次适配的功能

### 微信小程序（新增）
- **开屏广告**：自动跳过
- **激励视频广告**：手动关闭后照样发奖（不用等视频播完）
- **试玩广告**：自动发奖（点一下就到账）
- 微信 8.0.81（versionCode 3220）实测通过
- 小程序广告由微信统一提供（自研 mbAd 通道），**各小程序通用**

### B站（原有功能不变）
- 开屏广告跳过
- 激励视频 / 短剧 / 小说：点开即退照样拿奖励
- 小游戏激进模式：点一下直接发奖

### 界面 / 体验
- 状态卡同时检测 B站 + 微信小程序，显示「已生效 · B站 / 微信小程序」，不再误报「模块未运行」
- 拦截统计、运行日志支持微信
- LSPosed 作用域列表对「哔哩哔哩」「微信」显示 **推荐应用** 徽章（新增旧版 API 的 `xposedscope` 元数据）
- 支持场景 3 → 5

## 安装 / 作用域

1. 需要 root + LSPosed
2. 作用域勾选：**哔哩哔哩（tv.danmaku.bili）** + **微信（com.tencent.mm）**（模块页会显示「推荐应用」）
3. 微信只注入 `:appbrand*` 小程序子进程，主进程不挂任何 hook
4. 升级后软重启一次（LSPosed 会缓存旧模块）

## 说明

- 微信视频广告为 native 渲染，采用「手动关闭 → 强制判定看完 → 发奖」的保守方案，不自动关闭视频（微信暂不支持激进模式）
- B站 的激进模式保持不变

## 界面预览

| 设置页 |
| --- |
| ![设置页](https://cdn.jsdelivr.net/gh/Xposed-Modules-Repo/io.github.alei2020.biliadskip@main/screenshots/settings.jpg) |

## 下载（国内建议用镜像）

| 通道 | 地址 |
| --- | --- |
| 直链（官方） | https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| 镜像 1 | https://ghfast.top/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| 镜像 2 | https://gh-proxy.com/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| LSPosed 仓库 | 管理器里搜「跳广告拿奖励」直接安装 |

**SHA-256**：`9DFF32AC27AFD4B8E17C3A57139FFCDDCD7521E13F0B1A9F5D0F5712FC65158F`
