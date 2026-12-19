package com.blacklauncher.app.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import java.net.URLEncoder

enum class SearchProvider(val titleRu: String, val baseUrl: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/search?q="),
    BRAVE("Brave Search", "https://search.brave.com/search?q="),
    YANDEX("Яндекс", "https://ya.ru/search/?text=")
}

enum class AiAssistantTarget(
    val titleRu: String,
    val packageNames: List<String>,
    val webUrl: String
) {
    AUTO_INSTALLED(
        titleRu = "Авто (установленный ИИ)",
        packageNames = listOf(
            "com.openai.chatgpt",
            "com.anthropic.claude",
            "com.google.android.apps.bard",
            "com.deepseek.chat",
            "ai.perplexity.app.android"
        ),
        webUrl = "https://chatgpt.com/"
    ),
    CHATGPT(
        titleRu = "ChatGPT",
        packageNames = listOf("com.openai.chatgpt"),
        webUrl = "https://chatgpt.com/"
    ),
    CLAUDE(
        titleRu = "Claude",
        packageNames = listOf("com.anthropic.claude"),
        webUrl = "https://claude.ai/new"
    ),
    GEMINI(
        titleRu = "Google Gemini",
        packageNames = listOf("com.google.android.apps.bard"),
        webUrl = "https://gemini.google.com/app"
    ),
    DEEPSEEK(
        titleRu = "DeepSeek",
        packageNames = listOf("com.deepseek.chat"),
        webUrl = "https://chat.deepseek.com/"
    ),
    PERPLEXITY(
        titleRu = "Perplexity",
        packageNames = listOf("ai.perplexity.app.android"),
        webUrl = "https://www.perplexity.ai/"
    )
}

/**
 * Pure zero-network External AI & Web Search Handoff helper.
 * Delegates strictly via Android system Intents ([Intent.ACTION_SEND] / [Intent.ACTION_VIEW])
 * and [ClipboardManager] without requiring `android.permission.INTERNET`.
 */
object SearchHandoffHelper {

    fun buildWebSearchUrl(provider: SearchProvider, query: String): String {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) {
            val qIdx = provider.baseUrl.indexOf('?')
            return if (qIdx > 0) provider.baseUrl.substring(0, qIdx) else provider.baseUrl
        }
        val encoded = URLEncoder.encode(cleaned, Charsets.UTF_8.name())
        return provider.baseUrl + encoded
    }

    fun buildAiWebUrl(target: AiAssistantTarget, query: String): String {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return target.webUrl
        val encoded = URLEncoder.encode(cleaned, Charsets.UTF_8.name())
        return when (target) {
            AiAssistantTarget.CHATGPT, AiAssistantTarget.AUTO_INSTALLED ->
                "https://chatgpt.com/?q=$encoded"
            AiAssistantTarget.PERPLEXITY ->
                "https://www.perplexity.ai/search?q=$encoded"
            AiAssistantTarget.CLAUDE,
            AiAssistantTarget.GEMINI,
            AiAssistantTarget.DEEPSEEK -> target.webUrl
        }
    }

    fun resolveInstalledAiPackage(
        pm: PackageManager,
        preferred: AiAssistantTarget = AiAssistantTarget.AUTO_INSTALLED
    ): String? {
        for (pkg in preferred.packageNames) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(pkg)
            }
            val canSend = runCatching {
                pm.queryIntentActivities(sendIntent, 0).isNotEmpty()
            }.getOrDefault(false)
            if (canSend) return pkg

            val hasLaunch = runCatching {
                pm.getLaunchIntentForPackage(pkg) != null
            }.getOrDefault(false)
            if (hasLaunch) return pkg
        }
        return null
    }

    fun launchAiHandoff(
        context: Context,
        query: String,
        preferred: AiAssistantTarget = AiAssistantTarget.AUTO_INSTALLED
    ): Boolean {
        val prompt = query.trim()
        val pm = context.packageManager
        val installedPkg = resolveInstalledAiPackage(pm, preferred)

        // Try direct ACTION_SEND to candidate package(s) even if PackageManager visibility is restricted
        val candidatePackages = if (installedPkg != null) {
            listOf(installedPkg)
        } else {
            preferred.packageNames
        }

        if (prompt.isNotEmpty()) {
            for (pkg in candidatePackages) {
                val sendOk = runCatching {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        setPackage(pkg)
                        putExtra(Intent.EXTRA_TEXT, prompt)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(sendIntent)
                    true
                }.getOrDefault(false)
                if (sendOk) return true
            }
        }

        if (installedPkg != null) {
            if (prompt.isNotEmpty()) {
                copyPromptToClipboard(context, prompt)
            }
            val launchedMain = runCatching {
                val launchIntent = pm.getLaunchIntentForPackage(installedPkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launchIntent != null) {
                    context.startActivity(launchIntent)
                    if (prompt.isNotEmpty()) {
                        showToastSafe(context, "Запрос скопирован — вставьте в ИИ")
                    }
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (launchedMain) return true
        }

        // Web fallback via system browser: copy prompt to clipboard + open assistant HTTPS URL
        if (prompt.isNotEmpty()) {
            copyPromptToClipboard(context, prompt)
            showToastSafe(context, "Запрос скопирован — открываю ${preferred.titleRu}")
        }
        val targetUrl = buildAiWebUrl(preferred, prompt)
        return runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    fun launchWebSearch(
        context: Context,
        query: String,
        provider: SearchProvider = SearchProvider.DUCKDUCKGO
    ): Boolean {
        val url = buildWebSearchUrl(provider, query)
        return runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    private fun copyPromptToClipboard(context: Context, prompt: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("AI Prompt", prompt))
        }
    }

    private fun showToastSafe(context: Context, text: String) {
        runCatching {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}
