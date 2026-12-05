package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.net.Uri;
import android.text.Html;
import android.text.TextUtils;

import com.bilibili.pure.ui.player.BiliUrlParser;
import com.bilibili.pure.ui.player.BiliVideoRef;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.SubtitleWordHit;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.data.history.LanguageResolver;
import com.mmjang.ankihelper.data.subtitle.SubtitleWordSearch;

import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 根据历史卡片当前预览项组的内容动态生成 Anki 备注内容。
 *
 * <p>顺序、标题、自定义 AI 按钮都以「预览项组」配置为准：单词放 Anki 正面，
 * 其余区块按预览项顺序拼成背面 HTML；AI 内容会把 Markdown 转成 HTML。
 * 历史记录没有音频资源，这里只提供用于 TTS 的纯文本和语言。</p>
 */
public final class HistoryCardContentBuilder {

    private HistoryCardContentBuilder() {
    }

    public static final class Content {
        public final String word;
        public final String html;
        public final String audioText;
        public final String language;

        Content(String word, String html, String audioText, String language) {
            this.word = word;
            this.html = html;
            this.audioText = audioText;
            this.language = language;
        }
    }

    private static final Parser MD_PARSER = Parser.builder()
            .extensions(Collections.singletonList(TablesExtension.create()))
            .build();
    private static final HtmlRenderer MD_RENDERER = HtmlRenderer.builder()
            .extensions(Collections.singletonList(TablesExtension.create()))
            .build();

    public static Content build(Context context, HistoryPOJO history) {
        Settings settings = Settings.getInstance(context);
        String groupId = history.getPreviewGroupId();
        HistoryPreviewGroup group = settings.getPreviewGroup(groupId);
        if (group == null) {
            groupId = HistoryPreviewGroup.DEFAULT_GROUP_ID;
        }
        List<HistoryActionConfig> configs = settings.getHistoryActionConfigs(groupId);
        List<String> order = settings.getPreviewItemOrder(groupId);
        if (order == null || order.isEmpty()) {
            order = defaultOrder(configs);
        }

        Map<String, String> aiResults = parseAiActions(history.getAiActionsJson());
        String wordRaw = history.getWord() == null ? "" : history.getWord();
        String sentence = history.getSentence() == null ? "" : history.getSentence();
        String dictionaryDefinition = history.getDefinition() == null ? "" : history.getDefinition();
        String aiDefinition = history.getAiDefinition() == null ? "" : history.getAiDefinition();
        String note = history.getNote() == null ? "" : history.getNote();
        String url = history.getUrl() == null ? "" : history.getUrl();
        String translation = history.getTranslation() == null ? "" : history.getTranslation();

        StringBuilder html = new StringBuilder();
        for (String key : order) {
            if (Settings.isPreviewConfigKey(key)) {
                HistoryActionConfig config = findConfig(configs, Settings.previewConfigId(key));
                if (config == null) {
                    continue;
                }
                String content = PhonemeActionResolver.resolveEffectiveContent(
                        context, aiResults, config, history);
                if (TextUtils.isEmpty(content)) {
                    continue;
                }
                String title = TextUtils.isEmpty(config.getTitle())
                        ? config.getDisplayName() : config.getTitle();
                appendSection(html, title, stripStyleAndScript(markdownToHtml(content)),
                        config.isHideTitleBar(), config.getAlign(), "section-ai");
                continue;
            }

            HistoryPreviewBlockConfig blockConfig =
                    settings.getPreviewBlockConfig(groupId, key);
            boolean hideTitle = blockConfig != null && blockConfig.isHideTitleBar();
            String align = blockConfig != null ? blockConfig.getAlign() : HistoryPreviewBlockConfig.ALIGN_LEFT;

            switch (key) {
                case Settings.PREVIEW_BLOCK_WORD:
                    // 单词作为 Anki 正面字段，不在背面内容里重复
                    break;
                case Settings.PREVIEW_BLOCK_SENTENCE: {
                    if (TextUtils.isEmpty(sentence)) {
                        break;
                    }
                    String body = escapeHtml(sentence).replace("\n", "<br/>");
                    if (!TextUtils.isEmpty(translation)) {
                        body += "<div class=\"translation\">" + escapeHtml(translation) + "</div>";
                    }
                    appendSection(html, blockTitle(context, settings, groupId, key),
                            body, hideTitle, align, "section-sentence");
                    break;
                }
                case Settings.PREVIEW_BLOCK_DEFINITION: {
                    if (TextUtils.isEmpty(dictionaryDefinition) && TextUtils.isEmpty(aiDefinition)) {
                        break;
                    }
                    StringBuilder body = new StringBuilder();
                    if (!TextUtils.isEmpty(dictionaryDefinition)) {
                        body.append(htmlOrMarkdown(dictionaryDefinition));
                    }
                    if (!TextUtils.isEmpty(aiDefinition)) {
                        String aiTitle = settings.getAiMeaningTitle(groupId);
                        if (TextUtils.isEmpty(aiTitle)) {
                            aiTitle = context.getString(R.string.str_ai_meaning);
                        }
                        body.append("<div class=\"ai-block\"><div class=\"ai-title\">")
                                .append(escapeHtml(aiTitle))
                                .append("</div><div class=\"ai-body\">")
                                .append(stripStyleAndScript(markdownToHtml(aiDefinition)))
                                .append("</div></div>");
                    }
                    appendSection(html, blockTitle(context, settings, groupId, key),
                            body.toString(), hideTitle, align, "section-definition");
                    break;
                }
                case Settings.PREVIEW_BLOCK_NOTE: {
                    if (TextUtils.isEmpty(note)) {
                        break;
                    }
                    appendSection(html, blockTitle(context, settings, groupId, key),
                            stripStyleAndScript(note).replace("\n", "<br/>"), hideTitle, align,
                            "section-note");
                    break;
                }
                case Settings.PREVIEW_BLOCK_URL: {
                    String body = buildUrlSectionBody(context, history, url);
                    if (TextUtils.isEmpty(body)) {
                        break;
                    }
                    appendSection(html, blockTitle(context, settings, groupId, key),
                            body, hideTitle, align, "section-url");
                    break;
                }
                default:
                    break;
            }
        }

        String audioText = plainText(wordRaw);
        if (audioText.isEmpty()) {
            audioText = plainText(sentence);
        }
        // 音频语言按实际要朗读的文本识别，避免中文记录被预览组的英文语言配置带偏，
        // 导致用英文语音合成/写 [tts] 标签而读不出中文。
        String audioLanguage = LanguageResolver.detect(audioText);
        if (TextUtils.isEmpty(audioLanguage)) {
            audioLanguage = LanguageResolver.of(history);
        }
        return new Content(escapeHtml(wordRaw), html.toString(), audioText,
                audioLanguage);
    }

