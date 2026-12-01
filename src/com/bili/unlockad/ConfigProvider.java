package com.bili.unlockad;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 只读配置提供者：B站 进程里的 Xposed 钩子通过它读取配置，
 * 这样设置界面不需要 root（写自己的 SharedPreferences 即可）。
 */
public class ConfigProvider extends ContentProvider {

    public static final String AUTHORITY = "io.github.alei2020.biliadskip.config";
    public static final Uri URI = Uri.parse("content://" + AUTHORITY + "/conf");
    public static final String KEY = "conf_text";
    public static final String PREF_FILE = "biliadskip";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        String text = "";
        try {
            SharedPreferences sp = getContext().getSharedPreferences(PREF_FILE, 0);
            text = sp.getString(KEY, "");
        } catch (Throwable ignored) {
        }
        MatrixCursor c = new MatrixCursor(new String[]{"conf"});
        c.addRow(new Object[]{text});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "text/plain";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        // B站 进程里的钩子通过 insert 上报拦截统计（无需 root）
        try {
            if (values != null) {
                SharedPreferences.Editor e = getContext()
                        .getSharedPreferences(PREF_FILE, 0).edit();
                for (String k : values.keySet()) {
                    Integer v = values.getAsInteger(k);
                    if (v != null) e.putInt("stat_" + k, v);
                }
                e.apply();
            }
        } catch (Throwable ignored) {
        }
        return uri;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
