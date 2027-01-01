# 更新日志

## v2.5.33（正式版，versionCode 84）

- 新增微信 8.0.81 视频号短剧推广拦截；短剧时间线不再插入推广 Feed
- 优化抖音部分小游戏的广告兼容性，保留默认快速路径
- 启动时自动检查 GitHub 最新版本；发现新版本时要求更新后才能继续使用
- 应用内反馈入口统一改为 Telegram 群：https://t.me/TGGNJL
- 保留 B站、微信小程序 / 小游戏、抖音小游戏和短剧功能
- 非商业许可条款保持不变
- 增加侵权联系说明：如有侵权，请通过 Telegram 联系作者，核实后立即删除：https://t.me/alei191

## v2.5.32（正式版，versionCode 83）

- 新增抖音短剧内部插播广告跳过，适配抖音 41.8.0 的短剧选集 / 插播广告路径
- 短剧插播广告无感跳过，直接继续播放 / 进入下一集
- 修复部分机型、部分广告位首次遇到新广告位时会先播放原广告的问题
- 优化广告位识别：未确认的广告位优先直接跳过，确认有效的广告位再按完整流程处理
- 兼容部分机型和抖音版本之间的接口差异
- 修复导出日志中 B站 / 微信 / 抖音版本显示失败的问题
- 保留 v2.5.28 稳定微信逻辑和贡献者卡片

## v2.5.31（正式版，versionCode 82）

- 回滚 v2.5.30 中未通过微信真机验证的 `WxHook.java` 改动，恢复 v2.5.28 的微信广告处理逻辑
- 修复微信跳广告失灵回归
- 保留抖音 Lynx `iI` / 原生 Fragment 适配、DouX watchdog 和奖励回调
- 保留 APP 贡献者卡片（玩了个机儿、RemnantCloudGodofWar）
- 保留 v2.5.30 的日志导出、版本信息和非商业许可

## v2.5.30（正式版，versionCode 81）

- APP 设置页贡献者名单精简为两位：
  - 玩了个机儿（作者 / 项目维护）
  - RemnantCloudGodofWar（WHYCF，抖音 Lynx / 原生适配、微信兼容修复）
- 贡献者列表改为头像徽标 + 姓名 + 说明的卡片样式
- 保留 v2.5.29 的全部抖音、微信、日志和图标功能

## v2.5.29（正式版，versionCode 80）

- 合并抖音 Lynx / 原生奖励 Fragment 适配：支持抖音 41.8.0 的 `iI(int,int,int)`，兼容旧版 `fI`
- 新增 15 秒 DouX watchdog，未触发奖励 Fragment 时回退 Nuke，避免正常广告位被误伤
- 抖音默认走 DouX 原生 / Lynx 秒过路径，修复 `bI` / `fI` 缺失时卡住的问题
- 补齐奖励事件字段和回调，提升奖励到账率
- 修复微信 `replaceAll` 的 `${1}` 异常、类名探测失败和事件名兼容
- 抖音日志镜像、导出日志中的抖音版本号继续保留
- 贡献者：**RemnantCloudGodofWar（WHYCF）** 负责抖音 Lynx / 原生适配、DouX watchdog、微信兼容性修复
- 本正式版包含 2.5.35–2.5.49 测试分支的全部改动

## v2.5.49（versionCode 100）

- 抖音：修复 watchdog 误伤——旧 show 的 15 秒看门狗在新一次 show 之后才触发，读到被清空的触发记录，把正常走 Lynx 的广告位错误标成 NO_DOUX，之后退回 nuke 等 30 秒
- 现在 watchdog 绑定自己那次 show 的时间戳，后面有新 show 时旧定时器自动作废，只对真正“这次 show 一直没触发 Fragment”的情况回退
- versionName：2.5.49；versionCode：100

## v2.5.48（versionCode 99）

- 抖音：默认模式改为 doux（未知广告位首次直接走原生/Lynx Fragment 秒过，不再先 nuke 等 30 秒）
- 抖音：doux 增加 watchdog——show 后 15 秒内没有奖励 Fragment 触发，自动把该广告位记为 nuke，以后固定走 nuke 兜底
- versionName：2.5.48；versionCode：99

