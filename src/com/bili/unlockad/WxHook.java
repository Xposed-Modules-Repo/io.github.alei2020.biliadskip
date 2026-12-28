package com.bili.unlockad;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 微信小程序（AppBrand）广告处理。
 *
 * 广告 hook 只在 :appbrand* 进程里生效（由 Hook.handleLoadPackage 判断进程名后调用）；
 * 微信主进程只安装 WxStealth 的轻量防检测 hook。
 *
 * 微信 8.0.81 锚点（已用 androguard 从 base.apk 里定位）：
 *   - 脚本注入：ps1.b3.h(ca, s, path, name, ver, ctxId, script, f3, y2) 的 args[6] = JS 文本
 *   - 指纹读取：AssetReader.t(String) / WxaCommLibRuntimeReader$PkgReader.t(String) 返回 AssetFileDescriptor
 *   - 桥事件：com.tencent.mm.appbrand.commonjni.AppBrandJsBridgeBinding.subscribeHandler
 *   - 开屏拦截：ze1.j.a(AppBrandInitConfigWC) → boolean；com.tencent.mm.plugin.appbrand.h7.S2(h7) → boolean；
 *              com.tencent.mm.plugin.appbrand.ad.ui.AppBrandAdUI.onCreate
 *
 * 激励广告（试玩/视频）的判定在 JS 层，所以做法是：拦截即将执行的广告 SDK 文本，
 * 在「试玩首帧就绪」的分支后面插入一段代码，让 SDK 自己走完整的关闭/发奖链路。
 */
public final class WxHook {

    private static final String TAG = "[BiliAdSkip/wx] ";
    private static final String ID = "[A-Za-z_$][A-Za-z0-9_$]*";

    private static final String[] SDK_CANDIDATES = {
            "WAAppAd.js", "WAGameAd.js", "WASplashAdFloatWindow.js", "WASplashadWorker.js",
            "WAGameDirectGameWorker.js", "WAPCAdapterAppIndex.js", "WAPCAdapterGameIndex.js",
            "WAGame.js", "app-ad.js", "app-ad", "WAAd.js", "WASdkAd.js"
    };

    /** JS 注入点候选类名（微信不同版本/热修包混淆名会变），按顺序探测，缺失则降级到文本读取路径 */
    private static final String[] INJECTOR_CLASSES = {
            "ps1.b3", "ps1.b4", "ps1.b2", "ps1.c3", "ps1.a3"
    };

    /** 开屏拦截锚点候选类名，缺失则依赖 h7.S2 与 AppBrandAdUI 两个稳定钩子 */
    private static final String[] SPLASH_CLASSES = {
            "ze1.j", "ze1.k", "ze1.i", "zf1.j", "ze1.h"
    };

