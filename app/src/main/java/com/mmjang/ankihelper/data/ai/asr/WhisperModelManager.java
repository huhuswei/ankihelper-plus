package com.mmjang.ankihelper.data.ai.asr;

import android.content.Context;

import com.liulishuo.filedownloader.BaseDownloadTask;
import com.liulishuo.filedownloader.FileDownloadListener;
import com.liulishuo.filedownloader.FileDownloader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Whisper 模型管理：清单、缺失检查、串行下载（复用 FileDownloader，支持断点续传）。
 * <p>
 * 模型下载到外部私有目录 {@code getExternalFilesDir("whisper_models")}，
 * 该目录也支持手动放入模型文件以绕过下载。
 */
public class WhisperModelManager {

    private static final String MODEL_DIR = "whisper_models";
    private static final String BASE_URL =
            "https://github.com/niedev/RTranslator/releases/download/2.0.0/";

    /** 识别所需模型（Recognizer 实际加载 5 个）。 */
    private static final Model[] MODELS = {
            new Model("Whisper_initializer.onnx", BASE_URL + "Whisper_initializer.onnx", 69),
            new Model("Whisper_encoder.onnx", BASE_URL + "Whisper_encoder.onnx", 88000),
            new Model("Whisper_decoder.onnx", BASE_URL + "Whisper_decoder.onnx", 173000),
            new Model("Whisper_cache_initializer.onnx", BASE_URL + "Whisper_cache_initializer.onnx", 14000),
            new Model("Whisper_detokenizer.onnx", BASE_URL + "Whisper_detokenizer.onnx", 461)
    };

    private static class Model {
        final String name;
        final String url;
        final long sizeKb;

        Model(String name, String url, long sizeKb) {
            this.name = name;
            this.url = url;
            this.sizeKb = sizeKb;
        }
    }

    /** 模型下载进度回调（回调线程不保证在主线程）。 */
    public interface DownloadListener {
        /** 开始下载某个文件。 */
        void onFileStart(String fileName, int index, int totalCount);

        /** 某个文件下载进度。 */
        void onFileProgress(String fileName, int percent, long soFarBytes, long totalBytes);

        /** 某个文件下载完成。 */
        void onFileCompleted(String fileName, int completedCount, int totalCount);

        /** 全部文件下载完成。 */
        void onAllCompleted();

        /** 某个文件下载失败。 */
        void onError(String fileName, Throwable throwable);
    }

    /** 模型目录路径。 */
    public static File getModelDir(Context context) {
        File dir = context.getExternalFilesDir(MODEL_DIR);
        if (dir == null) {
            dir = new File(context.getFilesDir(), MODEL_DIR);
        }
        return dir;
    }

    /** 5 个模型是否全部就绪。 */
    public static boolean areModelsReady(Context context) {
        File dir = getModelDir(context);
        for (Model m : MODELS) {
            File f = new File(dir, m.name);
            if (!f.exists() || f.length() == 0) {
                return false;
            }
        }
        return true;
    }

    /** 返回缺失的模型文件名列表。 */
    public static List<String> missingModels(Context context) {
        List<String> missing = new ArrayList<>();
        File dir = getModelDir(context);
        for (Model m : MODELS) {
            File f = new File(dir, m.name);
            if (!f.exists() || f.length() == 0) {
                missing.add(m.name);
            }
        }
        return missing;
    }

    /** 缺失模型总大小（KB，用于展示）。 */
    public static long missingTotalSizeKb(Context context) {
        long total = 0;
        File dir = getModelDir(context);
        for (Model m : MODELS) {
            File f = new File(dir, m.name);
            if (!f.exists() || f.length() == 0) {
                total += m.sizeKb;
            }
        }
        return total;
    }

    /** 串行下载所有缺失模型。 */
    public static void downloadMissingModels(Context context, DownloadListener listener) {
        final List<String> missing = missingModels(context);
        final int totalCount = missing.size();
        if (totalCount == 0) {
            if (listener != null) {
                listener.onAllCompleted();
            }
            return;
        }
        File dir = getModelDir(context);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        downloadNext(context, missing, 0, totalCount, listener);
    }

    private static void downloadNext(final Context context, final List<String> missing,
                                     final int index, final int totalCount,
                                     final DownloadListener listener) {
        if (index >= totalCount) {
            if (listener != null) {
                listener.onAllCompleted();
            }
            return;
        }
        final String fileName = missing.get(index);
        Model model = findModel(fileName);
        if (model == null) {
            // 未知文件名，跳过
            downloadNext(context, missing, index + 1, totalCount, listener);
            return;
        }
        File dir = getModelDir(context);
        final File target = new File(dir, fileName);

        if (listener != null) {
            listener.onFileStart(fileName, index + 1, totalCount);
        }

        BaseDownloadTask task = FileDownloader.getImpl().create(model.url)
                .setPath(target.getPath(), false)
                .setCallbackProgressTimes(300)
                .setMinIntervalUpdateSpeed(400)
                .setListener(new FileDownloadListener() {
                    @Override
                    protected void pending(BaseDownloadTask task, int soFarBytes, int totalBytes) {
                    }

                    @Override
                    protected void connected(BaseDownloadTask task, String etag, boolean isContinue, int soFarBytes, int totalBytes) {
                    }

                    @Override
                    protected void progress(BaseDownloadTask task, int soFarBytes, int totalBytes) {
                        if (listener != null) {
                            int percent = totalBytes > 0 ? (int) (soFarBytes * 100.0f / totalBytes) : 0;
                            listener.onFileProgress(fileName, percent, soFarBytes, totalBytes);
                        }
                    }

                    @Override
                    protected void blockComplete(BaseDownloadTask task) {
                    }

                    @Override
                    protected void retry(BaseDownloadTask task, Throwable ex, int retryingTimes, int soFarBytes) {
                    }

                    @Override
                    protected void completed(BaseDownloadTask task) {
                        task.reuse();
                        if (listener != null) {
                            listener.onFileCompleted(fileName, index + 1, totalCount);
                        }
                        downloadNext(context, missing, index + 1, totalCount, listener);
                    }

                    @Override
                    protected void paused(BaseDownloadTask task, int soFarBytes, int totalBytes) {
                    }

                    @Override
                    protected void warn(BaseDownloadTask task) {
                    }

                    @Override
                    protected void error(BaseDownloadTask task, Throwable e) {
                        task.reuse();
                        if (listener != null) {
                            listener.onError(fileName, e);
                        }
                    }
                });
        task.start();
    }

    private static Model findModel(String name) {
        for (Model m : MODELS) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        return null;
    }

    /** 删除全部模型文件（重新下载用）。 */
    public static void deleteAllModels(Context context) {
        File dir = getModelDir(context);
        if (!dir.exists()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }
}
