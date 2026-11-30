package com.bili.unlockad;

import android.app.Activity;
import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * B站 广告解锁 v1.2
 *
 * 功能：
 *   1. 激励广告：点开即退也能拿奖励（翻转 onAdDontReward）
 *   2. 开屏广告：直接跳过（SplashManager 返回 null + ColdSplashWrapper 返回 false）
 *   3. 自动发现奖励回调实现类，不依赖混淆类名
 *   4. 配置化 + 日志落盘
 */
public class Hook implements IXposedHookLoadPackage {

    private static final String TAG = "[BiliAdUnlock] ";
    private static final String TARGET = "tv.danmaku.bili";
    private static final String CLS_INFO = "com.bilibili.gripper.api.ad.reward.RewardAdInfo";
    private static final String CLS_LISTENER = "com.bilibili.gripper.api.ad.reward.RewardAdListener";
    private static final String CLS_SPLASH_MGR = "tv.danmaku.bili.splash.ad.core.SplashManager";
    private static final String CLS_SPLASH_WRAPPER = "tv.danmaku.bili.splash.shell.ColdSplashWrapper";
    private static final String CONF = "/data/local/tmp/bili_unlockad.conf";

    private static final String[] KNOWN = {
            "com.bilibili.lib.fasthybrid.ability.ui.iaa.BWARewardHelper$b",
            "fhp", "nc8", "p860",
    };

    private static boolean autoReward = false;
    private static boolean autoClose = false;
    private static boolean logFile = true;
    private static boolean splashSkip = true;
    private static int delayMs = 400;

