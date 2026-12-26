package com.bili.unlockad;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Reward-video skip for Douyin mini-games (ported from "激励视频跳过" v13). */
public final class DouyinHook implements IXposedHookLoadPackage {
    private static final String HOST = "com.ss.android.ugc.aweme";
    private static final String HEARTBEAT =
            "/sdcard/Android/media/com.ss.android.ugc.aweme/bili_unlockad_dy_heartbeat.conf";
    private static final String DY_LOG =
            "/sdcard/Android/media/com.ss.android.ugc.aweme/bili_unlockad_dy.log";
    private static final String MODE_FILE =
            "/sdcard/Android/media/com.ss.android.ugc.aweme/bili_unlockad_dy_modes.conf";
    private static final int LOADED = 1;
    private static final int CLOSED = 2;
    private static final int MODE_NUKE = 0;
    private static final int MODE_DOUX = 1;
    private static final String[] IMPLS = {
            "com.tt.miniapphost.ad.api.AdApiServiceImpl",
            "com.minigame.merge.miniapp.ad.AdApiServiceImpl"
    };
    private static final Set<String> OPS = new HashSet<String>(Arrays.asList("load", "show", "destroy"));
    // NukeApp-OSS 0.1.2 的实现按“服务实例 + adUnitId”保存每个广告的状态；
    // 之前按服务实例只保存一个状态，连续广告会互相覆盖。
    private static final Map<Object, Map<String, Integer>> STATES =
            Collections.synchronizedMap(new WeakHashMap<Object, Map<String, Integer>>());
    private static final Map<String, Integer> MODES =
            Collections.synchronizedMap(new HashMap<String, Integer>());
    private static final Map<String, Long> LAST_NUKE_SHOW =
            Collections.synchronizedMap(new HashMap<String, Long>());
    private static final Set<String> DESTROYED_AFTER_SHOW =
            Collections.synchronizedSet(new HashSet<String>());
    private static final Map<Object, Boolean> FRAGMENT_SEEN =
            Collections.synchronizedMap(new WeakHashMap<Object, Boolean>());
    private static volatile boolean DOUX_ACTIVE;
    private static boolean installed;

