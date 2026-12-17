# 跳广告拿奖励 v2.5.18（正式版）

## 版本

- versionName：2.5.18
- versionCode：69
- SHA-256：`679AD348A1CA8AB62D2907BFFC1021F2204FBEF32940EA163DDF9541B4B507BA`

## 功能

- 普通激励视频：`mbAd_MbRewardAd_OnClose` 强制 `isEnded=true`
- 直玩广告：`WAGame.js` 的 `rewardedTime` 改为 1 秒
- 视频号直播广告：跳过直播间，直接成功回调发奖
- 自动适配 Tinker 热更新后的真实 `DelegateLastClassLoader`
- 兼容旧加载入口 `ps1.b3.h` 与新入口 `os1.f.f` / `AbsReader.n`
- 日志记录实际基础库版本，例如：
  `commlib text read: WAGame.js reader=PkgReader[1688] [3.18.2]`

## 微信版本与基础库核对（当前实测环境）

- 微信显示版本：**8.0.81**
- 微信安装包 **versionCode：3240**（用 MT 管理器打开微信安装包确认）
- 小程序基础库：**commLib 1688 / WAVersion 3.18.2**
- 检查 `/data/data/com.tencent.mm/MicroMsg/appbrand/pkg/commLib` 是否有：
  `_1123949441_1688.wxapkg`
- 日志确认实际加载：
  `reader=PkgReader[1688] [3.18.2]`

## 微信官方下载

官网当前 Android 正式版为 8.0.81（2026-12-11 发布）；官方 Android **64 位**安装包：

- 文件：`weixin8081android3240_0x28005131_arm64_1.apk`
- 官方下载：https://dldir1v6.qq.com/weixin/android/weixin8081android3240_0x28005131_arm64_1.apk
- 官网页面：https://weixin.qq.com/

注意：官网 Android 32 位下载仍是旧版 8.0.42，请群友使用 64 位包。

完整核对步骤见 [版本核对与安装.md](版本核对与安装.md)。

## 风险提示与免责声明

- 本项目为个人学习、技术研究和本机体验优化工具，非商业、非官方，与腾讯、微信、哔哩哔哩、酷安及其关联公司无任何关联。
- 仅涉及本机广告跳过和激励领取流程，不涉及付费内容破解、数据窃取、攻击、商业代刷、批量刷奖励或绕过平台风控。
- 使用可能违反相关平台的用户协议或广告规则，导致账号被限流、功能限制、活动资格取消或封禁；请自行评估并承担风险。
- 请勿用于商业售卖、付费代刷、批量操作、恶意分发或其他不当用途。
- 本项目按“现状”提供，不构成任何明示或默示担保；作者不对使用或分发产生的直接或间接损失承担责任。
- 不同地区的法律和平台规则不同，具体问题请咨询当地专业律师；请在确认所在地规则后再使用或传播。