## v2.5.47（versionCode 98）

- 抖音 41.8.0 Lynx 适配：`AbsRewardLynxFragment.iI(int,int,int)` 为发奖完成方法（旧版 `fI(int,int,int)` 已被改成直播用的 `fI(ILynxEventListener)`），锚点按 iI→fI 顺序解析，失败再按签名兜底
- Lynx 可用性探测同步识别 iI；触发时日志打印实际调用的方法名（`doux lynx complete via iI …`）
- versionName：2.5.47；versionCode：98

## v2.5.46（versionCode 97）

- 抖音：修复 nuke→doux 学习失效——延迟 close 后重新计时，学习窗口 5s→30s，自动把新广告位切换到原生 doux 秒跳（无需再手改 modes.conf）
- 抖音：doux 发奖失败过的广告位本进程内不再学习（避免 nuke↔doux 反复切换）
- versionName：2.5.46；versionCode：97

## v2.5.45（versionCode 96）

- 抖音：修复“大部分游戏用不了”——doux 可用性不再只看 Lynx 的 fI；原生 `RewardAdNativeFragment`（bI/onBackPressed + 补计时器）在就允许 doux，恢复原版的通用跳广告路径
- 抖音：Lynx 且 fI 缺失的广告仍按单广告回退 nuke（等待发奖），不影响原生路径的其它游戏
- versionName：2.5.45；versionCode：96

## v2.5.44（versionCode 95）

- 抖音：深度探针再进一层——打印 `OperateVideoAdApiHandler` 持有的广告对象（`0UUS/0UUC/0UTx` 等）字段与值，用于定位真实视频广告的时长/进度对象
- versionName：2.5.44；versionCode：95

## v2.5.43（versionCode 94）

- 抖音：深度探针——打印 event 的 `LJIILJJIL` 计时对象、`LJIIJ` 列表、result 捕获对象 `l0/l1` 的字段与数值（`NESTED`/`SHALLOW` 行），用于定位真正控制“观看进度/时长”的对象，进而做进度填充秒过
- 行为沿用 2.5.42（按真实/兜底时长发奖，稳定可用）
- versionName：2.5.43；versionCode：94

## v2.5.42（versionCode 93）

- 抖音：时长改为从广告 event 的 JSON 配置字段（`LJIIJJI` 里的 `rewardedTime/duration/...`）解析，等待时长=该广告实际秒数（10/15/30 自适应，不再统一兜底 30s）
- 抖音：`show` 不再要求先命中我们抓到的 `load`，缺 load 也按已加载处理并延迟发奖，缓解“点了没反应”
- 抖音：`VALUES` 日志字符串放宽到 1500 字，方便核对 `LJIIJJI` 完整配置
- versionName：2.5.42；versionCode：93

## v2.5.41（versionCode 92）

- 抖音：改为“自适应时长发奖”——show 时从广告 event 的 int 字段里猜本次时长（5~60s，取最大值），到点再发 `isEnded=true` 的 close；读不到就兜底 30s。解决时长不固定（10/15/30s）被秒关判“未完成”
- 抖音：保留 event boolean 置真与 VALUES 探针（日志 `schedule close adId=.. in Ns` 可核对读到的秒数）
- versionName：2.5.41；versionCode：92

## v2.5.40（versionCode 91）

- 抖音：探针增强——首次打印 event/result 的 int/long/boolean/String 字段当前值（`VALUES …`），用于确认时长/进度/isEnded 到底在哪几个字段
- versionName：2.5.40；versionCode：91

## v2.5.39（versionCode 90）

- 抖音：根据 2.5.38 探针（event `X.1T03` 有 3 个 boolean 字段、emit=`LIZIZ(String,JSONObject)`），关闭回调时把这些 boolean 字段直接置 true（只改 JSON 不够，部分版本 onClose 是从 event 字段序列化）
- 抖音：close 回调 JSON 补充 `isEnd/isEnded/isRewarded/rewarded/ended/errMsg` 多重别名
- versionName：2.5.39；versionCode：90

## v2.5.38（versionCode 89）