    private static void log(String s) {
        XposedBridge.log("[BiliAdSkip/dy] " + s);
        try {
            synchronized (DouyinHook.class) {
                File f = new File(DY_LOG);
                File dir = f.getParentFile();
                if (dir != null && !dir.exists()) dir.mkdirs();
                if (f.length() > 2 * 1024 * 1024) {
                    File old = new File(DY_LOG + ".old");
                    if (old.exists()) old.delete();
                    f.renameTo(old);
                }
                FileOutputStream out = new FileOutputStream(f, true);
                String line = "[" + new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS")
                        .format(new java.util.Date()) + "] " + s + "\n";
                out.write(line.getBytes("UTF-8"));
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void writeHeartbeat() {
        try {
            File f = new File(HEARTBEAT);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            FileOutputStream out = new FileOutputStream(f, false);
            out.write(("ts=" + System.currentTimeMillis() + "\nmode=generic\n").getBytes());
            out.close();
        } catch (Throwable ignored) {
        }
    }

    private static void loadModes() {
        try {
            File f = new File(MODE_FILE);
            if (!f.exists()) return;
            java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) {
                int p = line.indexOf('=');
                if (p <= 0) continue;
                String key = line.substring(0, p).trim();
                String val = line.substring(p + 1).trim();
                if ("1".equals(val)) MODES.put(key, MODE_DOUX);
            }
            br.close();
            log("loaded modes=" + MODES.size());
        } catch (Throwable t) {
            log("load modes fail: " + t);
        }
    }

    private static void saveModes() {
        try {
            File f = new File(MODE_FILE);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            StringBuilder sb = new StringBuilder();
            synchronized (MODES) {
                for (Map.Entry<String, Integer> e : MODES.entrySet()) {
                    if (e.getValue() == MODE_DOUX) sb.append(e.getKey()).append("=1\n");
                }
            }
            FileOutputStream out = new FileOutputStream(f, false);
            out.write(sb.toString().getBytes("UTF-8"));
            out.close();
        } catch (Throwable t) {
            log("save modes fail: " + t);
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!HOST.equals(lp.packageName) || lp.classLoader == null) return;
        synchronized (DouyinHook.class) {
            if (installed) return;
            installed = true;
            loadModes();
            log("inject into " + lp.processName);
            int n = 0;
            for (String name : IMPLS) {
                try {
                    int count = hookSdk(lp.classLoader, name);
                    log("hooked " + name + "=" + count);
                    n += count;
                } catch (Throwable t) {
                    log("hook " + name + " fail: " + t);
                }
            }
            log(n > 0 ? "ready hooks=" + n : "no matching ad api in this process");
            hookDouXFragments(lp.classLoader);
            hookInterstitialAds(lp.classLoader);
            hookSplashAds(lp.classLoader);
            hookMinorCheck(lp.classLoader);
            writeHeartbeat();
        }
    }

    /**
     * DouX 的原生/Lynx 奖励 Fragment 路径。
     * 只在当前广告已被学习标记为 MODE_DOUX 时执行，避免与 NukeApp 通用路径并发。
     */
    private static void hookDouXFragments(ClassLoader cl) {
        hookFragment(cl, "com.ss.android.excitingvideo.sdk.RewardAdNativeFragment", "bI", false);
        hookFragment(cl, "com.bytedance.android.ad.reward.dynamicad.AbsRewardLynxFragment", "uI", true);
        // fI 实际在子类 RewardAdLynxFragment 上；只挂父类会在初始化时误判“方法缺失”。
        hookFragment(cl, "com.bytedance.android.ad.reward.dynamicad.RewardAdLynxFragment", "uI", true);
    }

    private static void hookFragment(ClassLoader cl, final String className,
                                     final String completeName, final boolean lynx) {
        try {
            Class<?> cls = XposedHelpers.findClass(className, cl);
            // 不在初始化时按父类判断 bI/fI：Lynx 的 fI 在子类，且不同抖音版本可能改名。
            // 留到触发时按实际 Fragment 类查找；找不到就不隐藏广告，避免卡死。
            XC_MethodHook trigger = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    final Object self = pm.thisObject;
                    if (self == null || !DOUX_ACTIVE) return;
                    Method resolvedMethod = lynx
                            ? findMethodByName(self.getClass(), "fI", int.class, int.class, int.class)
                            : findMethodByName(self.getClass(), completeName);
                    if (resolvedMethod == null && lynx) {
                        // 某些抖音版本把 fI 的整型参数声明成 Integer/long 等包装或宽类型，
                        // 不再死卡 int,int,int 签名，按名称+3参数兜底。
                        resolvedMethod = findMethodByArity(self.getClass(), "fI", 3);
                    }
                    final Method completeMethod = resolvedMethod;
                    if (completeMethod == null) {
                        if (lynx) {
                            log("doux fragment fI missing runtime " + self.getClass().getName());
                            DOUX_ACTIVE = false;
                            return;
                        }
                        // 某些抖音版本的 bI 名称/可见性有变化；onBackPressed() 内部会调用自己的
                        // 完成逻辑，补满计时器后走它能避免“广告已隐藏但永远不结束”的卡死。
                        Method back = findMethodByName(self.getClass(), "onBackPressed");
                        if (back == null) {
                            log("doux fragment bI/back missing runtime " + self.getClass().getName());
                            DOUX_ACTIVE = false;
                            return;
                        }
                        log("doux fragment bI missing; fallback onBackPressed " + self.getClass().getName());
                        try {
                            back.setAccessible(true);
                            setNativeTimer(self);
                            back.invoke(self);
                        } catch (Throwable t) {
                            log("doux fallback back fail: " + t);
                        } finally {
                            DOUX_ACTIVE = false;
                        }
                        return;
                    }
                    try {
                        completeMethod.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    synchronized (FRAGMENT_SEEN) {
                        if (FRAGMENT_SEEN.containsKey(self)) return;
                        FRAGMENT_SEEN.put(self, Boolean.TRUE);
                    }
                    log("doux fragment trigger " + className + " method=" + completeMethod.getName());
                    hideAdView(self);
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() {
                            try {
                                if (lynx) {
                                    // 这里必须用反射 Method.invoke，参数类型是 int；
                                    // XposedHelpers.callMethod(1,1,1) 会按 Integer 查找而抛 NoSuchMethodError。
                                    completeMethod.invoke(self, 1, 1, 1);
                                    log("doux lynx fI reward " + className);
                                    Method close = findMethodByName(self.getClass(), "close");
                                    if (close != null) {
                                        close.setAccessible(true);
                                        close.invoke(self);
                                    }
                                } else {
                                    setNativeTimer(self);
                                    completeMethod.invoke(self);
                                    log("doux fragment complete " + className);
                                    Method back = findMethodByName(self.getClass(), "onBackPressed");
                                    if (back != null) {
                                        back.setAccessible(true);
                                        back.invoke(self);
                                    }
                                }
                            } catch (Throwable t) {
                                log("doux fragment complete fail " + className + ": " + t);
                            } finally {
                                DOUX_ACTIVE = false;
                            }
                        }
                    });
                }
            };
            XposedBridge.hookAllMethods(cls, "onViewCreated", trigger);
            XposedBridge.hookAllMethods(cls, "onResume", trigger);
            log("doux fragment hook " + className + " complete=" + completeName);
        } catch (Throwable t) {
            log("doux fragment hook skip " + className + ": " + t);
        }
    }

    private static void setNativeTimer(Object self) {
        try {
            Object timer = XposedHelpers.getObjectField(self, "s");
            if (timer != null) {
                Field totalField = timer.getClass().getDeclaredField("LIZ");
                Field elapsedField = timer.getClass().getDeclaredField("LIZLLL");
                totalField.setAccessible(true);
                elapsedField.setAccessible(true);
                long total = totalField.getLong(timer);
                elapsedField.setLong(timer, total);
                log("doux native timer filled total=" + total);
            }
        } catch (Throwable t) {
            log("doux native timer fill fail: " + t);
        }
    }

    private static void hideAdView(Object self) {
        try {
            Object viewObj = XposedHelpers.callMethod(self, "getView");
            if (!(viewObj instanceof View)) return;
            View view = (View) viewObj;
            view.setVisibility(View.INVISIBLE);
            view.setBackgroundColor(Color.TRANSPARENT);
            ViewParent parent = view.getParent();
            int depth = 0;
            while (parent instanceof ViewGroup && depth++ < 4) {
                ((ViewGroup) parent).setBackgroundColor(Color.TRANSPARENT);
                parent = parent.getParent();
            }
            Object activity = XposedHelpers.callMethod(self, "getActivity");
            if (activity != null) {
                try {
                    android.view.Window w = ((Activity) activity).getWindow();
                    if (w != null) w.setBackgroundDrawable(
                            new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            log("hide ad view fail: " + t);
        }
    }

    /**
     * DouX's reward paths: after the reward fragment is created, call its
     * complete method and then close it.  The two classes are the native and
     * Lynx reward-ad fragments used by Douyin mini-games.
     */
    private static void hookInterstitialAds(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.ss.android.excitingvideo.interstitial.InterstitialSheoAdView", cl);
            int count = 0;
            for (final Method m : cls.getDeclaredMethods()) {
                if (m.getReturnType() != Void.TYPE || m.getParameterCount() != 4) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p[0] != Integer.TYPE || p[1] != String.class
                        || p[2] != Boolean.TYPE || p[3] != Boolean.TYPE) continue;
                m.setAccessible(true);
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        pm.setResult(null);
                        log("interstitial skipped method=" + m.getName());
                    }
                });
                count++;
            }
            log("interstitial hooks=" + count);
        } catch (Throwable t) {
            log("interstitial skip: " + t);
        }
    }

    private static void hookSplashAds(ClassLoader cl) {
        try {
            final Class<?> splash = XposedHelpers.findClass(
                    "com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity", cl);
            final Class<?> main = XposedHelpers.findClass(
                    "com.ss.android.ugc.aweme.main.MainActivity", cl);
            XposedBridge.hookAllMethods(splash, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    try {
                        Activity a = (Activity) pm.thisObject;
                        Intent i = new Intent(a, main).setPackage(a.getPackageName());
                        a.startActivity(i);
                        a.finish();
                        log("splash ad finished");
                    } catch (Throwable t) {
                        log("splash ad finish fail: " + t);
                    }
                }
            });
            log("splash hook installed");
        } catch (Throwable t) {
            log("splash skip: " + t);
        }
    }

    private static void hookMinorCheck(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.minigame.merge.miniapp.game.health.AntiAddictionMgr", cl);
            int count = 0;
            for (final Method m : cls.getDeclaredMethods()) {
                if (!"realDispatch".equals(m.getName()) || m.getReturnType() != Boolean.TYPE) continue;
                m.setAccessible(true);
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        pm.setResult(Boolean.TRUE);
                    }
                });
                count++;
            }
            log("minor check hooks=" + count);
        } catch (Throwable t) {
            log("minor check skip: " + t);
        }
    }

    private static int hookSdk(ClassLoader cl, String name) {
        final boolean minigame = name.contains("minigame");
        Class<?> cls = XposedHelpers.findClass(name, cl);
        int n = 0;
        for (final Method m : cls.getDeclaredMethods()) {
            int mod = m.getModifiers();
            if (Modifier.isStatic(mod) || Modifier.isAbstract(mod)) continue;
            if (minigame && !("LJIIIZ".equals(m.getName()) || "LJJJLL".equals(m.getName()))) {
                continue;
            }
            if (m.getReturnType() != Void.TYPE || m.getParameterCount() != 2) continue;
            Class<?> eventCls = m.getParameterTypes()[0];
            Class<?> resultCls = m.getParameterTypes()[1];
            if (findEvent(eventCls) == null || stringFields(eventCls).isEmpty()
                    || findSuccess(resultCls, minigame) == null) continue;
            try {
                m.setAccessible(true);
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        try {
                            handleCall(pm, m, minigame);
                        } catch (Throwable t) {
                            log("callback err: " + t);
                        }
                    }
                });
                n++;
            } catch (Throwable t) {
                log("hook method " + m.getName() + " fail: " + t);
            }
        }
        return n;
    }

    private static int modeOf(String adId) {
        Integer m = MODES.get(adId);
        return m == null ? MODE_NUKE : m;
    }

    private static boolean shouldLearnDoux(String adId) {
        Long t = LAST_NUKE_SHOW.get(adId);
        if (t == null) return false;
        if (DESTROYED_AFTER_SHOW.contains(adId)) {
            LAST_NUKE_SHOW.remove(adId);
            DESTROYED_AFTER_SHOW.remove(adId);
            return false;
        }
        if (System.currentTimeMillis() - t > 5000L) {
            LAST_NUKE_SHOW.remove(adId);
            DESTROYED_AFTER_SHOW.remove(adId);
            return false;
        }
        return true;
    }

    private static void handleCall(XC_MethodHook.MethodHookParam pm, Method method, boolean minigame) throws Exception {
        Object self = pm.thisObject;
        Object eventCls = pm.args[0];
        Object result = pm.args[1];
        if (self == null || eventCls == null || result == null) return;
        synchronized (STATES) {
            writeHeartbeat();
            String adId = adIdOf(eventCls);
            if (adId == null) adId = "";
            String action = actionOf(eventCls);
            int mode = modeOf(adId);
            log("api action=" + action + " adId=" + adId + " mode="
                    + (mode == MODE_DOUX ? "doux" : "nuke") + " method=" + method.getName());

            // DouX 模式的广告不拦截，交给原生流程创建奖励 Fragment。
            // 这里必须完全不调用 setResult，否则原广告根本不会创建。
            if (mode == MODE_DOUX) {
                if ("show".equals(action)) {
                    DOUX_ACTIVE = true;
                    log("route=doux adId=" + adId + " allow original show");
                } else if ("destroy".equals(action)) {
                    DOUX_ACTIVE = false;
                }
                return;
            }

            DOUX_ACTIVE = false;
            Map<String, Integer> states = STATES.get(self);
            if (states == null) {
                states = new HashMap<String, Integer>();
                STATES.put(self, states);
            }
            Integer state = states.get(adId);

            if (action == null) {
                if (shouldLearnDoux(adId)) {
                    MODES.put(adId, MODE_DOUX);
                    saveModes();
                    log("learn=doux adId=" + adId + " reason=create-without-destroy");
                    return;
                }
                // create 方法：为这个 adUnitId 建立独立状态
                states.put(adId, LOADED);
                pm.setResult(null);
                answer(eventCls, result, "loaded", minigame);
                return;
            }
            if ("destroy".equals(action)) {
                LAST_NUKE_SHOW.remove(adId);
                DESTROYED_AFTER_SHOW.remove(adId);
                states.remove(adId);
                pm.setResult(null);
                return;
            }
            if ("load".equals(action)) {
                if (shouldLearnDoux(adId)) {
                    MODES.put(adId, MODE_DOUX);
                    saveModes();
                    log("learn=doux adId=" + adId + " reason=load-without-destroy");
                    // 当前 load 让原流程执行，下一次 show 走 DouX
                    return;
                }
                states.put(adId, LOADED);
                pm.setResult(null);
                answer(eventCls, result, "loaded", minigame);
                return;
            }
            if ("show".equals(action)) {
                if (state == null || state != LOADED) {
                    pm.setResult(null);
                    refuse(result, minigame);
                    return;
                }
                states.put(adId, CLOSED);
                LAST_NUKE_SHOW.put(adId, System.currentTimeMillis());
                DESTROYED_AFTER_SHOW.remove(adId);
                pm.setResult(null);
                answer(eventCls, result, "close", minigame);
            }
        }
    }

    private static String adIdOf(Object event) {
        for (Field f : stringFields(event.getClass())) {
            try {
                if ("LIZ".equals(f.getName())) {
                    f.setAccessible(true);
                    Object v = f.get(event);
                    return v instanceof String ? (String) v : null;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void answer(Object event, Object result, String state, boolean minigame) throws Exception {
        Method success = findSuccess(result.getClass(), minigame);
        Method emit = findEvent(event.getClass());
        if (success == null || emit == null) return;
        success.setAccessible(true);
        emit.setAccessible(true);
        if (success.getParameterCount() == 0) success.invoke(result);
        else success.invoke(result, new Object[]{null});
        JSONObject body = new JSONObject();
        if ("close".equals(state)) {
            body.put("mode", "ad");
            body.put("count", LOADED);
        }
        emit.invoke(event, state, body);
    }

    private static void refuse(Object result, boolean minigame) throws Exception {
        Method failure = findFailure(result.getClass());
        if (failure == null) return;
        failure.setAccessible(true);
        if (minigame) {
            failure.invoke(result, 1003, 8, "D", "Reward video is not loaded; call load before show");
        } else {
            failure.invoke(result, 1003, 8, "Reward video is not loaded; call load before show", "D");
        }
    }

    private static Method findMethodByName(Class<?> cls, String name, Class<?>... params) {
        while (cls != null && cls != Object.class) {
            try {
                Method m = cls.getDeclaredMethod(name, params);
                if (m != null) return m;
            } catch (Throwable ignored) {
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private static Method findMethodByArity(Class<?> cls, String name, int count) {
        while (cls != null && cls != Object.class) {
            for (Method m : safe(cls)) {
                if (name.equals(m.getName()) && m.getParameterCount() == count
                        && !Modifier.isStatic(m.getModifiers())) {
                    return m;
                }
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private static Method findEvent(Class<?> cls) {
        while (cls != null && cls != Object.class) {
            for (Method m : safe(cls)) {
                if (m.getReturnType() == Void.TYPE && m.getParameterCount() == 2
                        && m.getParameterTypes()[0] == String.class
                        && m.getParameterTypes()[1] == JSONObject.class) {
                    return m;
                }
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private static Method findSuccess(Class<?> cls, boolean minigame) {
        Method fallback = null;
        Method fallbackOne = null;
        while (cls != null && cls != Object.class) {
            for (Method m : safe(cls)) {
                if (m.getReturnType() != Void.TYPE || Modifier.isStatic(m.getModifiers())
                        || m.isSynthetic() || m.isBridge()) continue;
                if (minigame) {
                    if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == Object.class) return m;
                    if (m.getParameterCount() == 1 && fallbackOne == null) fallbackOne = m;
                } else if (m.getParameterCount() == 0) {
                    return m;
                }
                if (fallback == null && m.getParameterCount() <= 1) fallback = m;
            }
            cls = cls.getSuperclass();
        }
        return fallbackOne != null ? fallbackOne : fallback;
    }

    private static Method findFailure(Class<?> cls) {
        while (cls != null && cls != Object.class) {
            for (Method m : safe(cls)) {
                if (m.getReturnType() == Void.TYPE && m.getParameterCount() == 4) {
                    Class<?>[] t = m.getParameterTypes();
                    if (t[0] == Integer.TYPE && t[1] == Integer.TYPE
                            && t[2] == String.class && t[3] == String.class) return m;
                }
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private static String actionOf(Object obj) {
        for (Field f : stringFields(obj.getClass())) {
            try {
                f.setAccessible(true);
                Object v = f.get(obj);
                if (v instanceof String && OPS.contains(v)) return (String) v;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static List<Field> stringFields(Class<?> cls) {
        List<Field> out = new ArrayList<Field>();
        while (cls != null && cls != Object.class) {
            for (Field f : cls.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == String.class) out.add(f);
            }
            cls = cls.getSuperclass();
        }
        return out;
    }

    private static Method[] safe(Class<?> cls) {
        try {
            return cls.getDeclaredMethods();
        } catch (Throwable ignored) {
            return new Method[0];
        }
    }
}
