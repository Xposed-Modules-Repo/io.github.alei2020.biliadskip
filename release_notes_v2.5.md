# 跳广告拿奖励 v2.5

## 修复

- **微信小游戏试玩广告连续领取后，再点广告没响应**
  - 去掉试玩跳过逻辑里提前调用的 `t.mb.destroy()`：外层 `RewardedVideoAd` 还会复用 mb 连接，提前销毁会留下「`t.mb` 非空但已死」的状态，后续 `show()` 无响应
  - 试玩跳过逻辑的去重键优先使用每一条广告的 `traceid`；极端缺失时使用一次性 id，避免 `undefined` 把后续广告全部误判为已处理

## 新增 / 调整

- **反馈页完整日志导出**
  - 不再只读 B站私有日志最后 80 行；完整读取 B站私有/镜像日志 + 微信日志（含 debug/scripts/procs 调试日志）
  - 新增「⑥ 导出完整日志到文件（txt）」，通过系统文件选择器保存，不截断
  - 环境信息增加微信版本；复制/分享使用完整报告
- **设置页新增「结束微信所有后台进程（强停）」**
  - 点击确认后通过 root 执行 `am force-stop com.tencent.mm`，一次清掉微信主进程和小程序/小游戏后台
  - 模块/微信更新或旧进程状态异常时，可直接在 App 内强制停止微信，无需重装
- **Telegram 问题反馈群：https://t.me/TGGNJL**
  - 设置页操作卡增加「问题反馈 Telegram 群」入口（点击复制群号）
  - 反馈页增加 Telegram 反馈群按钮
  - README / 更新日志同步更新
- **不生效处理指引**
  - 设置页使用说明、反馈页、README 均补充：
    1. 只保留本模块
    2. 点设置页「结束微信所有后台进程」强停微信 / 完整重启手机
    3. 仍不生效：到微信官网下载最新版微信，覆盖安装（保留聊天记录）后重启手机
    4. 还不行：导出日志，加 Telegram 反馈群 https://t.me/TGGNJL
- **微信风控提示**
  - 设置页、使用说明、反馈页、README 均提示：微信风控较严格，点开激励视频后建议等待 **3~5 秒**再关闭，较稳；不要连续快速点广告
- 使用说明中的作用域更新为「哔哩哔哩 + 微信」，补充微信小程序 / 小游戏支持场景

## 版本

- versionName：2.5
- versionCode：50

## 下载

| 通道 | 地址 |
| --- | --- |
| 直链（官方） | https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| 镜像 1 | https://ghfast.top/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| 镜像 2 | https://gh-proxy.com/https://github.com/Xposed-Modules-Repo/io.github.alei2020.biliadskip/releases/latest/download/BiliAdSkip.apk |
| LSPosed 仓库 | 管理器里搜「跳广告拿奖励」直接安装 |

**SHA-256**：`E0C2BF8BAF73026A1F6C1AEE01C9ADDC60890EAAD6BE7276B43618ABA7CB2126`
