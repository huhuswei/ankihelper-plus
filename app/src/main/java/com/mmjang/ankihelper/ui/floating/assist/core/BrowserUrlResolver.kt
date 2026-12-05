package com.mmjang.ankihelper.ui.floating.assist.core

import android.accessibilityservice.AccessibilityService
import android.util.Patterns
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 从当前活动窗口里尽力解析浏览器地址。
 *
 * 节点所有权：本类内部创建的节点在方法结束时回收；[resolve] 获取的
 * rootInActiveWindow 也在 finally 中回收。
 */
class BrowserUrlResolver(private val service: AccessibilityService) {

    fun resolve(): String {
        val rootNode = service.rootInActiveWindow ?: return ""
        return try {
            val urlFromAddressBar = findUrlFromAddressBar(rootNode)
            if (urlFromAddressBar.isNotEmpty()) {
                return urlFromAddressBar
            }

            val urlFromTitleBar = findUrlFromTitleBar(rootNode)
            if (urlFromTitleBar.isNotEmpty()) {
                return urlFromTitleBar
            }

            findUrlFromGeneric(rootNode)
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        } finally {
            recycle(rootNode)
        }
    }

    private fun findUrlFromAddressBar(node: AccessibilityNodeInfo): String {
        val addressBarIds = listOf(
            // Kiwi Browser
            "com.kiwibrowser.browser:id/url_bar",
            "com.kiwibrowser.browser:id/search_box_text",
            "com.kiwibrowser.browser:id/location_bar",

            // Chrome 和基于Chromium的浏览器
            "com.android.chrome:id/url_bar",
            "com.android.chrome:id/location_bar",
            "com.chrome.beta:id/url_bar",
            "com.chrome.dev:id/url_bar",
            "com.chrome.canary:id/url_bar",

            // Firefox
            "org.mozilla.firefox:id/url_bar",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.fenix:id/url_bar",

            // Opera
            "com.opera.browser:id/url_field",
            "com.opera.browser:id/address_bar",
            "com.opera.mini.native:id/url_field",

            // Brave
            "com.brave.browser:id/url_bar",
            "com.brave.browser:id/location_bar",

            // Edge
            "com.microsoft.emmx:id/url_bar",
            "com.microsoft.emmx:id/location_bar",

            // Samsung Internet
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.samsung.android.app.sbrowser:id/location_bar_edit_text",

            // UC Browser
            "com.UCMobile.intl:id/address_bar",
            "com.uc.browser:id/address_bar",

            // QQ Browser
            "com.tencent.mtt:id/address_bar",

            // 通用标识
            "url_bar",
            "address_bar",
            "location_bar",
            "search_box",
            "omnibox"
        )

        val editTextNodes = mutableListOf<AccessibilityNodeInfo>()
        collectEditTextNodes(node, editTextNodes)
        return try {
            for (editText in editTextNodes) {
                val nodeId = editText.viewIdResourceName ?: ""
                if (addressBarIds.any { nodeId.contains(it, ignoreCase = true) }) {
                    val text = getNodeUrlText(editText)
                    if (isValidUrl(text)) {
                        return normalizeUrl(text)
                    }
                }

                val contentDesc = editText.contentDescription?.toString() ?: ""
                if (contentDesc.contains("url", ignoreCase = true) ||
                    contentDesc.contains("address", ignoreCase = true) ||
                    contentDesc.contains("search", ignoreCase = true)
                ) {
                    val text = getNodeUrlText(editText)
                    if (isValidUrl(text)) {
                        return normalizeUrl(text)
                    }
                }
            }
            ""
        } finally {
            editTextNodes.forEach { recycle(it) }
        }
    }

    private fun findUrlFromTitleBar(node: AccessibilityNodeInfo): String {
        val titleBarIds = listOf(
            "com.kiwibrowser.browser:id/toolbar",
            "com.android.chrome:id/toolbar",
            "org.mozilla.firefox:id/toolbar",
            "com.opera.browser:id/toolbar",
            "toolbar",
            "action_bar"
        )

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                val nodeId = child.viewIdResourceName ?: ""
                if (titleBarIds.any { id -> nodeId.contains(id, ignoreCase = true) }) {
                    val text = getNodeUrlText(child)
                    if (isValidUrl(text)) {
                        return normalizeUrl(text)
                    }

                    val urlInToolbar = findUrlInToolbar(child)
                    if (urlInToolbar.isNotEmpty()) {
                        return urlInToolbar
                    }
                }
            } finally {
                recycle(child)
            }
        }

        return ""
    }

    private fun findUrlInToolbar(node: AccessibilityNodeInfo): String {
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                if (child.className?.toString()?.contains("TextView") == true) {
                    val text = getNodeUrlText(child)
                    if (isValidUrl(text)) {
                        return normalizeUrl(text)
                    }
                }

                val result = findUrlInToolbar(child)
                if (result.isNotEmpty()) {
                    return result
                }
            } finally {
                recycle(child)
            }
        }
        return ""
    }

    private fun findUrlFromGeneric(node: AccessibilityNodeInfo): String {
        val urlCandidates = mutableListOf<String>()
        collectUrlCandidates(node, urlCandidates)
        return urlCandidates.maxByOrNull { it.length } ?: ""
    }

    private fun collectUrlCandidates(
        node: AccessibilityNodeInfo,
        urlCandidates: MutableList<String>
    ) {
        val text = getNodeUrlText(node)
        if (isValidUrl(text)) {
            urlCandidates.add(normalizeUrl(text))
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                collectUrlCandidates(child, urlCandidates)
            } finally {
                recycle(child)
            }
        }
    }

    private fun collectEditTextNodes(
        node: AccessibilityNodeInfo,
        list: MutableList<AccessibilityNodeInfo>
    ) {
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val keep = child.className?.toString()?.contains("edittext") == true
            if (keep) {
                list.add(child)
            }
            collectEditTextNodes(child, list)
            if (!keep) {
                recycle(child)
            }
        }
    }

    private fun getNodeUrlText(node: AccessibilityNodeInfo): String {
        return when {
            node.text != null -> node.text.toString().trim()
            node.contentDescription != null -> node.contentDescription.toString().trim()
            else -> ""
        }
    }

    private fun isValidUrl(text: String): Boolean {
        return Patterns.WEB_URL.matcher(text).matches()
    }

    private fun normalizeUrl(url: String): String {
        var normalized = url.trim()

        val prefixesToRemove = listOf("网址：", "URL：", "地址：", "url:", "address:")
        prefixesToRemove.forEach { prefix ->
            if (normalized.startsWith(prefix, ignoreCase = true)) {
                normalized = normalized.substring(prefix.length).trim()
            }
        }

        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            normalized = "https://$normalized"
        }

        return normalized
    }

    private fun recycle(node: AccessibilityNodeInfo?) {
        if (node == null) return
        try {
            @Suppress("DEPRECATION")
            node.recycle()
        } catch (_: Exception) {
            // 已回收或节点失效时忽略
        }
    }
}
