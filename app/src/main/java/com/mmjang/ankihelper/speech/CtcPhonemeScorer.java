package com.mmjang.ankihelper.speech;

import android.content.Context;
import android.util.Log;

import com.mmjang.ankihelper.data.language.LanguageProfiles;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

/**
 * CTC 音素评分引擎：基于神经网络 CTC 声学模型（如 wav2vec2 base-960h）做
 * <b>强制对齐</b>（forced alignment）的音素打分。
 * <p>
 * 核心思路（同 SpeechBrain / torchaudio 的发音评测）：
 * <ol>
 *   <li>把目标文本（词序列）编码为词汇表中的 token 序列（英文为字符级）；</li>
 *   <li>用 CTC 模型分别对<b>标准发音</b>（TTS）与<b>用户录音</b>前向，得到帧级后验概率；</li>
 *   <li>CTC 强制对齐得到每个目标 token 在两端音频上的时间区间与平均后验概率；</li>
 *   <li>音素得分 = 用户音频上该音素区间的 CTC 置信度 ÷ 标准音频上对应区间的置信度——
 *       读得越接近标准，置信度比越高；</li>
 *   <li>词边界取自 CTC 对齐，音素边界在词内按时长先验切分。</li>
 * </ol>
 * <p>
 * 所有计算在后台线程调用；模型未就绪或加载失败时降级为纯文本分。
 */
public final class CtcPhonemeScorer {

    private static final String TAG = "CtcPhonemeScorer";

    /** 参考置信度下限：低于它视为标准对齐异常，避免除零放大噪声。 */
    private static final float MIN_REF_PROB = 0.05f;
    /** wav2vec2 要求采样率。 */
    private static final int TARGET_SAMPLE_RATE = 16000;
    /** CTC 帧移 20ms = 2 个 10ms UI 帧。 */
    private static final int FRAMES_PER_CTC = 2;

    /** 会话缓存：模型根目录路径 → OrtSession（跨评分复用，避免反复加载 91MB 模型）。 */
    private static final Map<String, OrtSession> SESSIONS = new HashMap<>();

    /**
     * 加载失败的模型：模型文件路径 → 失败时的文件长度。
     * 大模型（如 303MB 的 XLSR-53 Large）加载失败常伴随 OutOfMemoryError，
     * 不记负缓存会让每次录音都重试一次同等规模的内存分配；文件长度变化（重新下载）后允许重试。
     */
    private static final Map<String, Long> FAILED_LOADS = new HashMap<>();

    /**
     * 标准音频（TTS）前向结果缓存：目标文本 → 帧级 logits。
     * 同一例句重录时标准发音相同，跳过第二次 wav2vec2 前向，显著缩短例句评分时间。
     */
    private static final Map<String, float[][]> STD_LOGITS_CACHE = new HashMap<>();
    private static final int STD_LOGITS_CACHE_MAX = 8;

    private CtcPhonemeScorer() {
    }

