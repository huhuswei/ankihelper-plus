package com.mmjang.ankihelper.ui.history;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.text.TextUtils;

import com.ichi2.anki.FlashCardsContract;
import com.ichi2.anki.api.AddContentApi;
import com.mmjang.ankihelper.data.plan.DefaultPlan;
import com.mmjang.ankihelper.util.Trace;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 查询历史专用 Anki 模板：不依赖划词方案，字段固定为
 * 单词 / 音频 / 预览项内容 / Note ID，内容由 {@link HistoryCardContentBuilder} 动态生成。
 *
 * <p>卡片带「内容 / 听写」两个 Tab：听写页隐藏单词，播放音频并让用户输入答案；
 * 背面按输入内容显示正确/错误结果，再展示完整预览项内容。</p>
 */
public final class HistoryAnkiModel {

    public static final String MODEL_NAME = "Anki划词助手-历史卡片";
    public static final String[] FIELDS = {"Word", "Audio", "Content", "Note ID"};
    public static final int NOTE_ID_INDEX = 3;
    /** 模板版本标记：旧模型会自动升级模板/样式，已升级过的模型不重复覆盖。 */
    private static final String MODEL_VERSION_MARKER = "akhp-history-card-v13";

    private static final String[] CARD_NAMES = {"History Card"};

    private static final String LANDSCAPE =
            "<svg class='akhp-landscape' viewBox='0 0 640 180' preserveAspectRatio='none' aria-hidden='true'>"
                    + "<path d='M0 150 L80 96 L120 120 L190 70 L250 125 L320 88 L390 130 L460 78 L530 120 L600 92 L640 112 L640 180 L0 180 Z' "
                    + "style='fill:var(--akhp-jade);opacity:.18'/>"
                    + "<path d='M0 162 L70 128 L140 148 L220 108 L300 150 L380 118 L460 152 L540 122 L640 150 L640 180 L0 180 Z' "
                    + "style='fill:var(--akhp-azurite);opacity:.20'/>"
                    + "<path d='M0 174 L110 148 L220 168 L330 144 L430 170 L540 152 L640 168 L640 180 L0 180 Z' "
                    + "style='fill:var(--akhp-ink);opacity:.14'/>"
                    + "<path d='M60 132 q28 -9 56 0 t56 0' style='fill:none;stroke:var(--akhp-card);"
                    + "stroke-width:5;stroke-linecap:round;opacity:.55'/>"
                    + "<path d='M320 118 q24 -7 48 0 t48 0' style='fill:none;stroke:var(--akhp-card);"
                    + "stroke-width:4;stroke-linecap:round;opacity:.45'/>"
                    + "</svg>";

    /** Sun in light mode, crescent moon in dark mode. Kept outside the stretched SVG so it stays round. */
    private static final String CELESTIAL =
            "<span class='akhp-celestial' aria-hidden='true'></span>";

    /** 听写页背景：曹操《观沧海》的水墨海景（山岛、树木、百草、秋风、洪波、日月星汉）。 */
    private static final String SEA_SCENE =
            "<div class='akhp-sea-scene' aria-hidden='true'>"
            + "<svg class='akhp-sea-art' viewBox='0 0 640 320' preserveAspectRatio='xMidYMid slice'>"
            + "<circle cx='468' cy='66' r='22' style='fill:var(--akhp-sun-color,#f4c542);opacity:.55'/>"
            + "<circle cx='468' cy='66' r='36' style='fill:var(--akhp-sun-color,#f4c542);opacity:.06'/>"
            + "<circle cx='404' cy='42' r='12' style='fill:var(--akhp-moon-color,#e6dcc0);opacity:.65'/>"
            + "<circle cx='338' cy='38' r='1.3' style='fill:var(--akhp-text);opacity:.3'/>"
            + "<circle cx='358' cy='58' r='1.1' style='fill:var(--akhp-text);opacity:.24'/>"
            + "<circle cx='386' cy='28' r='1.2' style='fill:var(--akhp-text);opacity:.28'/>"
            + "<circle cx='432' cy='34' r='1.5' style='fill:var(--akhp-text);opacity:.26'/>"
            + "<circle cx='512' cy='40' r='1.2' style='fill:var(--akhp-text);opacity:.25'/>"
            + "<circle cx='548' cy='72' r='1.4' style='fill:var(--akhp-text);opacity:.28'/>"
            + "<circle cx='580' cy='52' r='1.1' style='fill:var(--akhp-text);opacity:.24'/>"
            + "<circle cx='318' cy='76' r='1.2' style='fill:var(--akhp-text);opacity:.22'/>"
            + "<path d='M40 88 q100 -22 200 -8 t200 -10' style='fill:none;stroke:var(--akhp-jade);stroke-width:2;stroke-linecap:round;opacity:.16'/>"
            + "<path d='M120 112 q100 -16 196 -4 t180 -8' style='fill:none;stroke:var(--akhp-jade);stroke-width:1.5;stroke-linecap:round;opacity:.12'/>"
            + "<path d='M0 222 L60 199 L110 216 L170 186 L226 214 L288 196 L344 220 L640 220 L640 266 L0 266 Z' style='fill:var(--akhp-jade);opacity:.16'/>"
            + "<path d='M230 244 L300 216 L356 236 L414 204 L466 230 L520 212 L580 236 L640 224 L640 274 L230 274 Z' style='fill:var(--akhp-azurite);opacity:.16'/>"
            + "<path d='M382 258 L410 212 L432 226 L454 178 L476 208 L498 190 L526 226 L554 210 L590 246 L620 232 L640 250 L640 320 L382 320 Z' style='fill:var(--akhp-text);opacity:.14'/>"
            + "<path d='M360 280 L390 236 L414 250 L436 220 L452 244 L482 226 L508 258 L536 238 L566 270 L600 252 L640 276 L640 320 L360 320 Z' style='fill:var(--akhp-azurite);opacity:.14'/>"
            + "<path d='M470 216 L470 176 M470 188 l-13 -11 M470 196 l15 -12 M470 204 l-12 -9' style='fill:none;stroke:var(--akhp-text);stroke-width:2;stroke-linecap:round;opacity:.32'/>"
            + "<path d='M512 232 L512 198 M512 210 l-11 -8 M512 218 l13 -9 M512 224 l-9 -7' style='fill:none;stroke:var(--akhp-text);stroke-width:2;stroke-linecap:round;opacity:.28'/>"
            + "<path d='M584 258 L584 228 M584 238 l-10 -8 M584 246 l11 -8' style='fill:none;stroke:var(--akhp-text);stroke-width:1.7;stroke-linecap:round;opacity:.24'/>"
            + "<path d='M436 250 q5 -12 11 0 M448 252 q4 -9 10 0 M560 270 q5 -11 11 0 M572 272 q4 -8 9 0 M402 264 q4 -9 9 0' style='fill:none;stroke:var(--akhp-jade);stroke-width:1.5;stroke-linecap:round;opacity:.3'/>"
            + "<path d='M0 256 Q160 246 320 256 T640 252 L640 320 L0 320 Z' style='fill:var(--akhp-azurite);opacity:.10'/>"
            + "<path d='M0 278 q32 -11 64 0 t64 0 t64 0 t64 0 t64 0 t64 0 t64 0 t64 0 t64 0' style='fill:none;stroke:var(--akhp-azurite);stroke-width:1.6;stroke-linecap:round;opacity:.26'/>"
            + "<path d='M-20 296 q36 -13 72 0 t72 0 t72 0 t72 0 t72 0 t72 0 t72 0 t72 0 t72 0' style='fill:none;stroke:var(--akhp-azurite);stroke-width:1.4;stroke-linecap:round;opacity:.20'/>"
            + "<path d='M372 300 q36 -48 96 -30 q42 12 40 44 q-56 -24 -98 8' style='fill:none;stroke:var(--akhp-azurite);stroke-width:3;stroke-linecap:round;opacity:.32'/>"
            + "<path d='M500 294 q30 -20 58 -2 q-26 0 -42 14' style='fill:none;stroke:var(--akhp-text);stroke-width:1.5;stroke-linecap:round;opacity:.12'/>"
            + "<path d='M66 286 q22 -6 44 0 M160 292 q20 -5 40 0 M282 286 q20 -5 40 0 M538 272 q20 -5 40 0' style='fill:none;stroke:var(--akhp-moon-color,#e6dcc0);stroke-width:3;stroke-linecap:round;opacity:.5'/>"
            + "<path d='M300 132 q8 -8 16 0 M320 124 q7 -7 14 0' style='fill:none;stroke:var(--akhp-text);stroke-width:1.5;stroke-linecap:round;opacity:.22'/>"
            + "</svg>"
            + "</div>";
    /** 听写页的题签：观沧海 + 曹印。 */
    private static final String SEA_POEM =
            "<div class='akhp-sea-poem' aria-hidden='true'>观沧海<i>曹</i></div>";

