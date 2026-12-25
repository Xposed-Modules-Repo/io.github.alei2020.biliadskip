package com.bili.unlockad;

import android.content.Context;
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
    private static final int LOADED = 1;
    private static final int CLOSED = 2;
    private static final String[] IMPLS = {
            "com.tt.miniapphost.ad.api.AdApiServiceImpl",
            "com.minigame.merge.miniapp.ad.AdApiServiceImpl"
    };
    private static final Set<String> OPS = new HashSet<String>(Arrays.asList("load", "show", "destroy"));
    private static final Map<Object, Integer> STATES =
            Collections.synchronizedMap(new WeakHashMap<Object, Integer>());
    private static final Map<Object, Boolean> FRAGMENT_SEEN =
            Collections.synchronizedMap(new WeakHashMap<Object, Boolean>());
    private static boolean installed;

    private static void log(String s) {
        XposedBridge.log("[BiliAdSkip/dy] " + s);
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

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!HOST.equals(lp.packageName) || lp.classLoader == null) return;
        synchronized (DouyinHook.class) {
            if (installed) return;
            installed = true;
            log("inject into " + lp.processName);
            int n = 0;
            boolean minigameProcess = lp.processName != null && lp.processName.contains("minigame");
            for (String name : IMPLS) {
                try {
                    if (minigameProcess && name.contains("minigame")) {
                        log("minigame process: skip generic " + name + "; use DouX fragments");
                        continue;
                    }
                    int count = hookSdk(lp.classLoader, name);
                    log("hooked " + name + "=" + count);
                    n += count;
                } catch (Throwable t) {
                    log("hook " + name + " fail: " + t);
                }
            }
            log(n > 0 ? "ready hooks=" + n : "no matching ad api in this process");
            writeHeartbeat();
            if (minigameProcess || n == 0) {
                hookDouXFragments(lp.classLoader);
            } else {
                log("generic hooks active; DouX fragment fallback skipped");
            }
        }
    }

    /**
     * DouX's reward paths: after the reward fragment is created, call its
     * complete method and then close it.  The two classes are the native and
     * Lynx reward-ad fragments used by Douyin mini-games.
     */
    private static void hookDouXFragments(ClassLoader cl) {
        hookFragment(cl, "com.ss.android.excitingvideo.sdk.RewardAdNativeFragment", "bI", false);
        hookFragment(cl, "com.bytedance.android.ad.reward.dynamicad.AbsRewardLynxFragment", "uI", true);
    }

    private static void hookFragment(ClassLoader cl, final String className,
                                     final String completeName, final boolean lynx) {
        try {
            Class<?> cls = XposedHelpers.findClass(className, cl);
            try {
                XposedBridge.hookAllMethods(cls, "onCreateView", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam pm) {
                        Object v = pm.getResult();
                        if (v instanceof View) {
                            try {
                                ((View) v).setVisibility(View.INVISIBLE);
                                ((View) v).setBackgroundColor(Color.TRANSPARENT);
                            } catch (Throwable ignored) { }
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
            XC_MethodHook trigger = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    final Object self = pm.thisObject;
                    if (self == null) return;
                    synchronized (FRAGMENT_SEEN) {
                        if (FRAGMENT_SEEN.containsKey(self)) return;
                        FRAGMENT_SEEN.put(self, Boolean.TRUE);
                    }
                    log("doux fragment trigger " + className);
                    hideAdView(self);
                    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                        public void run() {
                            try {
                                if (lynx) {
                                    // DouX Lynx 路径：补满观看进度，直接走 fI(已看时长>=目标时长) 发奖，
                                    // 再关闭 Fragment；单纯调用 uI() 会因为进度不足只关闭不发奖。
                                    XposedHelpers.callMethod(self, "fI", 1, 1, 1);
                                    log("doux lynx fI reward " + className);
                                    XposedHelpers.callMethod(self, "close");
                                } else {
                                    // 原生路径：把计时器 elapsed 补到 total，让 LIZIZ() 返回 true，
                                    // 否则 executeOnComplete() 只会发“未看完”回调。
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
                                    Object complete = XposedHelpers.callMethod(self, completeName);
                                    log("doux fragment complete " + className + " -> " + complete);
                                    XposedHelpers.callMethod(self, "onBackPressed");
                                }
                            } catch (Throwable t) {
                                log("doux fragment complete fail " + className + ": " + t);
                            }
                        }
                    }, 180);
                }
            };
            XposedBridge.hookAllMethods(cls, "onViewCreated", trigger);
            // 41.8.0: AbsRewardLynxFragment does not declare onViewCreated;
            // onResume is declared and is used as the fallback trigger.
            XposedBridge.hookAllMethods(cls, "onResume", trigger);
            log("doux fragment hook " + className + " complete=" + completeName);
        } catch (Throwable t) {
            log("doux fragment hook skip " + className + ": " + t);
        }
    }

    private static void hideAdView(Object self) {
        try {
            Object viewObj = XposedHelpers.callMethod(self, "getView");
            if (!(viewObj instanceof View)) return;
            View view = (View) viewObj;
            view.setVisibility(View.INVISIBLE);
            view.setBackgroundColor(Color.TRANSPARENT);
            // 广告 Fragment 通常覆盖在游戏容器上；容器默认黑底会导致第一帧闪黑。
            ViewParent parent = view.getParent();
            int depth = 0;
            while (parent instanceof ViewGroup && depth++ < 4) {
                ((ViewGroup) parent).setBackgroundColor(Color.TRANSPARENT);
                parent = parent.getParent();
            }
            Object activity = XposedHelpers.callMethod(self, "getActivity");
            if (activity != null) {
                log("ad host activity=" + activity.getClass().getName());
                try {
                    android.view.Window w = ((android.app.Activity) activity).getWindow();
                    if (w != null) {
                        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            log("hide ad view fail: " + t);
        }
    }

    private static int hookSdk(ClassLoader cl, String name) {
        final boolean minigame = name.contains("minigame");
        Class<?> cls = XposedHelpers.findClass(name, cl);
        int n = 0;
        for (final Method m : cls.getDeclaredMethods()) {
            int mod = m.getModifiers();
            if (Modifier.isStatic(mod) || Modifier.isAbstract(mod)) continue;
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

    private static void handleCall(XC_MethodHook.MethodHookParam pm, Method method, boolean minigame) throws Exception {
        Object self = pm.thisObject;
        Object eventCls = pm.args[0];
        Object result = pm.args[1];
        if (self == null || eventCls == null || result == null) return;
        synchronized (STATES) {
            writeHeartbeat();
            Integer state = STATES.get(self);
            String action = actionOf(eventCls);
            log("api action=" + action + " state=" + state + " method=" + method.getName());
            // 不能把“第一次调用”一律当成 load：有些小游戏在上一轮
            // destroy 后会直接 show，此时必须回 close，否则游戏会一直等。
            if ("destroy".equals(action)) {
                STATES.remove(self);
                pm.setResult(null);
                return;
            }
            if ("load".equals(action)) {
                STATES.put(self, LOADED);
                pm.setResult(null);
                answerOnMain(eventCls, result, "loaded", minigame, 80);
                return;
            }
            if ("show".equals(action)) {
                STATES.put(self, CLOSED);
                pm.setResult(null);
                answerOnMain(eventCls, result, "close", minigame, 350);
                return;
            }
            if (state == null) {
                STATES.put(self, LOADED);
                pm.setResult(null);
                answerOnMain(eventCls, result, "loaded", minigame, 80);
            }
        }
    }

    private static void answerOnMain(final Object event, final Object result,
                                     final String state, final boolean minigame,
                                     final long delayMs) {
        Runnable r = new Runnable() {
            public void run() {
                try {
                    answer(event, result, state, minigame);
                } catch (Throwable t) {
                    log("callback err: " + t);
                }
            }
        };
        if (delayMs <= 0 && Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
        } else {
            new Handler(Looper.getMainLooper()).postDelayed(r, delayMs);
        }
    }

    private static void answer(Object event, Object result, String state, boolean minigame) throws Exception {
        Method success = findSuccess(result.getClass(), minigame);
        Method emit = findEvent(event.getClass());
        if (success == null || emit == null) return;
        success.setAccessible(true);
        emit.setAccessible(true);
        JSONObject body = new JSONObject();
        if ("close".equals(state)) {
            body.put("count", LOADED);
            // 原生顺序：先 emit close，再完成 method callback。
            // 反过来的话，小游戏可能先恢复又收到 close，连续广告后会停在暂停状态。
            emit.invoke(event, state, body);
            if (success.getParameterCount() == 0) success.invoke(result);
            else success.invoke(result, new Object[]{null});
        } else {
            if (success.getParameterCount() == 0) success.invoke(result);
            else success.invoke(result, new Object[]{null});
            emit.invoke(event, state, body);
        }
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