- 抖音：nuke 奖励回调的 success 参数改为回传带 `isEnded/isRewarded` 的 JSON（而非 null），并在失败时记录日志
- 抖音：首次遇到奖励 API 时 dump 出 event/result 的字段与方法，便于定位真实发奖契约
- 抖音：answer 增加成功/失败日志（state/success/emit/body），用于确认“观看进度未完成”到底卡在哪一步
- versionName：2.5.38；versionCode：89

## v2.5.37（versionCode 88）

- 签名：改用固定签名 keystore（`signing/bili_release.jks`，alias `biliunlock`），此后所有版本签名一致，可直接覆盖升级，不再每次换签名
- 抖音：小游戏激励视频「观看进度未完成」修复（nuke 关闭回调补 `isEnded/isRewarded=true`）
- 微信：奖励视频 OnClose 事件按名模糊匹配，兼容不同微信版本
- versionName：2.5.37；versionCode：88

## v2.5.36（versionCode 87）

- 抖音：修复小游戏激励视频「点击观看后提示观看进度未完成」——nuke 关闭回调的事件体补齐 `isEnded=true / isRewarded=true`（此前只回 `mode/count`，游戏读到 `isEnded` 缺失=false 判定未看完，不给奖励）
- 抖音：沿用 v2.5.35 的 doux 可用性闸门（`fI` 缺失时统一走 nuke），避免误学习卡死
- versionName：2.5.36；versionCode：87

## v2.5.35（versionCode 86）

- 抖音：修复“用不了”——`RewardAdLynxFragment` 取不到 `fI` 时不再误把广告学习成 doux 后卡死；doux 不可用统一回退 nuke（拦截 show 并回调发奖）
- 抖音：`doux usable` 仅在明确存在 `fI(int,int,int)` 锚点时启用；运行时解析不到发奖方法则隐藏并关闭广告，同时把该 adId 退回 nuke
- 抖音：`fI` 解析增加签名形态兜底（3/2 个 int 参数的 void 方法、complete/finish/reward 候选名）
- 微信：修复 `replaceAll` 组引用 `"${1}"` 导致的 `IllegalArgumentException: capturing group name {1} starts with digit character`（rewardedTime / rewardedDuration 补丁此前从未生效）
- 微信：`ps1.b3` / `ze1.j` 锚点改为多候选探测 + 缺失静默降级，消除 `ClassNotFoundException` 刷屏
- 微信：`app loader probe` 改用实例实际类的 ClassLoader，消除 `ContextWrapper.mBase` 为空时的 `NullPointerException`
- versionName：2.5.35；versionCode：86

## v2.5.28（修复版）

- 移除抖音小游戏 Fragment 完成流程的 180ms 固定延迟
- 广告视图创建时即隐藏，完成回调直接执行，奖励即时到账
- 保留 v2.5.27 的连续广告防卡死、隐藏广告、防闪黑、抖音心跳
- versionName：2.5.28；versionCode：79

## v2.5.27（修复版）

- 修复抖音小游戏连续看广告后暂停/卡死：小游戏进程不再走通用 `AdApiServiceImpl` 模拟，改为 DouX 的 Native/Lynx Fragment 流程
- 补齐 Fragment 的已观看状态：原生计时器补满、Lynx 调用 `fI` 奖励分支，解决“自动关闭但不到账”
- 隐藏广告 Fragment 和广告容器，给广告 View / 父容器 / 宿主窗口设置透明背景，消除瞬时闪黑
- 抖音小游戏加入心跳检测，设置页显示“已生效 · 抖音小游戏”
- 保留微信浏览型广告倒计时修复、权限强检、v2.5.26 的抖音基础能力
- versionName：2.5.27；versionCode：78

## v2.5.26（正式版）

- 新增抖音小游戏 / 小程序激励视频跳过与奖励回调
- 修复微信浏览型激励广告倒计时（`WAAppAd.js` / `WAGameAd.js`）
- 设置页加入所有文件访问权限强检
- 设置页标注「激进模式（仅 B站）」；微信 / 抖音使用各自固定逻辑
- 设置页移除“运行日志”卡片，保留下方“导出日志 / 反馈问题”入口
- 底部操作区精简：检查更新、导出日志/反馈、使用说明、强停微信
- 设置页底部增加 GitHub 项目主页入口，点击可打开仓库点 Star
- 保留 B站、微信原有能力和更新检查
- 致谢：NukeApp-OSS、DouX 作者、LSPosed / Xposed API，以及提供浏览广告倒计时修复思路的用户
- 说明：抖音短剧专用 `playlet_reward_*` 入口尚未单独适配；服务端校验奖励以实际到账为准
- versionName：2.5.26；versionCode：77

