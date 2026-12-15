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
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 微信小程序（AppBrand）广告处理。
 *
 * 只在 :appbrand* 进程里生效（由 Hook.handleLoadPackage 判断进程名后调用），
 * 微信主进程里不装任何 hook。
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
            "app-ad.js", "app-ad", "WAAd.js", "WASdkAd.js"
    };

    private static File sLog;
    private static boolean sLogFailed;
    private static boolean sVideoLogged;

    private static boolean wxAggressive = false;
    private static int wxDelayMs = 2000;
    private static int wxRewardCount = 0;

    private static final String WX_MEDIA = "/storage/emulated/0/Android/media/com.tencent.mm";
    private static final String BILI_CONF = "/storage/emulated/0/Android/media/tv.danmaku.bili/bili_unlockad.conf";

    private WxHook() { }

    /** 入口：仅在 com.tencent.mm:appbrand* 进程调用 */
    public static void hook(ClassLoader cl, String procName) {
        log("inject into " + procName + " (wechat appbrand)");
        loadWxConfig();
        writeWxHeartbeat("inject");
        try { hookBridge(cl); } catch (Throwable t) { log("bridge hook fail: " + t); }
        try { hookInjector(cl); } catch (Throwable t) { log("injector hook fail: " + t); }
        try { hookReaders(cl); } catch (Throwable t) { log("reader hook fail: " + t); }
        try { hookSplash(cl); } catch (Throwable t) { log("splash hook fail: " + t); }
    }

    // ---------------- 桥事件：视频广告时间轴 / mbAd 日志 ----------------

    private static void hookBridge(ClassLoader cl) {
        Class<?> bridge = XposedHelpers.findClass(
                "com.tencent.mm.appbrand.commonjni.AppBrandJsBridgeBinding", cl);
        XposedBridge.hookAllMethods(bridge, "subscribeHandler", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam pm) {
                try {
                    if (pm.args == null || pm.args.length < 2) return;
                    if (!(pm.args[0] instanceof String) || !(pm.args[1] instanceof String)) return;
                    String type = (String) pm.args[0];
                    String raw = (String) pm.args[1];

                    if ("mbAd_MbRewardAd_OnClose".equals(type)) {
                        // 视频激励广告关闭：强制 isEnded=true → 没看完也发奖
                        pm.args[1] = forceJsonReward(raw, "data");
                        log("videoad OnClose forced isEnded=true raw=" + raw);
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
                        log("bridge event " + type);
                    }
                } catch (Throwable t) {
                    log("bridge err: " + t);
                }
            }
        });
        log("bridge hooked");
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
        Class<?> b3 = XposedHelpers.findClass("ps1.b3", cl);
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
                        String script = (String) a[6];
                        dumpSdk(path, script);
                        String patched = patchAdSdk(path, script);
                        if (patched != script) pm.args[6] = patched;
                    } catch (Throwable t) {
                        log("inject err: " + t);
                    }
                }
            });
            n++;
        }
        log("injector hooked: ps1.b3.h x" + n);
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

    // ---------------- 小程序开屏广告 ----------------

    private static void hookSplash(ClassLoader cl) {
        try {
            Class<?> zj = XposedHelpers.findClass("ze1.j", cl);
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
            log("splash hook a: ze1.j");
        } catch (Throwable t) {
            log("splash hook a fail: " + t);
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
        return name.toLowerCase().contains("ad") && name.endsWith(".js");
    }

    private static String patchAdSdk(String path, String content) {
        try {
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
        return "setTimeout((()=>{try{var w=globalThis;w.__biliWxPlayable=w.__biliWxPlayable||{};"
                + "var id=t.adProxy?.data?.traceid;"
                + "if(!w.__biliWxPlayable[id]){w.__biliWxPlayable[id]=1;"
                + "var q=t.mb;if(q&&q.mbId){t.isEnded=!0,"
                + reward + ".call(this,0,!0),Promise.resolve(" + close + ".call(this)).catch(function(){}),"
                + "q.destroy().catch(function(){})}}}catch(_){}}),200)";
    }

    /** 把广告 SDK 文本落盘，供本地分析结构 */
    private static final Set<String> sDumped = new java.util.HashSet<String>();

    private static void dumpSdk(String path, String content) {
        try {
            if (!sDumped.add(path)) return;
            File dir = new File("/storage/emulated/0/Android/media/com.tencent.mm");
            dir.mkdirs();
            String safe = path.replaceAll("[^A-Za-z0-9_.-]", "_");
            File f = new File(dir, "bili_unlockad_sdk_" + safe);
            FileWriter w = new FileWriter(f, false);
            w.write(content);
            w.close();
            log("sdk dumped: " + f.getAbsolutePath() + " size=" + content.length());
        } catch (Throwable t) {
            log("sdk dump fail: " + t);
        }
    }

    // ---------------- 自己的日志（微信 media 目录，模块 App 可读） ----------------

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