    /**
     * 执行 CTC 音素评分。
     *
     * @param context  上下文（取模型路径）
     * @param lang     语言代码（选择该语言的 CTC 模型）
     * @param standard TTS 标准发音（用于显示波形与参考置信度）
     * @param user     用户录音
     * @param words    目标文本的音素解析结果（逐词）
     * @param isWord   单词模式（true）还是例句模式（false）
     * @param textScore Whisper 文本分（-1 表示未启用）
     * @return 评分结果；模型不可用或异常时降级为文本分
     */
    public static ScoreResult score(Context context, String lang,
                                    WavReader.WavData standard, WavReader.WavData user,
                                    List<WordPhonemes> words, boolean isWord, int textScore) {
        int text = Math.max(0, textScore);
        boolean hasText = textScore >= 0;
        if (standard == null || user == null || words == null || words.isEmpty()) {
            return unavailable(text, words);
        }
        // 用户录音无实质语音时无法评分
        if (!hasVoiceEnergy(user.samples)) {
            return unavailable(text, words);
        }
        PhonemeCtcModelManager.Model model = PhonemeCtcModelManager.getSelectedModel(context, lang);
        if (model == null || !PhonemeCtcModelManager.isModelReady(context, model)) {
            Log.e(TAG, "ctc model not ready for lang=" + lang
                    + " model=" + (model == null ? "none" : model.name));
            return unavailable(text, words, "音素打分模型未下载或模型文件缺失");
        }
        try {
            CtcVocab vocab;
            if (PhonemeCtcModelManager.VOCAB_CHAR_EN.equals(model.vocabType)) {
                vocab = CtcVocab.charEn();
            } else if (PhonemeCtcModelManager.VOCAB_JSON.equals(model.vocabType)) {
                vocab = CtcVocab.fromVocabJson(PhonemeCtcModelManager.vocabFile(context, model));
            } else {
                vocab = CtcVocab.fromFile(PhonemeCtcModelManager.vocabFile(context, model));
            }
            if (vocab.size() == 0) {
                return unavailable(text, words, "词汇表为空");
            }
            // 中文等连续文字不分词：评分单元间不插入空格 token（避免字间强加停顿）
            boolean insertSpaces = !LanguageProfiles.tokenizeByCharacter(lang);
            // 编码目标序列，并记录每个词的 token 索引范围（与 words 索引严格对齐，
            // 避免个别词编码失败导致后续词错位）
            List<Integer> allTokens = new ArrayList<>();
            List<int[]> wordTokenRanges = new ArrayList<>();
            int spaceId = vocab.spaceId();
            for (int wi = 0; wi < words.size(); wi++) {
                wordTokenRanges.add(null); // 占位
            }
            for (int wi = 0; wi < words.size(); wi++) {
                if (wi > 0 && insertSpaces && spaceId >= 0) {
                    allTokens.add(spaceId);
                }
                int start = allTokens.size();
                int[] wt = vocab.encode(words.get(wi).word);
                if (wt.length == 0) {
                    continue;
                }
                for (int id : wt) {
                    allTokens.add(id);
                }
                wordTokenRanges.set(wi, new int[]{start, allTokens.size() - 1});
            }
            if (allTokens.isEmpty()) {
                return unavailable(text, words, "目标文本无法编码为音素序列");
            }
            int[] tokens = new int[allTokens.size()];
            for (int i = 0; i < tokens.length; i++) {
                tokens[i] = allTokens.get(i);
            }
            if (tokens.length == 0) {
                return unavailable(text, words, "目标文本无法编码");
            }

            OrtEnvironment env = OrtEnvironment.getEnvironment();
            OrtSession session = getSession(env, context, model);
            if (session == null) {
                Log.e(TAG, "ctc session null (load failed)");
                return unavailable(text, words, "音素打分模型加载失败");
            }
            int blankId = vocab.blankId();

            // 前向：标准与用户各得帧级 logits（标准 TTS 结果按「模型+文本」缓存，重录同一例句时跳过）
            String stdKey = buildTextKey(model, words);
            float[][] stdLogits;
            synchronized (STD_LOGITS_CACHE) {
                stdLogits = STD_LOGITS_CACHE.get(stdKey);
            }
            if (stdLogits == null) {
                stdLogits = runModel(env, session, standard);
                if (stdLogits.length > 0) {
                    synchronized (STD_LOGITS_CACHE) {
                        if (STD_LOGITS_CACHE.size() >= STD_LOGITS_CACHE_MAX) {
                            STD_LOGITS_CACHE.clear();
                        }
                        STD_LOGITS_CACHE.put(stdKey, stdLogits);
                    }
                }
            }
            float[][] usrLogits = runModel(env, session, user);
            if (stdLogits.length == 0 || usrLogits.length == 0) {
                Log.e(TAG, "runModel empty: std=" + (stdLogits == null ? "null" : stdLogits.length)
                        + " usr=" + (usrLogits == null ? "null" : usrLogits.length));
                return unavailable(text, words, "语音模型推理失败");
            }
            // 校验输出维度与词汇表一致（防止模型/vocab 不匹配导致索引错乱）
            if (stdLogits[0].length != vocab.size() || usrLogits[0].length != vocab.size()) {
                Log.e(TAG, "vocab mismatch: std V=" + stdLogits[0].length
                        + " usr V=" + usrLogits[0].length + " vocab=" + vocab.size());
                return unavailable(text, words, "模型词汇表与内置词表不匹配");
            }
            float[][] stdProbs = softmax(stdLogits);
            float[][] usrProbs = softmax(usrLogits);

            // CTC 强制对齐
            CtcForcedAlign.TokenSpan[] stdSpans = CtcForcedAlign.align(stdProbs, blankId, tokens);
            CtcForcedAlign.TokenSpan[] usrSpans = CtcForcedAlign.align(usrProbs, blankId, tokens);
            if (stdSpans.length == 0 || usrSpans.length == 0) {
                Log.e(TAG, "align empty: tokens=" + tokens.length
                        + " stdFrames=" + stdProbs.length + " usrFrames=" + usrProbs.length);
                return unavailable(text, words, "语音强制对齐失败");
            }

            // 逐词逐音素评分
            List<WordPhonemeScore> wordScores = new ArrayList<>();
            int acousticSum = 0;
            int durSum = 0;
            for (int wi = 0; wi < words.size(); wi++) {
                WordPhonemes w = words.get(wi);
                int[] tr = wordTokenRanges.get(wi);
                if (tr == null) {
                    wordScores.add(new WordPhonemeScore(w.word, false, new ArrayList<>(),
                            w.phonemeSets, 0, true));
                    continue;
                }
                int tStart = tr[0];
                int tEnd = tr[1];
                // 用户词区间（用户 CTC 帧）。
                // 放宽判定：只要词内「部分」字符对齐成功就视为读出，避免因个别字符发音偏差
                // 导致整词 0 分；未对齐的字符在音素分配时自然落到 1 分下限。
                int usrWs = Integer.MAX_VALUE;
                int usrWe = Integer.MIN_VALUE;
                boolean read = false;
                for (int i = tStart; i <= tEnd; i++) {
                    CtcForcedAlign.TokenSpan sp = usrSpans[i];
                    if (sp.startFrame < 0) {
                        continue;
                    }
                    read = true;
                    usrWs = Math.min(usrWs, sp.startFrame);
                    usrWe = Math.max(usrWe, sp.endFrame);
                }
                // 标准词区间（标准 CTC 帧）
                int stdWs = Integer.MAX_VALUE;
                int stdWe = Integer.MIN_VALUE;
                boolean stdOk = true;
                for (int i = tStart; i <= tEnd; i++) {
                    CtcForcedAlign.TokenSpan sp = stdSpans[i];
                    if (sp.startFrame < 0) {
                        stdOk = false;
                        break;
                    }
                    stdWs = Math.min(stdWs, sp.startFrame);
                    stdWe = Math.max(stdWe, sp.endFrame);
                }
                if (!stdOk) {
                    stdWs = 0;
                    stdWe = Math.max(0, stdProbs.length - 1);
                }

                // 音素边界：按字符 span 分配（避免切分落在字符间的空白帧上导致 0 分）
                int[][] usrRanges = assignPhonemeRanges(w.phonemes, usrSpans, tStart, tEnd, blankId);
                int[][] stdRanges = assignPhonemeRanges(w.phonemes, stdSpans, tStart, tEnd, blankId);

                if (!read || usrWe < usrWs) {
                    // 用户未读出该词：音素全 0 分，userRead=false；
                    // 但标准发音上该词的位置仍可用于点击定位播放（用标准帧区间）
                    List<PhonemeScore> zero = new ArrayList<>();
                    for (int k = 0; k < w.phonemes.size(); k++) {
                        Phoneme p = w.phonemes.get(k);
                        int a = stdRanges[k][0] < 0 ? 0
                                : clampFrame(stdRanges[k][0] * FRAMES_PER_CTC, stdProbs.length);
                        int b = stdRanges[k][1] < 0 ? a
                                : clampFrame(stdRanges[k][1] * FRAMES_PER_CTC, stdProbs.length);
                        zero.add(new PhonemeScore(p, 0, Grade.BAD, a, b));
                    }
                    wordScores.add(new WordPhonemeScore(w.word, true, zero,
                            w.phonemeSets, 0, false));
                    continue;
                }

                List<PhonemeScore> pScores = new ArrayList<>();
                int wSum = 0;
                int wDur = 0;
                for (int k = 0; k < w.phonemes.size(); k++) {
                    Phoneme p = w.phonemes.get(k);
                    float usrProb = probInRange(usrSpans, tStart, tEnd,
                            usrRanges[k][0], usrRanges[k][1]);
                    float stdProb = probInRange(stdSpans, tStart, tEnd,
                            stdRanges[k][0], stdRanges[k][1]);
                    int score = clamp(Math.round(100f * usrProb / Math.max(stdProb, MIN_REF_PROB)));
                    if (score < 1) {
                        // 已成功对齐到用户语音的音素给最低 1 分，避免「有波形却全 0」
                        score = 1;
                    }
                    // 标准帧显示：CTC 帧 → 10ms UI 帧
                    int stdA = clampFrame(stdRanges[k][0] * FRAMES_PER_CTC, stdProbs.length);
                    int stdB = clampFrame(stdRanges[k][1] * FRAMES_PER_CTC, stdProbs.length);
                    pScores.add(new PhonemeScore(p, score, PhonemeScore.gradeOf(score), stdA, stdB));
                    int dur = Math.max(1, usrRanges[k][1] - usrRanges[k][0] + 1);
                    wSum += score * dur;
                    wDur += dur;
                }
                int wScore = wDur > 0 ? Math.round(wSum / (float) wDur) : 0;
                wordScores.add(new WordPhonemeScore(w.word, true, pScores,
                        w.phonemeSets, wScore, true));
                acousticSum += wSum;
                durSum += wDur;
            }

            int acousticScore = durSum > 0 ? Math.round(acousticSum / (float) durSum) : text;

            // 诊断：没有任何词的音素被成功对齐（用户语音与目标不匹配/录音问题）
            String reason = null;
            if (durSum == 0) {
                reason = "未识别到目标音素，请确认录音清晰并读出目标内容";
            }

            int overall;
            if (hasText) {
                float acW = isWord ? 0.7f : 0.65f;
                float txW = isWord ? 0.3f : 0.35f;
                overall = clamp(Math.round(acW * acousticScore + txW * text));
            } else {
                overall = acousticScore;
            }
            return new ScoreResult(overall, text, acousticScore, true, wordScores,
                    null, null, reason);
        } catch (Exception e) {
            Log.e(TAG, "ctc score failed, fallback to text score: " + e.getMessage(), e);
            return unavailable(text, words, "评分异常：" + e.getMessage());
        }
    }

