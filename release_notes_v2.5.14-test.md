# 跳广告拿奖励 v2.5.14-test（提前安装新基础库文本入口钩子）

## 为什么还要一版

v2.5.13 已安装 `os1.f.f` 和 `AbsReader.n` 钩子，但日志里两个钩子都安装了，却没有出现任何：

- `wxa asset read`
- `commlib text read`
- `sdk patched`

说明不是补丁逻辑没跑通，而是钩子安装时，新基础库的脚本可能已经在 appbrand 进程启动的最早期被读取了。

## 本版

- appbrand 进程先执行 `WxHook.hook`，再安装 WxStealth
- WxHook 内优先安装 `hookNewScriptLoaders`
- 新增 `WAGameAppServiceWC.init observed` 诊断
- `os1.f.f` 记录读取的所有资产路径
- 仍保留 v2.5.13 的两条文本入口补丁和旧逻辑

## 版本

- 2.5.14-test / versionCode 64
