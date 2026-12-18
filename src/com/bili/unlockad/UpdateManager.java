package com.bili.unlockad;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Manual GitHub release check + in-app APK download/install. */
public final class UpdateManager {

    public interface Listener {
        void onChecking();
        void onNoUpdate(String latestVersion);
        void onUpdate(Release release);
        void onProgress(int percent, long done, long total);
        void onDownloaded(File file);
        void onError(String message);
    }

    public static final class Release {
        public String version;
        public String tag;
        public String notes;
        public String apkUrl;
    }

    private static final String[] REPOS = {
            "Xposed-Modules-Repo/io.github.alei2020.biliadskip",
            "alei2020/BiliAdSkip"
    };

    private UpdateManager() { }

    public static void check(final Activity activity, final Listener listener) {
        listener.onChecking();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String current = currentVersion(activity);
                    Release latest = null;
                    Exception lastError = null;
                    for (String repo : REPOS) {
                        try {
                            final Release r = fetchLatest(repo);
                            if (r != null) {
                                latest = r;
                                break;
                            }
                        } catch (Exception e) {
                            lastError = e;
                        }
                    }
                    if (latest == null) {
                        final String msg = lastError == null ? "network unavailable" : lastError.getMessage();
                        post(activity, new Runnable() {
                            @Override public void run() { listener.onError(msg); }
                        });
                        return;
                    }
                    final Release found = latest;
                    if (compareVersion(found.version, current) <= 0) {
                        post(activity, new Runnable() {
                            @Override public void run() { listener.onNoUpdate(current); }
                        });
                    } else {
                        post(activity, new Runnable() {
                            @Override public void run() { listener.onUpdate(found); }
                        });
                    }
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    post(activity, new Runnable() {
                        @Override public void run() { listener.onError(msg); }
                    });
                }
            }
        }, "BiliAdSkip-update-check").start();
    }

    public static void download(final Activity activity, final Release release, final Listener listener) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                File tmp = new File(activity.getCacheDir(), UpdateProvider.FILE_NAME + ".part");
                File out = UpdateProvider.updateFile(activity);
                InputStream in = null;
                FileOutputStream fos = null;
                try {
                    HttpURLConnection conn = open(release.apkUrl);
                    long total = conn.getContentLengthLong();
                    in = conn.getInputStream();
                    fos = new FileOutputStream(tmp);
                    byte[] buf = new byte[16384];
                    long done = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        done += n;
                        final int percent = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
                        final long d = done;
                        final long t = total;
                        post(activity, new Runnable() {
                            @Override public void run() { listener.onProgress(percent, d, t); }
                        });
                    }
                    fos.flush();
                    fos.close();
                    fos = null;
                    in.close();
                    in = null;
                    conn.disconnect();
                    if (out.exists()) out.delete();
                    if (!tmp.renameTo(out)) throw new Exception("cannot save update package");
                    final File saved = out;
                    post(activity, new Runnable() {
                        @Override public void run() { listener.onDownloaded(saved); }
                    });
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    post(activity, new Runnable() {
                        @Override public void run() { listener.onError(msg); }
                    });
                } finally {
                    try { if (fos != null) fos.close(); } catch (Exception ignored) { }
                    try { if (in != null) in.close(); } catch (Exception ignored) { }
                    if (tmp.exists()) tmp.delete();
                }
            }
        }, "BiliAdSkip-update-download").start();
    }

    public static void install(Activity activity, File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "\u8bf7\u5148\u5141\u8bb8\u672c\u5e94\u7528\u5b89\u88c5\u672a\u77e5\u5e94\u7528",
                    Toast.LENGTH_LONG).show();
            Intent setting = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            setting.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(setting);
            return;
        }
        Uri uri = Uri.parse("content://" + UpdateProvider.AUTHORITY + "/" + UpdateProvider.FILE_NAME);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(intent);
    }

    private static Release fetchLatest(String repo) throws Exception {
        HttpURLConnection conn = open("https://api.github.com/repos/" + repo + "/releases/latest");
        InputStream in = conn.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        conn.disconnect();
        JSONObject root = new JSONObject(new String(bos.toByteArray(), "UTF-8"));
        Release r = new Release();
        r.tag = root.optString("tag_name", "");
        r.notes = root.optString("body", "");
        String name = root.optString("name", "");
        Matcher m = Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)*)").matcher(r.tag + " " + name);
        if (!m.find()) throw new Exception("release has no version");
        r.version = m.group(1);
        JSONArray assets = root.optJSONArray("assets");
        String fallback = null;
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) continue;
                String an = a.optString("name", "");
                String url = a.optString("browser_download_url", "");
                if (an.endsWith(".apk") && !url.isEmpty()) {
                    if (fallback == null) fallback = url;
                    if ("BiliAdSkip.apk".equals(an)) { fallback = url; break; }
                }
            }
        }
        if (fallback == null) throw new Exception("release has no apk");
        r.apkUrl = fallback;
        return r;
    }

    private static HttpURLConnection open(String address) throws Exception {
        URL url = new URL(address);
        for (int i = 0; i < 6; i++) {
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "BiliAdSkip");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) throw new Exception("redirect without location");
                url = new URL(url, loc);
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new Exception("HTTP " + code);
            }
            return conn;
        }
        throw new Exception("too many redirects");
    }

    private static String currentVersion(Activity activity) {
        try {
            PackageInfo pi = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            return pi.versionName == null ? "0" : pi.versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    private static int compareVersion(String a, String b) {
        String[] x = a == null ? new String[0] : a.split("\\.");
        String[] y = b == null ? new String[0] : b.split("\\.");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xv = parseInt(x, i);
            int yv = parseInt(y, i);
            if (xv != yv) return xv < yv ? -1 : 1;
        }
        return 0;
    }

    private static int parseInt(String[] a, int i) {
        if (a == null || i >= a.length) return 0;
        try { return Integer.parseInt(a[i]); } catch (Exception e) { return 0; }
    }

    private static void post(Activity activity, Runnable r) {
        activity.runOnUiThread(r);
    }
}