    // ---------------- CTC 模型推理 ----------------

    /** 获取会话（缓存复用；加载失败返回 null，并记负缓存避免反复重试）。 */
    private static OrtSession getSession(OrtEnvironment env, Context context,
                                         PhonemeCtcModelManager.Model model) {
        File modelFile = PhonemeCtcModelManager.modelFile(context, model);
        String key = modelFile.getPath();
        synchronized (SESSIONS) {
            OrtSession cached = SESSIONS.get(key);
            if (cached != null) {
                return cached;
            }
            Long failedLen = FAILED_LOADS.get(key);
            if (failedLen != null && failedLen == modelFile.length()) {
                // 已确认加载失败且模型文件未变化，不再重试
                return null;
            }
        }
        try {
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            // BASIC_OPT：基础图优化（冗余节点融合），不动 QDQ/动态量化结构，推理更快
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            // 4 线程：wav2vec2 是计算密集型（Conv/MatMul），多线程可显著缩短推理时间
            opts.setIntraOpNumThreads(4);
            // 关闭 CPU arena 与内存模式优化，降低大模型在低内存设备上加载失败的几率
            opts.setCPUArenaAllocator(false);
            opts.setMemoryPatternOptimization(false);
            OrtSession session = env.createSession(modelFile.getPath(), opts);
            synchronized (SESSIONS) {
                OrtSession existing = SESSIONS.get(key);
                if (existing != null) {
                    session.close();
                    return existing;
                }
                SESSIONS.put(key, session);
                FAILED_LOADS.remove(key);
            }
            return session;
        } catch (Throwable t) {
            // 大模型（303MB 的 XLSR-53）加载失败可能是 OutOfMemoryError（Error 而非 Exception），
            // 若漏出去会击穿调用方 catch (Exception) 直接崩应用；这里统一降级为「模型不可用」
            Log.e(TAG, "load ctc model failed: " + modelFile.getPath()
                    + " msg=" + t.getMessage(), t);
            synchronized (SESSIONS) {
                FAILED_LOADS.put(key, modelFile.length());
            }
            return null;
        }
    }

