package com.mmjang.ankihelper.ui.translation;

import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.ai.AIServerConfig;
import com.mmjang.ankihelper.data.ai.LLMBackend;
import com.mmjang.ankihelper.util.Trace;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class AITranslator implements Translator {

    private static final String TAG = "AITranslator";
    private static final float TEMPERATURE = 0.1f;

    private LLMBackend backend;
    private String model;
    private String configId;

    public AITranslator() {
        initBackend();
    }

    private void initBackend() {
        AIServiceManager mgr = AIServiceManager.getInstance();
        if (!mgr.isReady()) {
            backend = null;
            model = null;
            configId = null;
            return;
        }
        AIServerConfig config = mgr.getCurrentConfig();
        if (config == null) {
            backend = null;
            model = null;
            configId = null;
            return;
        }
        this.backend = new LLMBackend(config.getBaseUrl(), config.getApiKey());
        this.model = config.getModel();
        this.configId = config.getId();
    }

    private void ensureBackend() {
        AIServiceManager mgr = AIServiceManager.getInstance();
        AIServerConfig current = mgr.getCurrentConfig();
        if (current != null) {
            if (!current.getId().equals(configId)) {
                initBackend();
            }
        } else {
            backend = null;
            model = null;
            configId = null;
        }
    }

    private String mapLang(String code) {
        if (code == null || code.isEmpty() || "auto".equals(code)) return "";
        switch (code) {
            case "zh": return "中文";
            case "en": return "英文";
            case "rus": return "俄文";
            case "fra": return "法文";
            case "deu": return "德文";
            case "spa": return "西班牙文";
            case "jpn": return "日文";
            case "kor": return "韩文";
            case "tha": return "泰文";
            default: return code;
        }
    }

    @Override
    public String translate(String query) {
        return translate(query, getAuto(), getZh());
    }

    @Override
    public String translate(String query, String from, String to) {
        ensureBackend();
        if (backend == null || model == null || model.isEmpty()) {
            return "⚠️ AI 翻译未就绪，请先在 AI 词典设置中配置并启用 AI 服务";
        }

        String fromLang = mapLang(from);
        String toLang = mapLang(to);

        String systemPrompt = "你是一个翻译引擎。请将用户输入的文本从"
                + (fromLang.isEmpty() ? "自动检测的语言" : fromLang)
                + "翻译为" + toLang + "。\n"
                + "请只输出翻译结果，不要输出任何解释、备注或额外内容。\n"
                + "如果原文已经是" + toLang + "，直接输出原文。";

        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", query));

        try {
            Trace.i(TAG, "Calling AI translate: " + from + " -> " + to);
            String result = backend.chatCompletion(messages, model, TEMPERATURE);
            if (result != null) {
                result = result.trim();
            }
            return result != null ? result : "";
        } catch (IOException e) {
            Trace.e(TAG, "AI translate failed: " + e.getMessage());
            return "⚠️ 翻译失败: " + e.getMessage();
        }
    }

    @Override
    public String name() {
        return "AI 翻译";
    }

    @Override
    public String getZh() { return "zh"; }
    @Override
    public String getAuto() { return "auto"; }
    @Override
    public String getEn() { return "en"; }
    @Override
    public String getRus() { return "rus"; }
    @Override
    public String getFra() { return "fra"; }
    @Override
    public String getDeu() { return "deu"; }
    @Override
    public String getSpa() { return "spa"; }
    @Override
    public String getJpn() { return "jpn"; }
    @Override
    public String getKor() { return "kor"; }
    @Override
    public String getTha() { return "tha"; }
}