    /** 长内容滚动时铺在卡片底层的山河瀑布长卷。 */
    /** 长内容滚动时铺在卡片底层的山河银河长卷：大留白、单层山河、少量星点。 */
    /** 长内容滚动背景：大留白、单条银河星带、少量星芒和底部山河。 */
    private static final String SCROLL_ART =
            "<div class='akhp-scroll-art' aria-hidden='true'>"
            + "<svg viewBox='0 0 640 1600' preserveAspectRatio='none'>"
            + "<defs><filter id='akhp-galaxy-soft' x='-30%' y='-30%' width='160%' height='160%'><feGaussianBlur stdDeviation='9'/></filter></defs>"
            + "<!-- 一条克制的银河星带，留出大面积纸白 -->"
            + "<path d='M566 150 C520 430 490 680 420 940 C360 1160 300 1360 200 1580' style='fill:none;stroke:var(--akhp-azurite);stroke-width:115;stroke-linecap:round;opacity:.20;filter:url(#akhp-galaxy-soft)'/>"
            + "<path d='M546 180 C500 450 470 690 400 950 C340 1170 280 1370 185 1580' style='fill:none;stroke:var(--akhp-jade);stroke-width:50;stroke-linecap:round;opacity:.14;filter:url(#akhp-galaxy-soft)'/>"
            + "<path d='M558 165 C512 440 482 680 412 940 C352 1160 292 1360 195 1580' style='fill:none;stroke:var(--akhp-moon-color,#e6dcc0);stroke-width:14;stroke-linecap:round;opacity:.20;filter:url(#akhp-galaxy-soft)'/>"
            + "<!-- 少量明确的星芒，不铺碎星 -->"
            + "<path d='M560 225 l1.6 3 l3 1.6 l-3 1.6 l-1.6 3 l-1.6 -3 l-3 -1.6 l3 -1.6 Z' style='fill:var(--akhp-moon-color,#e6dcc0);opacity:.55'/>"
            + "<path d='M528 335 l1.6 5 l5 1.6 l-5 1.6 l-1.6 5 l-1.6 -5 l-5 -1.6 l5 -1.6 Z' style='fill:var(--akhp-ochre);opacity:.6'/>"
            + "<path d='M500 460 l1.6 3 l3 1.6 l-3 1.6 l-1.6 3 l-1.6 -3 l-3 -1.6 l3 -1.6 Z' style='fill:var(--akhp-azurite);opacity:.52'/>"
            + "<path d='M470 590 l1.6 6 l6 1.6 l-6 1.6 l-1.6 6 l-1.6 -6 l-6 -1.6 l6 -1.6 Z' style='fill:var(--akhp-moon-color,#e6dcc0);opacity:.58'/>"
            + "<path d='M438 730 l1.6 7 l7 1.6 l-7 1.6 l-1.6 7 l-1.6 -7 l-7 -1.6 l7 -1.6 Z' style='fill:var(--akhp-ochre);opacity:.6'/>"
            + "<path d='M405 880 l1.6 4 l4 1.6 l-4 1.6 l-1.6 4 l-1.6 -4 l-4 -1.6 l4 -1.6 Z' style='fill:var(--akhp-azurite);opacity:.5'/>"
            + "<path d='M368 1040 l1.6 6 l6 1.6 l-6 1.6 l-1.6 6 l-1.6 -6 l-6 -1.6 l6 -1.6 Z' style='fill:var(--akhp-moon-color,#e6dcc0);opacity:.55'/>"
            + "<path d='M330 1200 l1.6 3 l3 1.6 l-3 1.6 l-1.6 3 l-1.6 -3 l-3 -1.6 l3 -1.6 Z' style='fill:var(--akhp-ochre);opacity:.5'/>"
            + "<path d='M285 1370 l1.6 5 l5 1.6 l-5 1.6 l-1.6 5 l-1.6 -5 l-5 -1.6 l5 -1.6 Z' style='fill:var(--akhp-azurite);opacity:.5'/>"
            + "<path d='M240 1520 l1.6 4 l4 1.6 l-4 1.6 l-1.6 4 l-1.6 -4 l-4 -1.6 l4 -1.6 Z' style='fill:var(--akhp-moon-color,#e6dcc0);opacity:.5'/>"
            + "<!-- 底部只留两层山河与一条河，避免背景元素堆叠 -->"
            + "<path d='M0 1270 Q80 1180 170 1230 T350 1190 T540 1240 T640 1185 L640 1600 L0 1600 Z' style='fill:var(--akhp-jade);opacity:.18'/>"
            + "<path d='M0 1410 Q130 1320 260 1370 T500 1330 T640 1370 L640 1600 L0 1600 Z' style='fill:var(--akhp-azurite);opacity:.16'/>"
            + "<path d='M0 1510 Q160 1460 320 1485 T640 1465 L640 1600 L0 1600 Z' style='fill:var(--akhp-text);opacity:.08'/>"
            + "<path d='M500 1270 Q600 1350 470 1435 Q350 1510 385 1600 L175 1600 Q255 1485 215 1415 Q175 1345 320 1265 Q445 1195 395 1135 L500 1105 Z' style='fill:var(--akhp-azurite);opacity:.20'/>"
            + "<path d='M440 1380 q55 -18 110 0 M365 1470 q55 -16 110 0 M300 1550 q45 -14 90 0' style='fill:none;stroke:var(--akhp-azurite);stroke-width:2;stroke-linecap:round;opacity:.4'/>"
            + "<path d='M0 1235 q120 -22 240 0 t240 0 t160 0' style='fill:none;stroke:var(--akhp-card);stroke-width:18;stroke-linecap:round;opacity:.4'/>"
            + "</svg>"
            + "</div>";

