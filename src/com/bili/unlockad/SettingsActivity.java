package com.bili.unlockad;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;

/**
 * 设置界面（v1.9 重绘）
 * 设计参考 TenNet：浅灰底 + 大圆角卡片 + 状态卡 + 统计卡 + 底部胶囊导航
 */
public class SettingsActivity extends Activity {

    private static final String CONF = "/data/local/tmp/bili_unlockad.conf";
    /** B站 自己的外部目录：模块写入后，B站 进程可直接读取（无需 root） */
    private static final String BILI_EXT_DIR = "/sdcard/Android/media/tv.danmaku.bili";
    private static final String BILI_EXT_CONF = BILI_EXT_DIR + "/bili_unlockad.conf";
    private static final int BG = 0xFFF2F2F7;
    private static final int CARD = 0xFFFFFFFF;
    private static final int TEXT = 0xFF1C1C1E;
    private static final int SUB = 0xFF8E8E93;
    private static final int ACCENT = 0xFFFB7299;
    private static final int OK = 0xFF34C759;
    private static final int BAD = 0xFFFF3B30;
    private static final String TELEGRAM_GROUP = "https://t.me/TGGNJL";
    private static final String AUTHOR_TELEGRAM = "https://t.me/alei191";

    private Switch swSplash, swAggressive, swLog;
    private SeekBar sbDelay;
    private TextView tvDelay, tvStatusTitle, tvStatusDesc, tvStatusIcon, tvModeHint;
    private TextView tvStatScene, tvStatHit, tvStatDetail;
    private FrameLayout statusCard;
    private boolean rootOk = false;
    /** 正在按配置刷新界面时，不要触发自动保存 */
    private boolean loading = false;
    private boolean permissionDialogShowing = false;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable autoSaveTask = new Runnable() {
        public void run() { doSave(true); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, dp(12), p, dp(40));
        sc.addView(root);
        sc.setClipToPadding(false);

        // ---------- 标题 ----------
        TextView title = new TextView(this);
        title.setText("跳广告拿奖励");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(TEXT);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, dp(2));
        root.addView(title);

        TextView tvVer = new TextView(this);
        tvVer.setTextSize(12);
        tvVer.setTextColor(SUB);
        tvVer.setGravity(Gravity.CENTER);
        tvVer.setPadding(0, 0, 0, dp(14));
        tvVer.setText("v" + appVersionName() + " (" + appVersionCode() + ")");
        root.addView(tvVer);

        // ---------- 状态卡 ----------
        statusCard = new FrameLayout(this);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        statusCard.setLayoutParams(cardLp);
        statusCard.setBackground(roundRect(0xFFFFE5E5, dp(22)));

        LinearLayout statusInner = new LinearLayout(this);
        statusInner.setOrientation(LinearLayout.VERTICAL);
        statusInner.setPadding(dp(18), dp(18), dp(90), dp(18));

        tvStatusTitle = new TextView(this);
        tvStatusTitle.setTextSize(20);
        tvStatusTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatusTitle.setTextColor(TEXT);
        statusInner.addView(tvStatusTitle);

        tvStatusDesc = new TextView(this);
        tvStatusDesc.setTextSize(13);
        tvStatusDesc.setTextColor(0xFF6B6B70);
        tvStatusDesc.setPadding(0, dp(6), 0, 0);
        statusInner.addView(tvStatusDesc);

        statusCard.addView(statusInner);

