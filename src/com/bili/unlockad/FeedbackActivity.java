package com.bili.unlockad;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import java.io.File;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 反馈页：收集环境信息 + 模块日志，一键复制 / 分享 / 打开 GitHub Issue。
 * 日志位于 B站 私有目录，需 root 读取（本模块本来就要求 root）。
 */
public class FeedbackActivity extends Activity {

    private static final String TAG = "BiliAdSkip";
    private static final String BILI_PKG = "tv.danmaku.bili";
    private static final String LOG_PATH = "/data/data/tv.danmaku.bili/files/bili_unlockad.log";
    private static final String BILI_RUN_LOG =
            "/sdcard/Android/media/tv.danmaku.bili/bili_unlockad_run.log";
    private static final String WX_MEDIA = "/sdcard/Android/media/com.tencent.mm/";
    private static final String WX_LOG = WX_MEDIA + "bili_unlockad_wx.log";
    private static final String DY_MEDIA = "/sdcard/Android/media/com.ss.android.ugc.aweme/";
    private static final String DY_LOG = DY_MEDIA + "bili_unlockad_dy.log";
    private static final String ISSUE_URL =
            "https://github.com/alei2020/BiliAdSkip/issues/new?labels=bug&title=%5BBUG%5D%20";
    private static final String TELEGRAM_GROUP = "https://t.me/TGGNJL";
    private static final int REQ_EXPORT = 1001;

    private TextView infoView;
    private TextView logView;
    private String report = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("跳广告拿奖励 · 反馈");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView tip = new TextView(this);
        tip.setText("先把问题复现一次，再点下面的导出按钮。\n"
                + "完整报告包含 B站 私有/镜像日志 + 微信日志（含调试日志），不含账号信息。\n\n"
                + "不生效怎么办：只保留本模块，点设置页「结束微信所有后台进程」强停微信；仍无效，到微信官网下载最新版微信"
                + "覆盖安装（保留聊天记录）后再重启手机。\n"
                + "微信风控较严格：看激励视频建议点开后等 3~5 秒再关闭，较稳。\n"
                + "问题反馈 Telegram 群：" + TELEGRAM_GROUP);
        tip.setTextSize(13);
        root.addView(tip, lp());

        infoView = new TextView(this);
        infoView.setTextSize(13);
        infoView.setPadding(0, dp(12), 0, dp(8));
        root.addView(infoView, lp());