    private static final String HEADER =
            "<div class='akhp-top'>"
                    + "<div class='akhp-brand'>"
                    + "<span class='akhp-logo'>划</span>"
                    + "<span class='akhp-brand-text'>"
                    + "<span class='akhp-badge'>ANKIHELPER+</span>"
                    + "<span class='akhp-sub'>HISTORY CARD</span>"
                    + "</span>"
                    + "</div>"
                    + "<span class='akhp-vertical'>词笺</span>"
                    + "<span class='note-id' id='note-id'>{{Note ID}}</span>"
                    + "</div>"
                    + "<div class='akhp-tabs'>"
                    + "<button class='akhp-tab active' type='button' data-tab='content'>内容</button>"
                    + "<button class='akhp-tab' type='button' data-tab='dictation'>听写</button>"
                    + "</div>";

    private static final String FRONT_CONTENT_PANEL =
            "<section class='akhp-panel akhp-panel-content' data-panel='content'>"
                    + "<div class='akhp-hero akhp-hero-content'>"
                    + LANDSCAPE
                    + CELESTIAL
                    + "<div class='akhp-word-row'><div class='akhp-word'>{{Word}}</div></div>"
                    + "{{#Audio}}<div class='akhp-audio-row'><div class='akhp-audio akhp-audio-native' aria-hidden='true'>{{Audio}}</div><button class='akhp-play' type='button'>听 · 再听一遍</button></div>{{/Audio}}"
                    + "{{#Audio}}<div class='akhp-hint'>听发音，回想单词与释义；点击「显示答案」查看完整预览项。</div>{{/Audio}}"
                    + "{{^Audio}}<div class='akhp-hint'>回想单词与释义；点击「显示答案」查看完整预览项。</div>{{/Audio}}"
                    + "</div>"
                    + "</section>";

    private static final String BACK_CONTENT_PANEL =
            "<section class='akhp-panel akhp-panel-content' data-panel='content'>"
                    + "<div class='akhp-hero akhp-hero-content'>"
                    + LANDSCAPE
                    + CELESTIAL
                    + "<div class='akhp-word-row'><div class='akhp-word'>{{Word}}</div></div>"
                    + "{{#Audio}}<div class='akhp-audio-row'><div class='akhp-audio akhp-audio-native' aria-hidden='true'>{{Audio}}</div><button class='akhp-play' type='button'>听 · 再听一遍</button></div>{{/Audio}}"
                    + "</div>"
                    + "</section>";

    private static final String DICTATION_FRONT_PANEL =
            "<section class='akhp-panel akhp-panel-dictation' data-panel='dictation' style='display:none'>"
                    + "<div class='akhp-hero akhp-hero-dictation akhp-hero-front'>"
                    + SEA_SCENE
                    + SEA_POEM
                    + "<div class='akhp-mode-chip'>听写 · DICTATION</div>"
                    + "<div class='akhp-dictation-title'>听写模式</div>"
                    + "<div class='akhp-dictation-sub'>听发音，输入你听到的单词或短语</div>"
                    + "{{^Audio}}<div class='akhp-no-audio'>此卡片没有音频，可直接输入并核对答案</div>{{/Audio}}"
                    + "<div class='akhp-input-row'>"
                    + "<input class='akhp-input' id='akhp-input' type='text' autocomplete='off' "
                    + "autocapitalize='none' spellcheck='false' placeholder='输入听写答案…'>"
                    + "{{#Audio}}<button class='akhp-play akhp-play-icon' id='akhp-play' type='button' "
                    + "aria-label='播放发音' title='播放发音'>听</button>{{/Audio}}"
                    + "</div>"
                    + "<div class='akhp-dictation-tip'>输入后点击下面「显示答案」核对</div>"
                    + "</div>"
                    + "</section>";

    private static final String DICTATION_BACK_PANEL =
            "<section class='akhp-panel akhp-panel-dictation' data-panel='dictation' style='display:none'>"
                    + "<div class='akhp-hero akhp-hero-dictation akhp-hero-result'>"
                    + SEA_SCENE
                    + "<div class='akhp-mode-chip'>听写 · DICTATION</div>"
                    + "<div class='akhp-result' id='akhp-result'>"
                    + "<div class='akhp-result-badge' id='akhp-result-badge'>—</div>"
                    + "<div class='akhp-result-row'><span class='akhp-result-label'>你的答案</span>"
                    + "<span class='akhp-result-user' id='akhp-user-answer'>—</span></div>"
                    + "<div class='akhp-result-row'><span class='akhp-result-label'>正确答案</span>"
                    + "<span class='akhp-result-answer'>{{Word}}</span></div>"
                    + "</div>"
                    + "{{#Audio}}<button class='akhp-play' id='akhp-play' type='button'>听 · 再听一遍</button>{{/Audio}}"
                    + "</div>"
                    + "</section>";

    private static final String BACK_CONTENT =
            "<div class='akhp-content'>"
                    + "{{#Content}}{{Content}}{{/Content}}"
                    + "{{^Content}}<div class='akhp-empty'>暂无更多预览项内容</div>{{/Content}}"
                    + "</div>";