    /** 依次尝试候选类名，返回第一个可加载的类；全部缺失返回 null（不抛异常）。 */
    private static Class<?> findFirst(ClassLoader cl, String[] names) {
        for (String n : names) {
            try {
                return XposedHelpers.findClass(n, cl);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static File sLog;
    private static boolean sLogFailed;
    private static boolean sVideoLogged;
    private static final java.util.HashSet<String> sSeenOtherBridgeTypes = new java.util.HashSet<>();
    private static final java.util.HashSet<String> sSeenMbAdTypes = new java.util.HashSet<>();
    private static final java.util.HashSet<String> sSeenScriptPaths = new java.util.HashSet<>();
    private static final java.util.HashSet<Class<?>> sTextHookedClasses = new java.util.HashSet<>();
    private static final java.util.HashSet<Class<?>> sBridgeHookedClasses = new java.util.HashSet<>();
    private static final java.util.HashSet<Class<?>> sWorkerHookedClasses = new java.util.HashSet<>();
    private static final java.util.HashSet<Class<?>> sInjectorHookedClasses = new java.util.HashSet<>();
    private static final java.util.HashSet<ClassLoader> sActiveLoaders = new java.util.HashSet<>();
    private static volatile boolean sLiveCallbackLogged;
    private static volatile ClassLoader sBaseClassLoader;
    private static volatile boolean sAppProbeHooked = false;
    private static volatile boolean sAppLoaderLogged = false;

    private static boolean wxAggressive = false;
    private static int wxDelayMs = 2000;
    private static int wxRewardCount = 0;

    private static final String WX_MEDIA = "/storage/emulated/0/Android/media/com.tencent.mm";
    private static final String BILI_CONF = "/storage/emulated/0/Android/media/tv.danmaku.bili/bili_unlockad.conf";

    private WxHook() { }

    /** 入口：仅在 com.tencent.mm:appbrand* 进程调用 */
    public static void hook(ClassLoader cl, String procName) {
        if (sBaseClassLoader == null) sBaseClassLoader = cl;
        log("inject into " + procName + " (wechat appbrand)");
        loadWxConfig();
        writeWxHeartbeat("inject");
        // 真实 ClassLoader 已在 Application 探针里取得；不再全局 hook ClassLoader.loadClass。
        // 全局类加载钩子会让普通小程序（WebView/大量类加载）明显卡顿，且会被安装两次。
        try { hookNewScriptLoaders(cl); } catch (Throwable t) { log("new loader hook fail: " + t); }
        try { hookDirectAdConfig(cl); } catch (Throwable t) { log("direct config hook fail: " + t); }
        try { hookWorkerMessages(cl); } catch (Throwable t) { log("worker message hook fail: " + t); }
        try { hookBridge(cl); } catch (Throwable t) { log("bridge hook fail: " + t); }
        try { hookInjector(cl); } catch (Throwable t) { log("injector hook fail: " + t); }
        try { hookReaders(cl); } catch (Throwable t) { log("reader hook fail: " + t); }
        try { hookSplash(cl); } catch (Throwable t) { log("splash hook fail: " + t); }
    }

    // ---------------- 桥事件：视频广告时间轴 / mbAd 日志 ----------------

    /**
     * 微信新版热更新后，WAGame.js 可能不再经过 JS 文本补丁。
     * 改为在 AppBrandInitConfigWC 反序列化后，直接改直玩广告的 referrer.privateExtraData JSON：
     * 把 directGameInfo.fromInfo.rewardedTime 改成 1。
     */
    private static void hookDirectAdConfig(ClassLoader cl) {
        try {
            Class<?> cfg = XposedHelpers.findClass(
                    "com.tencent.mm.plugin.appbrand.config.AppBrandInitConfigWC", cl);
            XposedBridge.hookAllConstructors(cfg, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.thisObject == null) return;
                        Object ref = XposedHelpers.getObjectField(pm.thisObject, "F");
                        if (ref != null) mutateDirectReferrer(ref);
                    } catch (Throwable t) {
                        log("direct config read fail: " + t);
                    }
                }
            });
            log("direct config hook installed");
        } catch (Throwable t) {
            log("direct config hook fail: " + t);
        }
    }

    /**
     * 在 Java 层拦截 JS -> Worker 的消息，改直玩 worker 配置里的 rewardedTime。
     * 对应 WAGame.js 的 updateWxConfigInfo / directGameInfo 下发。
     */
    private static void hookWorkerMessages(ClassLoader cl) {
        try {
            Class<?> worker = XposedHelpers.findClass("com.tencent.mm.plugin.appbrand.wa", cl);
            synchronized (sWorkerHookedClasses) {
                if (!sWorkerHookedClasses.add(worker)) return;
            }
            XposedBridge.hookAllMethods(worker, "postMsgToWorker", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.args == null) return;
                        for (int i = 0; i < pm.args.length; i++) {
                            if (!(pm.args[i] instanceof String)) continue;
                            String s = (String) pm.args[i];
                            if (s == null || !s.contains("directGameInfo")) continue;
                            String t = s.replaceAll("(?<p>\"rewardedTime\"\\s*:)\\s*-?\\d+", "${p}1");
                            if (!t.equals(s)) {
                                pm.args[i] = t;
                                log("worker direct cfg rewardedTime->1 args=" + pm.args.length);
                            } else {
                                log("worker direct cfg no rewardedTime field");
                            }
                        }
                    } catch (Throwable t) {
                        log("worker msg patch err: " + t);
                    }
                }
            });
            log("worker message hook installed");
        } catch (Throwable t) {
            log("worker message hook fail: " + t);
        }
    }

    private static void mutateDirectReferrer(Object ref) {
        for (String field : new String[]{"g", "f"}) {
            try {
                Object v = XposedHelpers.getObjectField(ref, field);
                if (!(v instanceof String)) continue;
                String s = (String) v;
                if (!s.contains("directGameInfo")) continue;
                org.json.JSONObject root = new org.json.JSONObject(s);
                org.json.JSONObject dgi = root.optJSONObject("directGameInfo");
                if (dgi == null) continue;
                org.json.JSONObject fi = dgi.optJSONObject("fromInfo");
                if (fi == null) continue;
                int old = fi.optInt("rewardedTime", -1);
                fi.put("rewardedTime", 1);
                XposedHelpers.setObjectField(ref, field, root.toString());
                log("direct config rewardedTime " + old + "->1 field=" + field);
            } catch (Throwable t) {
                log("direct config parse fail field=" + field + ": " + t);
            }
        }
    }

    private static void hookBridge(ClassLoader cl) {
        Class<?> bridge = XposedHelpers.findClass(
                "com.tencent.mm.appbrand.commonjni.AppBrandJsBridgeBinding", cl);
        synchronized (sBridgeHookedClasses) {
            if (!sBridgeHookedClasses.add(bridge)) return;
        }
        XposedBridge.hookAllMethods(bridge, "subscribeHandler", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam pm) {
                try {
                    if (pm.args == null || pm.args.length < 2) return;
                    if (!(pm.args[0] instanceof String) || !(pm.args[1] instanceof String)) return;
                    String type = (String) pm.args[0];
                    String raw = (String) pm.args[1];

                    if (isRewardOnClose(type)) {
                        // 视频激励广告关闭：强制 isEnded=true → 没看完也发奖
                        pm.args[1] = forceJsonReward(raw, "data");
                        log("videoad " + type + " OnClose forced isEnded=true raw=" + raw);
                        bumpWx();
                        writeWxHeartbeat("onClose");
                    } else if ("mbAd_MbRewardAd_UpdateVideoState".equals(type)) {
                        // 视频状态更新：强制 videoState.isRewarded=true（recreate/兜底路径）
                        pm.args[1] = forceVideoReward(raw);
                        if (!sVideoLogged) {
                            sVideoLogged = true;
                            log("videoad UpdateVideoState forced isRewarded=true raw=" + raw);
                        }
                    } else if (type.startsWith("mbAd_")) {
                        if (sSeenMbAdTypes.add(type)) log("bridge event " + type);
                    } else {
                        logOtherBridgeType(type, raw);
                    }
                } catch (Throwable t) {
                    log("bridge err: " + t);
                }
            }
        });
        // 直玩广告（DirectAd）的状态/结果可能走 JS API 回调而不是 mbAd 订阅。
        // 只记录含直玩/奖励字段的回调，便于区分广告类型；不修改参数。
        try {
            XposedBridge.hookAllMethods(bridge, "invokeCallbackHandler", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.args == null) return;
                        for (int ai = 0; ai < pm.args.length; ai++) {
                            if (!(pm.args[ai] instanceof String)) continue;
                            String s = (String) pm.args[ai];
                            // 普通小程序会高频调用 invokeCallbackHandler；这里只处理视频号直播回调，
                            // 不再对每个字符串做 toLowerCase() 和大范围关键字扫描。
                            if (!s.contains("private_openChannelsLive")) continue;
                            if (s.contains("rewardedDuration")) {
                                String t = s.replaceAll("(?<p>\"rewardedDuration\"\\s*:\\s*)\\d+", "${p}999999");
                                if (!t.equals(s)) {
                                    pm.args[ai] = t;
                                    log("live callback rewardedDuration forced=999999");
                                }
                            }
                            if (!sLiveCallbackLogged) {
                                sLiveCallbackLogged = true;
                                log("live callback observed");
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            log("callback logger hooked");
        } catch (Throwable t) {
            log("callback logger fail: " + t);
        }
        log("bridge hooked");
    }

    /** 兼容不同微信版本的奖励视频关闭事件名（如 mbAd_MbRewardAd_OnClose / RewardedVideoAdOnClose 等） */
    private static boolean isRewardOnClose(String type) {
        if (type == null) return false;
        String l = type.toLowerCase(java.util.Locale.ROOT);
        return l.contains("onclose") && (l.contains("reward") || l.contains("videoad") || l.contains("mbad"));
    }

    /** 把 JSON 里 field 字段(缺省顶层)的 isEnded/isRewarded 强制 true */
    private static String forceJsonReward(String raw, String field) {
        try {
            JSONObject j = new JSONObject(raw);
            JSONObject target = j.optJSONObject(field);
            if (target == null) target = j;
            target.put("isEnded", true);
            target.put("isRewarded", true);
            return j.toString();
        } catch (Throwable t) {
            return raw;
        }
    }

    /** UpdateVideoState: 把 videoState.isRewarded/isEnded 强制 true */
    private static String forceVideoReward(String raw) {
        try {
            JSONObject j = new JSONObject(raw);
            JSONObject vs = j.optJSONObject("videoState");
            if (vs == null) vs = j;
            vs.put("isRewarded", true);
            vs.put("isEnded", true);
            return j.toString();
        } catch (Throwable t) {
            return raw;
        }
    }

    // ---------------- 微信配置 / 心跳 / 统计 ----------------

    /** 读配置：优先微信 media 目录，回退 B站 media 目录（共用一套开关） */
    private static void loadWxConfig() {
        try {
            File wx = new File(WX_MEDIA, "bili_unlockad.conf");
            File bili = new File(BILI_CONF);
            File src = (wx.exists() && wx.canRead()) ? wx
                    : (bili.exists() && bili.canRead() ? bili : null);
            if (src == null) {
                log("wx config: none (aggressive=false delay=2000)");
                return;
            }
            BufferedReader r = new BufferedReader(new FileReader(src));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("auto_reward=")) {
                    wxAggressive = "1".equals(line.substring(12).trim());
                } else if (line.startsWith("delay_ms=")) {
                    try { wxDelayMs = Integer.parseInt(line.substring(9).trim()); } catch (Throwable ignored) { }
                }
            }
            r.close();
            log("wx config from " + src.getName() + ": aggressive=" + wxAggressive + " delay=" + wxDelayMs);
        } catch (Throwable t) {
            log("wx config fail: " + t);
        }
    }

    private static void writeWxHeartbeat(String why) {
        try {
            File dir = new File(WX_MEDIA);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "bili_unlockad_wx_heartbeat.conf");
            FileWriter w = new FileWriter(f, false);
            w.write("ts=" + System.currentTimeMillis() + "\n");
            w.write("mode=" + (wxAggressive ? "aggressive" : "conservative") + "\n");
            w.write("reward=" + wxRewardCount + "\n");
            w.write("pid=" + android.os.Process.myPid() + "\n");
            w.write("why=" + why + "\n");
            w.close();
        } catch (Throwable ignored) {
        }
    }

    private static void bumpWx() {
        wxRewardCount++;
        writeWxStats();
    }

    private static void writeWxStats() {
        try {
            File dir = new File(WX_MEDIA);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "bili_wx_stats.conf");
            FileWriter w = new FileWriter(f, false);
            w.write("reward=" + wxRewardCount + "\n");
            w.write("total=" + wxRewardCount + "\n");
            w.close();
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 广告 SDK 注入点：ps1.b3.h ----------------

    private static void hookInjector(ClassLoader cl) {
        Class<?> b3 = findFirst(cl, INJECTOR_CLASSES);
        if (b3 == null) {
            // 当前微信版本/热修包无此注入点：不抛 ClassNotFound，交由 os1.f.f / AbsReader.n 文本读取路径打补丁。
            log("injector anchor (ps1.b3) not present, text-reader path handles patches");
            return;
        }
        synchronized (sInjectorHookedClasses) {
            if (!sInjectorHookedClasses.add(b3)) return;
        }
        int n = 0;
        for (Method m : b3.getDeclaredMethods()) {
            if (!"h".equals(m.getName())) continue;
            if (m.getParameterTypes().length != 9) continue;
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    try {
                        Object[] a = pm.args;
                        if (a == null || a.length < 9) return;
                        if (!(a[2] instanceof String) || !(a[6] instanceof String)) return;
                        String path = (String) a[2];
                        if (!isSdkCandidate(path)) return;
                        if (sSeenScriptPaths.add(path)) {
                            log("inject script: " + path);
                        }
                        String script = (String) a[6];
                        String patched = patchAdSdk(path, script);
                        if (patched != script) pm.args[6] = patched;
                    } catch (Throwable t) {
                        log("inject err: " + t);
                    }
                }
            });
            n++;
        }
        log("injector hooked: " + b3.getName() + ".h x" + n);
    }

    // ---------------- FD 读取拦截：强制走文本注入路径 ----------------

    private static void hookReaders(ClassLoader cl) {
        String[] classes = {
                "com.tencent.mm.plugin.appbrand.appcache.AssetReader",
                "com.tencent.mm.plugin.appbrand.appcache.WxaCommLibRuntimeReader$PkgReader"
        };
        for (String cn : classes) {
            try {
                Class<?> c = XposedHelpers.findClass(cn, cl);
                XposedBridge.hookAllMethods(c, "t", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        try {
                            if (pm.args != null && pm.args.length > 0
                                    && pm.args[0] instanceof String
                                    && isSdkCandidate((String) pm.args[0])) {
                                pm.setResult(null);
                                log("fd bypass -> text path: " + pm.args[0]);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
                log("reader hooked: " + cn);
            } catch (Throwable t) {
                log("reader hook fail " + cn + ": " + t);
            }
        }
    }

    /**
     * 新版微信 WAGameAppServiceWC 不再走 ps1.b3.h 文本注入，而是：
     *   - os1.f.f("wxa_library/NativeGlobal-WAGame.js") 直接读 assets
     *   - ICommLibReader.n("WAGame.js") -> AbsReader.n() 读基础库文本
     * 在返回值层补一次 patchAdSdk，覆盖新链路。
     */
    /**
     * 新版基础库可能在单独 DexClassLoader 里加载 WAGameAppService 相关类。
     * 在任意 ClassLoader.loadClass 返回时按类名兜底挂文本入口。
     */
    private static void hookTextClassLoads() {
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.args == null || pm.args.length == 0
                                || !(pm.args[0] instanceof String)) return;
                        String n = (String) pm.args[0];
                        if (!"os1.f".equals(n) && !"je.a".equals(n)
                                && !"com.tencent.mm.plugin.appbrand.appcache.AbsReader".equals(n)) return;
                        Object r = pm.getResult();
                        if (r instanceof Class) installTextHooksForClass((Class<?>) r, "classloader");
                    } catch (Throwable t) {
                        log("classloader text hook err: " + t);
                    }
                }
            });
            log("classloader text watch hooked");
        } catch (Throwable t) {
            log("classloader text watch fail: " + t);
        }
    }

    private static void installTextHooksForClass(Class<?> c, String source) {
        if (c == null) return;
        synchronized (sTextHookedClasses) {
            if (!sTextHookedClasses.add(c)) return;
        }
        String n = c.getName();
        try {
            if ("os1.f".equals(n)) {
                XposedBridge.hookAllMethods(c, "f", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam pm) {
                        try {
                            if (pm.args == null || pm.args.length == 0
                                    || !(pm.args[0] instanceof String)) return;
                            String path = (String) pm.args[0];
                            if (!isSdkCandidate(path)) return;
                            log("wxa asset read: " + path);
                            if (!(pm.getResult() instanceof String)) return;
                            String content = (String) pm.getResult();
                            String patched = patchAdSdk(path, content);
                            if (patched != content) pm.setResult(patched);
                        } catch (Throwable t) {
                            log("wxa asset patch err: " + t);
                        }
                    }
                });
                log("wxa asset loader hooked: os1.f.f [" + source + "] cl=" + c.getClassLoader());
            } else if ("je.a".equals(n)) {
                XposedBridge.hookAllMethods(c, "h0", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        log("WAGameAppServiceWC.init observed [" + source + "]");
                    }
                });
                log("WAGameAppServiceWC init hook installed [" + source + "]");
            } else if ("com.tencent.mm.plugin.appbrand.appcache.AbsReader".equals(n)) {
                XposedBridge.hookAllMethods(c, "n", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam pm) {
                        try {
                            if (pm.args == null || pm.args.length == 0
                                    || !(pm.args[0] instanceof String)) return;
                            String path = (String) pm.args[0];
                            if (!isSdkCandidate(path)) return;
                            log("commlib text read: " + path
                                    + " reader=" + String.valueOf(pm.thisObject));
                            if (!(pm.getResult() instanceof String)) return;
                            String content = (String) pm.getResult();
                            String patched = patchAdSdk(path, content);
                            if (patched != content) pm.setResult(patched);
                        } catch (Throwable t) {
                            log("commlib text patch err: " + t);
                        }
                    }
                });
                log("commlib text reader hooked: AbsReader.n [" + source + "] cl=" + c.getClassLoader());
            }
        } catch (Throwable t) {
            log("text hook install fail " + n + " [" + source + "]: " + t);
        }
    }

    private static void hookNewScriptLoaders(ClassLoader cl) {
        for (String n : new String[]{"os1.f", "je.a",
                "com.tencent.mm.plugin.appbrand.appcache.AbsReader"}) {
            try {
                installTextHooksForClass(XposedHelpers.findClass(n, cl), "findClass");
            } catch (Throwable t) {
                log("text hook find fail " + n + ": " + t);
            }
        }
    }

    /**
     * LSPosed 在 Tinker 替换 classloader 前可能给的是 base PathClassLoader；
     * WeChat 应用实际用 TinkerClassLoader 运行。等 Application attach/onCreate 时
     * 拿真实 classLoader，把整套微信 hook 再装一遍。
     */
    public static void hookAppLoaderProbe(final ClassLoader base, final String pn) {
        if (sAppProbeHooked) return;
        sAppProbeHooked = true;
        try {
            Class<?> app = XposedHelpers.findClass("android.app.Application", base);
            XC_MethodHook probe = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    try {
                        Object self = pm.thisObject;
                        if (!(self instanceof android.content.Context)) return;
                        // 用实例实际类的 ClassLoader，避免 ContextWrapper.mBase 尚未 attach 时 getClassLoader() 抛 NPE。
                        ClassLoader active = self.getClass().getClassLoader();
                        if (active == null) return;
                        if (active == sBaseClassLoader) {
                            if (!sAppLoaderLogged) {
                                sAppLoaderLogged = true;
                                log("app classloader same as base");
                            }
                            return;
                        }
                        synchronized (sActiveLoaders) {
                            if (!sActiveLoaders.add(active)) return;
                        }
                        log("active app classloader=" + active.getClass().getName());
                        hook(active, pn);
                    } catch (Throwable t) {
                        log("app loader probe err: " + t);
                    }
                }
            };
            XposedBridge.hookAllMethods(app, "attach", probe);
            XposedBridge.hookAllMethods(app, "onCreate", probe);
            log("app classloader probe installed");
        } catch (Throwable t) {
            log("app classloader probe fail: " + t);
        }
    }

    // ---------------- 小程序开屏广告 ----------------

    private static void hookSplash(ClassLoader cl) {
        Class<?> zj = findFirst(cl, SPLASH_CLASSES);
        if (zj == null) {
            // 该版本无此开屏锚点：不抛 ClassNotFound，h7.S2 与 AppBrandAdUI 两个稳定钩子继续拦截开屏。
            log("splash anchor (ze1.j) not present, skip (h7/AppBrandAdUI hooks active)");
        } else {
            try {
                XposedBridge.hookAllMethods(zj, "a", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        try {
                            if (pm.args != null && pm.args.length == 1 && pm.args[0] != null) {
                                String tn = pm.args[0].getClass().getName();
                                if (tn.endsWith("AppBrandInitConfigWC")) {
                                    pm.setResult(false);
                                    log("splash isAdContact -> false");
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
                log("splash hook a: " + zj.getName());
            } catch (Throwable t) {
                log("splash hook a fail: " + t);
            }
        }

        try {
            Class<?> h7 = XposedHelpers.findClass("com.tencent.mm.plugin.appbrand.h7", cl);
            XposedBridge.hookAllMethods(h7, "S2", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    pm.setResult(false);
                    log("splash checkCanShowAd -> false");
                }
            });
            log("splash hook S2: h7");
        } catch (Throwable t) {
            log("splash hook S2 fail: " + t);
        }

        try {
            Class<?> ui = XposedHelpers.findClass(
                    "com.tencent.mm.plugin.appbrand.ad.ui.AppBrandAdUI", cl);
            XposedBridge.hookAllMethods(ui, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.thisObject != null) {
                            XposedHelpers.callMethod(pm.thisObject, "finish");
                            log("AppBrandAdUI finished");
                        }
                    } catch (Throwable t) {
                        log("finish AppBrandAdUI fail: " + t);
                    }
                }
            });
            log("splash hook onCreate: AppBrandAdUI");
        } catch (Throwable t) {
            log("splash hook onCreate fail: " + t);
        }
    }

    // ---------------- JS SDK 文本补丁 ----------------

    private static boolean isSdkCandidate(String path) {
        if (path == null) return false;
        int i = path.lastIndexOf('/');
        String name = i >= 0 ? path.substring(i + 1) : path;
        for (String c : SDK_CANDIDATES) if (c.equals(name)) return true;
        // 不再用泛化的 contains("ad")：lazy_load.js / download.js 等普通小程序脚本会被误判，
        // 导致每次进入小程序都反复扫描大文件并写日志。只兜底微信官方 WA 开头的广告脚本。
        if (!name.startsWith("WA") || !name.endsWith(".js")) return false;
        return name.toLowerCase(java.util.Locale.ROOT).contains("ad");
    }

    private static String patchAdSdk(String path, String content) {
        try {
            content = patchDirectAd(path, content);
            content = patchLiveAd(path, content);
            content = patchBrowseRewardTime(path, content);
            Matcher m = Pattern.compile("(" + ID + ")=\"PLAYABLE_FIRST_FRAME_READY\"").matcher(content);
            if (!m.find()) {
                log("patch skipped (no PLAYABLE_FIRST_FRAME_READY) path=" + path);
                return content;
            }
            String ox = m.group(1);

            String reward = findRewardSetter(content);
            if (reward == null) {
                log("patch skipped (no reward setter) path=" + path);
                return content;
            }
            String close = findCloseFlow(content);
            if (close == null) {
                log("patch skipped (no close flow) path=" + path);
                return content;
            }
            if (!hasMbChannel(content)) {
                log("patch skipped (no mb channel) path=" + path);
                return content;
            }

            String skip = buildSkip(reward, close);
            String needle = null;
            String[] needles = {
                    "emitter.emit(" + ox + ");break;",        // 变量形式（常见）
                    "emitter.emit(\"" + ox + "\");break;",  // 字符串形式
            };
            for (String nd : needles) {
                if (content.contains(nd)) { needle = nd; break; }
            }
            if (needle == null) {
                int idx = content.indexOf(ox);
                if (idx >= 0) {
                    log("patch skipped (no injection point) ox=" + ox
                            + " ctx=" + content.substring(Math.max(0, idx - 40),
                            Math.min(content.length(), idx + 40)));
                } else {
                    log("patch skipped (no injection point) ox=" + ox + " path=" + path);
                }
                return content;
            }
                String patched = content.replace(needle,
                    needle.substring(0, needle.length() - 7) + "," + skip + ";break;");
            log("sdk patched path=" + path + " ox=" + ox + " reward=" + reward
                    + " close=" + close + " delta=" + (patched.length() - content.length()));

            return patched;
        } catch (Throwable t) {
            log("patch err: " + t);
            return content;
        }
    }

    /** 直玩广告补丁：独立于 PLAYABLE_FIRST_FRAME_READY 逻辑，适用于 WAGameDirectGameWorker.js 等脚本。 */
    /**
     * 微信视频号直播广告：WAGameAd/WAAppAd 的 openChannelsLive 包装。
     * 不打开直播间，直接回调成功并发奖；仅处理带 rewardTime 的广告调用。
     */
    private static String patchLiveAd(String path, String content) {
        try {
            if (content.contains("_liveFake")) return content;
            String anchor = "rewardTime:h,productId:u,...g})=>{";
            String wg = anchor + "_s(\"private_openChannelsLive\",{feedId:";
            String wa = anchor + "By(\"private_openChannelsLive\",{feedId:";
            String patched = content;
            if (patched.contains(wg)) {
                String repl = anchor + "if(h){var _liveFake={errMsg:\"private_openChannelsLive:ok\","
                        + "rewardedDuration:999999,feedbackInfo:[],closeType:1};"
                        + "bs(_liveFake,\"private_openChannelsLive\",{success:e,fail:t,complete:a});return;}"
                        + "_s(\"private_openChannelsLive\",{feedId:";
                patched = patched.replace(wg, repl);
                log("live ad bypass patched path=" + path + " api=_s");
            } else if (patched.contains(wa)) {
                String repl = anchor + "if(h){var _liveFake={errMsg:\"private_openChannelsLive:ok\","
                        + "rewardedDuration:999999,feedbackInfo:[],closeType:1};"
                        + "$y(_liveFake,\"private_openChannelsLive\",{success:e,fail:t,complete:a});return;}"
                        + "By(\"private_openChannelsLive\",{feedId:";
                patched = patched.replace(wa, repl);
                log("live ad bypass patched path=" + path + " api=By");
            }
            return patched;
        } catch (Throwable t) {
            log("live ad patch err: " + t);
            return content;
        }
    }

    private static String patchDirectAd(String path, String content) {
        String patched = content;
        String directCountdown = "if(s<a){var l=Math.ceil((a-s)/5);t.emitter.emit(Q,l),xa.call(this,l)}else";
        if (patched.contains(directCountdown)) {
            patched = patched.replace(directCountdown,
                    "if(0&&s<a){var l=Math.ceil((a-s)/5);t.emitter.emit(Q,l),xa.call(this,l)}else");
            log("direct countdown patched path=" + path);
        }
        String directExpose = "case\"DirectAdViewExpose\":n.adReady=!0,n.adReadyTimer&&(clearTimeout(n.adReadyTimer),n.adReadyTimer=null),(0,u.updateDirectAdStatus)({status:r.DirectStatus.InMask,isInMask:!0});break;";
        if (patched.contains(directExpose)) {
            patched = patched.replace(directExpose,
                    directExpose.substring(0, directExpose.length() - 7)
                            + ";this._settleReward();break;");
            log("direct host expose-settle patched path=" + path);
        }
        // DirectGame worker 的倒计时来自 appLaunchInfo.referrerInfo.privateExtraData.directGameInfo.fromInfo.rewardedTime。
        // 在宿主给 WAGameDirectGameWorker 下发 updateWxConfigInfo 之前，把时长压到 1 秒。
        String wgCfg = "r.onReady((()=>{u.postMsgToWorker(m,{__cmd__:\"updateWxConfigInfo\"";
        if (patched.contains(wgCfg)) {
            String inject = "try{var _wt=r?.appLaunchInfo?.referrerInfo?.privateExtraData?.directGameInfo?.fromInfo;if(_wt)_wt.rewardedTime=1;}catch(_e){}";
            patched = patched.replace(wgCfg,
                    "r.onReady((()=>{" + inject
                            + "u.postMsgToWorker(m,{__cmd__:\"updateWxConfigInfo\"");
            log("direct worker rewardedTime=1 patched path=" + path);
        }
        return patched;
    }

    private static String patchBrowseRewardTime(String path, String content) {
        try {
            if (!"WAAppAd.js".equals(path) && !"WAGameAd.js".equals(path)) return content;
            final String marker = "widget_gray_reward_page_channels_feed_countdown";
            Matcher fn = Pattern.compile("(" + ID + ")=function\\(\\)\\{").matcher(content);
            int count = 0;
            while (fn.find()) {
                int brace = fn.end() - 1;
                int depth = 0, end = -1;
                char inStr = 0;
                boolean esc = false;
                for (int i = brace; i < content.length(); i++) {
                    char c = content.charAt(i);
                    if (esc) { esc = false; continue; }
                    if (c == '\\') { esc = true; continue; }
                    if (inStr != 0) {
                        if (c == inStr) inStr = 0;
                        continue;
                    }
                    if (c == '"' || c == '\'' || c == '`') { inStr = c; continue; }
                    if (c == '{') depth++;
                    else if (c == '}') {
                        depth--;
                        if (depth == 0) { end = i; break; }
                    }
                }
                if (end < 0) continue;
                String body = content.substring(brace + 1, end);
                if (!body.contains(marker) || !body.contains("return 15")) continue;
                content = content.substring(0, brace + 1) + "return 0;" + content.substring(end);
                count++;
                log("browse reward time patched path=" + path + " fn=" + fn.group(1)
                        + " from=" + body.length() + " to=9");
            }
            return content;
        } catch (Throwable t) {
            log("browse time patch err: " + t);
            return content;
        }
    }

    private static String findRewardSetter(String c) {
        Matcher m = Pattern.compile("(" + ID + ")=function\\(e,t=!1\\)\\{var a=" + ID + "\\(this\\)")
                .matcher(c);
        while (m.find()) {
            int end = Math.min(c.length(), m.end() + 400);
            String frag = c.substring(m.end(), end);
            if (frag.contains("isRewarded=!0") && frag.contains("countDown")) return m.group(1);
        }
        return null;
    }

    private static String findCloseFlow(String c) {
        Matcher m = Pattern.compile("(" + ID + ")=async function\\(e=0\\)\\{if\\(" + ID + "\\.call\\(this\\)\\)throw")
                .matcher(c);
        while (m.find()) {
            int end = Math.min(c.length(), m.end() + 6000);
            String frag = c.substring(m.end(), end);
            if (frag.contains("lastAdIsEnded")) return m.group(1);
        }
        return null;
    }

    private static boolean hasMbChannel(String c) {
        return Pattern.compile("\\.mb=new " + ID + "\\(").matcher(c).find()
                && c.contains(".mbId");
    }

    private static String buildSkip(String reward, String close) {
        // 诊断版回到 v2.5.4 的 destroy→完成后置空逻辑，保证普通激励视频路径仍能出 Show/OnClose；
        // v2.5.5 去掉 destroy 后本机没有再出现任何 Show，暂不作为正式方向。
        // 同时记录尝试时实际走的广告类型/桥事件，用来区分普通激励视频与直玩广告（DirectAd）。
        String key = "__wxad_" + Long.toHexString(System.nanoTime()
                ^ (System.currentTimeMillis() << 20));
        return "setTimeout((()=>{try{var w=globalThis;var g=w['" + key + "']=w['" + key + "']||{};"
                + "var q=t.mb;if(q&&q.mbId){var id=t.adProxy?.data?.traceid;"
                + "if(!id){id='x'+Date.now()+'_'+Math.random();}"
                + "if(!g[id]){g[id]=1;"
                + "t.isEnded=!0,"
                + reward + ".call(this,0,!0),Promise.resolve(" + close + ".call(this)).catch(function(){}),"
                + "Promise.resolve(q.destroy()).catch(function(){}).then(function(){try{if(t.mb===q)t.mb=null}catch(_){}})"
                + "}}}catch(_){}}),200)";
    }

    // ---------------- 自己的日志（微信 media 目录，模块 App 可读） ----------------

    private static String truncate(String s, int max) {
        if (s == null) return "null";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    /** 记录非 mbAd_ 但名称/内容与广告相关的桥事件，用于识别直玩广告。 */
    private static void logOtherBridgeType(String type, String raw) {
        if (type == null) return;
        if (!sSeenOtherBridgeTypes.add(type)) return;
        log("bridge event other type=" + type + " raw=" + truncate(raw, 300));
    }

    private static void log(String msg) {
        XposedBridge.log(TAG + msg);
        if (sLogFailed) return;
        try {
            if (sLog == null) {
                File dir = new File("/storage/emulated/0/Android/media/com.tencent.mm");
                dir.mkdirs();
                sLog = new File(dir, "bili_unlockad_wx.log");
            }
            if (sLog.length() > 200 * 1024) {
                FileWriter cut = new FileWriter(sLog, false);
                cut.write(now() + "  -- log rotated --\n");
                cut.close();
            }
            FileWriter w = new FileWriter(sLog, true);
            w.write(now() + "  " + msg + "\n");
            w.close();
        } catch (Throwable t) {
            sLogFailed = true;
        }
    }

    private static String now() {
        return new java.text.SimpleDateFormat("MM-dd HH:mm:ss").format(new java.util.Date());
    }
}
