package com.mmjang.ankihelper.data.ai;

import com.mmjang.ankihelper.data.dict.Definition;
import com.mmjang.ankihelper.util.Constant;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 非 AI 词典的「AI 标注」支持：
 * <ol>
 *     <li>从词典释义 HTML 中抽取可标注的释义块（候选释义项）；</li>
 *     <li>把候选释义项整理成提示词文本，交给 {@link AIServiceManager} 调用模型；</li>
 *     <li>解析模型返回的 JSON，并把匹配项交给 WebView 高亮。</li>
 * </ol>
 * 本类只做纯文本/HTML 处理，不依赖 Activity，方便在主线程之外执行。
 */
public final class AiDefinitionAnnotator {

    /** 每张释义卡片最多送给模型的候选释义项数量。 */
    private static final int MAX_ITEMS_PER_CARD = 48;
    /** 一次标注请求最多送给模型的候选释义项数量。 */
    private static final int MAX_TOTAL_ITEMS = 160;
    /** 单个候选释义项在提示词中的最大字符数。 */
    private static final int MAX_ITEM_CHARS = 320;
    /** 一次标注请求的候选文本总字符数上限，避免提示词过长。 */
    private static final int MAX_PROMPT_CHARS = 16000;

    private static final String BLOCK_SELECTOR =
            "li,p,dd,dt,tr,td,th,h1,h2,h3,h4,h5,h6,div,section,article,blockquote,pre,table,"
                    + "tbody,thead,tfoot,ul,ol,dl";

    /**
     * 判定「是否有内容子块」的标签集合。td/th 不在此列，
     * 这样表格行 tr 会被当作一个可标注的叶子块，而不是把整张表合并成一个候选。
     */
    private static final Set<String> BLOCK_TAGS = new HashSet<>(Arrays.asList(
            "li", "p", "dd", "dt", "tr", "h1", "h2", "h3", "h4", "h5", "h6",
            "div", "section", "article", "blockquote", "pre", "table",
            "tbody", "thead", "tfoot", "ul", "ol", "dl"
    ));

    /** 计算元素自有文字时需要排除的子块标签（包含单元格）。 */
    private static final Set<String> DIRECT_TEXT_BLOCK_TAGS = new HashSet<>(BLOCK_TAGS);
    static {
        DIRECT_TEXT_BLOCK_TAGS.add("td");
        DIRECT_TEXT_BLOCK_TAGS.add("th");
    }

    private static final Pattern HAS_WORD_CHAR = Pattern.compile(".*[\\p{L}\\p{N}].*");
    private static final Pattern INVISIBLE = Pattern.compile("[\\u00AD\\u200B\\u200C\\u200D\\u2060\\uFEFF]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00A0]+");

    private AiDefinitionAnnotator() {
    }

    /** 一张释义卡片及其候选释义项。 */
    public static final class CardCandidates {
        public final int cardIndex;
        public final String dictionaryName;
        public final List<Item> items;

        CardCandidates(int cardIndex, String dictionaryName, List<Item> items) {
            this.cardIndex = cardIndex;
            this.dictionaryName = dictionaryName == null ? "" : dictionaryName;
            this.items = items;
        }
    }

    /** 一个候选释义项。 */
    public static final class Item {
        public final int index;
        public final String text;
        /** 用于在 WebView DOM 中定位该释义块的文本锚点。 */
        public final String anchor;

        Item(int index, String text) {
            this.index = index;
            this.text = text;
            this.anchor = buildAnchor(text);
        }
    }

    /** 模型返回的一条匹配结果。 */
    public static final class Match {
        public final int cardIndex;
        public final int itemIndex;
        public final String reason;
        public final String anchor;

        Match(int cardIndex, int itemIndex, String reason, String anchor) {
            this.cardIndex = cardIndex;
            this.itemIndex = itemIndex;
            this.reason = reason == null ? "" : reason;
            this.anchor = anchor == null ? "" : anchor;
        }
    }

