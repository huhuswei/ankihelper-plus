package com.mmjang.ankihelper.util;

import android.content.Context;
import android.os.Environment;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 安装内置 Anki 卡片模板依赖的本地媒体文件。
 *
 * <p>卡片模板只引用 {@code collection.media} 下的 {@code _xxx.js} 文件，不再直接访问 CDN，
 * 因此 AnkiDroid 打开卡片时不需要联网。应用启动、获得存储权限或更新默认模板时会调用这里：
 * 如果 AnkiDroid 媒体目录中缺少文件，优先从 APK assets 复制；只有 assets 中也没有可用文件时，
 * 才自动从 CDN 下载。文件名以 {@code _} 开头，避免被 Anki 的“检查媒体”当作未使用文件删除。</p>
 */
public final class AnkiCardMedia {

    private static final String TAG = "AnkiCardMedia";
    private static final int BUFFER_SIZE = 8 * 1024;
    private static final String TEMP_SUFFIX = ".part";

    /**
     * APK 内置资源 + AnkiDroid 媒体文件名 + 远程兜底地址。
     * minBytes 用于识别下载中断或历史遗留的空文件。
     */
    private static final MediaFile[] CARD_MEDIA = new MediaFile[]{
            new MediaFile(
                    "_jquery.min.js",
                    "jquery.min.js",
                    50_000,
                    "https://cdn.jsdelivr.net/npm/jquery@3.7.1/dist/jquery.min.js",
                    "https://cdnjs.cloudflare.com/ajax/libs/jquery/3.7.1/jquery.min.js",
                    "https://unpkg.com/jquery@3.7.1/dist/jquery.min.js"),
            new MediaFile(
                    "_jquery.touchSwipe.min.js",
                    "jquery.touchSwipe.min.js",
                    4_000,
                    "https://cdn.jsdelivr.net/npm/jquery-touchswipe@1.6.19/jquery.touchSwipe.min.js",
                    "https://cdnjs.cloudflare.com/ajax/libs/jquery.touchswipe/1.6.19/jquery.touchSwipe.min.js",
                    "https://unpkg.com/jquery-touchswipe@1.6.19/jquery.touchSwipe.min.js"),
            new MediaFile(
                    "_marked.min.js",
                    "marked.min.js",
                    10_000,
                    "https://cdn.jsdelivr.net/npm/marked@4.3.0/marked.min.js",
                    "https://cdnjs.cloudflare.com/ajax/libs/marked/4.3.0/marked.min.js",
                    "https://unpkg.com/marked@4.3.0/marked.min.js")
    };

    private static final Object INSTALL_LOCK = new Object();
    private static final Object FILE_LOCK = new Object();
    private static boolean sInstalling = false;
    private static boolean sInstallAgain = false;

    private AnkiCardMedia() {
    }