        Button btnCopy = new Button(this);
        btnCopy.setText("① 复制完整报告到剪贴板");
        btnCopy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("BiliAdSkip report", report));
                toast("已复制，粘贴到 Issue 或反馈里即可");
            }
        });
        root.addView(btnCopy, lp());

        Button btnShare = new Button(this);
        btnShare.setText("② 分享完整报告（微信/酷安/等）");
        btnShare.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "跳广告拿奖励 反馈");
                i.putExtra(Intent.EXTRA_TEXT, report);
                startActivity(Intent.createChooser(i, "分享报告"));
            }
        });
        root.addView(btnShare, lp());

        Button btnIssue = new Button(this);
        btnIssue.setText("③ 打开 GitHub 提 Issue");
        btnIssue.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("BiliAdSkip report", report));
                toast("报告已复制，粘贴进 Issue 正文即可");
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ISSUE_URL)));
                } catch (Throwable t) {
                    toast("无法打开浏览器，请手动访问 GitHub");
                }
            }
        });
        root.addView(btnIssue, lp());

        Button btnCoolapk = new Button(this);
        btnCoolapk.setText("④ 打开酷安（搜作者：玩了个机儿）");
        btnCoolapk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("author", "玩了个机儿"));
                try {
                    Intent i = getPackageManager().getLaunchIntentForPackage("com.coolapk.market");
                    if (i != null) {
                        startActivity(i);
                        toast("已复制作者名，酷安里搜一下即可");
                    } else {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.coolapk.com")));
                    }
                } catch (Throwable t) {
                    toast("无法打开酷安");
                }
            }
        });
        root.addView(btnCoolapk, lp());

        Button btnGroup = new Button(this);
        btnGroup.setText("⑤ 问题反馈 Telegram 群：" + TELEGRAM_GROUP + "（点击打开）");
        btnGroup.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_GROUP)));
                } catch (Throwable t) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("telegram_group", TELEGRAM_GROUP));
                    toast("Telegram 链接已复制");
                }
            }
        });
        root.addView(btnGroup, lp());

        Button btnExport = new Button(this);
        btnExport.setText("⑥ 导出完整日志到文件（txt）");
        btnExport.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TITLE,
                            "跳广告拿奖励-日志-"
                                    + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
                                    .format(new Date()) + ".txt");
                    startActivityForResult(i, REQ_EXPORT);
                } catch (Throwable t) {
                    toast("打开文件选择器失败");
                }
            }
        });
        root.addView(btnExport, lp());

        Button btnReload = new Button(this);
        btnReload.setText("重新读取日志");
        btnReload.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                reload();
            }
        });
        root.addView(btnReload, lp());

        TextView logTitle = new TextView(this);
        logTitle.setText("日志预览（最后 60 行）");
        logTitle.setPadding(0, dp(12), 0, dp(4));
        root.addView(logTitle, lp());

        logView = new TextView(this);
        logView.setTextSize(10);
        logView.setTextIsSelectable(true);

        ScrollView sc = new ScrollView(this);
        sc.addView(logView);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(sc, scLp);

        setContentView(root);
        reload();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_EXPORT || resultCode != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        if (uri == null) return;
        new Thread(new Runnable() {
            public void run() {
                java.io.OutputStream os = null;
                try {
                    String full = buildFullReport();
                    os = getContentResolver().openOutputStream(uri);
                    if (os == null) throw new java.io.IOException("openOutputStream returned null");
                    os.write(full.getBytes("UTF-8"));
                    os.flush();
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() { toast("完整日志已导出"); }
                    });
                } catch (Throwable t) {
                    final String err = String.valueOf(t);
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() { toast("导出失败：" + err); }
                    });
                } finally {
                    if (os != null) try { os.close(); } catch (Throwable ignored) { }
                }
            }
        }).start();
    }

    private void reload() {
        final String env = buildEnv();
        infoView.setText(env);
        new Thread(new Runnable() {
            public void run() {
                final String log = readAllLogs();
                final String preview = tail(log, 60);
                final String full = buildReport(env, log);
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        report = full;
                        logView.setText(preview.isEmpty() ? "（读不到日志）\n• 首次使用请在弹出的 ROOT 授权框点「允许」\n• 确认已把问题复现过一次\n• 确认模块在 LSPosed 中已启用并重启过" : preview);
                    }
                });
            }
        }).start();
    }

    /** 模块运行状态（读心跳文件） */
    private String heartbeatLine() {
        try {
            File f = new File("/sdcard/Android/media/tv.danmaku.bili/bili_unlockad_heartbeat.conf");
            if (!f.exists()) return "模块状态: 未生效（无心跳，需重启手机一次）";
            long ts = 0;
            String mode = "";
            BufferedReader br = new BufferedReader(new java.io.FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("ts=")) {
                    try { ts = Long.parseLong(line.substring(3).trim()); } catch (Throwable ignored) { }
                } else if (line.startsWith("mode=")) {
                    mode = line.substring(5).trim();
                }
            }
            br.close();
            long min = (System.currentTimeMillis() - ts) / 60000L;
            String m2 = "aggressive".equals(mode) ? "全自动" : "保守";
            if (min <= 5) {
                return "模块状态: 生效中（" + m2 + "，心跳 " + (min <= 0 ? "刚刚" : min + " 分钟前") + "）";
            }
            return "模块状态: 未运行（上次心跳 " + min + " 分钟前）";
        } catch (Throwable t) {
            return "模块状态: 读取失败";
        }
    }

    private String buildEnv() {
        StringBuilder sb = new StringBuilder();
        sb.append("模块版本: ").append(appVersion(getPackageName())).append('\n');
        sb.append(heartbeatLine()).append('\n');
        sb.append("B站版本: ").append(appVersion(BILI_PKG)).append('\n');
        sb.append("微信版本: ").append(appVersion("com.tencent.mm")).append('\n');
        sb.append("抖音版本: ").append(appVersion("com.ss.android.ugc.aweme")).append('\n');
        sb.append("Android: ").append(Build.VERSION.RELEASE)
                .append("  (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("机型: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("时间: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                .format(new Date()));
        return sb.toString();
    }

    private String buildReport(String env, String log) {
        return "### 环境信息\n```\n" + env + "\n```\n\n"
                + "### 完整日志\n```\n" + (log.isEmpty() ? "(空)" : log) + "\n```\n";
    }

    private String buildFullReport() {
        return buildReport(buildEnv(), readAllLogs());
    }

    private String appVersion(String pkg) {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(pkg, 0);
            return pi.versionName + " (" + pi.getLongVersionCode() + ")";
        } catch (Throwable t) {
            return "未安装/读取失败";
        }
    }

    /** 用 su 读私有目录里的完整日志（不截断） */
    private String readRootFile(String path) {
        StringBuilder sb = new StringBuilder();
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"su", "-c", "cat " + path});
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            br.close();
            p.waitFor();
        } catch (Throwable t) {
            return "";
        } finally {
            if (p != null) try { p.destroy(); } catch (Throwable ignored) { }
        }
        return sb.toString();
    }

    /** 直接读 media 目录里的日志；读不到时用 root 兜底（不截断） */
    private String readMediaFile(String path) {
        StringBuilder sb = new StringBuilder();
        File f = new File(path);
        if (f.exists()) {
            BufferedReader br = null;
            try {
                br = new BufferedReader(new java.io.FileReader(f));
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            } catch (Throwable ignored) {
            } finally {
                if (br != null) try { br.close(); } catch (Throwable ignored) { }
            }
        }
        if (sb.length() == 0) {
            return readRootFile(path);
        }
        return sb.toString();
    }

    private void appendLog(StringBuilder sb, String title, String content) {
        if (content == null || content.isEmpty()) return;
        sb.append("===== ").append(title).append(" =====\n");
        sb.append(content);
        if (!content.endsWith("\n")) sb.append('\n');
        sb.append('\n');
    }

    /** 完整读取 B站私有/镜像日志 + 微信日志（含调试日志），不截断 */
    private String readAllLogs() {
        StringBuilder sb = new StringBuilder();
        appendLog(sb, "B站私有日志 " + LOG_PATH, readRootFile(LOG_PATH));
        appendLog(sb, "B站镜像日志 " + BILI_RUN_LOG, readMediaFile(BILI_RUN_LOG));
        appendLog(sb, "微信日志 " + WX_LOG, readMediaFile(WX_LOG));
        appendLog(sb, "微信调试日志 " + WX_MEDIA + "bili_unlockad_wx_debug.log",
                readMediaFile(WX_MEDIA + "bili_unlockad_wx_debug.log"));
        appendLog(sb, "微信脚本日志 " + WX_MEDIA + "bili_unlockad_wx_scripts.log",
                readMediaFile(WX_MEDIA + "bili_unlockad_wx_scripts.log"));
        appendLog(sb, "微信进程日志 " + WX_MEDIA + "bili_unlockad_wx_procs.log",
                readMediaFile(WX_MEDIA + "bili_unlockad_wx_procs.log"));
        appendLog(sb, "抖音日志 " + DY_LOG, readMediaFile(DY_LOG));
        return sb.toString();
    }

    private String tail(String s, int lines) {
        if (s == null || s.isEmpty()) return "";
        String[] arr = s.split("\n");
        int from = Math.max(0, arr.length - lines);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < arr.length; i++) sb.append(arr[i]).append('\n');
        return sb.toString();
    }

    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