    /**
     * 从各释义卡片中抽取候选释义项。
     *
     * @param definitions    非 AI 词典返回的释义列表
     * @param dictionaryName 当前词典名（仅用于提示词上下文）
     */
    public static List<CardCandidates> collect(List<Definition> definitions, String dictionaryName) {
        List<CardCandidates> result = new ArrayList<>();
        if (definitions == null || definitions.isEmpty()) {
            return result;
        }
        int totalItems = 0;
        int estimatedChars = 0;
        for (int i = 0; i < definitions.size(); i++) {
            if (totalItems >= MAX_TOTAL_ITEMS || estimatedChars >= MAX_PROMPT_CHARS) {
                break;
            }
            List<Item> items = extractItems(getContent(definitions.get(i)));
            if (items.isEmpty()) {
                continue;
            }
            int available = Math.min(items.size(), MAX_TOTAL_ITEMS - totalItems);
            if (available <= 0) {
                break;
            }
            if (available < items.size()) {
                items = new ArrayList<>(items.subList(0, available));
                // subList 会丢失原来的 index 语义，这里重新编号。
                items = reindex(items);
            }
            int chars = 0;
            for (Item item : items) {
                chars += Math.min(item.text.length(), MAX_ITEM_CHARS) + 8;
            }
            if (estimatedChars + chars > MAX_PROMPT_CHARS && !result.isEmpty()) {
                break;
            }
            result.add(new CardCandidates(i, dictionaryName, items));
            totalItems += items.size();
            estimatedChars += chars;
        }
        return result;
    }

