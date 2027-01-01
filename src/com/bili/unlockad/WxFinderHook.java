package com.bili.unlockad;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 微信视频号短剧时间线去推广（微信 8.0.81 / versionCode 3240）。
 *
 * 8.0.81 类名与 8.0.78 参考模块不同：
 *   Presenter: wl2.g0
 *   DataMerger: wl2.v0
 *   BaseFinderFeed: com.tencent.mm.plugin.finder.model.BaseFinderFeed
 *   FinderItem.isNativeDramaPromotionFeed()
 *
 * 只在 FinderNativeDramaTimelineUI 页面加载时，从页面运行时 ClassLoader 安装，
 * 避免主 ClassLoader 尚未加载 Finder 插件类导致 Hook 安装失败。
 */
public final class WxFinderHook {
    private static final String TAG = "[BiliAdSkip/wxfinder] ";
    private static final String WX_LOG =
            "/sdcard/Android/media/com.tencent.mm/bili_unlockad_wx.log";
    private static final String DRAMA_ACTIVITY =
            "com.tencent.mm.plugin.finder.drama.timeline.FinderNativeDramaTimelineUI";
    private static final AtomicBoolean LIFECYCLE_HOOKED = new AtomicBoolean(false);
    private static final Set<ClassLoader> HOOKED_LOADERS =
            Collections.newSetFromMap(new IdentityHashMap<ClassLoader, Boolean>());
    private static final AtomicInteger BYPASS_LOGGED = new AtomicInteger();
    private static final AtomicInteger REQUEST_LOGGED = new AtomicInteger();

    private WxFinderHook() { }

    public static void install(ClassLoader cl, String processName) {
        if (!"com.tencent.mm".equals(processName)) return;
        if (LIFECYCLE_HOOKED.compareAndSet(false, true)) {
            try {
                Method m = Instrumentation.class.getDeclaredMethod(
                        "callActivityOnCreate", Activity.class, Bundle.class);
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam pm) {
                        try {
                            Activity a = (Activity) pm.args[0];
                            if (a != null && DRAMA_ACTIVITY.equals(a.getClass().getName())) {
                                installHooks(a.getClass().getClassLoader(), "活动运行时");
                            }
                        } catch (Throwable t) {
                            log("activity watcher err: " + t);
                        }
                    }
                });
                log("Finder drama activity watcher installed");
            } catch (Throwable t) {
                log("activity watcher install fail: " + t);
            }
        }
        try {
            installHooks(cl, "进程初始化");
        } catch (Throwable t) {
            log("process hook attempt fail: " + t);
        }
    }

    private static synchronized void installHooks(ClassLoader loader, String source) {
        if (loader == null || !HOOKED_LOADERS.add(loader)) return;
        try {
            Class<?> presenter = XposedHelpers.findClass("wl2.g0", loader);
            Class<?> feed = XposedHelpers.findClass(
                    "com.tencent.mm.plugin.finder.model.BaseFinderFeed", loader);
            Class<?> item = XposedHelpers.findClass(
                    "com.tencent.mm.plugin.finder.storage.FinderItem", loader);
            Class<?> dataMerger = XposedHelpers.findClass("wl2.v0", loader);

            Method promotionCheck = item.getDeclaredMethod("isNativeDramaPromotionFeed");
            Method feedItem = findMethod(feed, "z", "getFeedObject");
            Method allowSwipe = presenter.getDeclaredMethod("j");
            Method requestPromotion = presenter.getDeclaredMethod("K0", feed);
            Method countdownDone = findMethod(feed, "R", "getNativeDramaUnlockCountDownFinish");
            promotionCheck.setAccessible(true);

            // 1) 过滤时间线合并的数据，防止推广 Feed 进入列表。
            XposedBridge.hookAllMethods(dataMerger, "mergeDataAndNotify", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.args == null || pm.args.length < 2
                                || !(pm.args[1] instanceof List)) return;
                        List<?> incoming = (List<?>) pm.args[1];
                        if (incoming.isEmpty()) return;
                        ArrayList<Object> filtered = new ArrayList<>(incoming.size());
                        int removed = 0;
                        for (Object entry : incoming) {
                            if (isPromotion(feed, feedItem, promotionCheck, entry)) {
                                removed++;
                            } else {
                                filtered.add(entry);
                            }
                        }
                        if (removed > 0) {
                            pm.args[1] = filtered;
                            log("removed drama promotion feeds=" + removed + " left=" + filtered.size());
                        }
                    } catch (Throwable t) {
                        log("filter fail: " + t);
                    }
                }
            });

            // 2) 阻止为剧集请求推广内容。
            XposedBridge.hookMethod(requestPromotion, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam pm) {
                    pm.setResult(null);
                    if (REQUEST_LOGGED.getAndIncrement() < 8) {
                        log("blocked drama promotion request");
                    }
                }
            });

            // 3) 如果推广项已经出现，放行上滑，不让倒计时锁住下一集。
            XposedBridge.hookMethod(allowSwipe, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    if (pm.getThrowable() == null && Boolean.FALSE.equals(pm.getResult())) {
                        pm.setResult(Boolean.TRUE);
                        if (BYPASS_LOGGED.getAndIncrement() < 8) {
                            log("allow swipe override for promotion");
                        }
                    }
                }
            });

            // 4) 对推广 Feed 的倒计时状态视为已完成。
            XposedBridge.hookMethod(countdownDone, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam pm) {
                    try {
                        if (pm.getThrowable() != null || !Boolean.FALSE.equals(pm.getResult())) return;
                        Object obj = pm.thisObject;
                        if (isPromotion(feed, feedItem, promotionCheck, obj)) {
                            pm.setResult(Boolean.TRUE);
                        }
                    } catch (Throwable t) {
                        log("countdown override err: " + t);
                    }
                }
            });

            log("Finder drama hooks installed in " + source + " loader="
                    + Integer.toHexString(System.identityHashCode(loader)));
        } catch (Throwable t) {
            log("Finder hooks install fail in " + source + ": " + t);
        }
    }

    private static Method findMethod(Class<?> cls, String... names) throws NoSuchMethodException {
        for (String n : names) {
            try {
                Method m = cls.getDeclaredMethod(n);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(cls.getName() + " " + java.util.Arrays.toString(names));
    }

    private static boolean isPromotion(Class<?> feedClass, Method feedItem, Method promotionCheck,
                                       Object entry) throws Exception {
        if (entry == null || !feedClass.isInstance(entry)) return false;
        Object finderItem = feedItem.invoke(entry);
        if (finderItem == null) return false;
        return Boolean.TRUE.equals(promotionCheck.invoke(finderItem));
    }

    private static void log(String s) {
        XposedBridge.log(TAG + s);
        try {
            synchronized (WxFinderHook.class) {
                File f = new File(WX_LOG);
                File dir = f.getParentFile();
                if (dir != null && !dir.exists()) dir.mkdirs();
                FileOutputStream out = new FileOutputStream(f, true);
                String line = "[" + new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS")
                        .format(new java.util.Date()) + "] " + TAG + s + "\n";
                out.write(line.getBytes("UTF-8"));
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
