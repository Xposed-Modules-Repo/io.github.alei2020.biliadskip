package com.bili.unlockad;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import org.json.JSONObject;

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

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!HOST.equals(lp.packageName) || lp.classLoader == null) return;
        synchronized (DouyinHook.class) {
            if (installed) return;
            installed = true;
            log("inject into " + lp.processName);
            int n = 0;
            for (String name : IMPLS) {
                try {
                    n += hookSdk(lp.classLoader, name);
                } catch (Throwable t) {
                    log("hook " + name + " fail: " + t);
                }
            }
            log(n > 0 ? "ready hooks=" + n : "no matching ad api in this process");
            hookDouXFragments(lp.classLoader);
        }
    }

    /**
     * DouX's reward paths: after the reward fragment is created, call its
     * complete method and then close it.  The two classes are the native and
     * Lynx reward-ad fragments used by Douyin mini-games.
     */
    private static void hookDouXFragments(ClassLoader cl) {
        hookFragment(cl, "com.ss.android.excitingvideo.sdk.RewardAdNativeFragment", "bI");
        hookFragment(cl, "com.bytedance.android.ad.reward.dynamicad.AbsRewardLynxFragment", "uI");
    }

    private static void hookFragment(ClassLoader cl, final String className, final String completeName) {
        try {
            Class<?> cls = XposedHelpers.findClass(className, cl);
            XC_MethodHook trigger = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    final Object self = pm.thisObject;
                    if (self == null) return;
                    synchronized (FRAGMENT_SEEN) {
                        if (FRAGMENT_SEEN.containsKey(self)) return;
                        FRAGMENT_SEEN.put(self, Boolean.TRUE);
                    }
                    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                        public void run() {
                            try {
                                Object complete = XposedHelpers.callMethod(self, completeName);
                                log("doux fragment complete " + className + " -> " + complete);
                                XposedHelpers.callMethod(self, "onBackPressed");
                            } catch (Throwable t) {
                                log("doux fragment complete fail " + className + ": " + t);
                            }
                        }
                    }, 1200);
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
            Integer state = STATES.get(self);
            String action = actionOf(eventCls);
            if (state == null) {
                STATES.put(self, LOADED);
                pm.setResult(null);
                answer(eventCls, result, "loaded", minigame);
                return;
            }
            if (action == null) return;
            if ("load".equals(action)) {
                STATES.put(self, LOADED);
                pm.setResult(null);
                answer(eventCls, result, "loaded", minigame);
                return;
            }
            if ("destroy".equals(action)) {
                STATES.remove(self);
                pm.setResult(null);
                return;
            }
            if ("show".equals(action)) {
                if (state != LOADED) {
                    pm.setResult(null);
                    refuse(result, minigame);
                } else {
                    STATES.put(self, CLOSED);
                    pm.setResult(null);
                    answer(eventCls, result, "close", minigame);
                }
            }
        }
    }

    private static void answer(Object event, Object result, String state, boolean minigame) throws Exception {
        Method success = findSuccess(result.getClass(), minigame);
        Method emit = findEvent(event.getClass());
        if (success == null || emit == null) return;
        success.setAccessible(true);
        if (success.getParameterCount() == 0) success.invoke(result);
        else success.invoke(result, new Object[]{null});
        JSONObject body = new JSONObject();
        if ("close".equals(state)) {
            body.put("mode", "ad");
            body.put("count", LOADED);
        }
        emit.setAccessible(true);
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
