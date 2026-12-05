package com.mmjang.ankihelper.data.ai.asr;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.extensions.OrtxPackage;

/**
 * 离线 Whisper 语音识别（移植自 RTranslator，单语言版）。
 * <p>
 * 使用 6 个 ONNX 子模型完成从 PCM 到文本的识别：
 * initializer（mel 预处理）、encoder、cache_initializer、decoder、detokenizer。
 * <p>
 * 使用前必须已通过 {@link WhisperModelManager} 将 6 个模型下载到 modelDir。
 */
public class WhisperRecognizer {

    private static final String TAG = "WhisperRecognizer";

    private static final int MAX_TOKENS_PER_SECOND = 30;
    private static final int MAX_TOKENS = 445;

    private static final String[] LANGUAGES = {
            "en", "zh", "de", "es", "ru", "ko", "fr", "ja", "pt", "tr", "pl",
            "ca", "nl", "ar", "sv", "it", "id", "hi", "fi", "vi", "he", "uk",
            "el", "ms", "cs", "ro", "da", "hu", "ta", "no", "th", "ur", "hr",
            "bg", "lt", "la", "mi", "ml", "cy", "sk", "te", "fa", "lv", "bn",
            "sr", "az", "sl", "kn", "et", "mk", "br", "eu", "is", "hy", "ne",
            "mn", "bs", "kk", "sq", "sw", "gl", "mr", "pa", "si", "km", "sn",
            "yo", "so", "af", "oc", "ka", "be", "tg", "sd", "gu", "am", "yi",
            "lo", "uz", "fo", "ht", "ps", "tk", "nn", "mt", "sa", "lb", "my",
            "bo", "tl", "mg", "as", "tt", "haw", "ln", "ha", "ba", "jw", "su", "yue"
    };

    private static final int START_TOKEN_ID = 50258;
    private static final int TRANSCRIBE_TOKEN_ID = 50359;
    private static final int NO_TIMESTAMPS_TOKEN_ID = 50363;
    private static final int EOS_TOKEN_ID = 50257;

    private final String modelDir;
    private OrtEnvironment onnxEnv;
    private OrtSession initSession;
    private OrtSession encoderSession;
    private OrtSession cacheInitSession;
    private OrtSession decoderSession;
    private OrtSession detokenizerSession;
    private final Object lock = new Object();
    private boolean initialized = false;
    private boolean destroyed = false;

    /** 模型加载完成回调。 */
    public interface InitListener {
        void onInitializationFinished();

        void onError(String errorMessage);
    }

    public WhisperRecognizer(Context context, String modelDir, final InitListener initListener) {
        this.modelDir = modelDir;
        onnxEnv = OrtEnvironment.getEnvironment();

        String modelInitPath = modelDir + "/Whisper_initializer.onnx";
        String encoderPath = modelDir + "/Whisper_encoder.onnx";
        String decoderPath = modelDir + "/Whisper_decoder.onnx";
        String cacheInitPath = modelDir + "/Whisper_cache_initializer.onnx";
        String detokenizerPath = modelDir + "/Whisper_detokenizer.onnx";

        final long totalRamMB = getTotalRamSizeMB(context);

        new Thread(() -> {
            try {
                OrtSession.SessionOptions initSessionOptions = new OrtSession.SessionOptions();
                initSessionOptions.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
                initSessionOptions.setCPUArenaAllocator(false);
                initSessionOptions.setMemoryPatternOptimization(false);
                initSessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT);
                initSession = onnxEnv.createSession(modelInitPath, initSessionOptions);

                OrtSession.SessionOptions encoderSessionOptions = new OrtSession.SessionOptions();
                encoderSessionOptions.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
                if (totalRamMB <= 7000) {
                    encoderSessionOptions.setCPUArenaAllocator(false);
                    encoderSessionOptions.setMemoryPatternOptimization(false);
                } else {
                    encoderSessionOptions.setCPUArenaAllocator(true);
                    encoderSessionOptions.setMemoryPatternOptimization(true);
                }
                encoderSessionOptions.setSymbolicDimensionValue("batch_size", 1);
                encoderSessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT);
                encoderSession = onnxEnv.createSession(encoderPath, encoderSessionOptions);

                OrtSession.SessionOptions cacheSessionOptions = new OrtSession.SessionOptions();
                cacheSessionOptions.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
                cacheSessionOptions.setCPUArenaAllocator(false);
                cacheSessionOptions.setMemoryPatternOptimization(false);
                cacheSessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT);
                cacheInitSession = onnxEnv.createSession(cacheInitPath, cacheSessionOptions);

                OrtSession.SessionOptions decoderSessionOptions = new OrtSession.SessionOptions();
                decoderSessionOptions.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
                decoderSessionOptions.setCPUArenaAllocator(false);
                decoderSessionOptions.setMemoryPatternOptimization(false);
                decoderSessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT);
                decoderSession = onnxEnv.createSession(decoderPath, decoderSessionOptions);