    private static final String SHARED_JS =
            "<script>"
                    + "(function(){"
                    + "function $(s){return document.querySelector(s);}"
                    + "function all(s){return Array.prototype.slice.call(document.querySelectorAll(s));}"
                    + "function read(k){try{return localStorage.getItem(k)||'';}catch(e){return '';}}"
                    + "function write(k,v){try{localStorage.setItem(k,v);}catch(e){}}"
                    + "var noteEl=$('#note-id');var noteId=noteEl?(noteEl.textContent||'').trim():'';"
                    + "var wordEl=$('.akhp-word');var word=wordEl?(wordEl.textContent||'').trim():'';"
                    + "var key='akhp_history_'+(noteId||word||'unknown');"
                    + "var tabKey=key+'_tab';var inputKey=key+'_dictation';"
                    + "function setTab(tab,focusInput){"
                    + "all('.akhp-tab').forEach(function(b){var on=b.getAttribute('data-tab')===tab;"
                    + "b.classList.toggle('active',on);});"
                    + "all('.akhp-panel').forEach(function(p){"
                    + "p.style.display=p.getAttribute('data-panel')===tab?'':'none';});"
                    + "write(tabKey,tab);"
                    + "if(focusInput&&tab==='dictation'){var inp=$('#akhp-input');"
                    + "if(inp){try{inp.focus();inp.click();}catch(e){}"
                    + "setTimeout(function(){try{inp.focus();}catch(e){}},80);}}"
                    + "}"
                    + "all('.akhp-tab').forEach(function(btn){btn.addEventListener('click',function(e){"
                    + "e.preventDefault();e.stopPropagation();setTab(btn.getAttribute('data-tab'),true);});});"
                    + "var tab=read(tabKey);if(tab!=='dictation'){tab='content';}"
                    + "setTab(tab,tab==='dictation');"
                    + "var input=$('#akhp-input');"
                    + "if(input){write(inputKey,'');input.value='';"
                    + "input.addEventListener('input',function(){write(inputKey,input.value);});"
                    + "input.addEventListener('click',function(e){e.stopPropagation();});"
                    + "input.addEventListener('touchstart',function(e){e.stopPropagation();});}"
                    + "var userEl=$('#akhp-user-answer');"
                    + "if(userEl){var user=read(inputKey);userEl.textContent=user||'未作答';"
                    + "var badge=$('#akhp-result-badge');"
                    + "if(!user){badge.textContent='未';badge.className='akhp-result-badge empty';}"
                    + "else if(normalize(user)===normalize(word)){"
                    + "badge.textContent='正';badge.className='akhp-result-badge correct';}"
                    + "else{badge.textContent='误';badge.className='akhp-result-badge wrong';}}"
                    + "all('.akhp-play').forEach(function(btn){btn.addEventListener('click',function(e){"
                    + "e.preventDefault();e.stopPropagation();playAudio();});});"
                    + "function playAudio(){"
                    + "var audio=document.querySelector('.akhp-audio audio')||document.querySelector('audio');"
                    + "if(audio){try{audio.currentTime=0;var p=audio.play();"
                    + "if(p&&p.catch){p.catch(function(){});}}catch(e){}return;}"
                    + "var btn=document.querySelector('.akhp-audio button,.akhp-audio a,.akhp-audio .replay-button');"
                    + "if(btn){try{btn.click();}catch(e){}return;}"
                    + "var box=$('.akhp-audio');var raw=box?(box.textContent||''):'';"
                    + "var m=raw.match(/\\[anki:tts\\s+lang=([^\\]]+)\\]([\\s\\S]*?)\\[\\/anki:tts\\]/i);"
                    + "if(m&&window.speechSynthesis&&window.SpeechSynthesisUtterance){"
                    + "var lang=(m[1]||'en_US').replace('_','-');"
                    + "var u=new window.SpeechSynthesisUtterance(m[2]||word);u.lang=lang;u.rate=1.0;"
                    + "window.speechSynthesis.cancel();window.speechSynthesis.speak(u);}}"
                    + "function normalize(s){return (s||'').replace(/[\\s]+/g,' ').trim().toLowerCase()"
                    + ".replace(/[.,!?;:'…，。！？；：、]/g,'');}"
                    + "var skyRoot=document.documentElement;"
                    + "function skySet(k,v){try{skyRoot.style.setProperty(k,v);}catch(e){}}"
                    + "function skyUpdate(){"
                    + "var now=new Date();var h=now.getHours()+now.getMinutes()/60+now.getSeconds()/3600;"
                    + "var dark=!!document.querySelector('.nightMode');"
                    + "var year=now.getFullYear();var start=new Date(year,0,0);"
                    + "var doy=Math.floor((now-start)/86400000);"
                    + "var dec=23.44*Math.sin(2*Math.PI*(doy-81)/365)*Math.PI/180;"
                    + "var lat=35*Math.PI/180;var cosH=-Math.tan(lat)*Math.tan(dec);"
                    + "if(cosH<-1)cosH=-1;if(cosH>1)cosH=1;"
                    + "var daylight=2*Math.acos(cosH)*180/Math.PI/15;"
                    + "var sunrise=12-daylight/2;var sunset=12+daylight/2;"
                    + "if(dark){"
                    + "var epoch=Date.UTC(2000,0,6,18,14);var syn=29.530588853;"
                    + "var age=((now.getTime()-epoch)/86400000)%syn;if(age<0)age+=syn;"
                    + "var phase=age/syn;var transit=(12+24*phase)%24;"
                    + "var rise=(transit-6+24)%24;"
                    + "var elapsed=(h-rise+24)%24;"
                    + "if(elapsed<=12){"
                    + "var mp=elapsed/12;var mx=12+76*mp;var my=10+18*(1-Math.sin(Math.PI*mp));"
                    + "skySet('--akhp-celestial-x',mx.toFixed(1)+'%');"
                    + "skySet('--akhp-celestial-y',my.toFixed(1)+'px');"
                    + "skySet('--akhp-celestial-opacity','1');"
                    + "var shift=(1-Math.cos(2*Math.PI*phase))/2*100;"
                    + "if(phase<0.5)shift=-shift;"
                    + "skySet('--akhp-moon-shift',shift.toFixed(1)+'%');"
                    + "skySet('--akhp-sky-wash','rgba(147,170,184,.08)');"
                    + "}else{skySet('--akhp-celestial-opacity','0');"
                    + "skySet('--akhp-sky-wash','transparent');}return;}"
                    + "if(h>=sunrise-0.55&&h<sunrise){"
                    + "var sp=(h-(sunrise-0.55))/0.55;"
                    + "skySet('--akhp-celestial-x','8%');skySet('--akhp-celestial-y','30px');"
                    + "skySet('--akhp-celestial-opacity',(0.35+0.65*sp).toFixed(2));"
                    + "skySet('--akhp-sun-halo','rgba(243,180,95,.5)');"
                    + "skySet('--akhp-sun-glow','80px');"
                    + "skySet('--akhp-sky-wash','rgba(243,180,95,.18)');"
                    + "}else if(h>=sunrise&&h<=sunset){"
                    + "var dp=(h-sunrise)/(sunset-sunrise);var dx=12+76*dp;"
                    + "var dy=10+18*(1-Math.sin(Math.PI*dp));"
                    + "skySet('--akhp-celestial-x',dx.toFixed(1)+'%');"
                    + "skySet('--akhp-celestial-y',dy.toFixed(1)+'px');"
                    + "skySet('--akhp-celestial-opacity','1');"
                    + "var edge=(dp<0.16||dp>0.84);"
                    + "skySet('--akhp-sun-halo',edge?'rgba(243,180,95,.5)':'rgba(244,197,66,.35)');"
                    + "skySet('--akhp-sun-glow',edge?'60px':'30px');"
                    + "skySet('--akhp-sky-wash',edge?'rgba(243,180,95,.26)':'rgba(244,197,66,.12)');"
                    + "}else if(h>sunset&&h<=sunset+0.55){"
                    + "var ep=(h-sunset)/0.55;"
                    + "skySet('--akhp-celestial-x','92%');skySet('--akhp-celestial-y','30px');"
                    + "skySet('--akhp-celestial-opacity',(1-0.65*ep).toFixed(2));"
                    + "skySet('--akhp-sun-halo','rgba(239,154,77,.5)');"
                    + "skySet('--akhp-sun-glow','80px');"
                    + "skySet('--akhp-sky-wash','rgba(239,154,77,.18)');"
                    + "}else{skySet('--akhp-celestial-opacity','0');"
                    + "skySet('--akhp-sky-wash','transparent');}}"
                    + "skyUpdate();setInterval(skyUpdate,60000);"
                    + "})();"
                    + "</script>";

    private static final String QFMT =
            "<div class='akhp-card'>"
                    + SCROLL_ART
                    + "<div class='akhp-card-content'>"
                    + HEADER
                    + FRONT_CONTENT_PANEL
                    + DICTATION_FRONT_PANEL
                    + "<div class='akhp-footer'>ANKIHELPER+ · 词笺</div>"
                    + "</div>"
                    + "</div>"
                    + SHARED_JS;

    private static final String AFMT =
            "<div class='akhp-card'>"
                    + SCROLL_ART
                    + "<div class='akhp-card-content'>"
                    + HEADER
                    + BACK_CONTENT_PANEL
                    + DICTATION_BACK_PANEL
                    + BACK_CONTENT
                    + "<div class='akhp-footer'>ANKIHELPER+ · 词笺</div>"
                    + "</div>"
                    + "</div>"
                    + SHARED_JS;

