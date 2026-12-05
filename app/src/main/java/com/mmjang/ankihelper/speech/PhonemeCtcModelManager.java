package com.mmjang.ankihelper.speech;

import android.content.Context;
import android.util.Log;

import com.liulishuo.filedownloader.BaseDownloadTask;
import com.liulishuo.filedownloader.FileDownloadListener;
import com.liulishuo.filedownloader.FileDownloader;
import com.mmjang.ankihelper.data.Settings;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 音素打分 CTC 模型管理：按语言维护 CTC 声学模型清单、缺失检查、
 * 串行下载（复用 FileDownloader，支持断点续传），并加载模型文件路径供评分引擎使用。
 * 同一语言可配置多个模型（用 {@link Model#name} 区分目录），由
 * {@link #getSelectedModel} 按用户选择取用。
 * <p>
 * 模型下载到外部私有目录 {@code getExternalFilesDir("phoneme_ctc_models")/<lang>_<name>}，
 * 该目录也支持手动放入模型文件以绕过下载。
 * <p>
 * <b>扩展新模型：</b>只需在 {@link #MODELS} 中追加一个 {@link Model} 条目
 * （给出模型下载地址与词汇表类型），评分引擎即可自动适配，无需改动其它代码。
 * 词汇表（vocab）可为内置类型（如 {@link #VOCAB_CHAR_EN}）或通过
 * {@code vocabUrl} 下载的文本文件（每行一个 token）。
 */
public final class PhonemeCtcModelManager {

    private static final String TAG = "PhonemeCtcModelManager";

    private static final String MODEL_DIR = "phoneme_ctc_models";
    /** 模型文件固定名（目录按语言/模型名区分）。 */
    private static final String MODEL_FILE = "model.onnx";

    /** 内置词汇表类型：英文 wav2vec2 base-960h 字符集（32 tokens，blank=0，空格='|'）。 */
    public static final String VOCAB_CHAR_EN = "char_en";
    /** 词汇表类型：外部 HuggingFace vocab.json（{"token": id}，如中文 wav2vec2）。 */
    public static final String VOCAB_JSON = "json";

    /** 词汇表下载后的文件名（按类型区分：json 或 txt）。 */
    private static String vocabFileName(Model model) {
        return VOCAB_JSON.equals(model.vocabType) ? "vocab.json" : "vocab.txt";
    }

    /** 一个语言的音素打分 CTC 模型信息。 */
    public static final class Model {
        /** 语言代码（ISO 639-1，如 "en"）。 */
        public final String lang;
        /** 目录名（同一语言可有多个模型，用目录区分；默认 "default"）。 */
        public final String name;
        /** 设置页展示名。 */
        public final String displayName;
        /** 模型 onnx 文件下载地址。 */
        public final String url;
        /** 模型文件大小（KB，用于展示待下载大小）。 */
        public final long sizeKb;
        /** 词汇表类型：内置类型标识（如 {@link #VOCAB_CHAR_EN}）或 null（用 vocabUrl 下载）。 */
        public final String vocabType;
        /** 可选词汇表文本文件下载地址（vocabType 为 null 时使用）。 */
        public final String vocabUrl;

        Model(String lang, String name, String displayName, String url, long sizeKb,
              String vocabType, String vocabUrl) {
            this.lang = lang;
            this.name = name;
            this.displayName = displayName;
            this.url = url;
            this.sizeKb = sizeKb;
            this.vocabType = vocabType;
            this.vocabUrl = vocabUrl;
        }
    }

    /** 可选模型列表。新增语言在此追加一个条目即可。 */
    private static final List<Model> MODELS = new ArrayList<>();

    static {
        // 英文：wav2vec2 base-960h 字符级 CTC（用于强制对齐音素打分），int8 量化版约 91MB。
        // 来源：HuggingFace Xenova/wav2vec2-base-960h（facebook/wav2vec2-base-960h 的 ONNX int8 导出），
        // 经 hf-mirror.com 镜像下载（国内可达）。如需手动放置，把 model.onnx 放入
        // getExternalFilesDir("phoneme_ctc_models")/en_default/ 即可。
        MODELS.add(new Model("en", "default",
                "English CTC (wav2vec2 base 960h int8)",
                "https://hf-mirror.com/Xenova/wav2vec2-base-960h/resolve/main/onnx/model_quantized.onnx",
                91L * 1024,
                VOCAB_CHAR_EN, null));

        // 英文（备选）：wav2vec2 Large XLSR-53 英文微调，int8 ONNX 约 303MB，24 层。
        // 来源：HuggingFace Xenova/wav2vec2-large-xlsr-53-english（jonatasgrosman 原版的 ONNX 导出），
        // 经 hf-mirror.com 镜像下载。词表为 33 tokens 全小写字符集（a-z/'/-），需下载 vocab.json；
        // 目录 getExternalFilesDir("phoneme_ctc_models")/en_xlsr/。
        MODELS.add(new Model("en", "xlsr",
                "English XLSR-53 Large (int8)",
                "https://hf-mirror.com/Xenova/wav2vec2-large-xlsr-53-english/resolve/main/onnx/model_quantized.onnx",
                317490718L / 1024,
                VOCAB_JSON,
                "https://hf-mirror.com/Xenova/wav2vec2-large-xlsr-53-english/resolve/main/vocab.json"));

        // 西班牙语：暂时禁用。曾指向 srtipo/wav2vec2-spanish-onnx 的 model.onnx，但其内部含
        // ConvInteger 量化卷积（并非注释所写的纯 FP32），onnxruntime-android 的 CPU EP 不提供
        // ConvInteger 实现，加载必失败（ORT_NOT_IMPLEMENTED）。以后换成不含 ConvInteger 的
        // 西语 wav2vec2 CTC 模型（QDQ int8 或纯 FP32）后，取消下方注释即可恢复；模型文件
        // model.onnx 与 vocab.json 需放在 getExternalFilesDir("phoneme_ctc_models")/es_default/。
        /*
        MODELS.add(new Model("es", "default",
                "Spanish CTC (wav2vec2)",
                "https://hf-mirror.com/srtipo/wav2vec2-spanish-onnx/resolve/main/model.onnx",
                342433945L / 1024,
                VOCAB_JSON,
                "https://hf-mirror.com/srtipo/wav2vec2-spanish-onnx/resolve/main/vocab.json"));
        */

    }

    private static volatile boolean sDownloading;

    private PhonemeCtcModelManager() {
    }

    /** 模型下载/加载进度回调（回调线程不保证在主线程）。 */
    public interface DownloadListener {
        /** 某个文件开始下载（fileName, 当前序号, 总数）。 */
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

    // ---------------- 模型清单 ----------------

    /** 支持的语言代码列表（按 MODELS 出现顺序去重）。 */
    public static List<String> getSupportedLangs() {
        Set<String> langs = new LinkedHashSet<>();
        for (Model m : MODELS) {
            langs.add(m.lang);
        }
        return new ArrayList<>(langs);
    }

    /** 指定语言配置的全部模型（按 {@link #MODELS} 出现顺序）；无则返回空列表。 */
    public static List<Model> getModelsForLang(String lang) {
        List<Model> result = new ArrayList<>();
        for (Model m : MODELS) {
            if (m.lang.equals(lang)) {
                result.add(m);
            }
        }
        return result;
    }

    /**
     * 指定语言当前实际使用的模型（用户可在卡片菜单切换）。
     * <p>
     * 取用顺序：用户选中的 name 且就绪 → 该语言第一个就绪的 → 该语言第一个。
     * 只要该语言配置了模型就<b>保证非 null</b>，调用方仍按
     * {@code model == null || !isModelReady(context, model)} 判降级即可；
     * 「选中的模型被删掉」时也只会回退到其它就绪模型，不会让整语言失去评分能力。
     */
    public static Model getSelectedModel(Context context, String lang) {
        List<Model> models = getModelsForLang(lang);
        if (models.isEmpty()) {
            return null;
        }
        String name = Settings.getInstance(context).getPhonemeCtcModel(lang);
        for (Model m : models) {
            if (m.name.equals(name) && isModelReady(context, m)) {
                return m;
            }
        }
        for (Model m : models) {
            if (isModelReady(context, m)) {
                return m;
            }
        }
        return models.get(0);
    }

    /** 指定语言已下载就绪的全部模型（卡片菜单只列这些，未下载的不参与选择）。 */
    public static List<Model> getReadyModelsForLang(Context context, String lang) {
        List<Model> result = new ArrayList<>();
        for (Model m : getModelsForLang(lang)) {
            if (isModelReady(context, m)) {
                result.add(m);
            }
        }
        return result;
    }

    /** 该模型是否为用户当前选中的模型（不校验是否就绪）。 */
    public static boolean isSelected(Context context, Model model) {
        return model != null && model.name.equals(
                Settings.getInstance(context).getPhonemeCtcModel(model.lang));
    }

    // ---------------- 路径与就绪检查 ----------------

    /** 模型根目录。 */
    public static File getModelDir(Context context) {
        File dir = context.getExternalFilesDir(MODEL_DIR);
        if (dir == null) {
            dir = new File(context.getFilesDir(), MODEL_DIR);
        }
        return dir;
    }

    /** 指定语言模型的根目录。 */
    public static File getModelRoot(Context context, Model model) {
        return new File(getModelDir(context), model.lang + "_" + model.name);
    }

    /**
     * 指定语言<b>当前实际使用的</b>模型是否就绪（model.onnx 存在且非空）。
     * 与评分入口保持一致：用户选中的模型未下载时会回退到其它就绪模型，此时仍返回 true。
     */
    public static boolean isModelReady(Context context, String lang) {
        Model model = getSelectedModel(context, lang);
        return model != null && isModelReady(context, model);
    }

    /** 指定模型是否就绪。 */
    public static boolean isModelReady(Context context, Model model) {
        File f = modelFile(context, model);
        return f.exists() && f.length() > 0;
    }

    /** 模型 onnx 文件路径。 */
    public static File modelFile(Context context, Model model) {
        return new File(getModelRoot(context, model), MODEL_FILE);
    }

    /** 词汇表文件路径（内置类型时不存在，由 {@link CtcVocab} 内置返回）。 */
    public static File vocabFile(Context context, Model model) {
        return new File(getModelRoot(context, model), vocabFileName(model));
    }

    /** 是否正在下载。 */
    public static boolean isDownloading() {
        return sDownloading;
    }

    // ---------------- 下载 ----------------

    /** 下载指定模型（串行：model.onnx，必要时含 vocab.txt）。 */
    public static void downloadModel(final Context context, final Model model,
                                     final DownloadListener listener) {
        if (isModelReady(context, model)) {
            if (listener != null) {
                listener.onAllCompleted();
            }
            return;
        }
        if (sDownloading) {
            // 其它模型下载进行中：通知调用方，避免 UI 停在「下载中」等待
            if (listener != null) {
                listener.onError(MODEL_FILE, new IllegalStateException("另一模型正在下载"));
            }
            return;
        }
        sDownloading = true;

        // 待下载文件清单：model.onnx +（有 vocabUrl 时）词汇表文件（vocab.json/vocab.txt）
        final String vocabName = vocabFileName(model);
        final List<String> files = new ArrayList<>();
        files.add(MODEL_FILE);
        if (model.vocabUrl != null) {
            files.add(vocabName);
        }
        final int totalCount = files.size();

        File dir = getModelRoot(context, model);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        downloadNext(context, model, files, 0, totalCount, listener);
    }

    private static void downloadNext(final Context context, final Model model,
                                     final List<String> files, final int index,
                                     final int totalCount, final DownloadListener listener) {
        if (index >= totalCount) {
            sDownloading = false;
            if (listener != null) {
                listener.onAllCompleted();
            }
            return;
        }
        final String fileName = files.get(index);
        final String url;
        if (MODEL_FILE.equals(fileName)) {
            url = model.url;
        } else if (vocabFileName(model).equals(fileName)) {
            url = model.vocabUrl;
        } else {
            // 未知文件名，跳过
            downloadNext(context, model, files, index + 1, totalCount, listener);
            return;
        }
        File dir = getModelRoot(context, model);
        final File target = new File(dir, fileName);

        if (listener != null) {
            listener.onFileStart(fileName, index + 1, totalCount);
        }

        BaseDownloadTask task = FileDownloader.getImpl().create(url)
                .setPath(target.getPath(), false)
                .setCallbackProgressTimes(300)
                .setMinIntervalUpdateSpeed(400)
                .setListener(new FileDownloadListener() {
                    @Override
                    protected void pending(BaseDownloadTask task, int soFarBytes, int totalBytes) {
                    }

                    @Override
                    protected void connected(BaseDownloadTask task, String etag,
                                              boolean isContinue, int soFarBytes, int totalBytes) {
                    }

                    @Override
                    protected void progress(BaseDownloadTask task, int soFarBytes, int totalBytes) {
                        if (listener != null) {
                            int percent = totalBytes > 0
                                    ? (int) (soFarBytes * 100.0f / totalBytes) : 0;
                            listener.onFileProgress(fileName, percent, soFarBytes, totalBytes);
                        }
                    }

                    @Override
                    protected void blockComplete(BaseDownloadTask task) {
                    }

                    @Override
                    protected void retry(BaseDownloadTask task, Throwable ex,
                                         int retryingTimes, int soFarBytes) {
                    }

                    @Override
                    protected void completed(BaseDownloadTask task) {
                        task.reuse();
                        if (listener != null) {
                            listener.onFileCompleted(fileName, index + 1, totalCount);
                        }
                        downloadNext(context, model, files, index + 1, totalCount, listener);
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
                        sDownloading = false;
                        if (listener != null) {
                            listener.onError(fileName, e);
                        }
                    }
                });
        task.start();
    }

    /** 删除指定模型的全部文件（重新下载用）。同语言的其他模型不受影响。 */
    public static void deleteModel(Context context, Model model) {
        if (model == null) {
            return;
        }
        File dir = getModelRoot(context, model);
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