## v2.5.21（正式版）

- 修复普通小程序卡顿：移除全局 ClassLoader hook、收紧广告 SDK 判断、减少重复日志和扫描
- 设置页新增「检查更新」
- 支持 GitHub 拉取更新和 Telegram 群 加群更新
- GitHub 检查失败时提供加群更新入口
- 说明：部分小游戏会使用自身的广告完成时长或服务端校验；这类限制不属于通用模块的广告跳过逻辑，具体以游戏实际行为为准。
- versionName：2.5.21；versionCode：72

## v2.5.18（正式版）

- 视频号直播广告：直接跳过直播间，走 `openChannelsLive` 成功回调并发奖
- 直玩广告：`WAGame.js` 的 `rewardedTime` 改为 1 秒
- 普通激励视频：`OnClose` 强制 `isEnded=true`
- 适配 Tinker 热更新：自动获取真实 `DelegateLastClassLoader`，重新安装整套 hook
- 兼容旧加载入口 `ps1.b3.h` 与新入口 `os1.f.f` / `AbsReader.n`
- 日志增加实际基础库版本：`reader=PkgReader[1688] [3.18.2]`
- 兼容要求的完整说明见 `README.md` 的「微信版本与基础库核对」和 `版本核对与安装.md`
- versionName：2.5.18；versionCode：69

### 微信版本与基础库核对

- 微信官网当前 Android 正式版：**8.0.81（发布 2026-12-11）**
- 官方 Android 64 位安装包：`weixin8081android3240_0x28005131_arm64_1.apk`
- 官方下载：
- 用 MT 管理器打开微信安装包，确认 **versionCode = 3240**
- 用 MT 管理器（root）检查：
  `/data/data/com.tencent.mm/MicroMsg/appbrand/pkg/commLib`
  目录内存在 `_1123949441_1688.wxapkg`
- 模块日志确认实际加载：`reader=PkgReader[1688] [3.18.2]`
- 32 位官网旧包是 8.0.42，不要用来对齐本版

## v2.5.18-test

- 新增视频号直播广告处理：
  - 在 `WAGameAd.js` / `WAAppAd.js` 的 `openChannelsLive` 包裝中，带 `rewardTime` 的直播广告直接回调成功，不打开直播间
  - 伪造 `rewardedDuration=999999`，确保走发奖分支
  - `invokeCallbackHandler` 兜底：`private_openChannelsLive` 回调里的 `rewardedDuration` 改成 999999
- 保留 v2.5.17 的 commLib reader 版本日志

## v2.5.17-test

- 仅新增基础库版本日志，不改功能
- `AbsReader.n` 读取 WAGame.js/WAGameAd.js 时，日志附带 `reader=PkgReader[版本] [...]`
- 用于群友核对实际使用的 commLib 版本是 1688 还是其他版本

## v2.5.16-test

- v2.5.15 日志显示 classloader watch 装在 base.apk 的 PathClassLoader 上
- 但系统日志显示游戏进程实际加载 `/data/.../tinker/patch-43cd965a/dex/tinker_classN.apk` 的 classes9/13/17 等，证明 WeChat 热更新后实际运行代码来自 TinkerClassLoader
- LSPosed 先给到的是 base PathClassLoader，旧模块 hook 的是 base 里的旧类，热更新后的 Tinker 类没有被 hook
- 新增 Application attach/onCreate 探针：
  - 拿真实应用 classLoader
  - 如果不同于 base，就对真实 classLoader 再跑一遍 WxHook.hook
  - 日志记录 `active app classloader=...`
- 这一版是解决“更新后整个 hook 都没效果”的关键一层

## v2.5.15-test