    private static final String CSS =
            "/* " + MODEL_VERSION_MARKER + " */"
                    + ".card{--akhp-bg:#f3ead8;--akhp-card:#faf4e6;--akhp-soft:#f0e7d4;--akhp-text:#2a2925;--akhp-muted:#726b5d;--akhp-line:#ded1ba;--akhp-line-strong:#c9b99e;--akhp-accent:#a47a4f;--akhp-seal:#b4473a;--akhp-jade:#5c7a6b;--akhp-azurite:#5a7482;--akhp-ochre:#a47a4f;--akhp-wash:#edf1ea;--akhp-wash-trans:rgba(237,241,234,.84);--akhp-shadow:0 20px 50px -28px rgba(60,50,35,.4);font-family:'Songti SC','Noto Serif CJK SC','Source Han Serif SC',Georgia,'Times New Roman',serif;background:radial-gradient(1000px 600px at 8% 0%,rgba(92,122,107,.12),transparent 60%),radial-gradient(900px 500px at 100% 8%,rgba(180,71,58,.06),transparent 55%),var(--akhp-bg);color:var(--akhp-text);padding:14px;min-height:100vh;text-align:left;-webkit-text-size-adjust:100%;}"
                    + ".card.nightMode,.nightMode .card{--akhp-bg:#121411;--akhp-card:#181b16;--akhp-soft:#1e211b;--akhp-text:#ece4d3;--akhp-muted:#a39c8d;--akhp-line:#35362c;--akhp-line-strong:#4a4b3d;--akhp-accent:#c49a6c;--akhp-seal:#d07a6d;--akhp-jade:#9bb8a7;--akhp-azurite:#93aab8;--akhp-ochre:#c49a6c;--akhp-wash:#1c241e;--akhp-wash-trans:rgba(28,36,30,.84);--akhp-shadow:0 20px 50px -28px rgba(0,0,0,.6);background:radial-gradient(1000px 600px at 8% 0%,rgba(92,122,107,.12),transparent 60%),radial-gradient(900px 500px at 100% 8%,rgba(180,71,58,.06),transparent 55%),var(--akhp-bg);}"
                    + ".akhp-card,.akhp-card *{box-sizing:border-box;}"
                    + ".akhp-card{position:relative;max-width:680px;margin:0 auto;padding:34px 36px 24px;border:1px solid var(--akhp-line-strong);border-radius:4px;background-color:var(--akhp-card);background-image:radial-gradient(circle at 20% 30%,rgba(80,60,40,.035) 0 .6px,transparent .7px),radial-gradient(circle at 70% 60%,rgba(120,90,60,.025) 0 .5px,transparent .6px);background-size:6px 6px,9px 9px;box-shadow:var(--akhp-shadow);}"
                    + ".akhp-card::before{content:'';position:absolute;inset:8px;border:1px solid var(--akhp-line);border-radius:2px;pointer-events:none;z-index:2;}"
                    + ".akhp-card-content{position:relative;z-index:1;}"
                    + ".akhp-scroll-art{position:absolute;inset:0;z-index:0;overflow:hidden;pointer-events:none;border-radius:4px;opacity:.62;-webkit-mask-image:linear-gradient(180deg,transparent 0,transparent 240px,rgba(0,0,0,.25) 340px,#000 500px);mask-image:linear-gradient(180deg,transparent 0,transparent 240px,rgba(0,0,0,.25) 340px,#000 500px);}"
                    + ".akhp-scroll-art svg{display:block;width:100%;height:100%;}"
                    + ".nightMode .akhp-scroll-art,.card.nightMode .akhp-scroll-art{opacity:.70;}"
                    + ".nightMode .akhp-card,.card.nightMode .akhp-card{background-image:radial-gradient(circle at 20% 30%,rgba(255,240,210,.025) 0 .6px,transparent .7px),radial-gradient(circle at 70% 60%,rgba(255,240,210,.018) 0 .5px,transparent .6px);}"
                    + ".akhp-top{display:flex;align-items:flex-start;justify-content:space-between;gap:12px;margin-bottom:18px;}"
                    + ".akhp-brand{display:flex;align-items:center;gap:10px;min-width:0;}"
                    + ".akhp-logo{width:34px;height:34px;flex:0 0 34px;display:flex;align-items:center;justify-content:center;background:var(--akhp-seal);border:1px solid var(--akhp-seal);border-radius:2px;color:#f8f0df;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:20px;font-weight:600;line-height:1;}"
                    + ".akhp-brand-text{display:flex;flex-direction:column;line-height:1.2;}"
                    + ".akhp-badge{font-size:10.5px;letter-spacing:.18em;color:var(--akhp-text);font-weight:600;}"
                    + ".akhp-sub{font-size:8.5px;letter-spacing:.2em;color:var(--akhp-muted);margin-top:3px;}"
                    + ".akhp-vertical{writing-mode:vertical-rl;text-orientation:upright;font-family:'STKaiti','KaiTi','Kaiti SC','Songti SC',Georgia,serif;font-size:12px;letter-spacing:.28em;color:var(--akhp-muted);line-height:1;padding-top:2px;}"
                    + ".note-id{display:none;}"
                    + ".akhp-tabs{display:flex;justify-content:center;gap:40px;border-bottom:1px solid var(--akhp-line);margin:0 0 2px;}"
                    + ".akhp-tab{appearance:none;border:0;background:none;padding:10px 2px;color:var(--akhp-muted);font-family:'STKaiti','KaiTi','Kaiti SC','Songti SC',Georgia,serif;font-size:15px;font-weight:500;letter-spacing:.12em;border-bottom:2px solid transparent;margin-bottom:-1px;border-radius:0;cursor:pointer;touch-action:manipulation;-webkit-tap-highlight-color:transparent;transition:color .2s,border-color .2s;}"
                    + ".akhp-tab.active{color:var(--akhp-text);border-bottom-color:var(--akhp-seal);}"
                    + ".akhp-panel{display:block;}"
                    + ".akhp-hero{position:relative;padding:30px 2px 28px;overflow:hidden;}"
                    + ".akhp-hero-content{padding-top:54px;}"
                    + ".akhp-landscape{position:absolute;right:-8px;bottom:0;width:76%;height:118px;pointer-events:none;opacity:.75;filter:blur(.4px);}"
                    + ".akhp-sea-scene{position:absolute;inset:0;z-index:0;pointer-events:none;overflow:hidden;}"
                    + ".akhp-sea-art{position:absolute;inset:0;width:100%;height:100%;opacity:.66;-webkit-mask-image:linear-gradient(90deg,transparent 0%,rgba(0,0,0,.18) 30%,#000 68%);mask-image:linear-gradient(90deg,transparent 0%,rgba(0,0,0,.18) 30%,#000 68%);}"
                    + ".nightMode .akhp-sea-art,.card.nightMode .akhp-sea-art{opacity:.78;}"
                    + ".akhp-sea-poem{position:absolute;right:10px;top:7px;z-index:1;writing-mode:vertical-rl;text-orientation:upright;display:flex;flex-direction:column;align-items:center;font-family:'STKaiti','KaiTi','Kaiti SC','Songti SC',Georgia,serif;font-size:11px;letter-spacing:.2em;color:var(--akhp-muted);opacity:.7;pointer-events:none;}"
                    + ".akhp-sea-poem i{display:flex;align-items:center;justify-content:center;width:14px;height:14px;margin-top:8px;background:var(--akhp-seal);color:#f8f0df;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:8px;font-style:normal;letter-spacing:0;writing-mode:horizontal-tb;border-radius:1px;}"
                    + ".akhp-hero::after{content:'';position:absolute;left:0;right:0;bottom:0;height:78px;background:linear-gradient(180deg,transparent 0%,var(--akhp-card) 82%);pointer-events:none;z-index:0;}"
                    + ".akhp-hero-result .akhp-landscape{display:none;}"
                    + ".akhp-kicker,.akhp-word-row,.akhp-audio-row,.akhp-hint,.akhp-mode-chip,.akhp-dictation-title,.akhp-dictation-sub,.akhp-input-row,.akhp-dictation-tip,.akhp-play,.akhp-no-audio,.akhp-result{position:relative;z-index:1;}"
                    + ".akhp-kicker{text-align:center;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:13px;letter-spacing:.3em;color:var(--akhp-muted);margin-bottom:10px;}"
                    + ".akhp-word-row{display:block;text-align:center;}"
                    + ".akhp-word{display:block;text-align:center;margin:0 auto;font-family:'STKaiti','KaiTi','Kaiti SC','Songti SC','Noto Serif CJK SC',Georgia,serif;font-size:54px;line-height:1.05;font-weight:600;color:var(--akhp-text);word-break:break-word;}"
                    + ".akhp-audio-row{display:block;margin-top:14px;}"
                    + ".akhp-audio{flex:0 1 auto;min-width:50px;min-height:50px;max-width:300px;display:inline-flex;align-items:center;justify-content:center;padding:3px;border:1px solid var(--akhp-line);border-radius:2px;background:var(--akhp-soft);}"
                    + ".akhp-audio > *{min-width:44px;min-height:44px;}"
                    + ".akhp-audio audio{width:100%;max-width:280px;height:44px;}"
                    + ".akhp-audio-native{position:absolute;width:1px;height:1px;min-width:0;min-height:0;max-width:none;display:block;padding:0;margin:-1px;overflow:hidden;clip:rect(0,0,0,0);clip-path:inset(50%);white-space:nowrap;border:0;background:transparent;pointer-events:none;}"
                    + ".akhp-audio-row .akhp-play{width:100%;margin-top:0;}"
                    + ".akhp-hint{margin-top:18px;margin-left:auto;margin-right:auto;font-size:12.5px;line-height:1.8;color:var(--akhp-muted);max-width:92%;text-align:center;}"
                    + ".akhp-celestial{position:absolute;left:var(--akhp-celestial-x,50%);top:var(--akhp-celestial-y,18px);width:38px;height:38px;border-radius:50%;background:var(--akhp-sun-color,#f4c542);opacity:var(--akhp-celestial-opacity,1);box-shadow:0 0 var(--akhp-sun-glow,24px) var(--akhp-sun-halo,rgba(244,197,66,.35));transform:translateX(-50%);z-index:0;pointer-events:none;overflow:hidden;}"
                    + ".nightMode .akhp-celestial,.card.nightMode .akhp-celestial{background:var(--akhp-moon-color,#e6dcc0);box-shadow:0 0 var(--akhp-moon-glow,34px) var(--akhp-moon-halo,rgba(230,220,192,.24));}"
                    + ".nightMode .akhp-celestial::after,.card.nightMode .akhp-celestial::after{content:'';position:absolute;top:0;left:50%;width:100%;height:100%;border-radius:50%;background:var(--akhp-card);transform:translate(-50%,0) translateX(var(--akhp-moon-shift,0%));}"
                    + ".akhp-content{margin:4px 0 0;}"
                    + ".akhp-content .section{position:relative;margin:0;padding:18px 2px 20px;background:none;border:0;border-top:1px solid var(--akhp-line);border-radius:0;box-shadow:none;}"
                    + ".akhp-content .section:first-child{border-top:1px solid var(--akhp-line);}"
                    + ".akhp-content .section-title{display:flex;align-items:baseline;gap:9px;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:11px;letter-spacing:.18em;text-transform:none;color:var(--akhp-muted);font-weight:500;margin-bottom:9px;}"
                    + ".akhp-content .section-title::before{content:'';width:5px;height:5px;flex:0 0 5px;background:var(--akhp-seal);display:inline-block;}"
                    + ".akhp-content .section-ai .section-title{color:var(--akhp-jade);}"
                    + ".akhp-content .section-body{font-size:16px;line-height:1.9;color:var(--akhp-text);word-break:break-word;}"
                    + ".akhp-content p{margin:8px 0;}"
                    + ".akhp-content p:first-child{margin-top:0;}"
                    + ".akhp-content p:last-child{margin-bottom:0;}"
                    + ".akhp-content ul,.akhp-content ol{margin:8px 0;padding-left:20px;}"
                    + ".akhp-content li{margin:3px 0;}"
                    + ".akhp-content blockquote{margin:10px 0;padding-left:12px;border-left:1px solid var(--akhp-jade);color:var(--akhp-muted);font-style:italic;}"
                    + ".akhp-content table{border-collapse:collapse;width:100%;margin:8px 0;}"
                    + ".akhp-content th,.akhp-content td{border:1px solid var(--akhp-line);padding:7px 9px;text-align:left;}"
                    + ".akhp-content th{background:var(--akhp-soft);font-weight:600;}"
                    + ".akhp-content img{max-width:100%;height:auto;border-radius:2px;}"
                    + ".akhp-content code{background:var(--akhp-soft);padding:1px 4px;border-radius:2px;font-size:.92em;}"
                    + ".akhp-content pre{white-space:pre-wrap;background:var(--akhp-soft);padding:12px;border-radius:2px;overflow:auto;}"
                    + ".akhp-content .translation{margin-top:8px;color:var(--akhp-muted);font-size:14px;line-height:1.8;font-style:italic;}"
                    + ".akhp-content .ai-block{margin-top:12px;padding:12px 14px;background:var(--akhp-wash);border-left:2px solid var(--akhp-jade);border-radius:0;}"
                    + ".akhp-content .ai-title{font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:10px;letter-spacing:.18em;color:var(--akhp-jade);font-weight:600;margin-bottom:5px;}"
                    + ".akhp-content .video-links{margin-top:14px;border-top:1px solid var(--akhp-line);}"
                    + ".akhp-content .video-links-title{font-size:10px;letter-spacing:.18em;color:var(--akhp-muted);font-weight:600;margin:10px 0 2px;}"
                    + ".akhp-content .video-link{padding:7px 0;border-bottom:1px solid var(--akhp-line);}"
                    + ".akhp-content .video-link a{color:var(--akhp-text);text-decoration:none;font-size:14px;line-height:1.6;}"
                    + ".akhp-content .video-link a::before{content:'↗ ';color:var(--akhp-ochre);font-size:12px;}"
                    + ".akhp-content a{color:var(--akhp-ochre);text-decoration:underline;text-underline-offset:3px;text-decoration-thickness:1px;}"
                    + ".akhp-content a.url{font-weight:600;text-decoration:none;border-bottom:1px solid var(--akhp-line-strong);word-break:break-all;}"
                    + ".akhp-content .url-text{word-break:break-all;}"
                    + ".akhp-empty{color:var(--akhp-muted);font-size:14px;padding:10px 2px;}"
                    + ".akhp-footer{margin-top:20px;padding-top:14px;border-top:1px solid var(--akhp-line);font-size:8.5px;letter-spacing:.22em;color:var(--akhp-muted);text-align:center;}"
                    + ".akhp-footer::after{content:'';display:inline-block;width:4px;height:4px;background:var(--akhp-seal);margin-left:8px;vertical-align:middle;}"
                    + ".akhp-mode-chip{display:inline-flex;align-items:center;gap:8px;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:11px;letter-spacing:.2em;color:var(--akhp-muted);font-weight:500;margin-bottom:12px;}"
                    + ".akhp-mode-chip::before{content:'';width:5px;height:5px;background:var(--akhp-seal);}"
                    + ".akhp-dictation-title{font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:32px;line-height:1.15;font-weight:600;letter-spacing:.04em;color:var(--akhp-text);}"
                    + ".akhp-dictation-sub{margin-top:6px;color:var(--akhp-muted);font-size:13.5px;line-height:1.8;}"
                    + ".akhp-input-row{display:flex;align-items:flex-end;gap:10px;margin-top:24px;}"
                    + ".akhp-input{flex:1;min-width:0;width:100%;min-height:56px;padding:10px 2px;border:0;border-bottom:1px solid var(--akhp-line-strong);border-radius:0;background:transparent;color:var(--akhp-text);font-family:'STKaiti','KaiTi','Kaiti SC','Songti SC',Georgia,serif;font-size:24px;font-weight:500;outline:none;touch-action:manipulation;}"
                    + ".akhp-input::placeholder{color:var(--akhp-muted);}"
                    + ".akhp-input:focus{border-bottom-color:var(--akhp-seal);box-shadow:none;}"
                    + ".akhp-input-row .akhp-input{margin-top:0;}"
                    + ".akhp-play{appearance:none;border:1px solid var(--akhp-line-strong);display:inline-flex;align-items:center;justify-content:center;gap:8px;width:100%;min-height:54px;margin-top:20px;padding:13px 18px;border-radius:2px;background:var(--akhp-card);color:var(--akhp-text);font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:16px;font-weight:500;letter-spacing:.12em;cursor:pointer;touch-action:manipulation;-webkit-tap-highlight-color:transparent;transition:background .2s,border-color .2s,color .2s,transform .15s;}"
                    + ".akhp-play:active{background:rgba(180,71,58,.07);border-color:var(--akhp-seal);color:var(--akhp-seal);transform:translateY(1px);}"
                    + ".akhp-play-icon{flex:0 0 56px;width:56px;min-width:56px;height:56px;min-height:56px;margin-top:0;padding:0;border-radius:50%;background:var(--akhp-text);border:1px solid var(--akhp-text);color:var(--akhp-card);font-size:24px;letter-spacing:0;}"
                    + ".akhp-play-icon:active{background:var(--akhp-seal);border-color:var(--akhp-seal);color:#f8f0df;}"
                    + ".akhp-no-audio{margin-top:18px;padding:12px 14px;background:var(--akhp-wash);color:var(--akhp-muted);font-size:13px;line-height:1.7;}"
                    + ".akhp-dictation-tip{margin-top:10px;color:var(--akhp-muted);font-size:11.5px;letter-spacing:.03em;}"
                    + ".akhp-result{padding:18px;background:var(--akhp-wash-trans);border:1px solid var(--akhp-line);border-radius:2px;}"
                    + ".akhp-result-badge{display:inline-flex;align-items:center;justify-content:center;width:54px;height:54px;border:1.5px solid var(--akhp-seal);border-radius:2px;color:var(--akhp-seal);background:transparent;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:28px;font-weight:600;line-height:1;}"
                    + ".akhp-result-badge.correct{color:var(--akhp-seal);border-color:var(--akhp-seal);}"
                    + ".akhp-result-badge.wrong{color:var(--akhp-ochre);border-color:var(--akhp-ochre);}"
                    + ".akhp-result-badge.empty{color:var(--akhp-muted);border-color:var(--akhp-line-strong);}"
                    + ".akhp-result-row{display:flex;gap:12px;align-items:baseline;margin-top:10px;font-size:15px;}"
                    + ".akhp-result-label{flex:0 0 70px;font-size:10px;letter-spacing:.16em;color:var(--akhp-muted);}"
                    + ".akhp-result-user{color:var(--akhp-text);word-break:break-word;}"
                    + ".akhp-result-answer{font-weight:600;color:var(--akhp-text);word-break:break-word;}"
                    + "@media (max-width:480px){.card{padding:8px;}.akhp-card{padding:24px 20px 18px;}.akhp-card::before{inset:6px;}.akhp-word{font-size:42px;}.akhp-dictation-title{font-size:27px;}.akhp-input{font-size:22px;}.akhp-hint{max-width:100%;}.akhp-tabs{gap:28px;}.akhp-vertical{font-size:11px;}.akhp-top{gap:8px;}.akhp-celestial{width:30px;height:30px;}.akhp-hero-content{padding-top:48px;}}"
                    + ".word{font-family:'STKaiti','KaiTi','Kaiti SC','Songti SC',Georgia,serif;font-size:44px;line-height:1.05;font-weight:600;color:var(--akhp-text);word-break:break-word;}"
                    + ".audio audio{width:100%;max-width:280px;height:44px;}"
                    + ".content{margin-top:4px;}"
                    + ".section{padding:18px 2px;border-top:1px solid var(--akhp-line);background:none;}"
                    + ".section-title{display:flex;align-items:baseline;gap:9px;font-family:'STKaiti','KaiTi','Kaiti SC',Georgia,serif;font-size:11px;letter-spacing:.18em;color:var(--akhp-muted);font-weight:500;margin-bottom:9px;}"
                    + ".section-title::before{content:'';width:5px;height:5px;background:var(--akhp-seal);}"
                    + ".section-body{font-size:16px;line-height:1.9;color:var(--akhp-text);word-break:break-word;}"
                    + ".translation{margin-top:8px;color:var(--akhp-muted);font-size:14px;line-height:1.8;font-style:italic;}"
                    + ".ai-block{margin-top:12px;padding:12px 14px;background:var(--akhp-wash);border-left:2px solid var(--akhp-jade);}"
                    + ".ai-title{font-size:10px;letter-spacing:.18em;color:var(--akhp-jade);font-weight:600;margin-bottom:5px;}"
                    + ".video-links{margin-top:14px;border-top:1px solid var(--akhp-line);}"
                    + ".video-links-title{font-size:10px;letter-spacing:.18em;color:var(--akhp-muted);font-weight:600;margin:10px 0 2px;}"
                    + ".video-link{padding:7px 0;border-bottom:1px solid var(--akhp-line);}"
                    + ".video-link a{color:var(--akhp-text);text-decoration:none;font-size:14px;}"
                    + ".video-link a::before{content:'↗ ';color:var(--akhp-ochre);font-size:12px;}"
                    + ".url{color:var(--akhp-ochre);font-weight:600;word-break:break-all;text-decoration:none;border-bottom:1px solid var(--akhp-line-strong);}"
                    + ".url-text{word-break:break-all;}";