    private static List<String> defaultOrder(List<HistoryActionConfig> configs) {
        List<String> order = new ArrayList<>(Arrays.asList(
                Settings.PREVIEW_BLOCK_WORD,
                Settings.PREVIEW_BLOCK_SENTENCE,
                Settings.PREVIEW_BLOCK_DEFINITION,
                Settings.PREVIEW_BLOCK_NOTE,
                Settings.PREVIEW_BLOCK_URL));
        if (configs != null) {
            for (HistoryActionConfig config : configs) {
                order.add(Settings.previewConfigKey(config.getId()));
            }
        }
        return order;
    }

    private static HistoryActionConfig findConfig(List<HistoryActionConfig> configs, String id) {
        if (configs == null || TextUtils.isEmpty(id)) {
            return null;
        }
        for (HistoryActionConfig config : configs) {
            if (id.equals(config.getId())) {
                return config;
            }
        }
        return null;
    }

    private static String blockTitle(Context context, Settings settings, String groupId, String key) {
        HistoryPreviewBlockConfig config = settings.getPreviewBlockConfig(groupId, key);
        if (config != null && !TextUtils.isEmpty(config.getTitle())) {
            return config.getTitle();
        }
        switch (key) {
            case Settings.PREVIEW_BLOCK_WORD:
                return context.getString(R.string.search_scope_word);
            case Settings.PREVIEW_BLOCK_SENTENCE:
                return context.getString(R.string.str_history_detail_sentence);
            case Settings.PREVIEW_BLOCK_DEFINITION:
                return context.getString(R.string.str_history_detail_definition);
            case Settings.PREVIEW_BLOCK_NOTE:
                return context.getString(R.string.str_history_detail_note);
            case Settings.PREVIEW_BLOCK_URL:
                return context.getString(R.string.str_history_detail_url);
            default:
                return "";
        }
    }

    private static void appendSection(StringBuilder out, String title, String bodyHtml,
                                      boolean hideTitle, String align, String extraClass) {
        if (TextUtils.isEmpty(bodyHtml)) {
            return;
        }
        out.append("<div class=\"section");
        if (!TextUtils.isEmpty(extraClass)) {
            out.append(' ').append(extraClass);
        }
        out.append("\">");
        if (!hideTitle && !TextUtils.isEmpty(title)) {
            out.append("<div class=\"section-title\">")
                    .append(escapeHtml(title))
                    .append("</div>");
        }
        out.append("<div class=\"section-body\"");
        if (HistoryPreviewBlockConfig.ALIGN_CENTER.equals(align)) {
            out.append(" style=\"text-align:center\"");
        } else if (HistoryPreviewBlockConfig.ALIGN_RIGHT.equals(align)) {
            out.append(" style=\"text-align:right\"");
        }
        out.append(">").append(bodyHtml).append("</div></div>");
    }

    private static String htmlOrMarkdown(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (looksLikeHtml(trimmed)) {
            return stripStyleAndScript(trimmed);
        }
        return markdownToHtml(trimmed);
    }

    private static String markdownToHtml(String markdown) {
        if (TextUtils.isEmpty(markdown)) {
            return "";
        }
        try {
            Node document = MD_PARSER.parse(markdown);
            return MD_RENDERER.render(document);
        } catch (Exception e) {
            return escapeHtml(markdown).replace("\n", "<br/>");
        }
    }