    /**
     * 释放指定模型的推理会话与相关缓存（删除模型后调用）。
     * 会话不淘汰时，切换/删除模型后旧的 OrtSession 仍常驻内存（Large 模型可达数百 MB）。
     */
    public static void releaseSession(Context context, PhonemeCtcModelManager.Model model) {
        if (model == null) {
            return;
        }
        String key = PhonemeCtcModelManager.modelFile(context, model).getPath();
        OrtSession session;
        synchronized (SESSIONS) {
            session = SESSIONS.remove(key);
            FAILED_LOADS.remove(key);
        }
        if (session != null) {
            try {
                session.close();
            } catch (Exception ignored) {
            }
        }
        // 标准音频 logits 缓存的 key 含模型标识，模型删除后整个缓存都可能失效
        synchronized (STD_LOGITS_CACHE) {
            STD_LOGITS_CACHE.clear();
        }
    }

    /** 前向一段音频，返回帧级 logits [T][V]。 */
    private static float[][] runModel(OrtEnvironment env, OrtSession session,
                                      WavReader.WavData wav) throws OrtException {
        float[] samples = resample(wav.samples, wav.sampleRate, TARGET_SAMPLE_RATE);
        if (samples.length == 0) {
            return new float[0][0];
        }
        // HuggingFace wav2vec2 processor 默认零均值单位方差归一化，匹配模型训练/使用约定
        samples = normalizeSamples(samples);
        FloatBuffer buf = FloatBuffer.wrap(samples);
        String inputName = null;
        for (String name : session.getInputNames()) {
            inputName = name;
            break;
        }
        if (inputName == null) {
            return new float[0][0];
        }
        Map<String, OnnxTensor> inputs = new HashMap<>();
        try (OnnxTensor input = OnnxTensor.createTensor(env, buf, new long[]{1, samples.length})) {
            inputs.put(inputName, input);
            try (OrtSession.Result result = session.run(inputs)) {
                if (result.size() == 0) {
                    return new float[0][0];
                }
                OnnxTensor out = (OnnxTensor) result.get(0);
                Object value = out.getValue();
                if (value instanceof float[][][]) {
                    float[][][] arr = (float[][][]) value;
                    int T = arr[0].length;
                    int V = arr[0][0].length;
                    float[][] logits = new float[T][V];
                    for (int t = 0; t < T; t++) {
                        System.arraycopy(arr[0][t], 0, logits[t], 0, V);
                    }
                    return logits;
                }
            }
        }
        return new float[0][0];
    }

