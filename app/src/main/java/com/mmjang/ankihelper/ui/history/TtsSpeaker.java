package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.TextUtils;

import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.history.LanguageResolver;
import com.mmjang.ankihelper.domain.PronounceManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * TTS 朗读辅助：自动识别文本语言选择对应语音，也支持用户手动选择语音（按语言记忆）。
 */
public class TtsSpeaker {

    private static final String SETTINGS_VOICE_PREFIX = "quiz_tts_voice_";

    private final Settings mSettings;
    private TextToSpeech mTts;
    private boolean mReady = false;
    private String mPending = null;
    private final List<Voice> mAllVoices = new ArrayList<>();
    private final Map<String, Voice> mSelectedVoiceByLang = new HashMap<>();

    public TtsSpeaker(Context context) {
        mSettings = Settings.getInstance(context);
        mTts = new TextToSpeech(context, status -> {
            mReady = (status == TextToSpeech.SUCCESS);
            if (!mReady) {
                return;
            }
            PronounceManager.initDefaultVoicePerLanguageWithPriority(mTts.getVoices());
            mAllVoices.clear();
            mAllVoices.addAll(mTts.getVoices());
            // 读取用户为该语言保存的语音选择
            for (Voice v : mAllVoices) {
                if (v.getLocale() == null) {
                    continue;
                }
                String lang = v.getLocale().getLanguage();
                String savedName = mSettings.get(SETTINGS_VOICE_PREFIX + lang, "");
                if (!savedName.isEmpty() && savedName.equals(v.getName())) {
                    mSelectedVoiceByLang.put(lang, v);
                }
            }
            if (mPending != null) {
                speakInternal(mPending);
                mPending = null;
            }
        });
    }

    public void speak(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        if (mReady) {
            speakInternal(text);
        } else {
            mPending = text;
        }
    }

    public void stop() {
        if (mTts != null) {
            mTts.stop();
        }
    }

    public void shutdown() {
        if (mTts != null) {
            mTts.stop();
            mTts.shutdown();
        }
    }

    /** 某语言下的全部可用语音。 */
    public List<Voice> getVoicesForLanguage(String lang) {
        List<Voice> result = new ArrayList<>();
        for (Voice v : mAllVoices) {
            if (v.getLocale() != null && lang.equals(v.getLocale().getLanguage())) {
                result.add(v);
            }
        }
        return result;
    }

    /** 设置某语言使用的语音并持久化。 */
    public void setVoiceForLanguage(String lang, String voiceName) {
        for (Voice v : mAllVoices) {
            if (v.getName().equals(voiceName)) {
                mSelectedVoiceByLang.put(lang, v);
                mSettings.put(SETTINGS_VOICE_PREFIX + lang, voiceName);
                return;
            }
        }
    }

    /** 某语言当前使用的语音：用户手动选择优先，其次该语言默认语音；无则 null。 */
    public Voice getSelectedVoiceForLanguage(String lang) {
        Voice voice = mSelectedVoiceByLang.get(lang);
        if (voice == null) {
            for (Voice v : PronounceManager.getDefaultVoiceList()) {
                if (v.getLocale() != null && lang.equals(v.getLocale().getLanguage())) {
                    voice = v;
                    break;
                }
            }
        }
        return voice;
    }

    private void speakInternal(String text) {
        try {
            String lang = detectLanguage(text);
            Voice voice = mSelectedVoiceByLang.get(lang);
            if (voice == null) {
                for (Voice v : PronounceManager.getDefaultVoiceList()) {
                    if (v.getLocale() != null && lang.equals(v.getLocale().getLanguage())) {
                        voice = v;
                        break;
                    }
                }
            }
            if (voice != null) {
                mTts.setVoice(voice);
            } else {
                mTts.setLanguage(new Locale(lang));
            }
            // 应用全局播放速度（语音选择对话框里的速度调节）
            float speed = mSettings.get(Settings.PRONOUNCE_SPEED, 1.0f);
            mTts.setSpeechRate(speed);
            mTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tts_speaker");
        } catch (Exception ignored) {
        }
    }

    /** 文本语言识别；统一走 {@link LanguageResolver#detect(String)}（带缓存）。 */
    public static String detectLanguage(String text) {
        return LanguageResolver.detect(text);
    }
}
