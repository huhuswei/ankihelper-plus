<!-- 卡片依赖由 AnkiHelper 安装到 AnkiDroid collection.media，避免卡片加载时联网 -->
<script src="_jquery.min.js"></script>
<script src="_jquery.touchSwipe.min.js"></script>
<script src="_marked.min.js"></script>

<script>
    /* ===== 选中句子 & 查词 ===== */

    const INLINE_TAGS = new Set([
        'a', 'abbr', 'b', 'bdi', 'bdo', 'br', 'cite', 'code', 'data', 'dfn', 'em', 'i',
        'kbd', 'mark', 'q', 'rp', 'rt', 'rtc', 'ruby', 's', 'samp', 'small',
        'span', 'strong', 'sub', 'sup', 'time', 'u', 'var', 'wbr'
    ]);
    const sentenceHeadTester = /((\.(?![ .]))|[^.?!。？！…\r\n])+$/;
    const sentenceTailTester = /^((\.(?![ .]))|[^.?!。？！…\r\n])+(.)\3{0,2}/;

    function getSelectionSentence() {
        var url = "akhp://ankihelper/lookup?";
        var noteid = getNoteID();
        var sentence = "";
        const selection = window.getSelection();
        const selectedText = selection.toString();
        if (!selectedText.trim()) { return ''; }

        var sentenceHead = '';
        var sentenceTail = '';

        const anchorNode = selection.anchorNode;
        if (anchorNode.nodeType === Node.TEXT_NODE) {
            let leadingText = anchorNode.textContent.slice(0, selection.anchorOffset);
            for (let node = anchorNode.previousSibling; node; node = node.previousSibling) {
                if (node.nodeType === Node.TEXT_NODE) {
                    leadingText = node.textContent + leadingText;
                } else if (node.nodeType === Node.ELEMENT_NODE) {
                    leadingText = node.innerText + leadingText;
                }
            }
            for (let element = anchorNode.parentElement;
                element && INLINE_TAGS.has(element.tagName.toLowerCase()) && element !== document.body;
                element = element.parentElement) {
                for (let el = element.previousElementSibling; el; el = el.previousElementSibling) {
                    leadingText = el.innerText + leadingText;
                }
            }
            sentenceHead = (leadingText.match(sentenceHeadTester) || [''])[0];
        }

        const focusNode = selection.focusNode;
        if (selection.focusNode.nodeType === Node.TEXT_NODE) {
            let tailingText = selection.focusNode.textContent.slice(selection.focusOffset);
            for (let node = focusNode.nextSibling; node; node = node.nextSibling) {
                if (node.nodeType === Node.TEXT_NODE) {
                    tailingText += node.textContent;
                } else if (node.nodeType === Node.ELEMENT_NODE) {
                    tailingText += node.innerText;
                }
            }
            for (let element = focusNode.parentElement;
                element && INLINE_TAGS.has(element.tagName.toLowerCase()) && element !== document.body;
                element = element.parentElement) {
                for (let el = element.nextElementSibling; el; el = el.nextElementSibling) {
                    tailingText += el.innerText;
                }
            }
            sentenceTail = (tailingText.match(sentenceTailTester) || [''])[0];
        }

        sentence = (sentenceHead + selectedText + sentenceTail)
            .replace(/(^\s+)|(\s+$)/gm, '\n')
            .replace(/(^\s+)|(\s+$)/g, '');

        if (sentence != "") {
            location.href = url + "id=" + noteid + "&key=" + encodeURIComponent(selectedText) + "&content=" + encodeURIComponent(sentence);
        }
        if (document.selection) {
            document.selection.empty();
        } else if (window.getSelection) {
            window.getSelection().removeAllRanges();
        }
    }

    function getSelectionTextAndSearchOnHelper() {
        var url = "akhp://ankihelper/lookup?content=";
        var word = "";
        if (window.getSelection) {
            word = window.getSelection().toString();
        } else if (document.selection && document.selection.createRange) {
            word = document.selection.createRange().text;
        }
        if (word != "") {
            location.href = url + word;
        }
        if (document.selection) {
            document.selection.empty();
        } else if (window.getSelection) {
            window.getSelection().removeAllRanges();
        }
    }

    // 选中查词
    function getSelectionTextAndSearch() {
        var url = "dttp://app.dicttango/WordLookup?word=";
        var word = "";
        if (window.getSelection) {
            word = window.getSelection().toString();
        } else if (document.selection && document.selection.createRange) {
            word = document.selection.createRange().text;
        }
        if (word != "") {
            location.href = url + word;
        }
        if (document.selection) {
            document.selection.empty();
        } else if (window.getSelection) {
            window.getSelection().removeAllRanges();
        }
    }

    function getSelectionTextAndSearchOnEudic() {
        var word = "";
        if (window.getSelection) {
            word = window.getSelection().toString();
        } else if (document.selection && document.selection.createRange) {
            word = document.selection.createRange().text;
        }
        if (word != "") {
            var url = "intent:peek#Intent;action=colordict.intent.action.SEARCH;category=android.intent.category.DEFAULT;type=text/plain;component=com.eusoft.eudic/com.eusoft.dict.activity.dict.LightpeekActivity;scheme=eudic;S.EXTRA_QUERY=" + word + ";end";
            location.href = url;
        }
        if (document.selection) {
            document.selection.empty();
        } else if (window.getSelection) {
            window.getSelection().removeAllRanges();
        }
    }

    // 设备检测 & 滑动选择
    function isMobile() {
        try { document.createEvent("TouchEvent"); return true; } catch (e) { return false; }
    }

    if (typeof jQuery !== 'undefined') {
        $('button, a').on('touchstart touchmove touchend', function(e) {
            e.stopPropagation();
        });
        if (isMobile() == true && typeof jQuery.fn.swipe === 'function') {
            $(window).swipe({
                swipe: function(event, direction, distance, duration, fingerCount, fingerData) {
                    if ($(event.target).is('button, a')) { return; }
                    if (null == direction && window.getSelection().toString().trim()) {
                        getSelectionSentence();
                    } else if (document.selection) {
                        document.selection.empty();
                    } else if (window.getSelection) {
                        window.getSelection().removeAllRanges();
                    }
                },
                excludedElements: "button, a",
                threshold: 0,
                preventDefaultEvents: false
            });
        }
    }