    /** softmax（沿词汇表维），返回 [T][V]。 */
    private static float[][] softmax(float[][] logits) {
        int T = logits.length;
        int V = logits[0].length;
        float[][] p = new float[T][V];
        for (int t = 0; t < T; t++) {
            float max = logits[t][0];
            for (int v = 1; v < V; v++) {
                if (logits[t][v] > max) {
                    max = logits[t][v];
                }
            }
            double sum = 0.0;
            for (int v = 0; v < V; v++) {
                p[t][v] = (float) Math.exp(logits[t][v] - max);
                sum += p[t][v];
            }
            for (int v = 0; v < V; v++) {
                p[t][v] /= (float) sum;
            }
        }
        return p;
    }

    // ---------------- 音素切分与得分 ----------------

    /**
     * 词内音素边界：把该词的字符对齐区间按音素时长权重分配给各音素，
     * 音素区间 = 其名下所有字符 span 的并集（帧区间）。
     * <p>
     * 相比在词区间上按时长先验硬切，这样能保证每个音素区间都落在真实被激活的
     * 字符帧上，避免音素边界切到字符间的空白（blank）帧导致该音素概率为 0。
     *
     * @param phonemes 该词音素序列
     * @param spans    CTC 对齐结果（与该词 token 对应）
     * @param tStart   该词第一个 token 在 spans 中的索引（含）
     * @param tEnd     该词最后一个 token 在 spans 中的索引（含）
     * @return 每音素 [startFrame, endFrame]；未分配到有效字符时为 [-1,-1]
     */
    private static int[][] assignPhonemeRanges(List<Phoneme> phonemes,
                                               CtcForcedAlign.TokenSpan[] spans,
                                               int tStart, int tEnd, int blankId) {
        int n = phonemes.size();
        int[][] ranges = new int[n][2];
        if (n <= 0) {
            return ranges;
        }
        // 收集该词的有效字符 span（tokenIdx, start, end）
        List<int[]> valid = new ArrayList<>();
        for (int i = tStart; i <= tEnd; i++) {
            CtcForcedAlign.TokenSpan sp = spans[i];
            if (sp.startFrame < 0 || sp.tokenId == blankId) {
                continue;
            }
            valid.add(new int[]{sp.startFrame, sp.endFrame});
        }
        if (valid.isEmpty()) {
            for (int k = 0; k < n; k++) {
                ranges[k][0] = ranges[k][1] = -1;
            }
            return ranges;
        }
        int m = valid.size();
        // 音素时长权重 → 累积上界
        float[] w = new float[n];
        float sum = 0f;
        for (int k = 0; k < n; k++) {
            w[k] = Math.max(0f, phonemes.get(k).durationWeight);
            sum += w[k];
        }
        if (sum <= 0f) {
            for (int k = 0; k < n; k++) {
                w[k] = 1f;
            }
            sum = n;
        }
        float[] upper = new float[n];
        float acc = 0f;
        for (int k = 0; k < n; k++) {
            acc += w[k];
            upper[k] = acc / sum;
        }
        // 把字符索引按权重边界分给各音素（round 取整避免相邻音素重叠）
        for (int k = 0; k < n; k++) {
            int cStart = Math.round((k == 0 ? 0f : upper[k - 1]) * m);
            int cEnd = Math.round(upper[k] * m) - 1;
            if (cEnd < cStart) {
                cEnd = cStart;
            }
            if (cStart >= m) {
                cStart = m - 1;
            }
            int minS = Integer.MAX_VALUE;
            int maxE = Integer.MIN_VALUE;
            for (int c = cStart; c <= cEnd && c < m; c++) {
                minS = Math.min(minS, valid.get(c)[0]);
                maxE = Math.max(maxE, valid.get(c)[1]);
            }
            if (minS == Integer.MAX_VALUE) {
                ranges[k][0] = ranges[k][1] = -1;
            } else {
                ranges[k][0] = minS;
                ranges[k][1] = maxE;
            }
        }
        return ranges;
    }