    private static List<Item> reindex(List<Item> items) {
        List<Item> reindexed = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            reindexed.add(new Item(i, items.get(i).text));
        }
        return reindexed;
    }

    /**
     * 生成提示词里的候选释义项文本。格式：
     * <pre>
     * 【卡片 0｜柯林斯】
     * 0. 释义文本
     * 1. 释义文本
     * </pre>
     */
    public static String buildItemsText(List<CardCandidates> cards) {
        if (cards == null || cards.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (CardCandidates card : cards) {
            String header = "【卡片 " + card.cardIndex
                    + (card.dictionaryName.isEmpty() ? "" : "｜" + card.dictionaryName)
                    + "】\n";
            if (sb.length() + header.length() > MAX_PROMPT_CHARS) {
                break;
            }
            sb.append(header);
            for (Item item : card.items) {
                String line = item.index + ". " + truncate(item.text, MAX_ITEM_CHARS) + "\n";
                if (sb.length() + line.length() > MAX_PROMPT_CHARS) {
                    return sb.toString();
                }
                sb.append(line);
            }
        }
        return sb.toString();
    }

    /**
     * 解析模型返回的 JSON。即使解析失败也会返回「所有卡片的空匹配列表」，
     * 调用方通过传入的 response 是否为 null 区分请求失败与确实没有匹配。
     */
    public static Map<Integer, List<Match>> parseResponse(String response, List<CardCandidates> cards) {
        Map<Integer, CardCandidates> byCard = new LinkedHashMap<>();
        Map<Integer, List<Match>> result = new LinkedHashMap<>();
        if (cards != null) {
            for (CardCandidates card : cards) {
                byCard.put(card.cardIndex, card);
                result.put(card.cardIndex, new ArrayList<>());
            }
        }
        String json = extractJson(response);
        if (json == null || json.isEmpty()) {
            return result;
        }

        JSONArray matches = null;
        try {
            Object root = new JSONTokener(json).nextValue();
            if (root instanceof JSONObject) {
                matches = ((JSONObject) root).optJSONArray("matches");
            } else if (root instanceof JSONArray) {
                matches = (JSONArray) root;
            }
        } catch (Exception ignored) {
            return result;
        }
        if (matches == null) {
            return result;
        }

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < matches.length(); i++) {
            JSONObject match = matches.optJSONObject(i);
            if (match == null) {
                continue;
            }
            int cardIndex = optInt(match, "card", "cardIndex", "card_index", "c");
            int itemIndex = optInt(match, "item", "itemIndex", "item_index", "i", "index");
            CardCandidates card = byCard.get(cardIndex);
            if (card == null || itemIndex < 0 || itemIndex >= card.items.size()) {
                continue;
            }
            if (!seen.add(cardIndex + ":" + itemIndex)) {
                continue;
            }
            String reason = match.optString("reason", match.optString("说明", ""));
            reason = truncate(normalize(reason), 80);
            Item item = card.items.get(itemIndex);
            result.get(cardIndex).add(new Match(cardIndex, itemIndex, reason, item.anchor));
        }
        return result;
    }

    /**
     * 生成在 WebView 中高亮匹配释义项的 JavaScript。
     * 使用多级文本锚点（完整文本 → 前缀 → 去标点文本）定位 DOM 内容块，
     * 兼容在线词典片段、完整 MDX 文档以及被词典 JS 延迟渲染的内容。
     *
     * @param accentColor 当前主题主色，用于高亮背景和左侧标记
     * @return 执行后会返回实际高亮元素数量的 JS
     */
    public static String buildApplyScript(List<Match> matches, int accentColor) {
        JSONArray payload = new JSONArray();
        if (matches != null) {
            for (Match match : matches) {
                if (match == null || match.anchor == null || match.anchor.isEmpty()) {
                    continue;
                }
                JSONObject obj = new JSONObject();
                try {
                    obj.put("a", match.anchor);
                    obj.put("r", match.reason);
                } catch (Exception ignored) {
                    continue;
                }
                payload.put(obj);
            }
        }
        String data = quoteForJs(payload.toString());
        String css = quoteForJs(buildAnnotationCss(accentColor));
        int color = accentColor != 0 ? accentColor : 0xFF227D51;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        String bgValue = quoteForJs("rgba(" + r + "," + g + "," + b + ",0.30)");
        String shadowValue = quoteForJs("inset 3px 0 0 rgb(" + r + "," + g + "," + b + ")");
        return "(function(){"
                + "var DATA=JSON.parse(" + data + ");"
                + "var BG=" + bgValue + ",SHADOW=" + shadowValue + ";"
                + "var head=document.head||document.documentElement;"
                + "var old=document.getElementById('anki-ai-annotation-style');if(old)old.remove();"
                + "var st=document.createElement('style');st.id='anki-ai-annotation-style';"
                + "st.textContent=" + css + ";head.appendChild(st);"
                + "var root=document.querySelector('.definition-content')||document.body;"
                + "if(!root)return 0;"
                + "function norm(s){return (s||'').replace(/[\\u00AD\\u200B\\u200C\\u200D\\u2060\\uFEFF]/g,'').replace(/\\u00A0/g,' ').replace(/\\s+/g,' ').trim();}"
                + "function loose(s){return norm(s).toLowerCase().replace(/[\\s.,;:!?，。；：！？、“”‘’\"'()\\[\\]{}<>《》〈〉·…—\\-_\\/\\\\|]+/g,'');}"
                + "function restoreMark(el){"
                + "if(!el)return;"
                + "el.classList.remove('ai-annotated');"
                + "el.removeAttribute('title');"
                + "var bg=el.getAttribute('data-ai-old-bg');"
                + "if(bg!==null&&bg!==''){el.style.backgroundColor=bg;}else{el.style.removeProperty('background-color');}"
                + "var sh=el.getAttribute('data-ai-old-shadow');"
                + "if(sh!==null&&sh!==''){el.style.boxShadow=sh;}else{el.style.removeProperty('box-shadow');}"
                + "var br=el.getAttribute('data-ai-old-radius');"
                + "if(br!==null&&br!==''){el.style.borderRadius=br;}else{el.style.removeProperty('border-radius');}"
                + "var pl=el.getAttribute('data-ai-old-padding');"
                + "if(pl!==null&&pl!==''){el.style.paddingLeft=pl;}else{el.style.removeProperty('padding-left');}"
                + "el.removeAttribute('data-ai-old-bg');el.removeAttribute('data-ai-old-shadow');el.removeAttribute('data-ai-old-radius');el.removeAttribute('data-ai-old-padding');"
                + "}"
                + "var oldMarks=root.querySelectorAll('.ai-annotated');"
                + "for(var i=0;i<oldMarks.length;i++){restoreMark(oldMarks[i]);}"
                + "var nodes=root.querySelectorAll('*');"
                + "var used=[];"
                + "for(var m=0;m<DATA.length;m++){"
                + "var target=norm(DATA[m].a);if(!target)continue;"
                + "var variants=[];"
                + "function addVariant(v){v=norm(v);if(v&&variants.indexOf(v)<0)variants.push(v);}"
                + "addVariant(target);"
                + "var prefixLens=[120,80,48,28];"
                + "for(var q=0;q<prefixLens.length;q++){if(target.length>prefixLens[q])addVariant(target.substring(0,prefixLens[q]));}"
                + "var looseVars=[];"
                + "for(var q=0;q<variants.length;q++)looseVars.push(loose(variants[q]));"
                + "var best=null,bestScore=0,bestLen=0;"
                + "for(var k=0;k<nodes.length;k++){"
                + "var el=nodes[k];"
                + "var tag=(el.tagName||'').toUpperCase();"
                + "if(tag==='SCRIPT'||tag==='STYLE'||tag==='NOSCRIPT'||tag==='TEMPLATE'||tag==='HEAD'||tag==='HTML'||tag==='BODY')continue;"
                + "if(el.getClientRects&&el.getClientRects().length===0)continue;"
                + "var inner=norm(el.innerText||'');"
                + "var content=norm(el.textContent||'');"
                + "if(!inner&&!content)continue;"
                + "var looseInner=inner?loose(inner):'';"
                + "var looseContent=content?loose(content):'';"
                + "var textLen=inner.length||content.length;"
                + "for(var v=0;v<variants.length;v++){"
                + "var t=variants[v];"
                + "var score=0;"
                + "if(inner===t)score=1200-v*20;"
                + "else if(inner.indexOf(t)===0)score=1000-v*20;"
                + "else if(inner.indexOf(t)>=0)score=800-v*20;"
                + "else if(content===t)score=700-v*20;"
                + "else if(content.indexOf(t)===0)score=600-v*20;"
                + "else if(content.indexOf(t)>=0)score=500-v*20;"
                + "else if(target.indexOf(inner)===0&&inner.length>=Math.min(12,target.length))score=420-v*15;"
                + "else if(target.indexOf(content)===0&&content.length>=Math.min(12,target.length))score=410-v*15;"
                + "else{"
                + "var lv=looseVars[v];"
                + "if(lv.length>=12&&looseInner&&looseInner.indexOf(lv)>=0)score=400-v*15;"
                + "else if(lv.length>=12&&looseContent&&looseContent.indexOf(lv)>=0)score=380-v*15;"
                + "}"
                + "if(score>bestScore||(score===bestScore&&(textLen<bestLen||(textLen===bestLen&&best&&best.contains&&best.contains(el))))){bestScore=score;best=el;bestLen=textLen;}"
                + "}"
                + "}"
                + "if(!best){var rootText=norm(root.innerText||root.textContent);if(rootText&&rootText.indexOf(target)>=0)best=root;}"
                + "if(best&&used.indexOf(best)<0){"
                + "if(!best.hasAttribute('data-ai-old-bg')){"
                + "best.setAttribute('data-ai-old-bg',best.style.backgroundColor||'');"
                + "best.setAttribute('data-ai-old-shadow',best.style.boxShadow||'');"
                + "best.setAttribute('data-ai-old-radius',best.style.borderRadius||'');"
                + "best.setAttribute('data-ai-old-padding',best.style.paddingLeft||'');"
                + "}"
                + "best.classList.add('ai-annotated');"
                + "best.style.setProperty('background-color',BG,'important');"
                + "best.style.setProperty('box-shadow',SHADOW,'important');"
                + "best.style.setProperty('border-radius','4px','important');"
                + "var currentPad=0;"
                + "try{currentPad=parseFloat(window.getComputedStyle(best).paddingLeft)||0;}catch(e){currentPad=parseFloat(best.style.paddingLeft)||0;}"
                + "best.style.setProperty('padding-left',Math.max(currentPad,6)+'px','important');"
                + "if(DATA[m].r){best.setAttribute('title',DATA[m].r);}"
                + "used.push(best);"
                + "}"
                + "}"
                + "return used.length;"
                + "})()";
    }

    private static String buildAnnotationCss(int accentColor) {
        int color = accentColor != 0 ? accentColor : 0xFF227D51;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return ".ai-annotated{"
                + "background-color:rgba(" + r + "," + g + "," + b + ",0.28)!important;"
                + "box-shadow:inset 3px 0 0 rgb(" + r + "," + g + "," + b + ")!important;"
                + "padding-left:6px!important;"
                + "border-radius:4px!important;"
                + "}"
                + "html.dark-app .ai-annotated{background-color:rgba(" + r + "," + g + "," + b + ",0.20)!important;}"
                + "@media (prefers-color-scheme:dark){.ai-annotated{background-color:rgba("
                + r + "," + g + "," + b + ",0.20)!important;}}";
    }

    private static String quoteForJs(String value) {
        String quoted = JSONObject.quote(value);
        // U+2028/U+2029 在 JS 字符串字面量中会被当作换行，提前转义。
        return quoted.replace(String.valueOf((char) 0x2028), "\\u2028")
                .replace(String.valueOf((char) 0x2029), "\\u2029");
    }

    /** 清除某张卡片上的 AI 标注，并恢复元素原有的内联样式。 */
    public static String buildClearScript() {
        return "(function(){"
                + "var root=document.querySelector('.definition-content')||document.body;"
                + "function restoreMark(el){"
                + "if(!el)return;"
                + "el.classList.remove('ai-annotated');"
                + "el.removeAttribute('title');"
                + "var bg=el.getAttribute('data-ai-old-bg');"
                + "if(bg!==null&&bg!==''){el.style.backgroundColor=bg;}else{el.style.removeProperty('background-color');}"
                + "var sh=el.getAttribute('data-ai-old-shadow');"
                + "if(sh!==null&&sh!==''){el.style.boxShadow=sh;}else{el.style.removeProperty('box-shadow');}"
                + "var br=el.getAttribute('data-ai-old-radius');"
                + "if(br!==null&&br!==''){el.style.borderRadius=br;}else{el.style.removeProperty('border-radius');}"
                + "var pl=el.getAttribute('data-ai-old-padding');"
                + "if(pl!==null&&pl!==''){el.style.paddingLeft=pl;}else{el.style.removeProperty('padding-left');}"
                + "el.removeAttribute('data-ai-old-bg');el.removeAttribute('data-ai-old-shadow');el.removeAttribute('data-ai-old-radius');el.removeAttribute('data-ai-old-padding');"
                + "}"
                + "if(root){"
                + "var marks=root.querySelectorAll('.ai-annotated');"
                + "for(var i=0;i<marks.length;i++){restoreMark(marks[i]);}"
                + "}"
                + "var st=document.getElementById('anki-ai-annotation-style');if(st)st.remove();"
                + "return 1;"
                + "})()";
    }

    // ==================== HTML 候选抽取 ====================

    private static String getContent(Definition definition) {
        if (definition == null) {
            return "";
        }
        String content = definition.getDisplayHtml();
        if (content == null || content.trim().isEmpty()) {
            content = definition.getExportElement(Constant.DICT_FIELD_DEFINITION);
        }
        if (content == null || content.trim().isEmpty()) {
            content = definition.getExportElement(Constant.DICT_FIELD_KEYWORD);
        }
        return content == null ? "" : content;
    }

    private static List<Item> extractItems(String html) {
        List<Item> items = new ArrayList<>();
        if (html == null || html.trim().isEmpty()) {
            return items;
        }
        Document doc = Jsoup.parse(html);
        doc.select("script,style,noscript,template").remove();
        Element body = doc.body();
        if (body == null) {
            body = doc;
        }

        List<Element> all = new ArrayList<>();
        for (Element element : body.select(BLOCK_SELECTOR)) {
            if (isWrapperElement(element) || isIgnoredElement(element)) {
                continue;
            }
            String text = normalize(element.text());
            if (!isValidCandidateText(text)) {
                continue;
            }
            all.add(element);
        }

        Set<Element> selected = new HashSet<>();
        List<Element> structured = new ArrayList<>();
        for (Element element : all) {
            if (!hasBlockChild(element)) {
                continue;
            }
            String direct = directText(element);
            if (direct.isEmpty()) {
                continue;
            }
            String text = normalize(element.text());
            float ratio = (float) direct.length() / Math.max(1, text.length());
            boolean semantic = isSemanticElement(element);
            if (semantic) {
                // 含多个较长子块、且自身文字占比很低的容器（常见于 entry 外层）让位给子块。
                // 例句等被忽略的子块不计入，避免把「释义 + 例句」的定义容器误判为外层容器。
                int longChildBlocks = countLongBlockChildren(element);
                if (longChildBlocks < 2 || ratio >= 0.25f) {
                    structured.add(element);
                }
            } else if (direct.length() >= 12 && ratio >= 0.30f) {
                structured.add(element);
            }
        }
        // 结构块取最深层，避免 entry 外层与 def 内层重复。
        for (Element element : structured) {
            boolean hasStructuredDescendant = false;
            for (Element other : structured) {
                if (other != element && other.parents().contains(element)) {
                    hasStructuredDescendant = true;
                    break;
                }
            }
            if (!hasStructuredDescendant) {
                selected.add(element);
            }
        }
        // 未被结构块覆盖的叶子块（在线词典常见：每个释义/每行一个 p/li/div）。
        for (Element element : all) {
            if (hasBlockChild(element) || isInsideSelected(element, selected)) {
                continue;
            }
            selected.add(element);
        }

        Set<String> seen = new HashSet<>();
        for (Element element : all) {
            if (!selected.contains(element)) {
                continue;
            }
            String text = normalize(element.text());
            if (!seen.add(text)) {
                continue;
            }
            items.add(new Item(items.size(), text));
            if (items.size() >= MAX_ITEMS_PER_CARD) {
                break;
            }
        }
        if (items.isEmpty()) {
            String text = normalize(body.text());
            if (isValidCandidateText(text)) {
                items.add(new Item(0, truncate(text, 1200)));
            }
        }
        return items;
    }

    private static boolean isValidCandidateText(String text) {
        return text.length() >= 2
                && text.length() <= 1200
                && HAS_WORD_CHAR.matcher(text).matches();
    }

    private static boolean isWrapperElement(Element element) {
        if ("body".equals(element.tagName()) || "html".equals(element.tagName())) {
            return true;
        }
        String value = element.className() + " " + element.id();
        return value.toLowerCase(java.util.Locale.ROOT).contains("definition-content");
    }

    /** 例句、搭配、音频、图片等非释义内容不作为候选释义项。 */
    private static boolean isIgnoredElement(Element element) {
        String value = (element.className() + " " + element.id())
                .toLowerCase(java.util.Locale.ROOT);
        for (String token : value.split("[\\s_\\-]+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (token.equals("example") || token.startsWith("example")
                    || token.equals("sample")
                    || token.equals("eg") || token.equals("ex")
                    || token.contains("sentence")
                    || token.contains("colloc")
                    || token.contains("synonym") || token.contains("antonym")
                    || token.equals("phrase") || token.startsWith("phrase")
                    || token.equals("note") || token.startsWith("note")
                    || token.equals("usage") || token.contains("grammar")
                    || token.equals("audio") || token.equals("sound")
                    || token.equals("img") || token.equals("image") || token.equals("picture")
                    || token.equals("head") || token.startsWith("headword")
                    || token.equals("header") || token.equals("hw")
                    || token.equals("phonetic") || token.equals("phonetics")
                    || token.equals("pron") || token.equals("pronunciation")
                    || token.equals("title") || token.equals("caption")) {
                return true;
            }
        }
        return false;
    }

    /** 词典释义、义项、翻译等语义容器。 */
    private static boolean isSemanticElement(Element element) {
        String value = (element.className() + " " + element.id())
                .toLowerCase(java.util.Locale.ROOT);
        for (String token : value.split("[\\s_\\-]+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (token.equals("def") || token.equals("definition")
                    || token.equals("sense") || token.equals("meaning")
                    || token.equals("trans") || token.equals("translation")
                    || token.equals("gloss") || token.equals("explanation")
                    || token.equals("desc") || token.equals("description")
                    || token.equals("entry") || token.equals("item")
                    || token.startsWith("def_") || token.startsWith("def-")
                    || token.matches("def\\d+")
                    || token.startsWith("sense_") || token.startsWith("sense-")
                    || token.startsWith("meaning_") || token.startsWith("meaning-")
                    || token.startsWith("trans_") || token.startsWith("trans-")
                    || token.startsWith("translation")
                    || token.startsWith("gloss_") || token.startsWith("gloss-")
                    || token.startsWith("explanation")
                    || token.startsWith("desc_") || token.startsWith("desc-")
                    || token.startsWith("entry_") || token.startsWith("entry-")
                    || token.startsWith("item_") || token.startsWith("item-")) {
                return true;
            }
            if (token.contains("definition") || token.contains("meaning")
                    || token.contains("translation") || token.contains("explanation")) {
                return true;
            }
        }
        return false;
    }

    /** 元素自有文字（不含子级块元素里的例句等）。 */
    private static String directText(Element element) {
        StringBuilder builder = new StringBuilder();
        for (org.jsoup.nodes.Node node : element.childNodes()) {
            if (node instanceof org.jsoup.nodes.TextNode) {
                builder.append(((org.jsoup.nodes.TextNode) node).text());
            } else if (node instanceof Element) {
                Element child = (Element) node;
                if (!DIRECT_TEXT_BLOCK_TAGS.contains(child.tagName())) {
                    builder.append(child.text());
                }
            }
        }
        return normalize(builder.toString());
    }

    private static int countLongBlockChildren(Element element) {
        int count = 0;
        for (Element child : element.children()) {
            if (!BLOCK_TAGS.contains(child.tagName()) || isIgnoredElement(child)) {
                continue;
            }
            if (normalize(child.text()).length() >= 15) {
                count++;
            }
        }
        return count;
    }

    private static boolean isInsideSelected(Element element, Set<Element> selected) {
        for (Element parent : element.parents()) {
            if (selected.contains(parent)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBlockChild(Element element) {
        for (Element child : element.children()) {
            if (!BLOCK_TAGS.contains(child.tagName())) {
                continue;
            }
            if (!normalize(child.text()).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // ==================== 工具方法 ====================

    private static String buildAnchor(String text) {
        String normalized = normalize(text);
        if (normalized.length() <= 160) {
            return normalized;
        }
        return normalized.substring(0, 160);
    }

    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return WHITESPACE.matcher(INVISIBLE.matcher(text).replaceAll(""))
                .replaceAll(" ")
                .trim();
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, max);
    }

    private static String extractJson(String response) {
        if (response == null) {
            return null;
        }
        String text = response.trim();
        if (text.isEmpty()) {
            return null;
        }
        text = text.replace("```json", "").replace("```JSON", "").replace("```", "").trim();
        int objectStart = text.indexOf('{');
        int objectEnd = text.lastIndexOf('}');
        if (objectStart >= 0 && objectEnd > objectStart) {
            return text.substring(objectStart, objectEnd + 1);
        }
        int arrayStart = text.indexOf('[');
        int arrayEnd = text.lastIndexOf(']');
        if (arrayStart >= 0 && arrayEnd > arrayStart) {
            return text.substring(arrayStart, arrayEnd + 1);
        }
        return null;
    }

    private static int optInt(JSONObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key)) {
                int value = object.optInt(key, Integer.MIN_VALUE);
                if (value != Integer.MIN_VALUE) {
                    return value;
                }
            }
        }
        return -1;
    }
}