</script>

<script>
/* ===== Markdown 渲染 ===== */
window.renderMd = function() {
    var sources = document.querySelectorAll('.md-source');
    for (var i = 0; i < sources.length; i++) {
        var source = sources[i];
        var target = source.parentElement.querySelector('.md-target');
        if (source && target) {
            /* innerHTML 会把 > 序列化成 &gt;，导致 Markdown 引用语法失效 */
            var md = (source.innerHTML || '').replace(/&gt;/g, '>');
            if (md.trim()) {
                if (typeof marked !== 'undefined' && typeof marked.parse === 'function') {
                    target.innerHTML = marked.parse(md, {
                        breaks: true,
                        gfm: true,
                        headerIds: false,
                        mangle: false
                    });
                    source.style.display = 'none';
                } else {
                    target.textContent = md;
                }
            }
        }
    }
};
(function() {
    if (document.readyState !== 'loading') {
        window.renderMd();
    } else {
        document.addEventListener('DOMContentLoaded', window.renderMd);
    }
})();
</script>

<script>
/*
 * 长按文本选择：移除 <a> 的 href 属性，使 WebView 不再识别为链接，
 * 长按时自动进入文字选择模式（带手柄可拖动扩展选择）。
 * 点击仍可正常导航。
 * 使用 MutationObserver 监听动态添加的内容。
 */
(function() {
    function convertAnchor(a) {
        var h = a.getAttribute('href');
        if (!h || h.startsWith('javascript:') || h === 'void' || h === '#') return;
        if (a.getAttribute('data-href')) return; // 已转换
        a.setAttribute('data-href', h);
        a.removeAttribute('href');
        a.addEventListener('click', function(e) {
            var dh = this.getAttribute('data-href');
            if (dh) window.location.href = dh;
            e.preventDefault();
        });
    }

    function convertAnchors(root) {
        var anchors = root.querySelectorAll ? root.querySelectorAll('a[href]') : [];
        for (var i = 0; i < anchors.length; i++) {
            convertAnchor(anchors[i]);
        }
    }

    // 首次转换
    convertAnchors(document);

    // 监听动态添加的内容
    var observer = new MutationObserver(function(mutations) {
        for (var i = 0; i < mutations.length; i++) {
            var nodes = mutations[i].addedNodes;
            for (var j = 0; j < nodes.length; j++) {
                if (nodes[j].nodeType === 1) {
                    convertAnchors(nodes[j]);
                }
            }
        }
    });
    observer.observe(document.documentElement, {childList: true, subtree: true});
})();
</script>