    private static boolean looksLikeHtml(String value) {
        return value != null && value.matches("(?s).*<[a-zA-Z!/][^>]*>.*");
    }

    private static String stripStyleAndScript(String value) {
        if (TextUtils.isEmpty(value)) {
            return "";
        }
        return value
                .replaceAll("(?is)<style\\b[^>]*>.*?</style>", "")
                .replaceAll("(?is)<script\\b[^>]*>.*?</script>", "");
    }

    /**
     * 链接区块：主链接使用与历史卡片完全相同的显示名（打开视频 / 来自 domain 打开链接），
     * 并追加上「更多视频」里的视频词典定位链接（链接名为匹配到的字幕句子）。
     */
    private static String buildUrlSectionBody(Context context, HistoryPOJO history, String url) {
        StringBuilder body = new StringBuilder();
        if (!TextUtils.isEmpty(url)) {
            body.append(formatSourceUrl(context, url));
        }
        List<SubtitleWordHit> videoLinks = loadVideoDictionaryLinks(context, history);
        if (!videoLinks.isEmpty()) {
            body.append("<div class=\"video-links\"><div class=\"video-links-title\">")
                    .append(escapeHtml(context.getString(R.string.str_more_videos)))
                    .append("</div>");
            for (SubtitleWordHit hit : videoLinks) {
                String link = "";
                try {
                    link = BiliUrlParser.INSTANCE.buildCidLink(
                            hit.getBvid(), hit.getCid(), hit.getFromMs());
                } catch (Exception ignored) {
                }
                if (TextUtils.isEmpty(link)) {
                    continue;
                }
                String label = HistoryCardAdapter.ellipsizeSentence(hit.getSentence());
                if (TextUtils.isEmpty(label)) {
                    label = hit.getWord();
                }
                body.append("<div class=\"video-link\"><a href=\"")
                        .append(escapeHtml(link))
                        .append("\">")
                        .append(escapeHtml(label))
                        .append("</a></div>");
            }
            body.append("</div>");
        }
        return body.toString();
    }

    private static String formatSourceUrl(Context context, String url) {
        String trimmed = url == null ? "" : url.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String escaped = escapeHtml(trimmed);
        if (HistoryCardAdapter.isBilibiliVideoLink(trimmed)) {
            return "<a class=\"url\" href=\"" + escaped + "\">"
                    + escapeHtml(context.getString(R.string.str_jump_to_source))
                    + "</a>";
        }
        String domain = escapeHtml(HistoryCardAdapter.extractDomain(context, trimmed));
        return escapeHtml(context.getString(R.string.str_url_from))
                + " <i>" + domain + "</i> "
                + "<a class=\"url\" href=\"" + escaped + "\">"
                + escapeHtml(context.getString(R.string.str_open_link))
                + "</a>";
    }

    /** 与历史卡片「更多视频」一致的检索：先排除本视频，没结果再查全部，并去掉卡片自身链接。 */
    private static List<SubtitleWordHit> loadVideoDictionaryLinks(Context context, HistoryPOJO history) {
        String word = history.getWord();
        if (TextUtils.isEmpty(word)) {
            return Collections.emptyList();
        }
        try {
            String url = history.getUrl() == null ? "" : history.getUrl().trim();
            BiliVideoRef ref = null;
            if (!TextUtils.isEmpty(url)) {
                try {
                    ref = BiliUrlParser.INSTANCE.parse(Uri.parse(url));
                } catch (Exception ignored) {
                }
            }
            String excludeBvid = ref == null || ref.getBvid() == null ? "" : ref.getBvid();
            long cardFromMs = ref == null || ref.getStartMs() == null ? -1L : ref.getStartMs();
            String cardSentence = history.getSentence() == null
                    ? "" : history.getSentence().trim();

            List<SubtitleWordHit> hits = SubtitleWordSearch.INSTANCE.search(
                    context, word, excludeBvid, 50);
            if (hits.isEmpty()) {
                hits = SubtitleWordSearch.INSTANCE.search(context, word, null, 50);
            }
            hits = HistoryCardAdapter.dedupeMoreVideoHits(hits);
            hits = HistoryCardAdapter.removeCardOwnLink(
                    hits, excludeBvid, cardFromMs, cardSentence);
            return hits;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private static String plainText(String value) {
        if (TextUtils.isEmpty(value)) {
            return "";
        }
        try {
            return Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim();
        } catch (Exception e) {
            return value.trim();
        }
    }

    static String escapeHtml(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static Map<String, String> parseAiActions(String json) {
        if (TextUtils.isEmpty(json)) {
            return new HashMap<>();
        }
        try {
            Map<String, String> map = new Gson().fromJson(json,
                    new TypeToken<Map<String, String>>() {}.getType());
            return map != null ? map : new HashMap<String, String>();
        } catch (Exception e) {
            return new HashMap<>();
        }
    }
}
