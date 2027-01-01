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
    /** doux 发奖失败过的广告位：本进程内不再学习，避免 nuke<->doux 来回切换。 */
    private static final Set<String> NO_DOUX = Collections.synchronizedSet(new HashSet<String>());
    /** 记录每个 doux 广告位最近一次奖励 Fragment 触发的时间（watchdog 用）。 */
    private static final Map<String, Long> DOUX_TRIGGERED = new java.util.concurrent.ConcurrentHashMap<>();
    /** 记录每个 doux 广告位最近一次 show 的时间：watchdog 只对自己那次 show 负责，过期定时器直接忽略。 */
    private static final Map<String, Long> DOUX_SHOW_AT = new java.util.concurrent.ConcurrentHashMap<>();
    /** 当前 doux 广告的 adId，用于 fI 解析失败时把该广告回退到 nuke。 */
    private static volatile String sCurrentDouxAdId;
    /** 仅当 RewardAdLynxFragment 明确存在 fI(int,int,int) 锚点时才启用 doux；
     *  否则全部走 nuke，避免误学习后进入“doux 发不了奖、广告又不跳过”的死循环。 */
    private static volatile boolean sDouxUsable = false;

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
                else if ("0".equals(val)) NO_DOUX.add(key);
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
            synchronized (NO_DOUX) {
                for (String id : NO_DOUX) sb.append(id).append("=0\n");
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
            hookPlayletAds(lp.classLoader);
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
        // 探测 doux 是否可用：
        //  - 原生奖励 Fragment（RewardAdNativeFragment）只要类在，就能走 bI/onBackPressed + 补计时器（大部分游戏走这条）；
        //  - Lynx 奖励 Fragment 只有解析到 fI 锚点才算可用。
        // 之前只按 fI 判定，会把原生路径也一起关掉，导致“大部分游戏用不了”。
        boolean lynxUsable = false;
        try {
            Class<?> sub = XposedHelpers.findClass(
                    "com.bytedance.android.ad.reward.dynamicad.RewardAdLynxFragment", cl);
            Class<?> abs = null;
            try {
                abs = XposedHelpers.findClass(
                        "com.bytedance.android.ad.reward.dynamicad.AbsRewardLynxFragment", cl);
            } catch (Throwable ignored) {
            }
            lynxUsable = findLynxAnchor(sub) != null
                    || (abs != null && findLynxAnchor(abs) != null);
        } catch (Throwable t) {
            log("doux lynx probe fail: " + t);
        }
        boolean nativeUsable = false;
        try {
            XposedHelpers.findClass("com.ss.android.excitingvideo.sdk.RewardAdNativeFragment", cl);
            nativeUsable = true;
        } catch (Throwable t) {
            log("doux native probe fail: " + t);
        }
        sDouxUsable = lynxUsable || nativeUsable;
        log("doux usable=" + sDouxUsable + " native=" + nativeUsable + " lynx=" + lynxUsable);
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
                    try {
                        String aid = sCurrentDouxAdId;
                        if (aid != null) DOUX_TRIGGERED.put(aid, System.currentTimeMillis());
                    } catch (Throwable ignored) {
                    }
                    Method resolvedMethod = lynx
                            ? resolveLynxComplete(self.getClass())
                            : findMethodByName(self.getClass(), completeName);
                    final Method completeMethod = resolvedMethod;
                    if (completeMethod == null) {
                        if (lynx) {
                            log("doux fragment fI missing runtime " + self.getClass().getName());
                            // 解析不到发奖方法：隐藏广告并尝试关闭，同时把该 adId 退回 nuke，避免反复卡死。
                            hideAdView(self);
                            try {
                                Method back = findMethodByName(self.getClass(), "onBackPressed");
                                if (back != null) {
                                    back.setAccessible(true);
                                    back.invoke(self);
                                }
                            } catch (Throwable ignored) {
                            }
                            revertDoux(sCurrentDouxAdId);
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
                                    log("doux lynx complete via " + completeMethod.getName()
                                            + " on " + self.getClass().getName());
                                    completeMethod.invoke(self, 1, 1, 1);
                                    log("doux lynx reward " + className);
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

    /**
     * 抖音短剧内部插播广告：对齐 DouX 的 playlet_reward_insert_cache / insert_data。
     * 当前 41.8.0 的 PlayletInnerInsertAdComponent.check 锚点已不存在，
     * 但 AdInsertCacheCenter.LJ() 和 SeriesViewModel.zK(int,Aweme,boolean,boolean) 仍可拦截。
     */
    private static void hookPlayletAds(ClassLoader cl) {
        try {
            final Class<?> cache = XposedHelpers.findClass(
                    "com.ss.android.ugc.aweme.payment.insert.util.AdInsertCacheCenter", cl);
            XposedBridge.hookAllMethods(cache, "LJ", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.getResult() != null) {
                            log("playlet insert_cache suppressed ad=" + pm.getResult().getClass().getName());
                            pm.setResult(null);
                        }
                    } catch (Throwable t) {
                        log("playlet insert_cache suppress fail: " + t);
                    }
                }
            });
            log("playlet insert_cache hook installed");
        } catch (Throwable t) {
            log("playlet insert_cache hook fail: " + t);
        }

        try {
            final Class<?> vm = XposedHelpers.findClass(
                    "com.ss.android.ugc.aweme.playlet.pocket.SeriesViewModel", cl);
            int count = 0;
            for (Method m : vm.getDeclaredMethods()) {
                if (!"zK".equals(m.getName()) || m.getReturnType() != int.class
                        || m.getParameterCount() != 4) continue;
                Class<?>[] ps = m.getParameterTypes();
                if (ps[0] != int.class || !ps[2].equals(boolean.class)
                        || !ps[3].equals(boolean.class)) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        try {
                            if (pm.args != null && pm.args.length >= 2
                                    && awemeIsAd(pm.args[1])) {
                                log("playlet insert_data suppressed -> -4");
                                pm.setResult(-4);
                            }
                        } catch (Throwable t) {
                            log("playlet insert_data hook err: " + t);
                        }
                    }
                });
                count++;
            }
            log("playlet insert_data hooks=" + count);
        } catch (Throwable t) {
            log("playlet insert_data hook fail: " + t);
        }

        // 旧版本仍可能有 PlayletInnerInsertAdComponent.checkCanInsert；当前 41.8.0 缺失，存在则顺带处理。
        try {
            final Class<?> component = XposedHelpers.findClass(
                    "com.ss.android.ugc.aweme.payment.insert.PlayletInnerInsertAdComponent", cl);
            int count = 0;
            for (Method m : component.getDeclaredMethods()) {
                if (m.getReturnType() != boolean.class || m.getParameterCount() != 6) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam pm) {
                        if (Boolean.TRUE.equals(pm.getResult())) {
                            log("playlet inner insert check -> false");
                            pm.setResult(false);
                        }
                    }
                });
                count++;
            }
            log("playlet inner insert hooks=" + count);
        } catch (Throwable t) {
            log("playlet inner insert hook unavailable: " + t);
        }
    }

    private static boolean awemeIsAd(Object aweme) {
        if (aweme == null) return false;
        try {
            Method getAd = aweme.getClass().getMethod("getAd");
            Object r = getAd.invoke(aweme);
            return Boolean.TRUE.equals(r);
        } catch (Throwable t) {
            return false;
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
        // 默认走 doux（原生 RewardAdNativeFragment / Lynx RewardAdLynxFragment 秒过）；
        // 只有明确不可用（sDouxUsable=false）或 watchdog 判定“不走 Fragment”的广告位才回退 nuke。
        if (!sDouxUsable || NO_DOUX.contains(adId)) return MODE_NUKE;
        Integer m = MODES.get(adId);
        return m == null ? MODE_DOUX : m;
    }

    private static boolean shouldLearnDoux(String adId) {
        // doux 实现不可用时不学习，保持 nuke（nuke 已能拦截并回调发奖），避免把正常广告切换到坏路径。
        if (!sDouxUsable) return false;
        if (NO_DOUX.contains(adId)) return false;
        Long t = LAST_NUKE_SHOW.get(adId);
        if (t == null) return false;
        if (DESTROYED_AFTER_SHOW.contains(adId)) {
            LAST_NUKE_SHOW.remove(adId);
            DESTROYED_AFTER_SHOW.remove(adId);
            return false;
        }
        if (System.currentTimeMillis() - t > 30000L) {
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
            dumpOnce(eventCls, result);
            String action = actionOf(eventCls);
            int mode = modeOf(adId);
            if (mode == MODE_DOUX && !sDouxUsable) mode = MODE_NUKE;
            log("api action=" + action + " adId=" + adId + " mode="
                    + (mode == MODE_DOUX ? "doux" : "nuke") + " method=" + method.getName());

            // DouX 模式的广告不拦截，交给原生流程创建奖励 Fragment。
            // 这里必须完全不调用 setResult，否则原广告根本不会创建。
            if (mode == MODE_DOUX) {
                if ("show".equals(action)) {
                    DOUX_ACTIVE = true;
                    sCurrentDouxAdId = adId;
                    DOUX_TRIGGERED.remove(adId);
                    final String aid = adId;
                    final long showAt = System.currentTimeMillis();
                    DOUX_SHOW_AT.put(adId, showAt);
                    log("route=doux adId=" + adId + " allow original show");
                    // watchdog：默认 doux 后，如果这个广告位 15 秒内没创建任何奖励 Fragment，
                    // 说明它不走原生/Lynx，记下来以后固定走 nuke，避免真实广告漏放。
                    try {
                        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                            public void run() {
                                try {
                                    // 只处理“自己那次 show”的看门狗：如果后面又来了新的 show，这个旧定时器直接作废，
                                    // 否则会把新 show 清空 DOUX_TRIGGERED 误判成“没触发 Fragment”。
                                    Long curShow = DOUX_SHOW_AT.get(aid);
                                    if (curShow == null || curShow.longValue() != showAt) return;
                                    Long trig = DOUX_TRIGGERED.get(aid);
                                    if (trig == null || trig < showAt) {
                                        NO_DOUX.add(aid);
                                        if (MODES.remove(aid) != null) saveModes();
                                        DOUX_ACTIVE = false;
                                        log("doux watchdog: no fragment trigger, fallback nuke adId=" + aid);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        }, 15000L);
                    } catch (Throwable ignored) {
                    }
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
                // 有些版本 show 不经过我们抓到的 load，直接按已加载处理，避免“点了没反应”
                states.put(adId, CLOSED);
                LAST_NUKE_SHOW.put(adId, System.currentTimeMillis());
                DESTROYED_AFTER_SHOW.remove(adId);
                pm.setResult(null);
                // 该游戏按真实观看时长/进度判定，立即 close 会判“未完成”。
                // 从广告 event 里猜出本次时长（秒），到点再发 isEnded 发奖；读不到就兜底 30s。
                int secs = durationOf(eventCls);
                // 武侠大明星 5pt 的 Lynx 日志显示实际时长为 10 秒；先针对它试 5 秒，其他仍 30 秒。
                if (secs <= 0 && "5ptofn60jmfc1effqj".equals(adId)) secs = 5;
                if (secs <= 0) secs = 30;
                final Object ev = eventCls;
                final Object rs = result;
                final boolean mg = minigame;
                final String aid = adId;
                log("schedule close adId=" + adId + " in " + secs + "s");
                try {
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                        public void run() {
                            try {
                                answer(ev, rs, "close", mg);
                                // 延迟 close 后重新计时，保证后面的 load 还能命中学习窗口
                                LAST_NUKE_SHOW.put(aid, System.currentTimeMillis());
                                DESTROYED_AFTER_SHOW.remove(aid);
                            } catch (Throwable t) {
                                log("delayed close fail adId=" + aid + ": " + t);
                            }
                        }
                    }, (long) secs * 1000L);
                } catch (Throwable t) {
                    answer(eventCls, result, "close", minigame);
                }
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

    /** 从 event 的 int 字段与 JSON 配置字段里猜广告时长（秒）。 */
    private static int durationOf(Object event) {
        if (event == null) return 0;
        int best = 0;
        Class<?> c = event.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Class<?> t = f.getType();
                    if (t == int.class) {
                        int v = f.getInt(event);
                        if (v >= 5 && v <= 120 && v > best) best = v;
                    } else if (t == String.class) {
                        int d = durationFromJson((String) f.get(event));
                        if (d > best) best = d;
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return best;
    }

    private static final String[] DUR_KEYS = {
            "rewardedTime", "rewardTime", "duration", "videoDuration", "adDuration",
            "countdown", "countDown", "playTime", "adTime", "seconds", "time"
    };

    private static int durationFromJson(String s) {
        if (s == null || !s.startsWith("{")) return 0;
        try {
            JSONObject j = new JSONObject(s);
            int best = 0;
            for (String k : DUR_KEYS) {
                if (j.has(k)) {
                    int v = j.optInt(k, 0);
                    if (v >= 5 && v <= 120 && v > best) best = v;
                }
            }
            java.util.Iterator<String> it = j.keys();
            while (it.hasNext()) {
                Object o = j.opt(it.next());
                if (o instanceof JSONObject) {
                    int d = durationFromJson(((JSONObject) o).toString());
                    if (d > best) best = d;
                }
            }
            return best;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void answer(Object event, Object result, String state, boolean minigame) throws Exception {
        Method success = findSuccess(result.getClass(), minigame);
        Method emit = findEvent(event.getClass());
        if (success == null || emit == null) {
            log("answer skip state=" + state + " success=" + success + " emit=" + emit);
            return;
        }
        success.setAccessible(true);
        emit.setAccessible(true);
        JSONObject body = new JSONObject();
        if ("close".equals(state)) {
            body.put("mode", "ad");
            body.put("count", LOADED);
            // 抖音小游戏用 onClose(res) 的 res.isEnded 判定“是否看完”。
            // 多写几个别名兼容不同版本/JS 取值。
            body.put("isEnded", true);
            body.put("isRewarded", true);
            body.put("ended", true);
            body.put("isEnd", true);
            body.put("rewarded", true);
            body.put("errMsg", "close:ok");
            // 部分版本的 onClose 数据是从 event 对象的 boolean 字段序列化出来的，
            // 只改 JSON 不够，必须把 event 里的 boolean 字段一并置 true。
            forceBooleanFields(event, "event");
        }
        try {
            if (success.getParameterCount() == 0) {
                success.invoke(result);
            } else {
                Class<?> pt = success.getParameterTypes()[0];
                Object arg = null;
                if (pt == Object.class || pt == JSONObject.class
                        || pt == String.class) {
                    arg = (pt == String.class) ? body.toString() : body;
                }
                success.invoke(result, new Object[]{arg});
            }
        } catch (Throwable t) {
            log("answer success invoke fail: " + t);
        }
        try {
            emit.invoke(event, state, body);
        } catch (Throwable t) {
            log("answer emit fail: " + t);
        }
        log("answer state=" + state + " success=" + success.getName() + " emit=" + emit.getName() + " body=" + body);
    }

    private static final Set<String> sDumpedClasses = Collections.synchronizedSet(new HashSet<String>());

    /** 把对象里所有实例 boolean 字段置 true（用于让 event 序列化出的 isEnded/isRewarded 为真）。 */
    private static void forceBooleanFields(Object o, String role) {
        if (o == null) return;
        StringBuilder changed = new StringBuilder();
        Class<?> c = o.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (f.getType() != boolean.class && f.getType() != Boolean.class) continue;
                try {
                    f.setAccessible(true);
                    boolean before = f.getBoolean(o);
                    f.setBoolean(o, true);
                    if (!before) changed.append(f.getName()).append(" ");
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        if (changed.length() > 0) log("force " + role + " bool->true: " + changed);
    }

    /** 首次遇到某奖励 API 的 event/result 类时，把字段与方法打印出来，便于定位真实发奖契约。 */
    private static void dumpOnce(Object event, Object result) {
        if (event != null) {
            dumpClass(event.getClass(), "event");
            dumpValues(event, "event");
            dumpNested(event, "event", "LJIILJJIL");
            dumpNested(event, "event", "LJIIJ");
        }
        if (result != null) {
            dumpClass(result.getClass(), "result");
            dumpValues(result, "result");
            dumpNested(result, "result", "l0");
            dumpNested(result, "result", "l1");
            Object handler = null;
            try {
                Field hf = getFieldDeep(result.getClass(), "l1");
                if (hf != null) { hf.setAccessible(true); handler = hf.get(result); }
            } catch (Throwable ignored) {
            }
            dumpChildren(handler, "result.l1", 1);
            Object evt;
            try {
                Field ef = getFieldDeep(event.getClass(), "LJIILJJIL");
                if (ef != null) { ef.setAccessible(true); evt = ef.get(event); dumpChildren(evt, "event.LJIILJJIL", 1); }
            } catch (Throwable ignored) {
            }
        }
    }

    /** 浅打对象，并对它的非基础类型字段再浅打一层（跳过 context，避免刷屏）。 */
    private static void dumpChildren(Object o, String label, int depth) {
        if (o == null) return;
        dumpShallow(o, label);
        if (depth <= 0) return;
        Class<?> c = o.getClass();
        int n = 0;
        while (c != null && c != Object.class && n < 40) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Class<?> t = f.getType();
                if (t.isPrimitive() || t == String.class) continue;
                String nm = f.getName();
                if ("context".equals(nm)) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(o);
                    if (v != null) dumpShallow(v, label + "." + nm);
                } catch (Throwable ignored) {
                }
                if (++n >= 40) break;
            }
            c = c.getSuperclass();
        }
    }

    private static Field getFieldDeep(Class<?> c, String name) {
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                if (f != null) return f;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static void dumpNested(Object holder, String role, String fieldName) {
        if (holder == null) return;
        try {
            Field f = getFieldDeep(holder.getClass(), fieldName);
            if (f == null) return;
            f.setAccessible(true);
            Object v = f.get(holder);
            if (v == null) {
                log("NESTED " + role + "." + fieldName + " = null");
                return;
            }
            if (v instanceof java.util.List) {
                java.util.List<?> list = (java.util.List<?>) v;
                log("NESTED " + role + "." + fieldName + " list size=" + list.size());
                int i = 0;
                for (Object e : list) {
                    if (i++ >= 3) break;
                    dumpShallow(e, role + "." + fieldName + "[" + (i - 1) + "]");
                }
            } else {
                dumpShallow(v, role + "." + fieldName);
            }
        } catch (Throwable t) {
            log("NESTED " + role + "." + fieldName + " fail: " + t);
        }
    }

    private static void dumpShallow(Object o, String label) {
        if (o == null) { log("SHALLOW " + label + " = null"); return; }
        StringBuilder sb = new StringBuilder("SHALLOW " + label + " " + o.getClass().getName() + ":");
        Class<?> c = o.getClass();
        int n = 0;
        while (c != null && c != Object.class && n < 60) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Class<?> t = f.getType();
                try {
                    f.setAccessible(true);
                    if (t == int.class || t == long.class || t == boolean.class
                            || t == float.class || t == double.class || t == String.class) {
                        String v = String.valueOf(f.get(o));
                        if (v.length() > 120) v = v.substring(0, 120) + "…";
                        sb.append(" ").append(f.getName()).append("=").append(v).append(";");
                    } else {
                        Object nv = f.get(o);
                        if (nv != null) sb.append(" ").append(f.getName()).append("=<").append(nv.getClass().getSimpleName()).append(">;");
                    }
                } catch (Throwable ignored) {
                }
                if (++n >= 60) break;
            }
            c = c.getSuperclass();
        }
        log(sb.toString());
    }

    private static final Set<String> sDumpedValues = Collections.synchronizedSet(new HashSet<String>());

    /** 打印对象里 int/long/boolean/String 字段的当前值（每个类只打一次），用于判断时长/进度字段。 */
    private static void dumpValues(Object o, String role) {
        if (o == null) return;
        String key = role + ":" + o.getClass().getName();
        if (!sDumpedValues.add(key)) return;
        StringBuilder sb = new StringBuilder("VALUES " + role + " " + o.getClass().getName() + ":");
        Class<?> c = o.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Class<?> t = f.getType();
                if (t == int.class || t == long.class || t == boolean.class || t == String.class) {
                    try {
                        f.setAccessible(true);
                        String v = String.valueOf(f.get(o));
                        if (v.length() > 1500) v = v.substring(0, 1500) + "…";
                        sb.append(" ").append(f.getName()).append("=").append(v).append(";");
                    } catch (Throwable ignored) {
                    }
                }
            }
            c = c.getSuperclass();
        }
        log(sb.toString());
    }

    private static void dumpClass(Class<?> cls, String role) {
        if (cls == null) return;
        String key = role + ":" + cls.getName();
        if (!sDumpedClasses.add(key)) return;
        StringBuilder sb = new StringBuilder("DUMP " + role + " " + cls.getName() + " | fields:");
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                sb.append(" ").append(Modifier.isStatic(f.getModifiers()) ? "static " : "")
                        .append(f.getType().getSimpleName()).append(" ").append(f.getName()).append(";");
            }
            c = c.getSuperclass();
        }
        log(sb.toString());
        StringBuilder mb = new StringBuilder("DUMP " + role + " " + cls.getName() + " | methods:");
        c = cls;
        int n = 0;
        while (c != null && c != Object.class && n < 80) {
            for (Method m : safe(c)) {
                mb.append(" ").append(m.getName()).append("(");
                Class<?>[] ps = m.getParameterTypes();
                for (int i = 0; i < ps.length; i++) { if (i > 0) mb.append(","); mb.append(ps[i].getSimpleName()); }
                mb.append(")");
                if (++n >= 80) break;
            }
            c = c.getSuperclass();
        }
        log(mb.toString());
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

    /**
     * Lynx 奖励 Fragment 的“完成/发奖”锚点：
     *   41.8.0: AbsRewardLynxFragment.iI(int,int,int)（内部调用 onRewardComplete）
     *   旧版:   fI(int,int,int)
     */
    private static Method findLynxAnchor(Class<?> cls) {
        Method m = findMethodByName(cls, "iI", int.class, int.class, int.class);
        if (m != null) return m;
        m = findMethodByName(cls, "fI", int.class, int.class, int.class);
        if (m != null) return m;
        m = findMethodByArity(cls, "iI", 3);
        if (m != null) return m;
        m = findMethodByArity(cls, "fI", 3);
        return m;
    }

    /** 在 Lynx 奖励 Fragment 上定位“完成/发奖”方法：优先已知锚点，其次按签名形态兜底。 */
    private static Method resolveLynxComplete(Class<?> cls) {
        Method m = findLynxAnchor(cls);
        if (m != null) return m;
        m = findVoidIntArgs(cls, 3);
        if (m != null) return m;
        m = findVoidIntArgs(cls, 2);
        if (m != null) return m;
        for (String n : new String[]{"complete", "onComplete", "finishReward", "reward", "onReward"}) {
            for (int i = 0; i <= 3; i++) {
                m = findMethodByArity(cls, n, i);
                if (m != null) return m;
            }
        }
        return null;
    }

    /** 找 void 返回值、全部参数为 int 的实例方法（排除 setter/getter），用于发奖方法兜底。 */
    private static Method findVoidIntArgs(Class<?> cls, int count) {
        while (cls != null && cls != Object.class) {
            for (Method m : safe(cls)) {
                if (m.getReturnType() != Void.TYPE || Modifier.isStatic(m.getModifiers())
                        || m.isSynthetic() || m.isBridge()) continue;
                if (m.getParameterCount() != count) continue;
                String nm = m.getName();
                if (nm.startsWith("set") || nm.startsWith("get") || nm.startsWith("is")) continue;
                boolean allInt = true;
                for (Class<?> p : m.getParameterTypes()) {
                    if (p != Integer.TYPE) { allInt = false; break; }
                }
                if (allInt) return m;
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    /** doux 发奖失败时把该 adId 从 doux 模式移除，退回 nuke，并禁止本进程再次学习。 */
    private static void revertDoux(String adId) {
        if (adId == null) return;
        NO_DOUX.add(adId);
        if (MODES.remove(adId) != null) {
            saveModes();
            log("doux->nuke revert adId=" + adId);
        }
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