- v2.5.14 日志显示新钩子仍只在 app 主 classloader 安装，但 WAGameAppServiceWC.init 没触发
- 怀疑新版基础库在独立 DexClassLoader 中加载同一批类，绕过了 `lp.classLoader` 上的钩子
- 新增 `ClassLoader.loadClass` 监视：
  - 只要任何 classloader 加载 `os1.f`、`je.a`、`AbsReader`，立即挂对应文本入口
  - 记录命中的 classloader
- 保留 v2.5.14 的提前装钩顺序与全部旧逻辑

## v2.5.14-test

- v2.5.13 日志里新 loader 钩子安装成功，但软重启进游戏后没有任何 `wxa asset read` / `commlib text read`
- 怀疑新基础库在 `Application` 启动早期、模块装钩之前就读了脚本
- 调整加载顺序：
  - appbrand 进程先执行 WxHook.hook，再安装 WxStealth
  - WxHook 内先安装 os1.f.f / AbsReader.n / WAGameAppServiceWC.init 钩子
- 新增 `WAGameAppServiceWC.init observed` 诊断日志
- 记录所有 `os1.f.f` 读取的资产路径（`wxa asset read`）
- 行为逻辑不变

## v2.5.13-test

- 找到新版微信脚本加载入口：
  - `WAGameAppServiceWC.init` 通过 `os1.f.f("wxa_library/NativeGlobal-WAGame.js")` 直接读 assets
  - 游戏服务文本通过 `ICommLibReader.n("WAGame.js")` -> `AbsReader.n` 读取
  - 旧 `ps1.b3.h` / AssetReader.t 不再用于这些脚本，所以所有旧补丁都没触发
- 新增：
  - hook `os1.f.f(String):String`，对返回的 WAGame 资产文本执行 `patchAdSdk`
  - hook `AbsReader.n(String):String`，对返回的 WAGame.js/WAGameAd.js 等文本执行 `patchAdSdk`
  - 记录 `wxa asset read`、`commlib text read`、`sdk patched` 日志
- 保留 v2.5.12 Worker 消息补丁和 v2.5.9 直玩/激励视频逻辑

## v2.5.12-test

- 新增 Java 层 Worker 消息补丁：
  - hook `com.tencent.mm.plugin.appbrand.wa.postMsgToWorker`
  - 在包含 `directGameInfo` 的 `updateWxConfigInfo` 消息中，把 `"rewardedTime":N` 改为 1
- 不依赖 WAGame.js 文本补丁或 AppBrandInitConfig
- 保留 v2.5.11 诊断日志与 v2.5.10 配置 hook

## v2.5.11-test

- v2.5.10 Java 直玩配置 hook 已安装但未找到 directGameInfo；广告仍不变 1 秒
- 诊断加强：
  - 记录所有 `injector` 脚本路径，定位新版本真实加载的广告脚本
  - 记录所有非 mbAd 的 `subscribeHandler` 事件类型和 payload
  - 放宽 `invokeCallbackHandler` 日志到 reward/isEnded/isRewarded/ADOnCloseCallback/hostSettled 等
- 行为逻辑不变

## v2.5.10-test

- 适配微信内部版本 671109425（8.0.81 热更新）后 WAGame.js 文本补丁失效
- 新增 Java 层直玩配置补丁：
  - hook `AppBrandInitConfigWC` 构造完成
  - 读取 `referrer.g`（privateExtraData）和 `referrer.f`（extraData）JSON
  - 找到 `directGameInfo.fromInfo.rewardedTime` 后改成 1 秒
- 保留 v2.5.9 的 WAGame.js 文本补丁、普通激励视频 OnClose 强制、WxStealth

## v2.5.9-test

- 不再依赖直接改 `WAGameDirectGameWorker.js`（该 worker 由 WeChat 原生 createWXLibWorker 加载，当前 AssetReader 钩子看不到）
- 改为在 `WAGame.js` 下发 `updateWxConfigInfo` 前，把 `appLaunchInfo.referrerInfo.privateExtraData.directGameInfo.fromInfo.rewardedTime` 改为 1 秒
- Worker 倒计时阈值降为 1 秒，使直玩广告自动完成并回传 DirectAdPlayReached
- 保留 v2.5.8 的候选脚本和之前版本逻辑

