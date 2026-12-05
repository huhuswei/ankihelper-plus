package com.mmjang.ankihelper.speech;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 音素词典下载源：按语言维护「词 → IPA」词典的下载与加载，用于多语言音素评分。
 * <p>
 * 一种语言可有多本词典（如英文美式 en_US / 英式 en_UK），每本用独立 key 标识
 * （文件为 {@code <key>.txt}）。词典统一格式：UTF-8 文本，每行 {@code word<TAB>IPA}，
 * 支持 {@code #} 注释行。
 * <p>
 * 下载用 OkHttp（文件大小由 HTTP Content-Length 自动获取，chunked 时总大小未知，
 * 进度回调 percent 传 -1）。下载到临时文件、校验可解析后原子替换为
 * {@code getExternalFilesDir("phoneme_dicts")/<key>.txt}，加载后以 {@link HashMap} 缓存复用。
 */
public final class PhonemeDictManager {

    private static final String TAG = "PhonemeDictManager";

    private static final String DICT_DIR = "phoneme_dicts";
    /** 词典数据源：open-dict-data/ipa-dict（词 → IPA，格式 word<TAB>/IPA/）。
     *  用 jsDelivr CDN 而非 GitHub raw，国内网络访问更稳定。
     *  注意：jsDelivr 单文件上限 20MB，超过（de、ar）改走 GitHub raw。 */
    private static final String CDN_BASE =
            "https://cdn.jsdelivr.net/gh/open-dict-data/ipa-dict@master/data/";
    private static final String RAW_BASE =
            "https://raw.githubusercontent.com/open-dict-data/ipa-dict/master/data/";

    private static final String EN_US_DICT_URL = CDN_BASE + "en_US.txt";
    private static final String EN_UK_DICT_URL = CDN_BASE + "en_UK.txt";
    private static final String ES_DICT_URL = CDN_BASE + "es_ES.txt";
    private static final String ES_MX_DICT_URL = CDN_BASE + "es_MX.txt";
    private static final String FR_FR_DICT_URL = CDN_BASE + "fr_FR.txt";
    private static final String FR_QC_DICT_URL = CDN_BASE + "fr_QC.txt";
    private static final String JA_DICT_URL = CDN_BASE + "ja.txt";
    private static final String KO_DICT_URL = CDN_BASE + "ko.txt";
    private static final String YUE_DICT_URL = CDN_BASE + "yue.txt";
    private static final String PT_BR_DICT_URL = CDN_BASE + "pt_BR.txt";
    private static final String DE_DICT_URL = RAW_BASE + "de.txt";
    private static final String AR_DICT_URL = RAW_BASE + "ar.txt";

    private static final OkHttpClient sClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();

    /** 一个语言的音素词典信息。 */
    public static final class DictInfo {
        /** 词典 key（文件标识，如 "en_us"、"es"），下载/加载用它。 */
        public final String key;
        /** 归属语言（ISO 639-1，如 "en"）。 */
        public final String lang;
        public final String displayName;
        public final String url;

        DictInfo(String key, String lang, String displayName, String url) {
            this.key = key;
            this.lang = lang;
            this.displayName = displayName;
            this.url = url;
        }
    }

    /** 可选词典列表。 */
    private static final List<DictInfo> DICTS = new ArrayList<>();

    static {
        // 英文：美式/英式各一本，切换音标风格时加载对应词典
        DICTS.add(new DictInfo("en_us", "en", "English IPA (US)", EN_US_DICT_URL));
        DICTS.add(new DictInfo("en_uk", "en", "English IPA (UK)", EN_UK_DICT_URL));
        // 西班牙语：西班牙 + 墨西哥变体
        DICTS.add(new DictInfo("es", "es", "Spanish IPA", ES_DICT_URL));
        DICTS.add(new DictInfo("es_mx", "es", "Spanish IPA (Mexico)", ES_MX_DICT_URL));
        // 法语：法国 + 魁北克变体
        DICTS.add(new DictInfo("fr_fr", "fr", "French IPA (France)", FR_FR_DICT_URL));
        DICTS.add(new DictInfo("fr_qc", "fr", "French IPA (Quebec)", FR_QC_DICT_URL));
        // 德语/日语/韩语/阿拉伯语
        DICTS.add(new DictInfo("de", "de", "German IPA", DE_DICT_URL));
        DICTS.add(new DictInfo("ja", "ja", "Japanese IPA", JA_DICT_URL));
        DICTS.add(new DictInfo("ko", "ko", "Korean IPA", KO_DICT_URL));
        DICTS.add(new DictInfo("ar", "ar", "Arabic IPA", AR_DICT_URL));
        // 粤语 / 巴西葡萄牙语
        DICTS.add(new DictInfo("yue", "yue", "Cantonese IPA", YUE_DICT_URL));
        DICTS.add(new DictInfo("pt_br", "pt", "Portuguese IPA (Brazil)", PT_BR_DICT_URL));
    }

    /** 加载缓存：key -> (word -> IPA)。 */
    private static final Map<String, Map<String, String>> sCache = new HashMap<>();
    private static volatile boolean sDownloading;

    private PhonemeDictManager() {
    }

    /** 词典下载/加载进度回调（回调线程为后台下载线程，调用方需自行切主线程更新 UI）。 */
    public interface DownloadListener {
        void onProgress(int percent, long soFarBytes, long totalBytes);

        void onCompleted();

        void onError(Throwable throwable);
    }

    /** 全部可选词典。 */
    public static List<DictInfo> getDicts() {
        return DICTS;
    }

    /** 指定语言的全部词典（如英文返回美式+英式两本）。 */
    public static List<DictInfo> getDictsForLang(String lang) {
        List<DictInfo> result = new ArrayList<>();
        for (DictInfo d : DICTS) {
            if (d.lang.equals(lang)) {
                result.add(d);
            }
        }
        return result;
    }

    /** 按 key 查找词典信息；找不到返回 null。 */
    public static DictInfo getDictInfo(String key) {
        for (DictInfo d : DICTS) {
            if (d.key.equals(key)) {
                return d;
            }
        }
        return null;
    }

    /** 词典所在目录。 */
    public static File getDictDir(Context context) {
        File dir = context.getExternalFilesDir(DICT_DIR);
        if (dir == null) {
            dir = new File(context.getFilesDir(), DICT_DIR);
        }
        return dir;
    }

    /** 指定词典文件（<key>.txt）。 */
    public static File getDictFile(Context context, String key) {
        return new File(getDictDir(context), key + ".txt");
    }

    /** 指定词典是否已就绪（文件存在且非空）。 */
    public static boolean isDictReady(Context context, String key) {
        File f = getDictFile(context, key);
        return f.exists() && f.length() > 0;
    }

    /** 是否正在下载。 */
    public static boolean isDownloading() {
        return sDownloading;
    }

    /** 词典未就绪则后台下载并原子替换，已就绪直接回调 {@code onCompleted}。 */
    public static void downloadIfMissing(final Context context, final String key,
                                         final DownloadListener listener) {
        if (isDictReady(context, key)) {
            if (listener != null) {
                listener.onCompleted();
            }
            return;
        }
        if (sDownloading) {
            return;
        }
        final DictInfo info = getDictInfo(key);
        if (info == null) {
            if (listener != null) {
                listener.onError(new IOException("未配置的词典: " + key));
            }
            return;
        }
        sDownloading = true;
        new Thread(() -> {
            boolean ok = false;
            File tempFile = null;
            try {
                final File dir = getDictDir(context);
                if (!dir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                tempFile = new File(dir, key + ".txt.tmp");
                if (tempFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tempFile.delete();
                }
                Request request = new Request.Builder().url(info.url).build();
                try (Response response = sClient.newCall(request).execute()) {
                    if (!response.isSuccessful() || response.body() == null) {
                        throw new IOException("HTTP " + response.code());
                    }
                    long total = response.body().contentLength();
                    try (InputStream in = response.body().byteStream();
                         OutputStream out = new FileOutputStream(tempFile)) {
                        byte[] buf = new byte[8192];
                        long soFar = 0;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            soFar += n;
                            if (listener != null) {
                                // total<=0（如 chunked 传输无 Content-Length）时 percent=-1，调用方用不确定进度
                                int percent = total > 0 ? (int) (soFar * 100 / total) : -1;
                                listener.onProgress(percent, soFar, total);
                            }
                        }
                    }
                }
                // 校验可解析后原子替换，避免"假下载"
                if (tempFile.length() > 0 && !parseDictFile(tempFile).isEmpty()
                        && tempFile.renameTo(getDictFile(context, key))) {
                    ok = true;
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    tempFile.delete();
                }
            } catch (Exception e) {
                Log.w(TAG, "download dict failed: " + key, e);
                if (tempFile != null && tempFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tempFile.delete();
                }
                if (listener != null) {
                    listener.onError(e);
                }
            } finally {
                sDownloading = false;
                synchronized (sCache) {
                    sCache.remove(key); // 文件更新后清除旧缓存
                }
            }
            if (ok && listener != null) {
                listener.onCompleted();
            }
        }, "phoneme-dict-download").start();
    }

    /** 解析词典文件为 {@code word -> IPA} 映射；一个词多个发音保留完整串（逗号分隔）。 */
    private static Map<String, String> parseDictFile(File f) {
        Map<String, String> map = new HashMap<>();
        if (f == null || !f.exists()) {
            return map;
        }
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int tab = line.indexOf('\t');
                if (tab <= 0) {
                    continue;
                }
                String word = line.substring(0, tab).trim().toLowerCase();
                String ipa = line.substring(tab + 1).trim();
                if (!word.isEmpty() && !ipa.isEmpty()) {
                    // 同一单词多个发音合并为逗号分隔串，保留完整发音
                    if (map.containsKey(word)) {
                        map.put(word, map.get(word) + ", " + ipa);
                    } else {
                        map.put(word, ipa);
                    }
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "parse dict failed: " + f.getPath(), e);
        }
        return map;
    }

    /**
     * 加载指定词典为 {@code word -> IPA} 映射（缓存复用）。
     * 文件缺失/解析失败时返回空 Map（不抛异常）。
     * 只能在后台线程调用。
     */
    public static Map<String, String> loadDict(Context context, String key) {
        synchronized (sCache) {
            Map<String, String> cached = sCache.get(key);
            if (cached != null) {
                return cached;
            }
        }
        Map<String, String> map = parseDictFile(getDictFile(context, key));
        synchronized (sCache) {
            sCache.put(key, map);
        }
        return map;
    }

    /** 词典短标签（用于多词典音标展示）：en_us → us，en_uk → uk，es → es。 */
    public static String dictShortLabel(String key) {
        if (key == null) {
            return "";
        }
        int idx = key.indexOf('_');
        return idx > 0 ? key.substring(idx + 1) : key;
    }

    /**
     * 在指定词典集合中查询单词音标，返回格式化串。
     * <p>
     * 按语言过滤词典（只使用 {@code lang} 归属的词典）；词典内多个发音原样保留，
     * 输出格式为 {@code label+IPA}，多本词典之间用空格分隔，例如
     * {@code us/riːd/, /rɛd/ uk/riːd/}。全部未命中返回 {@code null}。
     * 只能传给可用的已下载词典，未下载/未配置的词典自动跳过。
     */
    public static String lookupWordInDicts(Context context, String word,
                                           List<String> dictKeys, String lang) {
        if (word == null || dictKeys == null || dictKeys.isEmpty()) {
            return null;
        }
        String clean = word.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}'\\-]", "");
        if (clean.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        // 按词典内置顺序输出（如英文 us 在前、uk 在后），保证展示稳定
        for (DictInfo info : getDicts()) {
            if (!dictKeys.contains(info.key)) {
                continue;
            }
            if (lang != null && !lang.isEmpty() && !lang.equals(info.lang)) {
                continue;
            }
            if (!isDictReady(context, info.key)) {
                continue;
            }
            String ipa = loadDict(context, info.key).get(clean);
            if (ipa == null || ipa.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(dictShortLabel(info.key)).append(ipa);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 删除指定词典文件并清缓存。 */
    public static void deleteDict(Context context, String key) {
        synchronized (sCache) {
            sCache.remove(key);
        }
        File f = getDictFile(context, key);
        if (f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** 清理全部缓存（下载更新后自动清理对应词典）。 */
    public static void clearCache() {
        synchronized (sCache) {
            sCache.clear();
        }
    }
}
