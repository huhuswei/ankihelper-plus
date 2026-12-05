package com.mmjang.ankihelper.data.ai;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;

import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.util.AnkiCardMedia;
import com.mmjang.ankihelper.util.Trace;

import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.json.JSONObject;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public class AIServiceManager {

    private static final String TAG = "AIServiceManager";
    private static final float DEFAULT_TEMPERATURE = 0.3f;

    // ==================== Default System Prompts ====================

    public static final String DEFAULT_LOOKUP_SYSTEM_PROMPT =
            "你是一个词典助手。根据单词所在的上下文（截取的原句），分析该单词在原句中的用法。\n"
            + "请使用 Markdown 格式回复，不要使用 JSON 格式。结构如下：\n"
            + "# 单词\n"
            + "/音标/  *词性*\n"
            + "**词性**：（该单词在句中是什么词性，如动词/名词/形容词等，并解释原因）\n"
            + "**释义**：（该单词在句中的具体含义，结合上下文给出准确解释）\n"
            + "**语境**：（分析该词在句中的使用场景、语气、情感色彩等）\n"
            + "**逻辑**：（该词在句中与其他成分的逻辑关系，如因果、转折、并列等）\n"
            + "**搭配**：（列出该词在句中及常见的固定搭配、短语结构）\n"
            + "> 例句\n"
            + "例句翻译";

    public static final String DEFAULT_CONTEXTUAL_SYSTEM_PROMPT =
            "你是一个词典助手。请分析单词或短语 {{单词}} 在句子{{上下文}}中的具体含义，严格按以下三行输出，"
            + "不要任何其他内容、不要 Markdown 符号、不要序号。请严格按照要求输出：\n"
            + "词性：<用单词语言描述>.<br/>\n"
            + "单词语言的释义：<单词用单词语言解释><br/>\n"
            + "释义：<b><单词给中文翻译，中文词语给单词语言翻译></b>";

    /** 非 AI 词典的「AI 标注」系统提示词：让模型从候选释义项中挑出符合当前语境的项。 */
    public static final String DEFAULT_ANNOTATE_SYSTEM_PROMPT =
            "你是一名词典释义标注助手。用户会给出一个单词/短语、它所在的例句（上下文），"
            + "以及从多本词典中抽取的候选释义项。\n"
            + "请找出哪些释义项与这个单词在例句中的具体用法相符，用于在词典结果中高亮标注。\n"
            + "规则：\n"
            + "1. 只选择真正符合例句语境的释义项；不要选择词头、音标、词性标题、例句、搭配、近义词等非释义内容。\n"
            + "2. 同一张卡片最多选择 3 项；没有匹配项的卡片不要输出。\n"
            + "3. 只输出 JSON，不要 Markdown 代码块，不要任何解释文字。格式：\n"
            + "{\"matches\":[{\"card\":0,\"item\":1,\"reason\":\"与例句中……的用法相符\"}]}\n"
            + "4. card 和 item 必须是候选列表中出现的编号；reason 用中文，20 字以内。\n"
            + "5. 如果没有任何释义项匹配，输出 {\"matches\":[]}。";

    public static final String DEFAULT_ENHANCE_SYSTEM_PROMPT =
            "你是一个语言学习助手。根据单词的词典释义，提供补充学习材料。\n"
            + "请使用 Markdown 格式回复，包含以下内容（用合适的 Markdown 标题和格式）：\n"
            + "## 用法说明\n"
            + "（语法特点、常见搭配、使用场景等）\n"
            + "## 易混淆词辨析\n"
            + "（对比该单词与近义词的区别）\n"
            + "## 常用搭配\n"
            + "（列出 2-3 个常见搭配和短语）\n"
            + "## 额外例句\n"
            + "（提供 2-3 个典型例句）\n"
            + "## 记忆技巧\n"
            + "（记忆技巧或词源说明）\n"
            + "注意：没有合适内容时可省略该章节。";

    private static AIServiceManager instance;

    private Settings settings;
    private AIServerConfig currentConfig;
    private LLMBackend backend;
    private boolean initialized = false;
    private String currentContext = "";

    private AIServiceManager() {}

    public static synchronized AIServiceManager getInstance() {
        if (instance == null) {
            instance = new AIServiceManager();
        }
        return instance;
    }

    public void init(Context context) {
        settings = Settings.getInstance(context);
        loadConfig();
        // 将卡片模板依赖的 JS 复制到 AnkiDroid collection.media，避免卡片联网加载
        AnkiCardMedia.ensureInstalledAsync(context);
        initialized = true;
    }

    // ==================== Cache 设置（动态读取，设置变更立即生效） ====================

    private boolean cacheEnabled() {
        return settings != null && settings.getAiCacheEnable();
    }

    private int cacheTtlDays() {
        return settings != null ? settings.getAiCacheTtl() : 1;
    }

    // ==================== Context ====================

    /**
     * Set the context for the next lookup.
     * Called by PopupActivity before calling wordLookup on AIDict.
     */
    public void setCurrentContext(String context) {
        this.currentContext = context != null ? context : "";
    }

    /**
     * Get and clear the current context.
     */
    public String getCurrentContext() {
        String ctx = currentContext;
        currentContext = "";
        return ctx;
    }

    // ==================== Config ====================

    private void loadConfig() {
        String currentId = settings.getAiCurrentConfigId();
        List<AIServerConfig> configs = settings.getAiServerConfigs();
        currentConfig = null;
        if (currentId != null && !currentId.isEmpty() && configs != null) {
            for (AIServerConfig config : configs) {
                if (config.getId().equals(currentId)) {
                    currentConfig = config;
                    break;
                }
            }
        }
        // Auto-select first available model when current model is empty
        if (currentConfig != null) {
            String model = currentConfig.getModel();
            List<String> models = currentConfig.getModels();
            if ((model == null || model.isEmpty()) && models != null && !models.isEmpty()) {
                currentConfig.setModel(models.get(0));
                // Persist the auto-selection so it survives restart
                saveCurrentConfig(currentConfig);
            }
        }
        rebuildBackend();
    }

    private void rebuildBackend() {
        if (currentConfig != null
                && currentConfig.getBaseUrl() != null && !currentConfig.getBaseUrl().isEmpty()
                && currentConfig.getApiKey() != null && !currentConfig.getApiKey().isEmpty()) {
            backend = new LLMBackend(currentConfig.getBaseUrl(), currentConfig.getApiKey());
        } else {
            backend = null;
        }
    }

    public boolean isEnabled() {
        return initialized && settings != null && settings.getAiEnable();
    }

    public void setEnabled(boolean enable) {
        if (settings != null) {
            settings.setAiEnable(enable);
        }
    }

    public boolean isReady() {
        return isEnabled() && currentConfig != null
                && currentConfig.getModel() != null && !currentConfig.getModel().isEmpty()
                && backend != null;
    }

    public AIServerConfig getCurrentConfig() {
        return currentConfig;
    }

    public void saveCurrentConfig(AIServerConfig config) {
        this.currentConfig = config;
        if (settings == null) return;

        List<AIServerConfig> configs = settings.getAiServerConfigs();
        if (configs == null) configs = new ArrayList<>();

        boolean found = false;
        for (int i = 0; i < configs.size(); i++) {
            if (configs.get(i).getId().equals(config.getId())) {
                configs.set(i, config);
                found = true;
                break;
            }
        }
        if (!found) {
            configs.add(config);
        }
        settings.setAiServerConfigs(configs);
        settings.setAiCurrentConfigId(config.getId());
        rebuildBackend();
    }

    public List<AIServerConfig> getAllConfigs() {
        if (settings == null) return new ArrayList<>();
        List<AIServerConfig> configs = settings.getAiServerConfigs();
        return configs != null ? configs : new ArrayList<>();
    }

    public void deleteConfig(String configId) {
        if (settings == null) return;
        List<AIServerConfig> configs = settings.getAiServerConfigs();
        if (configs == null) return;
        configs.removeIf(c -> c.getId().equals(configId));
        settings.setAiServerConfigs(configs);
        if (currentConfig != null && currentConfig.getId().equals(configId)) {
            currentConfig = null;
            backend = null;
            settings.setAiCurrentConfigId("");
        }
    }

    // ==================== Cache ====================

    /**
     * AI 缓存表 aicacheentry 归【外部】数据库（ExternalDatabase 管理，与 LitePal 的内部库是不同文件）。
     * 建表与读写全部走原生 SQLite，绝不经过 LitePal，避免「外部库建表、内部库查询」的 no such table 问题。
     */
    private static final String SQL_CREATE_AICACHE_TABLE =
            "CREATE TABLE IF NOT EXISTS aicacheentry (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "cacheKey TEXT UNIQUE, " +
            "word TEXT, " +
            "context TEXT, " +
            "resultJson TEXT, " +
            "createdAt INTEGER, " +
            "ttlDays INTEGER)";

    private boolean sAICacheTableChecked = false;

    /** 安全获取外部数据库；外部存储不可用等异常时返回 null（缓存静默失效，不崩溃）。 */
    private SQLiteDatabase safeGetDb() {
        try {
            return ExternalDatabase.getInstance().getDatabase();
        } catch (Exception e) {
            Trace.e(TAG, "Failed to get external database: " + e.getMessage());
            return null;
        }
    }

    /** 确保 aicacheentry 表存在（外部库）。 */
    private void ensureAICacheTable() {
        if (sAICacheTableChecked) {
            return;
        }
        SQLiteDatabase db = safeGetDb();
        if (db != null) {
            try {
                db.execSQL(SQL_CREATE_AICACHE_TABLE);
            } catch (Exception e) {
                Trace.e(TAG, "Failed to ensure AI cache table: " + e.getMessage());
            }
        }
        sAICacheTableChecked = true;
    }

    public void clearCache() {
        ensureAICacheTable();
        SQLiteDatabase db = safeGetDb();
        if (db == null) {
            return;
        }
        try {
            db.delete("aicacheentry", null, null);
        } catch (Exception e) {
            Trace.e(TAG, "Failed to clear cache: " + e.getMessage());
        }
    }

    // ==================== LookupResult ====================

    public static class LookupResult {
        public String word;
        public String content;      // AI dictionary result as markdown
        public String note;         // AI enhance content as markdown
        public String displayHtml;  // combined markdown for WebView
    }

    // ==================== Core Lookup ====================

    private String getLookupSystemPrompt() {
        if (settings != null) {
            String custom = settings.getAiLookupSystemPrompt();
            if (custom != null && !custom.trim().isEmpty()) {
                return custom.trim();
            }
        }
        return DEFAULT_LOOKUP_SYSTEM_PROMPT;
    }

    private String getEnhanceSystemPrompt() {
        if (settings != null) {
            String custom = settings.getAiEnhanceSystemPrompt();
            if (custom != null && !custom.trim().isEmpty()) {
                return custom.trim();
            }
        }
        return DEFAULT_ENHANCE_SYSTEM_PROMPT;
    }

    private String getContextualSystemPrompt() {
        if (settings != null) {
            String custom = settings.getAiContextualSystemPrompt();
            if (custom != null && !custom.trim().isEmpty()) {
                return custom.trim();
            }
        }
        return DEFAULT_CONTEXTUAL_SYSTEM_PROMPT;
    }

    /**
     * Replace template variables {{单词}} and {{上下文}} with actual values.
     */
    private String resolveTemplate(String template, String word, String context) {
        String result = template;
        if (word != null) result = result.replace("{{单词}}", word);
        if (context != null) result = result.replace("{{上下文}}", context);
        return result;
    }

    /**
     * AI word lookup with context-aware caching.
     *
     * @param word    the word to look up
     * @param context the surrounding text (can be null or empty)
     * @return LookupResult, or null if lookup fails or AI is disabled
     */
    public LookupResult lookup(String word, String context) {
        if (!isReady()) {
            Trace.e(TAG, "AI not ready, cannot lookup");
            return null;
        }

        String ctx = context != null ? context : "";

        // 1. Try cache
        if (cacheEnabled()) {
            LookupResult cached = getFromCache(word, ctx);
            if (cached != null) {
                Trace.i(TAG, "Cache hit for word=" + word);
                return cached;
            }
        }

        // 2. Call LLM
        String llmResponse = callLLM(word, ctx);
        if (llmResponse == null || llmResponse.isEmpty()) {
            return null;
        }

        // 3. Parse response into LookupResult
        LookupResult result = parseResponse(word, llmResponse);
        if (result == null) {
            return null;
        }

        // 4. Write cache
        if (cacheEnabled()) {
            saveToCache(word, ctx, result);
        }

        return result;
    }

    /**
     * AI-powered dictionary lookup with streaming output.
     * Callbacks fire on the LLMBackend's background thread (not UI thread).
     */
    public void lookupStream(String word, String context, LLMBackend.StreamCallback callback,
                              Thread[] threadOut) {
        if (!isReady()) {
            callback.onError(new IOException("AI 服务未就绪"));
            return;
        }

        String ctx = context != null ? context : "";

        // Check cache
        if (cacheEnabled()) {
            LookupResult cached = getFromCache(word, ctx);
            if (cached != null) {
                callback.onChunk(cached.content);
                callback.onComplete(cached.content);
                return;
            }
        }

        String systemPrompt = resolveTemplate(getLookupSystemPrompt(), word, context);

        String userMessage = "单词: " + word + "\n"
                + (ctx.isEmpty() ? "" : "上下文: " + ctx + "\n")
                + "请提供该单词的词典信息（Markdown格式）";

        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", userMessage));

        Trace.i(TAG, "Calling LLM for lookupStream, word=" + word);
        backend.chatCompletionStream(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE,
            new LLMBackend.StreamCallback() {
                @Override
                public void onChunk(String delta) {
                    callback.onChunk(delta);
                }

                @Override
                public void onComplete(String fullContent) {
                    String trimmed = fullContent.trim();
                    Trace.i(TAG, "Lookup stream complete, word=" + word + ", length=" + trimmed.length());
                    callback.onComplete(trimmed);

                    // Write cache
                    if (cacheEnabled() && !trimmed.isEmpty()) {
                        LookupResult result = parseResponse(word, trimmed);
                        if (result != null) {
                            saveToCache(word, ctx, result);
                        }
                    }
                }

                @Override
                public void onError(IOException error) {
                    Trace.e(TAG, "Lookup stream failed: " + error.getMessage());
                    callback.onError(error);
                }
            }, threadOut);
    }

    private String callLLM(String word, String context) {
        if (backend == null || currentConfig == null) {
            return null;
        }

        String systemPrompt = resolveTemplate(getLookupSystemPrompt(), word, context);

        String userMessage = "单词: " + word + "\n"
                + (context.isEmpty() ? "" : "上下文: " + context + "\n")
                + "请提供该单词的词典信息（Markdown格式）";

        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", userMessage));

        try {
            Trace.i(TAG, "Calling LLM for word=" + word);
            return backend.chatCompletion(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE);
        } catch (IOException e) {
            Trace.e(TAG, "LLM call failed: " + e.getMessage());
            return null;
        }
    }

    private LookupResult parseResponse(String word, String response) {
        LookupResult result = new LookupResult();
        result.word = word;
        // LLM already returns markdown directly — no JSON parsing needed
        String md = response.trim();
        result.content = md;
        result.displayHtml = md;
        return result;
    }

    // ==================== Cache Helpers ====================

    private String generateCacheKey(String word, String context) {
        String raw = word + "|||" + (context != null ? context : "");
        return md5(raw);
    }

    private LookupResult getFromCache(String word, String context) {
        ensureAICacheTable();
        String key = generateCacheKey(word, context);
        SQLiteDatabase db = safeGetDb();
        if (db == null) {
            return null;
        }
        Cursor c = null;
        try {
            c = db.query("aicacheentry",
                    new String[]{"resultJson", "createdAt", "ttlDays"},
                    "cacheKey = ?", new String[]{key}, null, null, null, "1");
            if (c.moveToFirst()) {
                long createdAt = c.getLong(1);
                int ttlDays = c.getInt(2);
                long age = System.currentTimeMillis() - createdAt;
                long ttlMs = ttlDays * 24L * 60 * 60 * 1000;
                if (age > ttlMs) {
                    db.delete("aicacheentry", "cacheKey = ?", new String[]{key});
                    return null;
                }
                JSONObject obj = new JSONObject(c.getString(0));
                LookupResult result = new LookupResult();
                result.word = obj.optString("word", word);
                result.content = obj.optString("content", "");
                result.note = obj.optString("note", "");
                result.displayHtml = obj.optString("displayHtml", "");
                return result;
            }
        } catch (Exception e) {
            Trace.e(TAG, "Failed to deserialize cache: " + e.getMessage());
            db.delete("aicacheentry", "cacheKey = ?", new String[]{key});
            return null;
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    private void saveToCache(String word, String context, LookupResult result) {
        ensureAICacheTable();
        try {
            JSONObject obj = new JSONObject();
            obj.put("word", result.word);
            obj.put("content", result.content);
            obj.put("note", result.note);
            obj.put("displayHtml", result.displayHtml);

            String cacheKey = generateCacheKey(word, context);

            SQLiteDatabase db = safeGetDb();
            if (db == null) {
                return;
            }
            // 先删除同 key 旧记录（cacheKey 唯一），避免更新失败导致缓存陈旧
            db.delete("aicacheentry", "cacheKey = ?", new String[]{cacheKey});
            ContentValues cv = new ContentValues();
            cv.put("cacheKey", cacheKey);
            cv.put("word", word);
            cv.put("context", context != null ? context : "");
            cv.put("resultJson", obj.toString());
            cv.put("createdAt", System.currentTimeMillis());
            cv.put("ttlDays", cacheTtlDays());
            db.insert("aicacheentry", null, cv);
        } catch (Exception e) {
            Trace.e(TAG, "Failed to save cache: " + e.getMessage());
        }
    }

    /** 增强内容缓存 key：包含现有词典释义内容，释义变化时增强结果也区分。 */
    private String generateEnhanceCacheKey(String word, String context, String existingContent) {
        return md5("enhance|||" + word + "|||" + (context != null ? context : "")
                + "|||" + (existingContent != null ? existingContent : ""));
    }

    /** 读取字符串缓存（用于增强等非 LookupResult 内容），命中且未过期返回内容，否则 null。 */
    private String getStringCache(String key) {
        ensureAICacheTable();
        SQLiteDatabase db = safeGetDb();
        if (db == null) {
            return null;
        }
        Cursor c = null;
        try {
            c = db.query("aicacheentry",
                    new String[]{"resultJson", "createdAt", "ttlDays"},
                    "cacheKey = ?", new String[]{key}, null, null, null, "1");
            if (c.moveToFirst()) {
                long createdAt = c.getLong(1);
                int ttlDays = c.getInt(2);
                long age = System.currentTimeMillis() - createdAt;
                long ttlMs = ttlDays * 24L * 60 * 60 * 1000;
                if (age > ttlMs) {
                    db.delete("aicacheentry", "cacheKey = ?", new String[]{key});
                    return null;
                }
                return c.getString(0);
            }
        } catch (Exception e) {
            Trace.e(TAG, "Failed to read cache: " + e.getMessage());
            return null;
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    /** 写入字符串缓存（先删除同 key 旧记录避免唯一冲突）。 */
    private void saveStringCache(String key, String word, String context, String content) {
        ensureAICacheTable();
        try {
            SQLiteDatabase db = safeGetDb();
            if (db == null) {
                return;
            }
            db.delete("aicacheentry", "cacheKey = ?", new String[]{key});
            ContentValues cv = new ContentValues();
            cv.put("cacheKey", key);
            cv.put("word", word);
            cv.put("context", context != null ? context : "");
            cv.put("resultJson", content);
            cv.put("createdAt", System.currentTimeMillis());
            cv.put("ttlDays", cacheTtlDays());
            db.insert("aicacheentry", null, cv);
        } catch (Exception e) {
            Trace.e(TAG, "Failed to save cache: " + e.getMessage());
        }
    }

    // ==================== AI Enhance (Markdown) ====================

    private final Parser mdParser = Parser.builder()
            .extensions(java.util.Collections.singletonList(TablesExtension.create()))
            .build();
    private final HtmlRenderer mdHtmlRenderer = HtmlRenderer.builder().build();

    /**
     * Convert markdown text to HTML for WebView display.
     */
    public String markdownToHtml(String markdown) {
        if (markdown == null) return "";
        Node document = mdParser.parse(markdown);
        return mdHtmlRenderer.render(document);
    }

    /**
     * Safely escape a string for use as a JavaScript template literal.
     */
    public static String jsEscape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("`", "\\`")
                .replace("${", "\\${")
                // 模型输出里可能出现 </script>，放进 <script> 内联模板字符串会提前闭合标签
                .replace("</", "<\\/");
    }

    // Shared CSS for WebView content rendering (used by both markdown and HTML modes)
    /**
     * AI 词典 Markdown 渲染样式：跟随 App 主题色的卡片风格。
     * --accent / --accent-rgb 由 wrapMarkdownForWebView 按当前主题色动态注入。
     */
    private static final String WEBVIEW_CSS =
            ":root{"
            + "--base-font:serif;"
            + "--code-font:'SFMono-Regular',Consolas,'Liberation Mono',Menlo,monospace;"
            + "--text:#1f1f24;"
            + "--muted:#6b6b76;"
            + "--border:rgba(0,0,0,.06);"
            + "--page-bg:transparent;"
            + "--item-bg:rgba(255,255,255,.62);"
            + "--item-border:rgba(0,0,0,.04);"
            + "--example-bg:rgba(var(--accent-rgb),.08);"
            + "}"
            + "html.dark-app{"
            + "--text:#d9d9e0;"
            + "--muted:#9aa0a6;"
            + "--border:rgba(255,255,255,.08);"
            + "--page-bg:#0d0d0d;"
            + "--item-bg:rgba(255,255,255,.055);"
            + "--item-border:rgba(255,255,255,.06);"
            + "--example-bg:rgba(var(--accent-rgb),.12);"
            + "}"
            + "*{box-sizing:border-box;}"
            + "html,body{margin:0;padding:0;}"
            + "body{font-family:var(--base-font);font-size:16px;text-align:left;color:var(--text);"
            + "background-color:var(--page-bg);"
            + "background-image:linear-gradient(180deg,rgba(var(--accent-rgb),.07) 0%,rgba(var(--accent-rgb),.015) 55%,rgba(var(--accent-rgb),0) 100%);"
            + "padding:14px 16px 18px;}"
            + "#content{line-height:1.7;font-size:16px;overflow-wrap:break-word;color:var(--text);}"
            + "#content>h1:first-child{position:relative;font-size:1.6em;font-weight:700;color:var(--text);"
            + "margin:0 0 8px;padding-left:14px;line-height:1.2;letter-spacing:0;}"
            + "#content>h1:first-child::before{content:\"\";position:absolute;left:0;top:4px;bottom:4px;width:4px;border-radius:4px;"
            + "background:linear-gradient(180deg,var(--accent),rgba(var(--accent-rgb),.35));}"
            + "#content h1{font-size:1.3em;margin:12px 0 6px;color:var(--text);font-weight:600;}"
            + "#content h2{font-size:1.15em;margin:14px 0 6px;font-weight:600;padding-bottom:3px;border-bottom:1px solid var(--border);}"
            + "#content h3{font-size:1.05em;margin:12px 0 4px;font-weight:600;}"
            + "#content h4,#content h5,#content h6{font-size:1em;margin:10px 0 4px;font-weight:600;}"
            + "#content p{margin:4px 0 10px;}"
            + "#content .field-label{color:var(--accent);font-weight:600;}"
            + "#content a{color:var(--accent);text-decoration:none;}"
            + "#content a:hover{text-decoration:underline;}"
            + "#content blockquote{position:relative;overflow:hidden;margin:12px 0;"
            + "padding:14px 46px 14px 18px;background:var(--example-bg);"
            + "border-left:4px solid var(--accent);border-radius:12px;color:var(--text);}"
            + "#content blockquote::after{content:\"”\";position:absolute;top:-4px;right:14px;"
            + "font-family:Georgia,'Times New Roman',serif;font-size:58px;line-height:1;"
            + "color:rgba(var(--accent-rgb),.22);pointer-events:none;}"
            + "#content blockquote p{margin:4px 0;position:relative;z-index:1;}"
            + "#content code{background:rgba(var(--accent-rgb),.10);padding:2px 6px;border-radius:3px;font-size:90%;font-family:var(--code-font);}"
            + "#content pre{background:rgba(var(--accent-rgb),.08);padding:12px 14px;border-radius:8px;overflow-x:auto;margin:10px 0;border:1px solid var(--border);}"
            + "#content pre code{background:transparent;padding:0;border-radius:0;font-size:90%;color:var(--text);}"
            + "#content hr{margin:16px 0;border:none;border-top:1px solid var(--border);}"
            + "#content em{font-style:italic;}"
            + "#content strong{font-weight:600;}"
            + "#content ul,#content ol{list-style:none;margin:10px 0;padding:0;}"
            + "#content ul>li,#content ol>li{position:relative;background:var(--item-bg);border:1px solid var(--item-border);"
            + "border-radius:12px;padding:12px 16px 12px 30px;margin:8px 0;}"
            + "#content ul>li::before{content:\"\";position:absolute;left:14px;top:18px;width:7px;height:7px;border-radius:50%;background:var(--accent);}"
            + "#content ol{counter-reset:item;}"
            + "#content ol>li{counter-increment:item;}"
            + "#content ol>li::before{content:counter(item);position:absolute;left:12px;top:13px;width:18px;height:18px;"
            + "border-radius:50%;background:rgba(var(--accent-rgb),.16);color:var(--accent);"
            + "font-size:11px;font-weight:700;line-height:18px;text-align:center;}"
            + "#content li ul,#content li ol{margin:8px 0 0;}"
            + "#content li li{background:transparent;border:none;padding:4px 0 4px 24px;margin:4px 0;}"
            + "#content li li::before{top:11px;left:10px;width:6px;height:6px;}"
            + "#content table{border-collapse:collapse;width:100%;margin:10px 0;font-size:95%;}"
            + "#content th,#content td{border:1px solid var(--border);padding:8px 12px;text-align:left;}"
            + "#content th{background:rgba(var(--accent-rgb),.08);font-weight:600;}"
            + "#content img{max-width:100%;height:auto;border-radius:8px;}";

    // HTML page frame reused by both rendering modes
    private static final String HTML_FRAME_HEAD =
            "<!DOCTYPE html><html><head>"
            + "<meta charset=\"utf-8\">"
            + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0,maximum-scale=1.0\">";

    private static final String HTML_FRAME_TAIL =
            "</body></html>";

    /** 非 AI 词典页面（如提示词预览）使用的默认主题色。 */
    private static final String DEFAULT_ACCENT_STYLE =
            "<style>:root{--accent:#227D51;--accent-rgb:34,125,81;}</style>";

    /**
     * Wrap pre-rendered HTML content in a styled WebView page.
     * Used when the "转为纯文本" toggle is OFF (HTML format mode).
     */
    public String wrapHtmlContent(String htmlContent) {
        if (htmlContent == null) htmlContent = "";
        return HTML_FRAME_HEAD
                + "<style>" + WEBVIEW_CSS + "</style>"
                + DEFAULT_ACCENT_STYLE
                + "</head><body>"
                + "<div id=\"content\">" + htmlContent + "</div>"
                + HTML_FRAME_TAIL;
    }

    /**
     * Wrap raw markdown content in an HTML page that uses marked.js
     * to render it in a WebView.
     *
     * Includes a JS pre-queue so appendMd is available from the very
     * first <script> tag — Java can call evaluateJavascript immediately
     * without waiting for the page to finish loading.
     *
     * Pre-queued deltas are flushed into the real marked-based renderer
     * as soon as marked.js finishes loading.
     */
    /**
     * WebView 用的内联 CSS（可能被历史保存时误存进释义文本，展示前用于清理）。
     */
    public static String getWebViewCss() {
        return WEBVIEW_CSS;
    }

    public String wrapMarkdownForWebView(String markdown) {
        return wrapMarkdownForWebView(markdown, false, 0);
    }

    public String wrapMarkdownForWebView(String markdown, boolean dark) {
        return wrapMarkdownForWebView(markdown, dark, 0);
    }

    /**
     * @param dark        应用当前是否深色模式
     * @param accentColor 当前主题主色；为 0 时使用默认绿色
     */
    public String wrapMarkdownForWebView(String markdown, boolean dark, int accentColor) {
        if (markdown == null) markdown = "";
        String escaped = jsEscape(markdown);
        String head = dark
                ? HTML_FRAME_HEAD.replace("<html>", "<html class=\"dark-app\">")
                : HTML_FRAME_HEAD;

        int accent = accentColor != 0 ? accentColor : 0xFF227D51;
        if (dark) {
            accent = blendWithWhite(accent, 0.22f);
        }
        String accentStyle = "<style>:root{--accent:#" + String.format("%06X", 0xFFFFFF & accent)
                + ";--accent-rgb:" + Color.red(accent) + "," + Color.green(accent) + "," + Color.blue(accent)
                + ";}</style>";

        return head
                // Pre-queue: appendMd available IMMEDIATELY after this script
                + "<script>"
                + "window._mdQueue=[];"
                + "window.appendMd=function(d){window._mdQueue.push(d);};"
                + "window.finalizeMd=function(){};"
                + "window.setThinking=function(show){"
                + "var e=document.getElementById('thinking-indicator');"
                + "if(e){e.style.display=show?'block':'none';}"
                + "};"
                // marked.js 缺失/加载失败时的兜底渲染：至少把内容以纯文本显示出来，
                // 否则页面会永远空白（只能杀应用重启）。
                + "window.__mdEsc=function(s){return String(s==null?'':s)"
                + ".replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');};"
                + "window.__mdParse=function(md){return '<pre style=\"white-space:pre-wrap;"
                + "word-break:break-word;font-family:var(--base-font);margin:0;\">'"
                + "+window.__mdEsc(md)+'</pre>';};"
                + "</script>"
                + "<script src=\"file:///android_asset/marked.min.js\"></script>"
                + "<style>" + WEBVIEW_CSS + "</style>"
                + accentStyle
                + "</head><body>"
                + "<div id=\"thinking-indicator\" style=\"display:none;padding:8px 0;color:#999;font-style:italic;\">‣思考中...</div>"
                + "<div id=\"content\" style=\"transform:translateZ(0);backface-visibility:hidden;-webkit-backface-visibility:hidden\"></div>"
                + "<script>"
                + "function wt(){var t=document.getElementById('content').querySelectorAll('table');for(var i=0;i<t.length;i++){var e=t[i];if(e.parentNode.id!='content')continue;var w=document.createElement('div');w.style.overflowX='auto';w.style.width='100%';e.parentNode.insertBefore(w,e);w.appendChild(e);}}"
                + "function markLabels(){"
                + "var root=document.getElementById('content');if(!root)return;"
                + "var ss=root.querySelectorAll('strong');"
                + "for(var i=0;i<ss.length;i++){"
                + "var s=ss[i];if(s.classList.contains('field-label'))continue;"
                + "var st=(s.textContent||'').trim();"
                + "var after=s.nextSibling?(s.nextSibling.textContent||''):'';"
                + "if(/^\\s*[：:]/.test(after)&&s.nextSibling&&s.nextSibling.nodeType===3){"
                + "var m=after.match(/^(\\s*[：:])([\\s\\S]*)$/);"
                + "if(m){s.appendChild(document.createTextNode(m[1]));s.nextSibling.textContent=m[2];}"
                + "}"
                + "if(/[：:]$/.test((s.textContent||'').trim())||/^\\s*[：:]/.test(after))s.classList.add('field-label');"
                + "}"
                + "}"
                // marked 可用时替换为真正的 Markdown 渲染（失败仍回落到纯文本）
                + "window.__mdParse=(function(fallback){"
                + "return function(md){"
                + "try{if(window.marked&&typeof marked.parse==='function'){"
                + "return marked.parse(md,{breaks:true,gfm:true,headerIds:false,mangle:false});}}catch(e){}"
                + "return fallback(md);"
                + "};"
                + "})(window.__mdParse);"
                + "var md=`" + escaped + "`;"
                + "var el=document.getElementById('content');"
                + "el.setAttribute('data-buf',md);"
                + "var h=window.__mdParse(md);el.innerHTML=h;el.setAttribute('data-html',h);"
                + "try{wt();markLabels();}catch(e){}"
                + "window._autoScroll=true;"
                + "window._completionAutoScroll=true;"
                + "window.addEventListener('scroll',function(){"
                + "var st=window.pageYOffset||document.documentElement.scrollTop;"
                + "var sh=document.documentElement.scrollHeight;"
                + "var ch=document.documentElement.clientHeight;"
                + "window._autoScroll=(st+ch>=sh-20);"
                + "window._completionAutoScroll=window._autoScroll;"
                + "},{passive:true});"
                // Real appendMd implementation
                + "var _realAppendMd=function(delta){"
                + "var e=document.getElementById('content');"
                + "var b=e.getAttribute('data-buf')||'';b+=delta;e.setAttribute('data-buf',b);"
                + "var p=e.getAttribute('data-html')||'';"
                + "var h=window.__mdParse(b);"
                + "if(h.substring(0,p.length)===p&&p){e.insertAdjacentHTML('beforeend',h.substring(p.length));}else{e.innerHTML=h;}"
                + "e.setAttribute('data-html',h);try{wt();markLabels();}catch(e){}"
                + "if(window._autoScroll){window.scrollTo(0,document.body.scrollHeight);}"
                + "};"
                + "window.appendMd=_realAppendMd;"
                // Drain pre-queue
                + "for(var _i=0;_i<window._mdQueue.length;_i++){_realAppendMd(window._mdQueue[_i]);}"
                + "window._mdQueue=null;"
                // Real finalizeMd implementation
                + "window.finalizeMd=function(){"
                + "var e=document.getElementById('content');"
                + "var b=e.getAttribute('data-buf')||'';"
                + "var h=window.__mdParse(b);e.innerHTML=h;e.setAttribute('data-html',h);"
                + "try{wt();markLabels();}catch(err){}"
                + "};"
                // 供原生层探测页面脚本是否真正执行
                + "window.__mdReady=true;"
                + "</script>"
                + HTML_FRAME_TAIL;
    }

    /**
     * AI-powered enhancement of dictionary results.
     * Returns raw markdown for storage in note field.
     */
    public String enhance(String word, String context, String existingContent) {
        if (!isReady()) {
            Trace.e(TAG, "AI not ready, cannot enhance");
            return null;
        }

        String ctx = context != null ? context : "";
        String existing = existingContent != null ? existingContent : "";

        // 尝试缓存：增强结果与释义内容相关，key 同时包含上下文与已有释义
        String cacheKey = null;
        if (cacheEnabled()) {
            cacheKey = generateEnhanceCacheKey(word, ctx, existing);
            String cached = getStringCache(cacheKey);
            if (cached != null) {
                Trace.i(TAG, "Enhance cache hit for word=" + word);
                return cached;
            }
        }

        String systemPrompt = resolveTemplate(getEnhanceSystemPrompt(), word, context);

        String userMessage = "单词: " + word + "\n"
                + (ctx.isEmpty() ? "" : "上下文: " + ctx + "\n")
                + "已有词典释义:\n" + existing + "\n"
                + "请用 Markdown 格式提供该单词的补充学习材料。";

        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", userMessage));

        try {
            Trace.i(TAG, "Calling LLM for enhance, word=" + word);
            String response = backend.chatCompletion(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE);
            if (response == null || response.isEmpty()) return null;
            String trimmed = response.trim();
            if (cacheEnabled() && cacheKey != null) {
                saveStringCache(cacheKey, word, ctx, trimmed);
            }
            return trimmed;
        } catch (IOException e) {
            Trace.e(TAG, "LLM enhance call failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * 获取单词在给定句子语境中的简单释义（非流式，后台线程调用）。
     *
     * @param word     目标单词/短语
     * @param sentence 截取的原句（可为空）
     * @return 简洁的中文释义；失败或未配置时返回 null
     */
    public String contextualMeaning(String word, String sentence) {
        if (!isReady()) {
            Trace.e(TAG, "AI not ready, cannot contextualMeaning");
            return null;
        }
        try {
            String systemPrompt = resolveTemplate(getContextualSystemPrompt(),
                    word == null ? "" : word, sentence == null ? "" : sentence);
            String userMessage = "单词/短语：" + (word == null ? "" : word)
                    + "\n句子：" + (sentence == null ? "" : sentence);
            List<LLMBackend.ChatMessage> messages = new ArrayList<>();
            messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
            messages.add(new LLMBackend.ChatMessage("user", userMessage));
            String response = backend.chatCompletion(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE);
            if (response == null || response.isEmpty()) {
                return null;
            }
            return response.trim();
        } catch (IOException e) {
            Trace.e(TAG, "contextualMeaning failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * 让模型从候选词典释义项中找出符合当前例句语境的项（非流式，后台线程调用）。
     * 返回原始模型响应，由 {@link AiDefinitionAnnotator#parseResponse(String, List)} 解析。
     *
     * @param word      目标单词/短语
     * @param context   截取的原句/上下文
     * @param itemsText {@link AiDefinitionAnnotator#buildItemsText(List)} 生成的候选释义项
     * @return 模型原始响应；失败或未配置时返回 null
     */
    public String annotateDictionaryItems(String word, String context, String itemsText) {
        if (!isReady()) {
            Trace.e(TAG, "AI not ready, cannot annotateDictionaryItems");
            return null;
        }
        if (itemsText == null || itemsText.trim().isEmpty()) {
            return null;
        }
        try {
            String userMessage = "单词/短语：" + (word == null ? "" : word)
                    + "\n例句（上下文）：" + (context == null ? "" : context)
                    + "\n候选释义项（格式：卡片编号.释义项编号 文本）：\n" + itemsText;
            List<LLMBackend.ChatMessage> messages = new ArrayList<>();
            messages.add(new LLMBackend.ChatMessage("system", DEFAULT_ANNOTATE_SYSTEM_PROMPT));
            messages.add(new LLMBackend.ChatMessage("user", userMessage));
            // 标注需要稳定、可复现的选择结果，使用较低温度。
            String response = backend.chatCompletion(messages, currentConfig.getModel(), 0.1f);
            if (response == null || response.isEmpty()) {
                return null;
            }
            return response.trim();
        } catch (IOException e) {
            Trace.e(TAG, "annotateDictionaryItems failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * 获取单词在给定句子语境中的简单释义（流式）。回调在 LLMBackend 的后台线程上触发。
     *
     * @param word      目标单词/短语
     * @param sentence  截取的原句（可为空）
     * @param prompt    自定义系统提示词；为空时使用全局/默认提示词
     * @param callback  流式回调（onChunk/onComplete/onError）
     * @param threadOut 可选单元素数组，用于接收后台线程引用以便中断
     */
    public void contextualMeaningStream(String word, String sentence, String prompt,
                                        LLMBackend.StreamCallback callback, Thread[] threadOut) {
        if (!isReady()) {
            callback.onError(new IOException("AI 服务未就绪"));
            return;
        }
        String effectivePrompt = (prompt == null || prompt.trim().isEmpty())
                ? getContextualSystemPrompt() : prompt.trim();
        String systemPrompt = resolveTemplate(effectivePrompt,
                word == null ? "" : word, sentence == null ? "" : sentence);
        String userMessage = "单词/短语：" + (word == null ? "" : word)
                + "\n句子：" + (sentence == null ? "" : sentence);
        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", userMessage));
        backend.chatCompletionStream(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE,
                callback, threadOut);
    }

    /**
     * 用自定义提示词调用 LLM 生成内容（非流式，后台线程调用）。
     * 提示词中可包含 {{单词}} / {{上下文}} 模板变量。
     *
     * @param word     目标单词/短语
     * @param sentence 截取的原句（可为空）
     * @param prompt   自定义提示词
     * @return 生成结果；失败或未配置时返回 null
     */
    public String generateWithPrompt(String word, String sentence, String prompt) {
        if (!isReady()) {
            Trace.e(TAG, "AI not ready, cannot generateWithPrompt");
            return null;
        }
        if (prompt == null || prompt.trim().isEmpty()) {
            return null;
        }
        try {
            String systemPrompt = resolveTemplate(prompt.trim(),
                    word == null ? "" : word, sentence == null ? "" : sentence);
            String userMessage = "单词/短语：" + (word == null ? "" : word)
                    + "\n句子：" + (sentence == null ? "" : sentence);
            List<LLMBackend.ChatMessage> messages = new ArrayList<>();
            messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
            messages.add(new LLMBackend.ChatMessage("user", userMessage));
            String response = backend.chatCompletion(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE);
            if (response == null || response.isEmpty()) {
                return null;
            }
            return response.trim();
        } catch (IOException e) {
            Trace.e(TAG, "generateWithPrompt failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * 用自定义提示词流式生成内容：提示词中可包含 {{单词}} / {{上下文}} 模板变量。
     * 回调在 LLMBackend 的后台线程上触发，UI 更新需自行切回主线程。
     *
     * @param word      目标单词/短语
     * @param sentence  截取的原句（可为空）
     * @param prompt    自定义提示词
     * @param callback  流式回调（onChunk/onComplete/onError）
     * @param threadOut 可选单元素数组，用于接收后台线程引用以便中断
     */
    public void generateWithPromptStream(String word, String sentence, String prompt,
                                         LLMBackend.StreamCallback callback, Thread[] threadOut) {
        if (!isReady()) {
            callback.onError(new IOException("AI 服务未就绪"));
            return;
        }
        if (prompt == null || prompt.trim().isEmpty()) {
            callback.onError(new IOException("提示词为空"));
            return;
        }
        String systemPrompt = resolveTemplate(prompt.trim(),
                word == null ? "" : word, sentence == null ? "" : sentence);
        String userMessage = "单词/短语：" + (word == null ? "" : word)
                + "\n句子：" + (sentence == null ? "" : sentence);
        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", userMessage));
        backend.chatCompletionStream(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE,
                callback, threadOut);
    }

    /**
     * 多轮追加对话：在配置的提示词基础上，携带历史消息调用 LLM，返回当前问题的回复（非流式，后台线程调用）。
     *
     * @param word        目标单词/短语
     * @param sentence    截取的原句（可为空）
     * @param prompt      自定义提示词（含 {{单词}} / {{上下文}} 模板变量）
     * @param history     已完成的对话消息，格式为 [用户, 助手, 用户, 助手, ...]；可为 null
     * @param userMessage 当前用户输入的消息
     * @return AI 回复；失败或未配置时返回 null
     */
    public String chat(String word, String sentence, String prompt,
                       List<String> history, String userMessage) {
        if (!isReady()) {
            Trace.e(TAG, "AI not ready, cannot chat");
            return null;
        }
        if (userMessage == null || userMessage.trim().isEmpty()) {
            return null;
        }
        try {
            String systemPrompt = resolveTemplate(prompt,
                    word == null ? "" : word, sentence == null ? "" : sentence);
            List<LLMBackend.ChatMessage> messages = new ArrayList<>();
            messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
            if (history != null) {
                for (int i = 0; i < history.size(); i++) {
                    String role = (i % 2 == 0) ? "user" : "assistant";
                    messages.add(new LLMBackend.ChatMessage(role, history.get(i)));
                }
            }
            messages.add(new LLMBackend.ChatMessage("user", userMessage));
            String response = backend.chatCompletion(
                    messages, currentConfig.getModel(), DEFAULT_TEMPERATURE);
            if (response == null || response.isEmpty()) {
                return null;
            }
            return response.trim();
        } catch (IOException e) {
            Trace.e(TAG, "chat failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * 多轮追加对话（流式）：在配置的提示词基础上，携带历史消息调用 LLM，边生成边通过回调返回。
     * 回调在 LLMBackend 的后台线程上触发，UI 更新需自行切回主线程。
     *
     * @param word        目标单词/短语
     * @param sentence    截取的原句（可为空）
     * @param prompt      自定义提示词（含 {{单词}} / {{上下文}} 模板变量）
     * @param history     已完成的对话消息，格式为 [用户, 助手, 用户, 助手, ...]；可为 null
     * @param userMessage 当前用户输入的消息
     * @param callback    流式回调（onChunk/onComplete/onError）
     * @param threadOut   可选单元素数组，用于接收后台线程引用以便中断
     */
    public void chatStream(String word, String sentence, String prompt,
                           List<String> history, String userMessage,
                           LLMBackend.StreamCallback callback, Thread[] threadOut) {
        if (!isReady()) {
            callback.onError(new IOException("AI 服务未就绪"));
            return;
        }
        if (userMessage == null || userMessage.trim().isEmpty()) {
            callback.onError(new IOException("消息为空"));
            return;
        }
        String systemPrompt = resolveTemplate(prompt,
                word == null ? "" : word, sentence == null ? "" : sentence);
        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        if (history != null) {
            for (int i = 0; i < history.size(); i++) {
                String role = (i % 2 == 0) ? "user" : "assistant";
                messages.add(new LLMBackend.ChatMessage(role, history.get(i)));
            }
        }
        messages.add(new LLMBackend.ChatMessage("user", userMessage));
        backend.chatCompletionStream(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE,
                new LLMBackend.StreamCallback() {
                    @Override
                    public void onChunk(String delta) {
                        callback.onChunk(delta);
                    }

                    @Override
                    public void onComplete(String fullContent) {
                        callback.onComplete(fullContent.trim());
                    }

                    @Override
                    public void onError(IOException error) {
                        callback.onError(error);
                    }

                    @Override
                    public void onThinking(boolean active) {
                        callback.onThinking(active);
                    }
                }, threadOut);
    }

    /**
     * AI-powered enhancement with streaming output.
     * Callbacks fire on the LLMBackend's background thread (not UI thread).
     */
    public void enhanceStream(String word, String context, String existingContent,
                               LLMBackend.StreamCallback callback,
                               Thread[] threadOut) {
        if (!isReady()) {
            callback.onError(new IOException("AI 服务未就绪"));
            return;
        }

        String systemPrompt = resolveTemplate(getEnhanceSystemPrompt(), word, context);

        String userMessage = "单词: " + word + "\n"
                + (context.isEmpty() ? "" : "上下文: " + context + "\n")
                + "已有词典释义:\n" + existingContent + "\n"
                + "请用 Markdown 格式提供该单词的补充学习材料。";

        List<LLMBackend.ChatMessage> messages = new ArrayList<>();
        messages.add(new LLMBackend.ChatMessage("system", systemPrompt));
        messages.add(new LLMBackend.ChatMessage("user", userMessage));

        Trace.i(TAG, "Calling LLM for enhanceStream, word=" + word);
        backend.chatCompletionStream(messages, currentConfig.getModel(), DEFAULT_TEMPERATURE, new LLMBackend.StreamCallback() {
            @Override
            public void onChunk(String delta) {
                callback.onChunk(delta);
            }

            @Override
            public void onComplete(String fullContent) {
                Trace.i(TAG, "Enhance stream complete, word=" + word + ", length=" + fullContent.length());
                callback.onComplete(fullContent.trim());
            }

            @Override
            public void onError(IOException error) {
                Trace.e(TAG, "Enhance stream failed: " + error.getMessage());
                callback.onError(error);
            }
        }, threadOut);
    }

    public java.util.LinkedHashMap<String, String> smartFill(String word,
                                                               java.util.LinkedHashMap<String, String> availableFields,
                                                               String[] targetFields) {
        // TODO: Phase 4
        return null;
    }

    // ==================== Utilities ====================

    /** 与白色混合，ratio 越大越浅；用于深色模式下提高主题色对比度。 */
    private static int blendWithWhite(int color, float ratio) {
        float r = Color.red(color) * (1 - ratio) + 255 * ratio;
        float g = Color.green(color) * (1 - ratio) + 255 * ratio;
        float b = Color.blue(color) * (1 - ratio) + 255 * ratio;
        return Color.rgb((int) r, (int) g, (int) b);
    }

    private String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;")
                .replace("\n", "<br>");
    }
}