## v2.5.8-test

- SDK 候选加入 `WAGameDirectGameWorker.js`、`WAPCAdapterAppIndex.js`、`WAPCAdapterGameIndex.js`
- 直玩补丁独立于 `PLAYABLE_FIRST_FRAME_READY` 执行

## v2.5.7-test

- 增加直玩广告（DirectAd）补丁：
  - 将 DirectAd 倒计时第一次 tick 强制走完成分支，使广告游戏立刻发出 DirectAdPlayReached
  - 宿主 DirectAd 管理器收到 DirectAdViewExpose 时立即 `_settleReward()` 兜底
- 诊断日志过滤收窄：只记录 DirectAd / hostSettled / ADOnCloseCallback
- 保留 v2.5.6 的 q.destroy→Promise 后清空、WxStealth、随机 JS guard、停止 SDK 转储

## v2.5.6-test

- 诊断版：恢复 v2.5.4 的 `q.destroy()` → 完成后清空 `t.mb` 逻辑（v2.5.5 去 destroy 后本机没有再出现 Show）
- 增加直玩广告桥事件日志：
  - `subscribeHandler` 中非 `mbAd_` 且含 ad/direct 的事件类型
  - `invokeCallbackHandler` 中含 direct / isRewarded / isEnded 的回调 payload
- 用于确认失败广告是普通激励视频还是直玩广告（DirectAd），不改奖励逻辑

## v2.5.5-test

- 试玩跳过逻辑不再调用 `q.destroy()`，也不主动清空 `t.mb`
  - v2.5.4 软重启实测：偶尔一次 Show/OnClose 后，后续反复只有 Create/OnLoad、没有 WeAppRewardAd_Show，奖励命中极低
  - 改为只做 `t.isEnded=true` + reward + close，让广告 SDK 自己管理连接生命周期
  - 保留随机 JS guard、包名隐藏、Xposed 栈检测绕过、停止 SDK 转储

## v2.5.4-test

- 回退 v2.5.2 的“destroy 后立即清空 t.mb”
  - v2.5.3 实测：第一次奖励成功后，日志持续出现 RecreateReq/Create/OnLoad，但没有新的 WeAppRewardAd_Show，后续广告打不开
  - 恢复 v2.5.1 的 destroy Promise 完成后置空，保留防检测改动

## v2.5.3-test

- 微信侧增加防检测：
  - 所有微信进程 hook `ApplicationPackageManager` 的 `queryIntentActivities`、`getPackageInfo`、`getApplicationInfo`、`getInstalledPackages`、`getInstalledApplications`，查询结果里去掉本模块包名
  - 微信 8.0.81 的 Xposed 栈检测 `com.tencent.mm.app.k3.a(StackTraceElement[])` 直接返回 false（WeKit 同款思路）
  - 试玩跳过 JS 不再使用 `__biliWxPlayable` 这个固定全局变量，改为随机属性名
  - 不再把 WAGameAd.js / WAAppAd.js 的 SDK 文本写到 `/sdcard/Android/media/com.tencent.mm/bili_unlockad_sdk_*`

## v2.5.2-test

- 试玩跳过后立即清空 `t.mb`，不再等 `q.destroy()` Promise 完成
  - 修复连续快速点广告时，下一次 show 复用正在销毁的旧连接，导致偶尔奖励不结算
  - 保留 `q.destroy()` 作为正常收尾，保证奖励结算
  - 保留 traceid fallback + q.mbId guard

## v2.5.1-test

- 试玩广告跳过逻辑恢复 `q.destroy()`，并在 destroy 完成后把 `t.mb` 置空
  - 修复 v2.5 去掉 `q.destroy()` 后出现的试玩广告奖励不结算
  - 保留清空引用，避免旧连接残留导致后续点广告无响应
  - 去重键继续使用 traceid 优先 + 一次性 id 兜底

## v2.5