    /** 计算 token 区间 [tStart,tEnd] 中落在 [a,b]（帧区间）内的 token 的时长加权平均概率。 */
    private static float probInRange(CtcForcedAlign.TokenSpan[] spans, int tStart, int tEnd,
                                     int a, int b) {
        double sum = 0.0;
        int weight = 0;
        for (int i = tStart; i <= tEnd; i++) {
            CtcForcedAlign.TokenSpan sp = spans[i];
            if (sp.startFrame < 0) {
                continue;
            }
            int ovlStart = Math.max(sp.startFrame, a);
            int ovlEnd = Math.min(sp.endFrame, b);
            int ovl = ovlEnd - ovlStart + 1;
            if (ovl > 0) {
                sum += ovl * sp.avgProb;
                weight += ovl;
            }
        }
        return weight > 0 ? (float) (sum / weight) : 0f;
    }

    // ---------------- 工具 ----------------

    private static boolean hasVoiceEnergy(float[] samples) {
        if (samples == null || samples.length == 0) {
            return false;
        }
        float peak = 0f;
        float sumSq = 0f;
        for (float s : samples) {
            float a = Math.abs(s);
            if (a > peak) {
                peak = a;
            }
            sumSq += s * s;
        }
        float rms = (float) Math.sqrt(sumSq / samples.length);
        return peak > 0.1f || rms > 0.02f;
    }