    /**
     * 在后台安装/修复模板资源。多次调用会合并，正在安装时再次调用会追加一轮检查。
     */
    public static void ensureInstalledAsync(Context context) {
        if (context == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        synchronized (INSTALL_LOCK) {
            if (sInstalling) {
                sInstallAgain = true;
                return;
            }
            sInstalling = true;
        }

        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    ensureInstalled(appContext);
                    synchronized (INSTALL_LOCK) {
                        if (!sInstallAgain) {
                            sInstalling = false;
                            return;
                        }
                        sInstallAgain = false;
                    }
                }
            }
        }, "anki-card-media");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * 同步安装/修复模板资源。调用方应避免在主线程频繁调用；正常只需复制几个小文件。
     *
     * @return 所有模板资源均已就绪时返回 true
     */
    public static boolean ensureInstalled(Context context) {
        if (context == null) {
            return false;
        }
        File mediaDir = getMediaDir(context);
        if (!mediaDir.isDirectory() && !mediaDir.mkdirs()) {
            Trace.e(TAG, "Cannot create AnkiDroid media directory: " + mediaDir.getAbsolutePath());
            return false;
        }

        synchronized (FILE_LOCK) {
            boolean allReady = true;
            for (MediaFile mediaFile : CARD_MEDIA) {
                try {
                    if (!ensureFile(context, mediaDir, mediaFile)) {
                        allReady = false;
                    }
                } catch (RuntimeException e) {
                    Trace.e(TAG, "Install " + mediaFile.mediaName + " failed: " + e.getMessage());
                    allReady = false;
                }
            }
            return allReady;
        }
    }

    /**
     * 返回 AnkiDroid 的 collection.media 目录。优先使用用户在设置中选择的目录。
     */
    public static File getMediaDir(Context context) {
        String dir = null;
        try {
            Settings settings = Settings.getInstance(context);
            if (settings != null) {
                dir = settings.getAnkiDroidDir();
            }
        } catch (Exception e) {
            Trace.e(TAG, "Read AnkiDroid media directory failed: " + e.getMessage());
        }

        File mediaDir;
        if (dir != null && !dir.trim().isEmpty()) {
            mediaDir = new File(dir);
        } else {
            mediaDir = new File(Environment.getExternalStorageDirectory(),
                    Constant.ANKIDROID + File.separator + Constant.ANKIDROID_MEDIA_DIRECTORY);
        }
        return mediaDir;
    }

    private static boolean ensureFile(Context context, File mediaDir, MediaFile mediaFile) {
        File dest = new File(mediaDir, mediaFile.mediaName);
        if (isUsable(dest, mediaFile.minBytes)) {
            return true;
        }

        // 清理上次中断留下的残缺文件，避免它一直阻止重新安装。
        if (dest.exists() && !dest.delete()) {
            Trace.e(TAG, "Cannot delete broken media file: " + dest.getAbsolutePath());
            return false;
        }

        CopyResult copyResult = copyFromAssets(context, mediaFile, dest);
        if (copyResult == CopyResult.COPIED) {
            Trace.i(TAG, "Installed " + mediaFile.mediaName + " from assets");
            return true;
        }
        // 只有 assets 中确实没有可用文件时才联网兜底。
        // 如果是目录不可写（例如还没授予存储权限），下载同样会失败，没必要发起请求。
        if (copyResult == CopyResult.ASSET_MISSING && download(mediaFile, dest)) {
            Trace.i(TAG, "Downloaded " + mediaFile.mediaName + " to " + dest.getAbsolutePath());
            return true;
        }
        Trace.e(TAG, "Failed to install " + mediaFile.mediaName);
        return false;
    }

    private static CopyResult copyFromAssets(Context context, MediaFile mediaFile, File dest) {
        File temp = new File(dest.getParentFile(), dest.getName() + TEMP_SUFFIX);
        InputStream in;
        try {
            in = context.getAssets().open(mediaFile.assetName);
        } catch (IOException e) {
            Trace.e(TAG, "Asset not found: " + mediaFile.assetName);
            return CopyResult.ASSET_MISSING;
        }

        try {
            try (OutputStream out = new FileOutputStream(temp)) {
                copy(in, out);
            }
            if (!isUsable(temp, mediaFile.minBytes)) {
                temp.delete();
                return CopyResult.ASSET_MISSING;
            }
            return replaceFile(temp, dest, mediaFile.minBytes)
                    ? CopyResult.COPIED : CopyResult.WRITE_FAILED;
        } catch (IOException e) {
            Trace.e(TAG, "Copy asset " + mediaFile.assetName + " failed: " + e.getMessage());
            temp.delete();
            return CopyResult.WRITE_FAILED;
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static boolean download(MediaFile mediaFile, File dest) {
        File temp = new File(dest.getParentFile(), dest.getName() + TEMP_SUFFIX);
        OkHttpClient client = MyApplication.getOkHttpClient();
        for (String remoteUrl : mediaFile.remoteUrls) {
            try {
                Request request = new Request.Builder()
                        .url(remoteUrl)
                        .header("User-Agent", Constant.UA)
                        .build();
                try (Response response = client.newCall(request).execute()) {
                    ResponseBody body = response.body();
                    if (!response.isSuccessful() || body == null) {
                        Trace.e(TAG, "Download " + remoteUrl + " failed: HTTP " + response.code());
                        continue;
                    }
                    try (InputStream in = body.byteStream();
                         OutputStream out = new FileOutputStream(temp)) {
                        copy(in, out);
                    }
                }
                if (!isUsable(temp, mediaFile.minBytes)) {
                    temp.delete();
                    continue;
                }
                return replaceFile(temp, dest, mediaFile.minBytes);
            } catch (Exception e) {
                Trace.e(TAG, "Download " + remoteUrl + " failed: " + e.getMessage());
                temp.delete();
            }
        }
        return false;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int length;
        while ((length = in.read(buffer)) != -1) {
            out.write(buffer, 0, length);
        }
        out.flush();
    }

    private static boolean replaceFile(File source, File dest, long minBytes) {
        if (dest.exists() && !dest.delete()) {
            Trace.e(TAG, "Cannot replace media file: " + dest.getAbsolutePath());
            source.delete();
            return false;
        }
        if (source.renameTo(dest)) {
            return true;
        }

        // renameTo 在极少数文件系统上会失败，退化为普通复制。
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            copy(in, out);
            if (isUsable(dest, minBytes)) {
                return true;
            }
            dest.delete();
            return false;
        } catch (IOException e) {
            Trace.e(TAG, "Replace media file " + dest.getAbsolutePath() + " failed: " + e.getMessage());
            dest.delete();
            return false;
        } finally {
            source.delete();
        }
    }

    private static boolean isUsable(File file, long minBytes) {
        return file != null && file.isFile() && file.canRead() && file.length() >= minBytes;
    }

    private enum CopyResult {
        COPIED,
        ASSET_MISSING,
        WRITE_FAILED
    }

    private static final class MediaFile {
        final String mediaName;
        final String assetName;
        final long minBytes;
        final String[] remoteUrls;

        MediaFile(String mediaName, String assetName, long minBytes, String... remoteUrls) {
            this.mediaName = mediaName;
            this.assetName = assetName;
            this.minBytes = minBytes;
            this.remoteUrls = remoteUrls;
        }
    }
}
