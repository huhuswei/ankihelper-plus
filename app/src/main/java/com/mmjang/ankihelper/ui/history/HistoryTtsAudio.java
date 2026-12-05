package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.TextUtils;

import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.domain.PronounceManager;

import java.io.File;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 历史卡片批量导出用的 TTS 辅助。
 *
 * <p>在 UI 线程创建并完成初始化，之后由导出线程同步调用 {@link #synthesizeToFile}
 * 等待回调完成。合成文件写入 AnkiDroid collection.media，返回可直接放进
 * {@code [sound:文件名]} 的文件名。</p>
 */
public final class HistoryTtsAudio {

    public interface InitCallback {
        void onReady(HistoryTtsAudio audio);

        void onFailed(HistoryTtsAudio audio);
    }

    private static final long SYNTH_TIMEOUT_SECONDS = 30;
    /** 历史卡片页用户手动选择的语音（与 HistoryCardActivity 保持一致）。 */
    private static final String HISTORY_VOICE_PREFIX = "history_card_tts_voice_";
    /** 兜底：其它页面按语言记忆的语音选择。 */
    private static final String QUIZ_VOICE_PREFIX = "quiz_tts_voice_";

    private final Context mContext;
    private final Settings mSettings;
    private volatile TextToSpeech mTts;
    private final Map<String, Voice> mVoiceByLanguage = new HashMap<>();
    private final Map<String, SynthTask> mTasks = new ConcurrentHashMap<>();
    private volatile boolean mReady = false;
    private volatile boolean mShutdown = false;

    public HistoryTtsAudio(Context context, InitCallback callback) {
        mContext = context.getApplicationContext();
        mSettings = Settings.getInstance(mContext);
        mTts = new TextToSpeech(mContext, status -> {
            TextToSpeech tts = mTts;
            if (tts == null || status != TextToSpeech.SUCCESS) {
                if (callback != null) {
                    callback.onFailed(this);
                }
                return;
            }
            if (mShutdown) {
                try {
                    tts.shutdown();
                } catch (Exception ignored) {
                }
                return;
            }
            try {
                Set<Voice> voices = tts.getVoices();
                PronounceManager.initDefaultVoicePerLanguageWithPriority(voices);
                // 优先使用用户在历史卡片语音选择里保存的语音；没有时才用该语言默认语音。
                if (voices != null) {
                    for (Voice voice : voices) {
                        if (voice == null || voice.getLocale() == null
                                || voice.getName() == null) {
                            continue;
                        }
                        String lang = voice.getLocale().getLanguage();
                        String saved = mSettings.get(HISTORY_VOICE_PREFIX + lang, "");
                        if (saved.isEmpty()) {
                            saved = mSettings.get(QUIZ_VOICE_PREFIX + lang, "");
                        }
                        if (!saved.isEmpty() && saved.equals(voice.getName())) {
                            mVoiceByLanguage.put(lang, voice);
                        }
                    }
                }
                for (Voice voice : PronounceManager.getDefaultVoiceList()) {
                    if (voice != null && voice.getLocale() != null) {
                        String lang = voice.getLocale().getLanguage();
                        if (!mVoiceByLanguage.containsKey(lang)) {
                            mVoiceByLanguage.put(lang, voice);
                        }
                    }
                }
            } catch (Exception ignored) {
                // 拿不到语音列表时仍可尝试 setLanguage
            }
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                }

                @Override
                public void onDone(String utteranceId) {
                    finishTask(utteranceId, true);
                }

                @Override
                public void onError(String utteranceId) {
                    finishTask(utteranceId, false);
                }

                @Override
                public void onError(String utteranceId, int errorCode) {
                    finishTask(utteranceId, false);
                }
            });
            mReady = true;
            if (callback != null) {
                callback.onReady(this);
            }
        });
    }

    public boolean isReady() {
        return mReady && !mShutdown && mTts != null;
    }

    /**
     * 把文本合成到 AnkiDroid 媒体目录。相同语言 + 文本会复用已有文件。
     *
     * @return 媒体文件名（不含目录）；失败返回 null
     */
    public String synthesizeToFile(String text, String language, File mediaDir) {
        TextToSpeech tts = mTts;
        if (!isReady() || tts == null || TextUtils.isEmpty(text) || mediaDir == null) {
            return null;
        }
        if (!mediaDir.isDirectory() && !mediaDir.mkdirs()) {
            return null;
        }
        String plain = text.trim();
        if (plain.isEmpty()) {
            return null;
        }

        String lang = TextUtils.isEmpty(language) ? "en" : language;
        String fileName = "_ankihelper_tts_" + md5(lang + "|" + plain) + ".wav";
        File file = new File(mediaDir, fileName);
        if (file.isFile()) {
            if (hasAudioData(file)) {
                return fileName;
            }
            // 旧版本可能留下只有 44 字节 WAV 头的静音文件，不能继续复用。
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }

        // 语音桶按 Locale.getLanguage() 建索引，这里先归一化（zh_CN/zh_en 都归到 zh）。
        String voiceLang = localeOf(lang).getLanguage();
        Voice voice = mVoiceByLanguage.get(voiceLang);
        if (voice == null) {
            voice = mVoiceByLanguage.get(lang);
        }
        com.mmjang.ankihelper.util.Trace.i("HistoryTtsAudio", "lang=" + lang
                + " voice=" + (voice == null ? "null" : voice.getName()));
        int result = TextToSpeech.ERROR;
        if (voice != null) {
            result = tts.setVoice(voice);
        }
        if (result != TextToSpeech.SUCCESS) {
            result = tts.setLanguage(localeOf(lang));
        }
        if (result != TextToSpeech.SUCCESS) {
            return null;
        }
        try {
            tts.setSpeechRate(mSettings.get(Settings.PRONOUNCE_SPEED, 1.0f));
        } catch (Exception ignored) {
        }

        String utteranceId = "history_tts_" + System.nanoTime();
        SynthTask task = new SynthTask();
        mTasks.put(utteranceId, task);
        int synthResult;
        try {
            synthResult = tts.synthesizeToFile(plain, null, file, utteranceId);
        } catch (Exception e) {
            mTasks.remove(utteranceId);
            file.delete();
            return null;
        }
        if (synthResult != TextToSpeech.SUCCESS) {
            mTasks.remove(utteranceId);
            file.delete();
            return null;
        }

        boolean done;
        try {
            done = task.latch.await(SYNTH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            done = false;
        }
        mTasks.remove(utteranceId);
        if (!done || !task.success || !hasAudioData(file)) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            return null;
        }
        return fileName;
    }

    /** Anki 字段里的 [tts] 标签。 */
    public static String ttsTag(String text, String language) {
        if (TextUtils.isEmpty(text)) {
            return "";
        }
        return "[anki:tts lang=" + localeFor(language) + "]" + text.trim() + "[/anki:tts]";
    }

    /** 常用语言到 TTS locale 的映射；未收录的退回语言码。 */
    public static String localeFor(String language) {
        if (TextUtils.isEmpty(language)) {
            return "en_US";
        }
        switch (language.toLowerCase(Locale.ROOT)) {
            case "zh":
                return "zh_CN";
            case "yue":
                return "zh_HK";
            case "zh_en":
            case "zh_en_ja_ko_yue":
                return "zh_CN";
            case "en":
                return "en_US";
            case "ja":
                return "ja_JP";
            case "ko":
                return "ko_KR";
            case "fr":
                return "fr_FR";
            case "de":
                return "de_DE";
            case "es":
                return "es_ES";
            case "ru":
                return "ru_RU";
            case "th":
                return "th_TH";
            case "ar":
                return "ar_SA";
            case "it":
                return "it_IT";
            case "pt":
                return "pt_PT";
            default:
                return language;
        }
    }

    private static Locale localeOf(String language) {
        String tag = localeFor(language).replace('_', '-');
        return Locale.forLanguageTag(tag);
    }

    private void finishTask(String utteranceId, boolean success) {
        if (utteranceId == null) {
            return;
        }
        SynthTask task = mTasks.get(utteranceId);
        if (task != null) {
            task.success = success;
            task.latch.countDown();
        }
    }

    public void shutdown() {
        mShutdown = true;
        mReady = false;
        for (SynthTask task : mTasks.values()) {
            task.latch.countDown();
        }
        mTasks.clear();
        try {
            if (mTts != null) {
                mTts.stop();
                mTts.shutdown();
            }
        } catch (Exception ignored) {
        }
    }

    /** TTS 引擎有时会返回 SUCCESS/onDone 但只写一个 44 字节 WAV 头，必须当作失败。 */
    private static boolean hasAudioData(File file) {
        if (file == null || !file.isFile() || file.length() <= 100) {
            return false;
        }
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
            byte[] header = new byte[12];
            raf.readFully(header);
            return header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'A' && header[10] == 'V' && header[11] == 'E';
        } catch (Exception e) {
            return false;
        }
    }

    private static String md5(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(text.hashCode());
        }
    }

    private static final class SynthTask {
        final CountDownLatch latch = new CountDownLatch(1);
        volatile boolean success = false;
    }
}