### 修复
- **微信小游戏试玩广告连续领取后，再点广告无响应**：
  - 去掉试玩跳过逻辑里对 `t.mb.destroy()` 的提前销毁；外层 `RewardedVideoAd` 还会复用 mb 连接，提前销毁会留下「t.mb 非空但已死」的状态，后续 `show()` 无响应
  - 跳过逻辑的去重键从可能为空的 `traceid` 改为广告实例 `mbId`，避免后续广告被一次性标记为已处理

### 新增 / 调整
- **设置页新增「结束微信所有后台进程（强停）」**
  - 点击后确认，root 执行 `am force-stop com.tencent.mm`，一次清掉微信主进程、小程序/小游戏后台与 xweb/hotpot 等进程
  - 用于模块/微信更新或旧进程状态异常时恢复，无需重装微信
- **Telegram 问题反馈群：https://t.me/TGGNJL**
  - 设置页操作卡增加「问题反馈 Telegram 群」入口（点击复制群号）
  - 反馈页增加 Telegram 反馈群按钮
  - README 的反馈方式同步更新
- **反馈页完整日志导出**：
  - 不再只读 B站私有日志的最后 80 行；完整读取 B站私有/镜像日志 + 微信日志（含 debug/scripts/procs 调试日志）
  - 新增「导出完整日志到文件（txt）」，通过系统文件选择器保存，不截断
  - 环境信息增加微信版本；复制/分享也使用完整报告
- **不生效处理指引**写入设置页使用说明、反馈页与 README：
  - 只保留本模块 → 强制结束微信/完整重启手机 → 仍不生效时到微信官网下载最新版微信覆盖安装（保留聊天记录）→ 重启手机
- **微信风控提示**写入设置页、设置页使用说明、反馈页与 README：
  - 微信风控较严格，点开激励视频后建议等待 3~5 秒再关闭，较稳；不要连续快速点广告
- 「使用说明」中的作用域描述更新为「哔哩哔哩 + 微信」；补充微信小程序/小游戏支持场景

### 版本
- versionName `2.5`，versionCode `50`

## v2.4

### 更名说明
**「B站跳广告奖励」→「跳广告拿奖励」**（英文标识 AdSkip、包名 `io.github.alei2020.biliadskip` 均不变，可直接覆盖升级）

更名原因：从 v2.4 起，模块功能范围已经从 **B站** 扩展到 **微信小程序**（两个平台、5 类广告场景）。旧名「B站跳广告奖励」只提了 B站，会让人误以为只支持 B站，也说不清核心能力；新名「跳广告拿奖励」一眼就能看懂做什么——跳过广告，照样拿激励奖励。

### 新增功能（本次适配）
- **微信小程序 · 开屏广告**：自动跳过
- **微信小程序 · 激励视频广告**：手动关闭后照发奖励（不用等视频播完）
- **微信小程序 · 试玩广告**：自动发奖（点一下就到账）
- 微信 8.0.81（versionCode 3220）实测通过；微信小程序的广告由微信统一提供（自研 mbAd 通道），**各小程序通用**
- **LSPosed 推荐应用徽章**：补充旧版 Xposed API 的 `xposedscope` 元数据，模块页作用域列表会为「哔哩哔哩」「微信」显示「推荐应用」标记

### 界面调整
- **状态检测双目标**：状态卡同时检测 B站 与微信小程序，显示「已生效 · B站 / 微信小程序」，不再误报「模块未运行」
- **拦截统计计入微信**：明细增加「微信 N」
- **运行日志合并**：B站 + 微信小程序两段日志
- 支持场景 3 → 5

### 安装/作用域
- 作用域勾选：**哔哩哔哩（tv.danmaku.bili）** + **微信（com.tencent.mm）**
- 微信只需注入 `:appbrand*`（小程序）子进程，主进程不挂任何 hook

### 说明
- 微信视频广告为 native 渲染，采用「手动关闭 → 强制判定看完 → 发奖」的保守方案，不自动关闭视频（微信暂不支持激进模式）
- B站 原有功能（开屏 / 激励 / 小游戏 / 短剧 / 小说）不变

## v2.1