        tvStatusIcon = new TextView(this);
        tvStatusIcon.setTextSize(30);
        tvStatusIcon.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatusIcon.setTextColor(Color.WHITE);
        tvStatusIcon.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(56), dp(56));
        iconLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        iconLp.rightMargin = dp(16);
        tvStatusIcon.setLayoutParams(iconLp);
        tvStatusIcon.setBackground(circle(BAD));
        statusCard.addView(tvStatusIcon);

        root.addView(statusCard);

        // ---------- 统计卡 ----------
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(stats);

        stats.addView(statCard("支持场景", "5", dp(6)));
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(dp(12), 1));
        stats.addView(spacer);
        stats.addView(statCard("拦截次数", "—", 0));

        tvStatDetail = new TextView(this);
        tvStatDetail.setTextSize(11);
        tvStatDetail.setTextColor(SUB);
        tvStatDetail.setPadding(dp(4), dp(6), 0, 0);
        tvStatDetail.setText("暂无数据（拦截一次广告后自动统计）");
        root.addView(tvStatDetail);

        // ---------- 设置卡 ----------
        LinearLayout settingCard = card(root, dp(12));

        TextView setTitle = sectionTitle("功能开关");
        settingCard.addView(setTitle);

        swSplash = addSwitchRow(settingCard, "跳过开屏广告", "从图标点开直接进主页", true);
        swAggressive = addSwitchRow(settingCard, "激进模式（仅 B站）", "仅 B站：广告不播直接发奖（可能被风控）", true);
        // 动态模式提示
        tvModeHint = new TextView(this);
        tvModeHint.setTextSize(12);
        tvModeHint.setPadding(dp(2), dp(4), 0, dp(10));
        settingCard.addView(tvModeHint);

        // 「自动关闭广告页」已并入激进模式，不再单独设置
        swLog = addSwitchRow(settingCard, "记录日志", "反馈问题时需要", true);

        // 自动关闭与激进模式解耦：短剧/小说靠它走控制器关闭流程
        swAggressive.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton v, boolean checked) {
                updateModeHint(checked);
                scheduleAutoSave();
            }
        });
        swSplash.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton v, boolean checked) { scheduleAutoSave(); }
        });

        swLog.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton v, boolean checked) { scheduleAutoSave(); }
        });

        TextView delayTitle = new TextView(this);
        delayTitle.setText("发奖延迟（广告展示多久后自动关闭）");
        delayTitle.setTextSize(15);
        delayTitle.setTextColor(TEXT);
        delayTitle.setPadding(0, dp(14), 0, dp(2));
        settingCard.addView(delayTitle);

        tvDelay = new TextView(this);
        tvDelay.setTextSize(12);
        tvDelay.setTextColor(SUB);
        settingCard.addView(tvDelay);

        sbDelay = new SeekBar(this);
        sbDelay.setMax(16);
        sbDelay.setProgress(20);         // 默认 2000ms：让广告真正展示一会儿，降低被限流概率
        tvDelay.setText("当前 2000 ms");
        sbDelay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int prog, boolean fromUser) {
                tvDelay.setText("当前 " + (prog * 100) + " ms");
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { scheduleAutoSave(); }
        });
        settingCard.addView(sbDelay);

        TextView delayHint = new TextView(this);
        delayHint.setTextSize(11);
        delayHint.setTextColor(SUB);
        delayHint.setPadding(0, dp(2), 0, dp(6));
        delayHint.setText("作用：控制广告展示多久后自动关闭并发奖。\n"
                + "· 越长（2000~3000ms）→ 越接近真实观看，不容易被广告平台限流，但要多等一会儿\n"
                + "· 越短（400~800ms）→ 关得越快，但曝光时长不足容易被判无效，导致「广告展示失败」\n"
                + "· 建议 1500~2500ms");
        settingCard.addView(delayHint);

        TextView wxRiskHint = new TextView(this);
        wxRiskHint.setTextSize(11);
        wxRiskHint.setTextColor(0xFFE07000);
        wxRiskHint.setPadding(0, dp(8), 0, dp(2));
        wxRiskHint.setText("微信风控较严格：点开激励视频后建议等 3~5 秒再关闭，较稳；不要连续快速点广告。");
        settingCard.addView(wxRiskHint);

        // ---------- 操作卡 ----------
        LinearLayout actionCard = card(root, dp(6));
        actionCard.addView(sectionTitle("更多"));
        actionCard.addView(actionRow("\u68c0\u67e5\u66f4\u65b0", new View.OnClickListener() {
            public void onClick(View v) { showUpdateMethodDialog(); }
        }));
        actionCard.addView(divider());
        actionCard.addView(actionRow("导出日志 / 反馈问题", new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, FeedbackActivity.class));
            }
        }));
        actionCard.addView(divider());
        actionCard.addView(actionRow("使用说明", new View.OnClickListener() {
            public void onClick(View v) { showHelp(); }
        }));
        actionCard.addView(divider());
        actionCard.addView(actionRow("结束微信所有后台进程（强停）", new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle("结束微信所有进程")
                        .setMessage("会强制停止微信主进程和所有小程序/小游戏后台，聊天记录不受影响。"
                                + "结束后重新打开微信再测试。")
                        .setPositiveButton("结束微信", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                new Thread(new Runnable() {
                                    public void run() {
                                        boolean ok = false;
                                        try {
                                            Process p = Runtime.getRuntime().exec(new String[]{
                                                    "su", "-c", "am force-stop com.tencent.mm"});
                                            p.waitFor();
                                            ok = p.exitValue() == 0;
                                        } catch (Throwable ignored) { }
                                        final boolean success = ok;
                                        runOnUiThread(new Runnable() {
                                            public void run() {
                                                toast(success
                                                        ? "已结束微信所有进程，重新打开微信测试"
                                                        : "结束微信失败，请检查 root 授权");
                                            }
                                        });
                                    }
                                }).start();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        }));

        TextView githubLink = new TextView(this);
        githubLink.setText("GitHub 项目主页 · 欢迎点个 Star");
        githubLink.setTextSize(13);
        githubLink.setTextColor(ACCENT);
        githubLink.setGravity(Gravity.CENTER);
        githubLink.setPadding(0, dp(16), 0, dp(4));
        githubLink.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/alei2020/BiliAdSkip")));
                } catch (Throwable t) {
                    toast("未找到浏览器");
                }
            }
        });
        root.addView(githubLink);
        TextView rightsNotice = new TextView(this);
        rightsNotice.setText("如有侵权，请通过 Telegram 联系作者，核实后立即删除。\nhttps://t.me/alei191");
        rightsNotice.setTextSize(12);
        rightsNotice.setTextColor(SUB);
        rightsNotice.setGravity(Gravity.CENTER);
        rightsNotice.setPadding(0, dp(10), 0, 0);
        rightsNotice.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse(AUTHOR_TELEGRAM)));
                } catch (Throwable t) {
                    toast("Telegram：" + AUTHOR_TELEGRAM);
                }
            }
        });
        root.addView(rightsNotice);
        TextView disclaimerTitle = new TextView(this);
        disclaimerTitle.setText("免责声明");
        disclaimerTitle.setTextSize(14);
        disclaimerTitle.setTypeface(Typeface.DEFAULT_BOLD);
        disclaimerTitle.setTextColor(TEXT);
        disclaimerTitle.setPadding(0, dp(18), 0, dp(4));
        root.addView(disclaimerTitle);

        TextView disclaimer = new TextView(this);
        disclaimer.setText("本项目为个人学习、技术研究和本机体验优化工具，非商业、非官方，与腾讯、微信、哔哩哔哩、酷安及其关联公司无任何关联。\n"
                + "仅涉及本机广告跳过和激励领取流程，不涉及付费内容破解、数据窃取、攻击、商业代刷、批量刷奖励或绕过平台风控。\n"
                + "使用后可能违反相关平台用户协议或广告规则，导致账号被限流、功能限制、活动资格取消或封禁；账号和平台风险自行承担。\n"
                + "请勿用于商业售卖、付费代刷、批量操作、恶意分发或其他不当用途。\n"
                + "本项目按“现状”提供，不构成任何明示或默示担保；作者不对使用或分发产生的直接或间接损失承担责任。");
        disclaimer.setTextSize(12);
        disclaimer.setTextColor(SUB);
        disclaimer.setLineSpacing(0, 1.2f);
        root.addView(disclaimer);



        LinearLayout contributorsCard = card(root, dp(12));
        contributorsCard.addView(sectionTitle("贡献者"));
        contributorsCard.addView(contributorRow("玩", "玩了个机儿", "作者 / 项目维护"));
        contributorsCard.addView(divider());
        contributorsCard.addView(contributorRow("W", "RemnantCloudGodofWar（WHYCF）",
                "抖音 Lynx / 原生适配、微信兼容修复"));

        // 底部按钮已移除（自动刷新 + 使用说明已覆盖其功能）
        setContentView(sc);

        updateModeHint(true);
        loadConf();
        checkHeartbeat();
        checkMandatoryUpdate();
    }

    // ---------------- UI 小工具 ----------------

    private LinearLayout card(LinearLayout parent, int topMargin) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(roundRect(CARD, dp(22)));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        c.setLayoutParams(lp);
        parent.addView(c);
        return c;
    }

    private LinearLayout statCard(String label, String value, int leftMargin) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(roundRect(CARD, dp(22)));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = leftMargin;
        c.setLayoutParams(lp);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(13);
        l.setTextColor(SUB);
        c.addView(l);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(26);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(TEXT);
        v.setPadding(0, dp(4), 0, 0);
        c.addView(v);
        if (label.startsWith("拦截")) tvStatHit = v;
        if (label.startsWith("支持")) tvStatScene = v;
        return c;
    }

    private LinearLayout contributorRow(String badge, String name, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView avatar = new TextView(this);
        avatar.setText(badge);
        avatar.setTextSize(15);
        avatar.setTextColor(0xFFFFFFFF);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(circle(ACCENT));
        int size = dp(38);
        row.addView(avatar, new LinearLayout.LayoutParams(size, size));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(name);
        title.setTextSize(14);
        title.setTextColor(TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        TextView sub = new TextView(this);
        sub.setText(desc);
        sub.setTextSize(11);
        sub.setTextColor(SUB);
        sub.setPadding(0, dp(3), 0, 0);
        col.addView(sub);
        return row;
    }

    private TextView sectionTitle(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(14);
        tv.setTextColor(SUB);
        tv.setPadding(0, 0, 0, dp(6));
        return tv;
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String desc) {
        return addSwitchRow(parent, title, desc, true);
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String desc, boolean defOn) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        col.setLayoutParams(colLp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTextColor(TEXT);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(SUB);
        d.setPadding(0, dp(2), 0, 0);
        col.addView(d);

        row.addView(col);

        Switch sw = new Switch(this);
        sw.setChecked(defOn);
        row.addView(sw);

        parent.addView(row);
        parent.addView(divider());
        return sw;
    }

    private LinearLayout actionRow(String text, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, dp(14));
        row.setOnClickListener(l);

        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTextColor(TEXT);
        row.addView(tv, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(22);
        arrow.setTextColor(SUB);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow);
        return row;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0x11000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        v.setLayoutParams(lp);
        return v;
    }


    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private void setAlpha(View v, float a) { v.setAlpha(a); }

    private String appVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private int appVersionCode() {
        try {
            android.content.pm.PackageInfo pi =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            return (int) (android.os.Build.VERSION.SDK_INT >= 28
                    ? pi.getLongVersionCode() : pi.versionCode);
        } catch (Throwable t) {
            return -1;
        }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    /** 启动时主动检查更新；发现新版本时要求更新后才能继续使用。 */
    private void checkMandatoryUpdate() {
        if (isFinishing() || isDestroyed()) return;
        UpdateManager.check(this, new UpdateManager.Listener() {
            public void onChecking() { }
            public void onNoUpdate(String latest) { }
            public void onUpdate(final UpdateManager.Release r) {
                showMandatoryUpdateDialog(r);
            }
            public void onError(String msg) {
                // 网络不可用时不阻断本地功能，但每次启动仍会重新主动检查。
            }
            public void onProgress(int percent, long done, long total) { }
            public void onDownloaded(File file) { }
        });
    }

    private void showMandatoryUpdateDialog(final UpdateManager.Release r) {
        String notes = r.notes == null ? "" : r.notes.trim();
        if (notes.length() > 1600) notes = notes.substring(0, 1600) + "...";
        String msg = "当前版本：v" + appVersionName() + "\n"
                + "最新版本：v" + r.version + "\n\n"
                + (notes.isEmpty() ? "" : notes + "\n\n")
                + "本版本要求更新后才能继续使用。";
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("发现新版本 v" + r.version)
                .setMessage(msg)
                .setCancelable(false)
                .setPositiveButton("立即更新", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        downloadUpdate(r);
                    }
                })
                .setNegativeButton("退出", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        finishAffinity();
                    }
                })
                .show();
        d.setCanceledOnTouchOutside(false);
    }

    private void showUpdateMethodDialog() {
        new AlertDialog.Builder(this)
                .setTitle("\u9009\u62e9\u66f4\u65b0\u65b9\u5f0f")
                .setItems(new String[]{
                        "GitHub \u62c9\u53d6\u66f4\u65b0",
                        "Telegram \u7fa4\u66f4\u65b0"
                }, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        if (which == 0) checkForUpdate();
                        else openGroupUpdate();
                    }
                })
                .setNegativeButton("\u53d6\u6d88", null)
                .show();
    }

    private void openGroupUpdate() {
        final String url = TELEGRAM_GROUP;
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("telegram_group", url));
            toast("Telegram 链接已复制：" + url);
        } catch (Throwable ignored) { }
        try {
            Intent tg = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            tg.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(tg);
            return;
        } catch (Throwable ignored) { }
        new AlertDialog.Builder(this)
                .setTitle("Telegram 反馈群")
                .setMessage("请打开浏览器访问：\n" + url)
                .setPositiveButton("知道了", null)
                .show();
    }

    private void showUpdateError(String msg) {
        new AlertDialog.Builder(this)
                .setTitle("\u68c0\u67e5\u66f4\u65b0\u5931\u8d25")
                .setMessage(msg + "\n\n\u6ca1\u6709\u79d1\u5b66\u4e0a\u7f51\u65f6\uff0c"
                        + "可以改用 Telegram 群更新。")
                .setPositiveButton("Telegram \u7fa4\u66f4\u65b0", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        openGroupUpdate();
                    }
                })
                .setNegativeButton("\u77e5\u9053\u4e86", null)
                .show();
    }

    private void checkForUpdate() {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("\u6b63\u5728\u68c0\u67e5\u66f4\u65b0...");
        pd.setCancelable(false);
        pd.show();
        UpdateManager.check(this, new UpdateManager.Listener() {
            public void onChecking() { }
            public void onNoUpdate(String latest) {
                pd.dismiss();

                toast("\u5df2\u662f\u6700\u65b0\u7248\u672c v" + latest);
            }
            public void onUpdate(final UpdateManager.Release r) {
                pd.dismiss();
                showUpdateDialog(r);
            }
            public void onError(String msg) {
                pd.dismiss();
                showUpdateError(msg);
            }
            public void onProgress(int percent, long done, long total) { }
            public void onDownloaded(File file) { }
        });
    }

    private void showUpdateDialog(final UpdateManager.Release r) {
        String notes = r.notes == null ? "" : r.notes.trim();
        if (notes.length() > 2000) notes = notes.substring(0, 2000) + "...";
        String msg = notes.isEmpty()
                ? "\u662f\u5426\u4e0b\u8f7d\u5e76\u5b89\u88c5\uff1f"
                : notes + "\n\n\u662f\u5426\u4e0b\u8f7d\u5e76\u5b89\u88c5\uff1f";
        new AlertDialog.Builder(this)
                .setTitle("\u53d1\u73b0\u65b0\u7248\u672c v" + r.version)
                .setMessage(msg)
                .setPositiveButton("\u4e0b\u8f7d\u66f4\u65b0",
                        new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                downloadUpdate(r);
                            }
                        })
                .setNegativeButton("\u53d6\u6d88", null)
                .show();
    }

    private void downloadUpdate(final UpdateManager.Release r) {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle("\u6b63\u5728\u4e0b\u8f7d\u66f4\u65b0");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();
        UpdateManager.download(this, r, new UpdateManager.Listener() {
            public void onChecking() { }
            public void onNoUpdate(String latest) { }
            public void onUpdate(UpdateManager.Release release) { }
            public void onProgress(int percent, long done, long total) {
                if (percent >= 0) pd.setProgress(percent);
            }
            public void onDownloaded(File file) {
                pd.dismiss();
                UpdateManager.install(SettingsActivity.this, file);
            }
            public void onError(String msg) {
                pd.dismiss();
                toast("\u4e0b\u8f7d\u5931\u8d25: " + msg);
            }
        });
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------------- 逻辑 ----------------

    // ---------------- 自动刷新 ----------------
    private long lastStatsMod = -1, lastWxStatsMod = -1;
    private boolean autoRefreshOn = false;

    private final Runnable autoRefresh = new Runnable() {
        public void run() {
            if (!autoRefreshOn) return;
            try {
                File stats = new File("/sdcard/Android/media/tv.danmaku.bili/bili_stats.conf");
                File wxStats = new File("/sdcard/Android/media/com.tencent.mm/bili_wx_stats.conf");
                boolean needStats = false;
                if (stats.exists()) {
                    long md = stats.lastModified();
                    if (md != lastStatsMod) { lastStatsMod = md; needStats = true; }
                }
                if (wxStats.exists()) {
                    long md = wxStats.lastModified();
                    if (md != lastWxStatsMod) { lastWxStatsMod = md; needStats = true; }
                }
                if (needStats) { refreshStats(); checkHeartbeat(); }
            } catch (Throwable ignored) {
            }
            uiHandler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        checkAllFilesPermission();
        autoRefreshOn = true;
        uiHandler.postDelayed(autoRefresh, 1500);
    }

    private boolean hasAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void checkAllFilesPermission() {
        if (hasAllFilesPermission() || permissionDialogShowing) return;
        permissionDialogShowing = true;
        new AlertDialog.Builder(this)
                .setTitle("\u9700\u8981\u6240\u6709\u6587\u4ef6\u8bbf\u95ee\u6743\u9650")
                .setMessage("\u6a21\u5757\u72b6\u6001\u3001\u65e5\u5fd7\u8bfb\u53d6\u548c\u8bbe\u7f6e\u4fdd\u5b58\u9700\u8981\u201c\u6240\u6709\u6587\u4ef6\u8bbf\u95ee\u6743\u9650\u201d\u3002\n\n\u8bf7\u6388\u6743\u540e\u518d\u4f7f\u7528\u3002")
                .setCancelable(false)
                .setPositiveButton("\u53bb\u6388\u6743", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        permissionDialogShowing = false;
                        if (Build.VERSION.SDK_INT >= 30) {
                            try {
                                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:" + getPackageName())));
                            } catch (Throwable t) {
                                try {
                                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:" + getPackageName())));
                                } catch (Throwable ignored) { }
                            }
                        } else {
                            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1001);
                        }
                    }
                })
                .setNegativeButton("\u9000\u51fa", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        permissionDialogShowing = false;
                        finish();
                    }
                })
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1001) checkAllFilesPermission();
    }

    @Override
    protected void onPause() {
        super.onPause();
        autoRefreshOn = false;
        uiHandler.removeCallbacks(autoRefresh);
    }

    private void loadConf() {
        // 优先读设备上真正生效的配置（media 目录），避免界面显示与实际不一致
        try {
            File eff = new File("/sdcard/Android/media/tv.danmaku.bili/bili_unlockad.conf");
            if (eff.exists() && eff.canRead()) {
                StringBuilder sb = new StringBuilder();
                BufferedReader br = new BufferedReader(new java.io.FileReader(eff));
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
                br.close();
                if (sb.length() > 0) {
                    applyConf(sb.toString());
                    checkHeartbeat();
                    refreshStats();
                    return;
                }
            }
        } catch (Throwable ignored) {
        }

        String saved = "";
        try {
            saved = getSharedPreferences(ConfigProvider.PREF_FILE, 0)
                    .getString(ConfigProvider.KEY, "");
        } catch (Throwable ignored) { }

        if (saved != null && !saved.trim().isEmpty()) {
            applyConf(saved);
            checkHeartbeat();
        } else {
            setStatus(false, "等待配置", "拨动任意开关即可自动保存");
        }
        refreshStats();
    }

    private void refreshStats() {
        // ① 读 B站 media 目录里的统计文件（模块有"所有文件访问"权限即可，不需要 root）
        int splash = 0, reward = 0, game = 0, total = 0, wxReward = 0;
        try {
            File sf = new File("/sdcard/Android/media/tv.danmaku.bili/bili_stats.conf");
            if (sf.exists()) {
                BufferedReader br = new BufferedReader(new java.io.FileReader(sf));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String k = line.substring(0, eq).trim();
                    int v;
                    try { v = Integer.parseInt(line.substring(eq + 1).trim()); } catch (Throwable t) { continue; }
                    if (k.equals("splash")) splash = v;
                    else if (k.equals("reward")) reward = v;
                    else if (k.equals("game")) game = v;
                    else if (k.equals("total")) total = v;
                }
                br.close();
                if (total == 0) total = splash + reward + game;
            }
        } catch (Throwable ignored) {
        }
        // ①.5 微信小程序的激励广告跳过也计入
        try {
            File wf = new File("/sdcard/Android/media/com.tencent.mm/bili_wx_stats.conf");
            if (wf.exists()) {
                BufferedReader br = new BufferedReader(new java.io.FileReader(wf));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("reward=")) {
                        try { wxReward = Integer.parseInt(line.substring(7).trim()); } catch (Throwable t) { }
                    }
                }
                br.close();
            }
        } catch (Throwable ignored) {
        }
        total += wxReward;
        reward += wxReward;
        if (total == 0) {
            try {
                android.content.SharedPreferences sp = getSharedPreferences(ConfigProvider.PREF_FILE, 0);
                splash = sp.getInt("stat_splash", splash);
                reward = sp.getInt("stat_reward", reward);
                game = sp.getInt("stat_game", game);
                total = sp.getInt("stat_total", splash + reward + game);
            } catch (Throwable ignored) {
            }
        }

        if (total > 0) {
            final int t = total, sp2 = splash, rw = reward, gm = game, wx = wxReward;
            if (tvStatHit != null) tvStatHit.setText(String.valueOf(t));
            if (tvStatDetail != null) {
                tvStatDetail.setText("开屏 " + sp2 + " · 激励 " + rw + " · 小游戏 " + gm
                        + (wx > 0 ? " · 微信 " + wx : ""));
            }
            return;
        }

        // ② 没有统计时，退回读日志（需要 root）
        new Thread(new Runnable() {
            public void run() {
                final int hits = countHits();
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (tvStatHit != null) tvStatHit.setText(hits <= 0 ? "—" : String.valueOf(hits));
                        if (tvStatDetail != null && hits <= 0) {
                            tvStatDetail.setText("暂无数据（拦截一次广告后自动统计）");
                        }
                    }
                });
            }
        }).start();
    }

    /** 统计日志里 hook 命中次数（需 root；失败返回 -1） */
    private int countHits() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "grep -c -E 'onAdDontReward|isEnded=true|splash cache' /data/data/tv.danmaku.bili/files/bili_unlockad.log"});
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            br.close();
            p.waitFor();
            return line == null ? -1 : Integer.parseInt(line.trim());
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 根据激进模式开关刷新提示 */
    private void updateModeHint(boolean aggressive) {
        if (tvModeHint == null) return;
        if (aggressive) {
            tvModeHint.setTextColor(0xFFE07000);
            tvModeHint.setText("当前：全自动模式（仅 B站）—— 广告不播直接发奖，可能触发 B站 风控");
        } else {
            tvModeHint.setTextColor(0xFF34A853);
            tvModeHint.setText("当前：保守模式 —— 广告需手动退出，退出后照样发奖（更安全）");
        }
    }

    private void setStatus(boolean ok, String title, String desc) {
        root_status(ok);
        tvStatusTitle.setText(title);
        tvStatusDesc.setText(desc);
        tvStatusIcon.setText(ok ? "✓" : "!");
        tvStatusIcon.setBackground(circle(ok ? OK : BAD));
        statusCard.setBackground(roundRect(ok ? 0xFFE7F8EC : 0xFFFFE5E5, dp(22)));
    }

    private void root_status(boolean ok) { rootOk = ok; }

    private void applyConf(String content) {
        loading = true;
        try {
            applyConfInner(content);
        } finally {
            loading = false;
        }
    }

    private void applyConfInner(String content) {
        boolean splash = !content.contains("splash_skip=0");
        boolean agg = content.contains("auto_reward=1");
        boolean close = content.contains("auto_close=1");
        boolean logOn = !content.contains("log_file=0");
        int delay = 2000;
        for (String line : content.split("\n")) {
            if (line.startsWith("delay_ms=")) {
                try { delay = Integer.parseInt(line.substring(9).trim()); }
                catch (Throwable ignored) { }
            }
        }
        swSplash.setChecked(splash);
        swAggressive.setChecked(agg);
        updateModeHint(agg);

        swLog.setChecked(logOn);
        sbDelay.setProgress(Math.max(0, Math.min(16, delay / 100)));
        tvDelay.setText("当前 " + delay + " ms");
    }

    private String buildConf() {
        return "# B站跳广告奖励 配置（由设置界面生成）\n"
                + "splash_skip=" + (swSplash.isChecked() ? "1" : "0") + "\n"
                + "auto_reward=" + (swAggressive.isChecked() ? "1" : "0") + "\n"
                + "auto_close=" + (swAggressive.isChecked() ? "1" : "0") + "\n"
                + "delay_ms=" + (sbDelay.getProgress() * 100) + "\n"
                + "log_file=" + (swLog.isChecked() ? "1" : "0") + "\n";
    }

    /** 读心跳文件，判断模块是否真的在运行（同时检测 B站 + 微信 + 抖音） */
    private void checkHeartbeat() {
        String[] bili = readHeartbeat("/sdcard/Android/media/tv.danmaku.bili/bili_unlockad_heartbeat.conf");
        String[] wx = readHeartbeat("/sdcard/Android/media/com.tencent.mm/bili_unlockad_wx_heartbeat.conf");
        String[] dy = readHeartbeat("/sdcard/Android/media/com.ss.android.ugc.aweme/bili_unlockad_dy_heartbeat.conf");
        long biliTs = parseTs(bili);
        long wxTs = parseTs(wx);
        long dyTs = parseTs(dy);
        long now = System.currentTimeMillis();

        if (biliTs > 0 && (now - biliTs) <= 5 * 60000L) {
            setStatus(true, "已生效 · B站",
                    "模块运行中 · " + modeText(bili[1]) + " · 更新于 " + ago(biliTs));
            return;
        }
        if (wxTs > 0 && (now - wxTs) <= 5 * 60000L) {
            setStatus(true, "已生效 · 微信小程序",
                    "模块运行中 · " + modeText(wx[1]) + " · 更新于 " + ago(wxTs));
            return;
        }
        if (dyTs > 0 && (now - dyTs) <= 5 * 60000L) {
            setStatus(true, "已生效 · 抖音小游戏",
                    "模块运行中 · " + modeText(dy[1]) + " · 更新于 " + ago(dyTs));
            return;
        }

        if (biliTs > 0 || wxTs > 0 || dyTs > 0) {
            long latest = Math.max(biliTs, Math.max(wxTs, dyTs));
            setStatus(false, "模块未运行",
                    "上次心跳 " + ago(latest) + " —— 重新打开 B站 / 微信小程序 / 抖音小游戏 即可恢复");
        } else {
            setStatus(false, "还没检测到运行",
                    "打开一次 B站、微信小程序 或抖音小游戏 即可自动检测；若都打开过仍是这样，重启手机一次");
        }
    }

    private String[] readHeartbeat(String path) {
        try {
            File f = new File(path);
            if (!f.exists()) return new String[]{null, null};
            String ts = null, mode = "";
            BufferedReader br = new BufferedReader(new java.io.FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if (k.equals("ts")) ts = v;
                else if (k.equals("mode")) mode = v;
            }
            br.close();
            return new String[]{ts, mode};
        } catch (Throwable t) {
            return new String[]{null, null};
        }
    }

    private long parseTs(String[] hb) {
        try {
            return (hb != null && hb[0] != null) ? Long.parseLong(hb[0]) : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    private String modeText(String mode) {
        if ("aggressive".equals(mode)) return "全自动";
        if ("generic".equals(mode)) return "通用";
        return "保守";
    }

    private String ago(long ts) {
        long min = (System.currentTimeMillis() - ts) / 60000L;
        return min <= 0 ? "刚刚" : (min + " 分钟前");
    }

    /** 重新读取设备上的配置并刷新界面（配置被外部改动时用） */
    private void reloadUi() {
        loadConf();
        checkHeartbeat();
        refreshStats();
        uiHandler.postDelayed(new Runnable() {
            public void run() {
                toast("已刷新：配置与拦截统计已重新读取");
            }
        }, 300);
    }

    /** 开关变化后 400ms 自动保存 */
    private void scheduleAutoSave() {
        if (loading) return;
        uiHandler.removeCallbacks(autoSaveTask);
        uiHandler.postDelayed(autoSaveTask, 400);
    }

    private void saveConf() {
        doSave(false);
    }

    private void doSave(final boolean quiet) {
        final String text = buildConf();
        try {
            getSharedPreferences(ConfigProvider.PREF_FILE, 0).edit()
                    .putString(ConfigProvider.KEY, text).apply();
        } catch (Throwable ignored) { }

        // 关键：写进 B站 自己的外部目录（B站 进程能直接读，不需要 root）
        final boolean wroteBili = writeBiliConf(text);
        // 微信小程序进程读不到 B站 media 目录（跨应用隔离），必须单独写微信目录
        final boolean wroteWx = writeWxConf(text);
        if (!wroteBili) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    setStatus(false, "已保存，但还没生效",
                            "需要授予「所有文件访问权限」，模块才能把配置交给 B站");
                    showAllFilesDialog();
                }
            });
        }

        // 顺便尝试写入 /data/local/tmp（有 root 时生效，没有也不影响）
        try {
            File f = new File(getCacheDir(), "bili_unlockad.conf");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(text.getBytes("UTF-8"));
            fo.close();
            Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "cp " + f.getAbsolutePath() + " " + CONF + " && chmod 644 " + CONF});
        } catch (Throwable ignored) { }

        if (wroteBili) {
            setStatus(true, quiet ? "已自动保存" : "已保存",
                    "已实时生效（B站 开着时 2 秒内自动应用）");
        }
        if (!quiet) toast("已保存");
        refreshStats();
    }

    /** 直接写进 B站 的外部目录（需要「所有文件访问权限」） */
    private boolean writeBiliConf(String text) {
        FileOutputStream fo = null;
        try {
            File dir = new File(BILI_EXT_DIR);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(BILI_EXT_CONF);
            fo = new FileOutputStream(f);
            fo.write(text.getBytes("UTF-8"));
            fo.close();
            fo = null;
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (fo != null) try { fo.close(); } catch (Throwable ignored) { }
        }
    }

    /** 写进微信 media 目录（微信 appbrand 进程读不到 B站 目录，必须单独写） */
    private boolean writeWxConf(String text) {
        FileOutputStream fo = null;
        try {
            File dir = new File("/sdcard/Android/media/com.tencent.mm");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "bili_unlockad.conf");
            fo = new FileOutputStream(f);
            fo.write(text.getBytes("UTF-8"));
            fo.close();
            fo = null;
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (fo != null) try { fo.close(); } catch (Throwable ignored) { }
        }
    }

    private void showAllFilesDialog() {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("需要「所有文件访问权限」")
                    .setMessage("模块要把配置写到 B站 的目录里，B站 才能读到。\n\n"
                            + "点「去授权」→ 找到本应用 → 打开「允许管理所有文件」→ 回来再点一次保存。\n\n"
                            + "（这是 Android 11 之后跨应用传配置的唯一免 root 方式）")
                    .setPositiveButton("去授权", new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface d, int w) {
                            try {
                                Intent i = new Intent(
                                        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        android.net.Uri.parse("package:" + getPackageName()));
                                startActivity(i);
                            } catch (Throwable t) {
                                try {
                                    startActivity(new Intent(
                                            android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                                } catch (Throwable t2) {
                                    toast("请到系统设置 → 应用 → 本应用 → 权限 里手动开启");
                                }
                            }
                        }
                    })
                    .setNegativeButton("稍后", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    private void showHelp() {
        new AlertDialog.Builder(this)
                .setTitle("使用说明 · v" + appVersionName())
                .setMessage("【安装】\n"
                        + "1. LSPosed 里启用本模块，作用域勾「哔哩哔哩」「微信」「抖音」\n"
                        + "2. 重启手机（或软重启 zygote）\n"
                        + "3. 首次保存配置/查看日志时，给「所有文件访问权限」\n\n"
                        + "【日常使用】\n"
                        + "· 改设置：拨动开关自动保存，目标应用重开即可生效\n"
                        + "· 换模块版本/改作用域：完整重启手机一次\n"
                        + "· 状态卡显示「模块未生效」时，按提示强制结束微信/B站或完整重启\n"
                        + "· 微信风控较严格：点开激励视频后建议等 3~5 秒再关闭，较稳\n\n"
                        + "【支持场景】\n"
                        + "· B站：开屏 / 激励 / 小游戏 / 短剧 / 小说\n"
                        + "· 微信小程序/小游戏：开屏 / 激励视频 / 试玩\n"
                        + "· 抖音小游戏：激励视频 / 原生 / Lynx 奖励广告\n"
                        + "· 微信视频广告：手动关闭后照发奖励\n\n"
                        + "【不生效怎么办】\n"
                        + "1. 只启用本模块，作用域勾哔哩哔哩 + 微信 + 抖音\n"
                        + "2. 点设置页「结束微信所有后台进程」强停微信，或完整重启手机\n"
                        + "3. 仍不生效：更新微信到官方最新版，"
                        + "覆盖安装（保留聊天记录）后再重启手机\n"
                        + "4. 还不行：导出日志，加入 Telegram 反馈群 " + TELEGRAM_GROUP + "\n\n"
                        + "【两种模式】\n"
                        + "· 全自动（激进，仅 B站）：更省事，可能触发风控\n"
                        + "· 保守：广告手动退出，也会照常发奖\n"
                        + "· 微信 / 抖音使用各自固定逻辑，不受此开关影响\n\n"
                        + "作者：玩了个机儿（酷安同名）\n"
                        + "GitHub：github.com/alei2020/BiliAdSkip\n"
                        + "问题反馈 Telegram 群：" + TELEGRAM_GROUP)
                .setPositiveButton("知道了", null)
                .show();
    }
}
