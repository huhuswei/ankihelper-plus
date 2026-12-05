package com.mmjang.ankihelper.speech;

import android.content.Context;

import java.util.Locale;

import fasttext.FastText;
import fasttext.FastTextPrediction;

/**
 * 离线 FastText lid.176 统计识别（量化版模型约 917KB，随 APK 打包在
 * {@code assets/fasttext/lid.176.ftz}），输出 ISO 639-1 语言码。
 * <p>
 * 模型为惰性单次加载（线程安全）；加载失败或识别为空时返回 null，
 * 由 {@link LangDetector} 的兜底逻辑处理。
 */
public final class FastTextDetector implements LanguageDetector {

    private static final String ASSET_PATH = "fasttext/lid.176.ftz";
    private static final String LABEL_PREFIX = "__label__";

    private static volatile FastText sModel;

    @Override
    public String name() {
        return "fasttext-lid176";
    }

    @Override
    public String detect(Context context, String text) {
        FastText model = loadModel(context);
        if (model == null) {
            return null;
        }
        try {
            FastTextPrediction p = model.predict(text);
            return p == null ? null : normalizeLabel(p.label());
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public void warmUp(Context context) {
        Thread t = new Thread(() -> {
            if (sModel == null) {
                loadModel(context);
            }
        }, "langdetect-warmup");
        t.setDaemon(true);
        t.start();
    }

    /** 惰性加载 FastText 模型；失败返回 null（不抛给调用方）。 */
    private static FastText loadModel(Context context) {
        FastText model = sModel;
        if (model != null) {
            return model;
        }
        synchronized (FastTextDetector.class) {
            if (sModel == null && context != null) {
                try {
                    sModel = FastText.loadModel(context.getAssets().open(ASSET_PATH));
                } catch (Exception e) {
                    // 模型损坏或读取失败：后续每次尝试重建会失败，这里置 null 由调用方回退
                }
            }
            return sModel;
        }
    }

    /** 去掉 FastText 的 {@code __label__} 前缀并转小写。 */
    private static String normalizeLabel(String label) {
        if (label == null) {
            return null;
        }
        if (label.startsWith(LABEL_PREFIX)) {
            label = label.substring(LABEL_PREFIX.length());
        }
        label = label.toLowerCase(Locale.ROOT);
        return label.isEmpty() ? null : label;
    }
}