### 新增功能
- **短剧广告全自动**：点「看广告解锁」后，广告页自动关闭、章节直接解锁，不用等 10 秒
- **小说广告全自动**：与短剧同一条链路，自动关闭 + 自动发奖
- **小游戏激进模式修复并生效**：拦截 `showRewardedVideoAd`，直接派发「已看完」事件，点一下就到账
- **拦截次数统计**：设置页显示总次数，并细分「开屏 / 激励 / 小游戏」
- **运行日志面板**：设置页底部直接看 B站 进程最近 60 行日志
  - 文件有变化才刷新（省电）
  - 右上角「复制」一键复制，正文可长按选中
  - 日志框内可独立上下滑动
- **模块生效检测**：通过心跳文件判断模块是否真的在运行
  - 显示「已生效 · 全自动/保守 · 更新于 x 分钟前」
  - 未运行时提示「B站 已关闭 / 模块未运行 · 重新打开 B站 即可恢复」
- **配置自动保存**：拨动开关即保存，不用再点按钮
- **配置实时生效**：B站 开着时改设置，2 秒内自动应用，不用强停
- **「所有文件访问」权限引导**：首次保存时引导授权，用于把配置交给 B站

### 修复的问题
- **激进模式完全没效果**：原来只 hook 了奖励回调的构造函数，而实例在模块加载前就已创建，永远不触发
- **小说提示「广告加载失败」**：广告还没展示就注入 `onAdClosed`，SDK 判定已结束，直接取消加载
- **短剧关掉广告页却提示「请观看广告」**：用 `finish()` 强行销毁页面，绕过了 SDK 自己的关闭流程
  - 改为调用广告控制器 `IRewardAdDisplay.close()`，让 SDK 走正规关闭 → 回调「未看完」→ 模块翻转为「给奖」
- **拦截次数一直显示「—」**：原来靠 root 读 B站 私有日志，普通用户拿不到
  - 改为钩子把统计写到 `/sdcard/Android/media/tv.danmaku.bili/bili_stats.conf`
- **配置读不到**（激进模式无效的隐藏原因）：
  - Android 11+ 包可见性限制，B站 进程查不到模块的 ContentProvider
  - `/sdcard/Android/data/` 对所有应用（含"所有文件访问"）禁读禁写
  - 改为写入 `/sdcard/Android/media/tv.danmaku.bili/bili_unlockad.conf`
- **换模块版本后静默失效**：LSPosed 缓存旧 APK 路径，新进程加载失败且无提示
  - 新增心跳检测，界面会明确提示需要重启

### 界面调整
- **发奖延迟默认值改为 2000ms**（原 400ms）：让广告真实展示约 2.6 秒再关闭，避免被广告平台判定为无效曝光而短时限流
- **「自动关闭广告页」已并入「激进模式」**：开启激进模式即全自动（连广告页一起关），不再需要单独开关
- 标题下显示版本号
- 「激进模式」不再与「自动关闭广告页」联动，两者独立
- 动态模式提示：开启时橙色「可能触发 B站 风控」，关闭时绿色「保守模式，手动退出也发奖」
- 移除底部「保存 / 重载 / 关于」按钮（功能已被自动保存与「使用说明」覆盖）
- 反馈页自动附带模块运行状态

### 说明
- 涉及模块版本更新后，仍需重启手机一次（LSPosed 的 dex 缓存机制），改设置不需要
- 支持场景：开屏广告 / 小游戏激励 / 短剧 / 小说

## v2.0
- 全新卡片式界面（状态卡 / 统计卡 / 开关卡）
- 新增设置页：跳过开屏、激进模式、自动关闭广告页、日志开关、发奖延迟
- 配置改为存储于应用内，模块通过 ContentProvider 读取（/data/local/tmp 仍兼容）
- 新增一键反馈：自动收集环境信息 + 日志，支持复制 / 分享 / 跳转 GitHub Issue / 打开酷安

## v1.5
- 支持 B站 小游戏的激励广告（打开广告后立即退出也能领奖励）
- 原理：小游戏的奖励判定在 JS 层，事件 `RewardedVideoAdOnClose` 携带 `isEnded` 字段；模块把该字段强制改为 true
- 顺带：广告加载失败也会被改写成"正常关闭 + 已看完"

## v1.4
- 新增：跳过开屏广告（清空 splash.json 缓存 + 三层 hook 兜底）
- 实测：开屏广告渲染次数归零