    private HistoryAnkiModel() {
    }

    /** 制作卡片对话框使用的牌组选项。 */
    public static final class DeckInfo {
        public final long id;
        public final String name;

        DeckInfo(long id, String name) {
            this.id = id;
            this.name = name == null ? "" : name;
        }
    }

    /**
     * 读取 AnkiDroid 的全部牌组，保证默认牌组存在，并把默认牌组排在第一位。
     * 必须在后台线程调用。
     */
    public static List<DeckInfo> loadDeckOptions(AddContentApi api) {
        List<DeckInfo> result = new ArrayList<>();
        if (api == null) {
            return result;
        }
        Map<Long, String> decks = null;
        try {
            decks = api.getDeckList();
        } catch (Exception ignored) {
        }
        if (decks != null) {
            for (Map.Entry<Long, String> entry : decks.entrySet()) {
                if (entry.getKey() != null && !TextUtils.isEmpty(entry.getValue())) {
                    result.add(new DeckInfo(entry.getKey(), entry.getValue()));
                }
            }
        }
        boolean hasDefault = false;
        for (DeckInfo deck : result) {
            if (DefaultPlan.DEFAULT_DECK_NAME.equals(deck.name)) {
                hasDefault = true;
                break;
            }
        }
        if (!hasDefault) {
            try {
                Long created = api.addNewDeck(DefaultPlan.DEFAULT_DECK_NAME);
                if (created != null) {
                    result.add(new DeckInfo(created, DefaultPlan.DEFAULT_DECK_NAME));
                } else if (decks != null && decks.containsKey(AddContentApi.DEFAULT_DECK_ID)) {
                    result.add(new DeckInfo(AddContentApi.DEFAULT_DECK_ID,
                            DefaultPlan.DEFAULT_DECK_NAME));
                }
            } catch (Exception ignored) {
            }
        }
        if (result.isEmpty()) {
            long fallback = ensureDeck(api);
            if (fallback > 0) {
                result.add(new DeckInfo(fallback, DefaultPlan.DEFAULT_DECK_NAME));
            }
        }
        Collections.sort(result, new Comparator<DeckInfo>() {
            @Override
            public int compare(DeckInfo left, DeckInfo right) {
                return left.name.compareToIgnoreCase(right.name);
            }
        });
        for (int i = 0; i < result.size(); i++) {
            if (DefaultPlan.DEFAULT_DECK_NAME.equals(result.get(i).name)) {
                if (i > 0) {
                    result.add(0, result.remove(i));
                }
                break;
            }
        }
        return result;
    }