                OrtSession.SessionOptions detokenizerSessionOptions = new OrtSession.SessionOptions();
                detokenizerSessionOptions.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
                detokenizerSessionOptions.setCPUArenaAllocator(false);
                detokenizerSessionOptions.setMemoryPatternOptimization(false);
                detokenizerSession = onnxEnv.createSession(detokenizerPath, detokenizerSessionOptions);

                initialized = true;
                if (initListener != null) {
                    initListener.onInitializationFinished();
                }
            } catch (OrtException e) {
                Log.e(TAG, "Failed to load whisper models", e);
                if (initListener != null) {
                    initListener.onError("模型加载失败：" + e.getMessage());
                }
            }
        }, "whisper-init").start();
    }

    public boolean isInitialized() {
        return initialized;
    }

    /**
     * 识别一段 PCM（16kHz 单声道 float，取值 [-1,1]）。
     * 在后台线程执行，结果通过 {@link WhisperResultListener} 回调。
     */
    public void recognize(final float[] data, final String languageCode, final WhisperResultListener listener) {
        if (data == null || data.length == 0) {
            if (listener != null) {
                listener.onError("录音为空");
            }
            return;
        }
        if (!initialized || destroyed) {
            if (listener != null) {
                listener.onError("模型尚未加载完成");
            }
            return;
        }
        new Thread(() -> {
            synchronized (lock) {
                try {
                    recognizeInternal(data, languageCode, listener);
                } catch (Exception e) {
                    Log.e(TAG, "Recognition failed", e);
                    if (listener != null) {
                        listener.onError("识别失败：" + e.getMessage());
                    }
                }
            }
        }, "whisper-recognize").start();
    }

    private void recognizeInternal(float[] data, String languageCode, WhisperResultListener listener) throws OrtException {
        int languageID = getLanguageID(languageCode);
        if (languageID < 0) {
            languageID = getLanguageID("en");
        }

        long startTime = SystemClock.elapsedRealtime();
        FloatBuffer floatAudioDataBuffer = FloatBuffer.wrap(data);
        OnnxTensor audioTensor = OnnxTensor.createTensor(
                onnxEnv, floatAudioDataBuffer, WhisperTensorUtils.tensorShape(1L, (long) data.length));

        // 预处理器（mel 特征）
        Map<String, OnnxTensor> initInputs = new HashMap<>();
        initInputs.put("audio_pcm", audioTensor);
        OrtSession.Result outputsInit = initSession.run(initInputs);
        OnnxTensor outputInit = (OnnxTensor) outputsInit.get(0);

        // encoder
        Map<String, OnnxTensor> inputs = new HashMap<>();
        inputs.put("input_features", outputInit);
        OrtSession.Result outputs = encoderSession.run(inputs);
        OnnxTensor outputEncoder = (OnnxTensor) outputs.get(0);

        // cache 初始化
        Map<String, OnnxTensor> cacheInitInput = new HashMap<>();
        cacheInitInput.put("encoder_hidden_states", outputEncoder);
        OrtSession.Result initResult = cacheInitSession.run(cacheInitInput);

        // 自回归解码
        ArrayList<Integer> completeOutput = new ArrayList<>();
        OrtSession.Result result = null;
        OrtSession.Result oldResult = null;
        int max = -1;
        boolean isFirstIteration = true;
        int j = 1;
        int[] decoderInitialInputIDs = {START_TOKEN_ID, languageID, TRANSCRIBE_TOKEN_ID, NO_TIMESTAMPS_TOKEN_ID};

        int maxTokens = (data.length / 16000) * MAX_TOKENS_PER_SECOND;
        if (maxTokens > MAX_TOKENS) {
            maxTokens = MAX_TOKENS;
        }
        // 下限：避免短单词（如只读一个词）在解码出 EOS 前被长度限制截断
        if (maxTokens < 100) {
            maxTokens = 100;
        }
        boolean hitMaxLength = false;

        OnnxTensor inputIDsTensor = null;
        Map<String, OnnxTensor> decoderInput;
        while (max != EOS_TOKEN_ID) {
            if (j <= 4) {
                inputIDsTensor = WhisperTensorUtils.convertIntArrayToTensor(
                        onnxEnv, new int[]{decoderInitialInputIDs[j - 1]});
            }
            decoderInput = new HashMap<>();
            decoderInput.put("input_ids", inputIDsTensor);
            if (isFirstIteration) {
                long[] shape = {1, 12, 0, 64};
                OnnxTensor decoderPastTensor = WhisperTensorUtils.createFloatTensorWithSingleValue(onnxEnv, 0, shape);
                for (int i = 0; i < 12; i++) {
                    decoderInput.put("past_key_values." + i + ".decoder.key", decoderPastTensor);
                    decoderInput.put("past_key_values." + i + ".decoder.value", decoderPastTensor);
                    decoderInput.put("past_key_values." + i + ".encoder.key",
                            (OnnxTensor) initResult.get("present." + i + ".encoder.key").get());
                    decoderInput.put("past_key_values." + i + ".encoder.value",
                            (OnnxTensor) initResult.get("present." + i + ".encoder.value").get());
                }
                isFirstIteration = false;
            } else {
                for (int i = 0; i < 12; i++) {
                    decoderInput.put("past_key_values." + i + ".decoder.key",
                            (OnnxTensor) result.get("present." + i + ".decoder.key").get());
                    decoderInput.put("past_key_values." + i + ".decoder.value",
                            (OnnxTensor) result.get("present." + i + ".decoder.value").get());
                    decoderInput.put("past_key_values." + i + ".encoder.key",
                            (OnnxTensor) initResult.get("present." + i + ".encoder.key").get());
                    decoderInput.put("past_key_values." + i + ".encoder.value",
                            (OnnxTensor) initResult.get("present." + i + ".encoder.value").get());
                }
            }

            oldResult = result;
            result = decoderSession.run(decoderInput);
            if (oldResult != null) {
                oldResult.close();
            }

            OnnxTensor decoderOutput = (OnnxTensor) result.get("logits").get();
            float[] outputValues = ((float[][][]) decoderOutput.getValue())[0][0];
            max = WhisperUtils.getIndexOfLargest(outputValues);
            completeOutput.add(max);

            if (j >= maxTokens) {
                hitMaxLength = true;
                max = EOS_TOKEN_ID;
            }
            if (max == EOS_TOKEN_ID) {
                break;
            }
            inputIDsTensor = WhisperTensorUtils.convertIntArrayToTensor(onnxEnv, new int[]{max});
            j++;
        }

        // detokenizer
        String finalText = "[(und)]";
        if (!hitMaxLength) {
            int[] sequences = completeOutput.stream().mapToInt(i -> i).toArray();
            Map<String, OnnxTensor> detokenizerInputs = new HashMap<>();
            detokenizerInputs.put("sequences",
                    WhisperTensorUtils.createInt32Tensor(onnxEnv, sequences, new long[]{1, 1, sequences.length}));
            OrtSession.Result detokenizerOutputs = detokenizerSession.run(detokenizerInputs);
            finalText = ((String[][]) detokenizerOutputs.get(0).getValue())[0][0];
            detokenizerOutputs.close();
        }

        // 清理资源
        outputsInit.close();
        outputs.close();
        initResult.close();
        if (result != null) {
            result.close();
        }

        String corrected = correctText(finalText);
        Log.i(TAG, "Recognized: " + corrected + " (lang=" + languageCode + ", " +
                (SystemClock.elapsedRealtime() - startTime) + "ms)");
        if (listener != null) {
            listener.onResult(corrected, 0.0);
        }
    }

    private String correctText(String text) {
        String corrected = text;
        String regex = "<\\|[^>]*\\|> ";
        corrected = corrected.replaceAll(regex, "");
        corrected = corrected.trim();
        if (corrected.length() >= 2) {
            char firstChar = corrected.charAt(0);
            if (Character.isLowerCase(firstChar)) {
                StringBuilder sb = new StringBuilder(corrected);
                sb.setCharAt(0, Character.toUpperCase(firstChar));
                corrected = sb.toString();
            }
            corrected = corrected.replace("...", "");
        }
        return corrected;
    }

    private int getLanguageID(String language) {
        for (int i = 0; i < LANGUAGES.length; i++) {
            if (LANGUAGES[i].equals(language)) {
                return START_TOKEN_ID + i + 1;
            }
        }
        Log.e(TAG, "Unsupported language code: " + language);
        return -1;
    }

    private static long getTotalRamSizeMB(Context context) {
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                return mi.totalMem / 1000000L;
            }
        } catch (Exception ignored) {
        }
        return 8000L;
    }

    /** 释放所有会话资源（页面销毁时调用）。 */
    public void destroy() {
        synchronized (lock) {
            destroyed = true;
            initialized = false;
            closeQuietly(initSession);
            closeQuietly(encoderSession);
            closeQuietly(cacheInitSession);
            closeQuietly(decoderSession);
            closeQuietly(detokenizerSession);
            initSession = null;
            encoderSession = null;
            cacheInitSession = null;
            decoderSession = null;
            detokenizerSession = null;
        }
    }

    private static void closeQuietly(OrtSession session) {
        if (session != null) {
            try {
                session.close();
            } catch (Exception ignored) {
            }
        }
    }
}