    private static Class<?> sListenerIface;
    private static ClassLoader sCl;
    private static File sLogFile;
    private static final Set<String> sHooked = new HashSet<String>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!TARGET.equals(lp.packageName)) return;
        sCl = lp.classLoader;
        loadConfig();
        log("inject into " + lp.packageName
                + " mode=" + (autoReward ? "aggressive" : "conservative")
                + " splash_skip=" + splashSkip);

        // 开屏拦截尽早挂
        if (splashSkip) {
            clearSplashCache();
            hookSplash(sCl);
        }
        hookGameAd(sCl);

        new Thread(new Runnable() {
            public void run() {
                for (int i = 0; i < 300; i++) {
                    try {
                        Class<?> iface = XposedHelpers.findClass(CLS_LISTENER, sCl);
                        if (iface != null) {
                            sListenerIface = iface;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                    try { Thread.sleep(100); } catch (InterruptedException e) { return; }
                }
                if (sListenerIface == null) {
                    log("listener interface not found");
                    return;
                }
                log("listener interface resolved: " + sListenerIface.getName());

                for (String n : KNOWN) {
                    try {
                        Class<?> c = XposedHelpers.findClass(n, sCl);
                        if (c != null) hookImpl(c);
                    } catch (Throwable ignored) {
                    }
                }
                hookClassLoader();
            }
        }, "bili-unlockad").start();
    }

    // ---------------- 开屏广告 ----------------

    private static final String SPLASH_CACHE = "/data/data/tv.danmaku.bili/files/splash2/splash.json";
    private static final String EMPTY_SPLASH =
            "{\"max_time\":0,\"min_interval\":0,\"pull_interval\":0,\"show\":[],\"keep_ids\":[]}";

    /** 把开屏广告缓存改成空清单（实测可彻底消除开屏广告） */
    private static void clearSplashCache() {
        try {
            File f = new File(SPLASH_CACHE);
            if (!f.exists()) {
                log("splash cache 不存在，跳过");
                return;
            }
            String cur = "";
            try {
                FileReader r = new FileReader(f);
                char[] buf = new char[64];
                int n = r.read(buf);
                r.close();
                cur = n > 0 ? new String(buf, 0, n) : "";
            } catch (Throwable ignored) {
            }
            if (cur.contains("\"show\":[]")) {
                log("splash cache 已是空清单");
                return;
            }
            FileWriter w = new FileWriter(f, false);
            w.write(EMPTY_SPLASH);
            w.close();
            log("splash cache 已清空（开屏广告素材失效）");
        } catch (Throwable t) {
            log("clearSplashCache failed: " + t);
        }
    }

    private static void hookSplash(final ClassLoader cl) {
        // 1) SplashManager.a(...) -> null（没有开屏广告订单）
        try {
            Class<?> sm = XposedHelpers.findClass(CLS_SPLASH_MGR, cl);
            if (sm != null) {
                XposedBridge.hookAllMethods(sm, "a", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        Class<?> rt = returnType(p);
                        if (rt != null && rt.getName().endsWith("SplashOrder")) {
                            log("SplashManager.a -> null（跳过开屏订单）");
                            p.setResult(null);
                        }
                    }
                });
                log("splash hook ok: SplashManager");
            }
        } catch (Throwable t) {
            log("hook SplashManager failed: " + t);
        }

        // 2) ColdSplashWrapper.a(...) -> false（不往主界面挂开屏 Fragment）
        try {
            Class<?> cw = XposedHelpers.findClass(CLS_SPLASH_WRAPPER, cl);
            if (cw != null) {
                XposedBridge.hookAllMethods(cw, "a", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        if (returnType(p) == boolean.class) {
                            log("ColdSplashWrapper.a -> false（不挂开屏页）");
                            p.setResult(Boolean.FALSE);
                        }
                    }
                });
                log("splash hook ok: ColdSplashWrapper");
            }
        } catch (Throwable t) {
            log("hook ColdSplashWrapper failed: " + t);
        }
        // 3) SplashContainerFragment -> 挂上就摘掉（Compose 渲染的开屏页）
        try {
            Class<?> frag = XposedHelpers.findClass("kntr.srcs.app.splash.startup.SplashContainerFragment", cl);
            if (frag != null) {
                XC_MethodHook remove = new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                        final Object f = p.thisObject;
                        if (f == null) return;
                        log("SplashContainerFragment 出现 -> 移除");
                        removeFragment(f);
                    }
                };
                XposedBridge.hookAllMethods(frag, "onCreate", remove);
                XposedBridge.hookAllMethods(frag, "onViewCreated", remove);
                log("splash hook ok: SplashContainerFragment");
            }
        } catch (Throwable t) {
            log("hook SplashContainerFragment failed: " + t);
        }
    }

    /** 通过反射调 getParentFragmentManager().beginTransaction().remove(f).commitAllowingStateLoss() */
    private static void removeFragment(final Object f) {
        try {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    try {
                        Object fm = f.getClass().getMethod("getParentFragmentManager").invoke(f);
                        Object tx = fm.getClass().getMethod("beginTransaction").invoke(fm);
                        Class<?> fragCls = Class.forName("androidx.fragment.app.Fragment");
                        tx.getClass().getMethod("remove", fragCls).invoke(tx, f);
                        tx.getClass().getMethod("commitAllowingStateLoss").invoke(tx);
                        log("开屏 Fragment 已移除");
                    } catch (Throwable t) {
                        log("remove fragment failed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            log("post remove failed: " + t);
        }
    }

    // ---------------- 小游戏广告 ----------------

    /**
     * 小游戏（fasthybrid game engine）的奖励判定：
     *   BWARewardAbility.m("RewardedVideoAdOnClose", id, {"isEnded": z})
     * JS 层靠 isEnded 决定给不给奖。
     * 这里把 isEnded 强制改成 true；错误事件也改写成"正常关闭 + 已看完"。
     */
    private static void hookGameAd(final ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.bilibili.lib.fasthybrid.game.engine.ability.impl.ad.BWARewardAbility", cl);
            if (cls == null) return;
            XposedBridge.hookAllMethods(cls, "m", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    Object[] a = p.args;
                    if (a == null || a.length < 3) return;
                    String event = (a[0] instanceof String) ? (String) a[0] : null;
                    if (event == null) return;
                    if ("RewardedVideoAdOnClose".equals(event)) {
                        if (a[2] instanceof org.json.JSONObject) {
                            try {
                                ((org.json.JSONObject) a[2]).put("isEnded", true);
                                log("game OnClose -> isEnded=true");
                            } catch (Throwable ignored) {
                            }
                        }
                    } else if ("RewardedVideoAdOnError".equals(event)) {
                        a[0] = "RewardedVideoAdOnClose";
                        org.json.JSONObject o = new org.json.JSONObject();
                        try {
                            o.put("isEnded", true);
                        } catch (Throwable ignored) {
                        }
                        a[2] = o;
                        log("game OnError -> OnClose(isEnded=true)");
                    }
                }
            });
            log("game hook ok: BWARewardAbility.m");
        } catch (Throwable t) {
            log("hook game ad failed: " + t);
        }
    }

    private static void hookClassLoader() {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                Object r = p.getResult();
                if (!(r instanceof Class)) return;
                Class<?> c = (Class<?>) r;
                if (sListenerIface == null || sListenerIface.equals(c)) return;
                try {
                    if (c.isInterface()) return;
                    if (sListenerIface.isAssignableFrom(c)) hookImpl(c);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class, boolean.class, cb);
        } catch (Throwable t) {
            log("hook loadClass(2) failed: " + t);
        }
        try {
            XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class, cb);
        } catch (Throwable t) {
            log("hook loadClass(1) failed: " + t);
        }
    }

    private static synchronized void hookImpl(final Class<?> cls) {
        String name = cls.getName();
        if (sHooked.contains(name)) return;
        sHooked.add(name);
        log("discovered impl: " + name);

        try {
            XposedBridge.hookAllMethods(cls, "onAdDontReward", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    Object[] a = p.args;
                    Object info = (a != null && a.length >= 4) ? a[3] : null;
                    int dur = (a != null && a.length >= 1 && a[0] instanceof Integer) ? (Integer) a[0] : 0;
                    int prog = (a != null && a.length >= 2 && a[1] instanceof Integer) ? (Integer) a[1] : 0;
                    log("onAdDontReward -> reward (" + p.thisObject.getClass().getName() + ")");
                    invoke(p.thisObject, "onAdReward", 3, new Object[]{dur, prog, info});
                    p.setResult(null);
                }
            });
        } catch (Throwable t) {
            log("hook onAdDontReward failed: " + t);
        }

        if (autoReward) {
            try {
                XposedBridge.hookAllConstructors(cls, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(final MethodHookParam p) {
                        final Object inst = p.thisObject;
                        if (inst == null) return;
                        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                            public void run() {
                                invoke(inst, "onAdReward", 3, new Object[]{0, 0, buildInfo()});
                                log("auto reward fired");
                            }
                        }, delayMs);
                        if (autoClose) {
                            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                                public void run() { closeAdActivities(); }
                            }, delayMs + 500);
                        }
                    }
                });
            } catch (Throwable t) {
                log("hook ctor failed: " + t);
            }
        }
    }

    // ---------------- 辅助 ----------------

    private static Class<?> returnType(XC_MethodHook.MethodHookParam p) {
        try {
            return (p.method instanceof Method) ? ((Method) p.method).getReturnType() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object buildInfo() {
        try {
            Class<?> c = XposedHelpers.findClass(CLS_INFO, sCl);
            if (c == null) return null;
            for (Constructor<?> ct : c.getDeclaredConstructors()) {
                Class<?>[] t = ct.getParameterTypes();
                if (t.length == 7 && t[0] == long.class && t[1] == int.class && t[2] == String.class
                        && t[3] == int.class && t[4] == String.class
                        && t[5] == boolean.class && t[6] == boolean.class) {
                    ct.setAccessible(true);
                    return ct.newInstance(0L, 0, "", 0, "", true, true);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void closeAdActivities() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method cur = at.getDeclaredMethod("currentActivityThread");
            cur.setAccessible(true);
            Object thread = cur.invoke(null);
            Field f = at.getDeclaredField("mActivities");
            f.setAccessible(true);
            Map<?, ?> acts = (Map<?, ?>) f.get(thread);
            if (acts == null) return;
            for (Object rec : new java.util.ArrayList<Object>(acts.values())) {
                try {
                    Field af = rec.getClass().getDeclaredField("activity");
                    af.setAccessible(true);
                    Object act = af.get(rec);
                    if (!(act instanceof Activity)) continue;
                    String n = act.getClass().getName();
                    if (n.contains("RewardAd") || n.contains("Rewarded") || n.contains("reward")) {
                        log("finish ad activity: " + n);
                        ((Activity) act).finish();
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            log("closeAdActivities failed: " + t);
        }
    }

    private static void invoke(Object target, String name, int argc, Object[] args) {
        try {
            for (Method m : target.getClass().getMethods()) {
                if (!m.getName().equals(name) || m.getParameterTypes().length != argc) continue;
                m.setAccessible(true);
                m.invoke(target, args);
                return;
            }
            for (Method m : target.getClass().getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterTypes().length != argc) continue;
                m.setAccessible(true);
                m.invoke(target, args);
                return;
            }
            log("method not found: " + name);
        } catch (Throwable t) {
            log("invoke " + name + " failed: " + t);
        }
    }

    // ---------------- 配置与日志 ----------------

    /** 从模块的 ContentProvider 读取配置（无需 root，B站 进程直接查） */
    private static String readConfFromProvider() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Method cur = at.getDeclaredMethod("currentApplication");
            cur.setAccessible(true);
            Object app = cur.invoke(null);
            if (!(app instanceof Context)) return null;
            android.net.Uri uri = android.net.Uri.parse(
                    "content://io.github.alei2020.biliadskip.config/conf");
            android.database.Cursor c = ((Context) app).getContentResolver()
                    .query(uri, null, null, null, null);
            if (c == null) return null;
            String text = null;
            if (c.moveToFirst()) text = c.getString(0);
            c.close();
            return text;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void parseConf(String content) {
        if (content == null) return;
        for (String line : content.split("\n")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            boolean on = v.equals("1") || v.equalsIgnoreCase("true");
            if (k.equals("auto_reward")) autoReward = on;
            else if (k.equals("auto_close")) autoClose = on;
            else if (k.equals("log_file")) logFile = on;
            else if (k.equals("splash_skip")) splashSkip = on;
            else if (k.equals("delay_ms")) {
                try { delayMs = Integer.parseInt(v); } catch (Throwable ignored) { }
            }
        }
    }

    private static void loadConfig() {
        String fromProvider = readConfFromProvider();
        if (fromProvider != null && !fromProvider.trim().isEmpty()) {
            parseConf(fromProvider);
            log("config from provider: " + fromProvider.replace("\n", " | "));
            return;
        }
        File f = new File(CONF);
        if (!f.exists()) return;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                boolean on = v.equals("1") || v.equalsIgnoreCase("true");
                if (k.equals("auto_reward")) autoReward = on;
                else if (k.equals("auto_close")) autoClose = on;
                else if (k.equals("log_file")) logFile = on;
                else if (k.equals("splash_skip")) splashSkip = on;
                else if (k.equals("delay_ms")) {
                    try { delayMs = Integer.parseInt(v); } catch (Throwable ignored) { }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (r != null) try { r.close(); } catch (Throwable ignored) { }
        }
    }

    private static void log(String msg) {
        XposedBridge.log(TAG + msg);
        if (!logFile) return;
        try {
            if (sLogFile == null) {
                Class<?> at = Class.forName("android.app.ActivityThread");
                Method cur = at.getDeclaredMethod("currentApplication");
                cur.setAccessible(true);
                Object appObj = cur.invoke(null);
                if (!(appObj instanceof Context)) return;
                sLogFile = new File(((Context) appObj).getFilesDir(), "bili_unlockad.log");
            }
            FileWriter w = new FileWriter(sLogFile, true);
            w.write(new java.text.SimpleDateFormat("MM-dd HH:mm:ss").format(new java.util.Date())
                    + "  " + msg + "\n");
            w.close();
        } catch (Throwable ignored) {
        }
    }
}