    /**
     * 解析本次导出的目标牌组。优先按 id，找不到再按名称找；牌组被删除时按原名称重建，
     * 最后回退到默认牌组。
     */
    public static long resolveDeckId(AddContentApi api, long preferredId, String preferredName) {
        Map<Long, String> decks = null;
        try {
            decks = api.getDeckList();
        } catch (Exception ignored) {
        }
        if (preferredId > 0 && (decks == null || decks.containsKey(preferredId))) {
            // 读取牌组列表临时失败时沿用刚选中的 id，避免按名称重复建组。
            return preferredId;
        }
        if (decks != null && !TextUtils.isEmpty(preferredName)) {
            for (Map.Entry<Long, String> entry : decks.entrySet()) {
                if (preferredName.equals(entry.getValue())) {
                    return entry.getKey();
                }
            }
        }
        if (!TextUtils.isEmpty(preferredName)) {
            try {
                Long created = api.addNewDeck(preferredName);
                if (created != null) {
                    return created;
                }
            } catch (Exception ignored) {
            }
        }
        return ensureDeck(api);
    }

    /**
     * 确保默认牌组存在。
     *
     * @return 牌组 id；失败返回 -1
     */
    public static long ensureDeck(AddContentApi api) {
        try {
            Map<Long, String> decks = api.getDeckList();
            if (decks != null) {
                for (Map.Entry<Long, String> entry : decks.entrySet()) {
                    if (DefaultPlan.DEFAULT_DECK_NAME.equals(entry.getValue())) {
                        return entry.getKey();
                    }
                }
            }
            Long created = api.addNewDeck(DefaultPlan.DEFAULT_DECK_NAME);
            if (created != null) {
                return created;
            }
            if (decks != null && decks.containsKey(AddContentApi.DEFAULT_DECK_ID)) {
                return AddContentApi.DEFAULT_DECK_ID;
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    /**
     * 确保历史卡片模板存在；同名但字段不匹配时自动换一个编号，避免破坏用户已有模板。
     *
     * @return model id；失败返回 null
     */
    public static Long ensureModel(AddContentApi api, long deckId, Context context) {
        Map<Long, String> models;
        try {
            models = api.getModelList();
        } catch (Exception e) {
            return null;
        }

        for (int attempt = 0; attempt < 5; attempt++) {
            String name = attempt == 0 ? MODEL_NAME : MODEL_NAME + " " + (attempt + 1);
            boolean nameExists = false;
            if (models != null) {
                for (Map.Entry<Long, String> entry : models.entrySet()) {
                    if (!name.equals(entry.getValue())) {
                        continue;
                    }
                    nameExists = true;
                    try {
                        String[] fields = api.getFieldList(entry.getKey());
                        if (Arrays.equals(fields, FIELDS)) {
                            updateTemplateIfNeeded(context, entry.getKey());
                            return entry.getKey();
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            if (nameExists) {
                continue;
            }
            try {
                Long created = api.addNewCustomModel(name, FIELDS, CARD_NAMES,
                        new String[]{QFMT}, new String[]{AFMT}, CSS, deckId, 0);
                if (created != null) {
                    return created;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /** 旧版历史卡片模板没有 Tab/听写；检测 CSS 版本标记后原地升级，已有卡片也会换上新布局。 */
    private static void updateTemplateIfNeeded(Context context, long modelId) {
        if (context == null) {
            return;
        }
        try {
            Uri modelUri = Uri.withAppendedPath(FlashCardsContract.Model.CONTENT_URI,
                    Long.toString(modelId));
            boolean upToDate = false;
            Cursor cursor = context.getContentResolver().query(modelUri,
                    new String[]{FlashCardsContract.Model.CSS}, null, null, null);
            if (cursor != null) {
                try {
                    if (cursor.moveToFirst()) {
                        String css = cursor.getString(0);
                        upToDate = css != null && css.contains(MODEL_VERSION_MARKER);
                    }
                } finally {
                    cursor.close();
                }
            }
            if (upToDate) {
                return;
            }
            ContentValues values = new ContentValues();
            values.put(FlashCardsContract.Model.CSS, CSS);
            context.getContentResolver().update(modelUri, values, null, null);

            Uri templatesUri = Uri.withAppendedPath(modelUri, "templates");
            Uri templateUri = Uri.withAppendedPath(templatesUri, "0");
            values = new ContentValues();
            values.put(FlashCardsContract.CardTemplate.NAME, CARD_NAMES[0]);
            values.put(FlashCardsContract.CardTemplate.QUESTION_FORMAT, QFMT);
            values.put(FlashCardsContract.CardTemplate.ANSWER_FORMAT, AFMT);
            context.getContentResolver().update(templateUri, values, null, null);
        } catch (Exception e) {
            Trace.e("HistoryAnkiModel", "Update template failed: " + e.getMessage());
        }
    }
}
