package com.mmjang.ankihelper.util;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 从 GitHub 拉取最新 release，判断是否有新版本，并返回下载页地址。
 */
public class VersionChecker {

    private static final String LATEST_RELEASE_URL =
            "https://api.github.com/repos/huhuswei/ankihelper-plus/releases/latest";

    public interface Callback {
        void onNewVersion(String latestVersion, String downloadUrl);

        void onNoUpdate();

        void onError();
    }

    public static void checkLatest(final Callback cb) {
        new Thread(() -> {
            final Handler handler = new Handler(Looper.getMainLooper());
            try {
                OkHttpClient client = new OkHttpClient();
                Request request = new Request.Builder().url(LATEST_RELEASE_URL).build();
                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful() || response.body() == null) {
                        handler.post(() -> cb.onError());
                        return;
                    }
                    String json = response.body().string();
                    JSONObject obj = new JSONObject(json);
                    String tag = obj.optString("tag_name", "");
                    String htmlUrl = obj.optString("html_url", "");
                    if (tag.isEmpty() || htmlUrl.isEmpty()) {
                        handler.post(() -> cb.onError());
                        return;
                    }
                    String latest = tag.replaceFirst("^[vV]", "");
                    handler.post(() -> cb.onNewVersion(latest, htmlUrl));
                }
            } catch (Exception e) {
                handler.post(() -> cb.onError());
            }
        }).start();
    }

    /** 版本号比较：v1 大于 v2 返回正数，相等返回 0，小于返回负数。 */
    public static int compareVersions(String v1, String v2) {
        String[] a = v1.split("\\.");
        String[] b = v2.split("\\.");
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int x = i < a.length ? safeInt(a[i]) : 0;
            int y = i < b.length ? safeInt(b[i]) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    private static int safeInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