    /**
     * 标准前向结果缓存的 key：模型标识 + 目标词序列。
     * <p>
     * 必须带模型标识——切换打分模型后仍命中旧模型的帧级 logits 会因输出维度不同
     * （base-960h 32 / xlsr 33）导致维度校验失败，静默降级为纯文本分。
     */
    private static String buildTextKey(PhonemeCtcModelManager.Model model, List<WordPhonemes> words) {
        String prefix = model.lang + "/" + model.name + "|";
        StringBuilder sb = new StringBuilder(prefix);
        for (WordPhonemes w : words) {
            if (sb.length() > prefix.length()) {
                sb.append(' ');
            }
            sb.append(w.word);
        }
        return sb.toString();
    }

    /** 零均值单位方差归一化（HuggingFace wav2vec2 processor 默认 do_normalize=true）。 */
    private static float[] normalizeSamples(float[] in) {
        if (in == null || in.length == 0) {
            return in;
        }
        double mean = 0.0;
        for (float s : in) {
            mean += s;
        }
        mean /= in.length;
        double var = 0.0;
        for (float s : in) {
            double d = s - mean;
            var += d * d;
        }
        var /= in.length;
        double std = Math.sqrt(var);
        if (std < 1e-5) {
            return in; // 全静音，保持原样避免除零
        }
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            out[i] = (float) ((in[i] - mean) / std);
        }
        return out;
    }

    /** 线性插值重采样（乘法用 double 避免大数组时 int 溢出）。 */
    private static float[] resample(float[] in, int inRate, int outRate) {
        if (in == null || in.length == 0) {
            return in;
        }
        if (inRate == outRate) {
            return in;
        }
        int outLen = Math.max(1, (int) Math.ceil(in.length * (double) outRate / inRate));
        float[] out = new float[outLen];
        for (int i = 0; i < outLen; i++) {
            double pos = i * (double) inRate / outRate;
            int i0 = (int) pos;
            int i1 = Math.min(i0 + 1, in.length - 1);
            float frac = (float) (pos - i0);
            out[i] = in[i0] * (1f - frac) + in[i1] * frac;
        }
        return out;
    }

    private static int clampFrame(int v, int ctcFrames) {
        return Math.max(0, Math.min(v, ctcFrames * FRAMES_PER_CTC - 1));
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }

    private static ScoreResult unavailable(int textScore, List<WordPhonemes> words) {
        return unavailable(textScore, words, null);
    }

    private static ScoreResult unavailable(int textScore, List<WordPhonemes> words, String reason) {
        int s = Math.max(0, textScore);
        List<WordPhonemeScore> ws = new ArrayList<>();
        for (WordPhonemes w : words) {
            ws.add(new WordPhonemeScore(w.word, false, new ArrayList<>(), 0, false));
        }
        return new ScoreResult(s, s, s, false, ws, null, null, reason);
    }
}
