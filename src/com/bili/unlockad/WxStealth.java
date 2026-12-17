package com.bili.unlockad;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 微信侧低风险防检测：
 * 1) 微信查询应用列表时隐藏本模块包；
 * 2) 微信的 Xposed 堆栈检测方法直接返回 false。
 *
 * 目标来自 WeKit 的实现思路：
 * - ApplicationPackageManager.queryIntentActivities/getPackageInfo/getApplicationInfo
 * - com.tencent.mm.app.k3.a(StackTraceElement[])
 */
final class WxStealth {

    private static final String MODULE_PKG = "io.github.alei2020.biliadskip";
    private static final String MM_XPOSED_CHECK_CLASS = "com.tencent.mm.app.k3";
    private static boolean sInstalled;

    private WxStealth() { }

    static void install(ClassLoader cl, String procName) {
        synchronized (WxStealth.class) {
            if (sInstalled) return;
            sInstalled = true;
        }
        try {
            hideModuleFromPackageManager(cl);
        } catch (Throwable t) {
            XposedBridge.log("[BiliAdSkip/stealth] pm hook fail: " + t);
        }
        try {
            bypassXposedCheck(cl);
        } catch (Throwable t) {
            XposedBridge.log("[BiliAdSkip/stealth] xposed detect hook fail: " + t);
        }
    }

    private static void hideModuleFromPackageManager(ClassLoader cl) {
        Class<?> apm;
        try {
            apm = XposedHelpers.findClass("android.app.ApplicationPackageManager", cl);
        } catch (Throwable t) {
            apm = XposedHelpers.findClass("android.app.ApplicationPackageManager", null);
        }

        XposedBridge.hookAllMethods(apm, "queryIntentActivities", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam pm) {
                Object r = pm.getResult();
                if (!(r instanceof List)) return;
                List<?> old = (List<?>) r;
                ArrayList<Object> out = new ArrayList<Object>(old.size());
                boolean changed = false;
                for (Object o : old) {
                    if (o instanceof ResolveInfo) {
                        ResolveInfo ri = (ResolveInfo) o;
                        if (ri.activityInfo != null && MODULE_PKG.equals(ri.activityInfo.packageName)) {
                            changed = true;
                            continue;
                        }
                    }
                    out.add(o);
                }
                if (changed) pm.setResult(out);
            }
        });

        XposedBridge.hookAllMethods(apm, "getPackageInfo", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam pm) {
                checkModuleName(pm);
            }
        });
        XposedBridge.hookAllMethods(apm, "getApplicationInfo", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam pm) {
                checkModuleName(pm);
            }
        });
        XposedBridge.hookAllMethods(apm, "getInstalledPackages", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam pm) {
                Object r = pm.getResult();
                if (!(r instanceof List)) return;
                List<?> old = (List<?>) r;
                ArrayList<Object> out = new ArrayList<Object>(old.size());
                boolean changed = false;
                for (Object o : old) {
                    if (o instanceof PackageInfo && MODULE_PKG.equals(((PackageInfo) o).packageName)) {
                        changed = true;
                        continue;
                    }
                    out.add(o);
                }
                if (changed) pm.setResult(out);
            }
        });
        XposedBridge.hookAllMethods(apm, "getInstalledApplications", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam pm) {
                Object r = pm.getResult();
                if (!(r instanceof List)) return;
                List<?> old = (List<?>) r;
                ArrayList<Object> out = new ArrayList<Object>(old.size());
                boolean changed = false;
                for (Object o : old) {
                    if (o instanceof ApplicationInfo && MODULE_PKG.equals(((ApplicationInfo) o).packageName)) {
                        changed = true;
                        continue;
                    }
                    out.add(o);
                }
                if (changed) pm.setResult(out);
            }
        });
        XposedBridge.log("[BiliAdSkip/stealth] package manager hooks installed");
    }

    private static void checkModuleName(XC_MethodHook.MethodHookParam pm) {
        if (pm.args == null || pm.args.length == 0) return;
        Object a0 = pm.args[0];
        if (a0 instanceof String && MODULE_PKG.equals(a0)) {
            pm.setThrowable(new PackageManager.NameNotFoundException(MODULE_PKG));
        }
    }

    private static void bypassXposedCheck(ClassLoader cl) {
        Class<?> check = XposedHelpers.findClass(MM_XPOSED_CHECK_CLASS, cl);
        XposedHelpers.findAndHookMethod(check, "a", StackTraceElement[].class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam pm) {
                pm.setResult(false);
            }
        });
        XposedBridge.log("[BiliAdSkip/stealth] WeChat xposed stack check bypassed");
    }
}
