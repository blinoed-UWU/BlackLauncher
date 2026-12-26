package com.blacklauncher.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.lifecycle.lifecycleScope
import com.blacklauncher.app.R
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.ExtensionValidator
import com.blacklauncher.app.neural.LocalNeuralComposer
import com.blacklauncher.app.neural.NeuralExtension
import kotlinx.coroutines.launch

/**
 * Black Neural Studio — Create new launcher features, interactive micro-widgets,
 * custom Omnibox commands, battery/time automations, and complete theme blueprints
 * via:
 *   1. Built-in Offline AI Synthesizer (LocalNeuralComposer, <5ms, 0 Internet)
 *   2. External Neural Networks (ChatGPT, Gemini, Claude, DeepSeek) via 1-tap Schema Prompt Bridge
 *   3. Sandboxed BlackExtensionPack v1 JSON Importer (0 eval, strict URI allowlist)
 */
class NeuralStudioActivity : AppCompatActivity() {

    private lateinit var repo: LauncherRepository
    private lateinit var promptInput: EditText
    private lateinit var modulesContainer: LinearLayout
    private var lastPromptText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = LauncherRepository.get(this)

        val accent = repo.prefs.value.resolvedAccentColor

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.COLOR_OLED_BLACK)
        }

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = UiKit.dp(this@NeuralStudioActivity, 14f)
            setPadding(p, p, p, p)
        }
        topBar.addView(UiKit.buildTopBarBackButton(this) { finish() })
        topBar.addView(TextView(this).apply {
            text = "ИИ-Студия функций"
            textSize = 18.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(this).apply {
            text = "0 Internet"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(accent)
            val ph = UiKit.dp(this@NeuralStudioActivity, 9f)
            val pv = UiKit.dp(this@NeuralStudioActivity, 4f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.roundedBg(UiKit.COLOR_SURFACE, UiKit.dp(this@NeuralStudioActivity, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
        })
        root.addView(topBar)

        val contentCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiKit.dp(this@NeuralStudioActivity, 16f)
            setPadding(p, UiKit.dp(this@NeuralStudioActivity, 4f), p, UiKit.dp(this@NeuralStudioActivity, 32f))
        }

        // Card 1: AI Constructor (Offline Synthesizer + External LLM Bridge + Sandboxed JSON Import)
        val creatorCard = makeCard()
        creatorCard.addView(TextView(this).apply {
            text = "Создать новую функцию описанием"
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        })
        creatorCard.addView(TextView(this).apply {
            text = "Опиши виджет, команду поиска, авто-сценарий или тему — встроенный ИИ соберёт модуль офлайн, либо отправь точный промпт в ChatGPT / Gemini / Claude."
            textSize = 12.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(this@NeuralStudioActivity, 4f), 0, UiKit.dp(this@NeuralStudioActivity, 10f))
        })

        promptInput = EditText(this).apply {
            hint = "Например: Таймер помодоро на 30 минут с бирюзовым акцентом #38BDF8"
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 14f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.START
            val p = UiKit.dp(this@NeuralStudioActivity, 12f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(this@NeuralStudioActivity, 14f).toFloat(), UiKit.COLOR_BORDER, 1)
        }
        creatorCard.addView(promptInput)

        // Example prompt suggestion pills
        val chipScroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiKit.dp(this@NeuralStudioActivity, 8f) }
        }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "Таймер Помодоро 25 мин",
            "Счётчик воды 8 стаканов",
            "Чеклист: Код, Спорт, Чтение",
            "Команда гх для GitHub",
            "Ночной стелс после 23:00",
            "Киберпанк тема #C084FC"
        ).forEach { sample ->
            chipRow.addView(TextView(this).apply {
                text = sample
                textSize = 11.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                val ph = UiKit.dp(this@NeuralStudioActivity, 10f)
                val pv = UiKit.dp(this@NeuralStudioActivity, 6f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(this@NeuralStudioActivity, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = UiKit.dp(this@NeuralStudioActivity, 6f) }
                setOnClickListener {
                    promptInput.setText(sample)
                    promptInput.setSelection(sample.length)
                }
            })
        }
        chipScroller.addView(chipRow)
        creatorCard.addView(chipScroller)

        // Primary Action: Instant Offline Synthesizer
        creatorCard.addView(makeActionBtn("Собрать мгновенно (офлайн ИИ)", accent, UiKit.COLOR_OLED_BLACK) {
            val text = promptInput.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(this, "Введи описание функции или выбери пример выше", Toast.LENGTH_SHORT).show()
                return@makeActionBtn
            }
            lastPromptText = text
            val created = LocalNeuralComposer.synthesizeFromPrompt(text)
            repo.upsertNeuralExtension(created)
            if (created.kind == ExtensionKind.THEME_BLUEPRINT) {
                repo.applyThemeBlueprint(created)
                Toast.makeText(this, "Тема «${created.title}» создана и применена", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Модуль «${created.title}» создан и включён", Toast.LENGTH_SHORT).show()
            }
            promptInput.setText("")
        })

        // Secondary Row: External LLM Prompt Bridge + Paste JSON from Clipboard
        val bridgeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiKit.dp(this@NeuralStudioActivity, 8f) }
        }
        bridgeRow.addView(makeHalfBtn("Промпт для ИИ", UiKit.COLOR_PILL, UiKit.COLOR_TEXT_PRIMARY, false, R.drawable.ic_sparkles, accent) {
            val req = promptInput.text.toString().trim().ifEmpty {
                "Создай 2 полезных виджета и команду поиска для продуктивной работы"
            }
            val fullPrompt = ExtensionValidator.buildSystemPromptForExternalAi(req)
            copyToClipboard("BlackLauncher AI Prompt", fullPrompt)
            Toast.makeText(this, "Промпт скопирован! Отправляй в любую нейросеть", Toast.LENGTH_SHORT).show()
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, fullPrompt)
            }
            runCatching { startActivity(Intent.createChooser(send, "Отправить промпт нейросети")) }
        })
        bridgeRow.addView(makeHalfBtn("Импорт JSON", UiKit.COLOR_PILL, accent, true, R.drawable.ic_backup, accent) {
            showJsonImportDialog()
        })
        creatorCard.addView(bridgeRow)
        contentCol.addView(creatorCard)

        // Section 2: Installed Neural Extensions
        contentCol.addView(TextView(this).apply {
            text = "УСТАНОВЛЕННЫЕ ИИ-МОДУЛИ"
            textSize = 11.5f
            letterSpacing = 0.12f
            setTextColor(accent)
            setPadding(UiKit.dp(this@NeuralStudioActivity, 4f), UiKit.dp(this@NeuralStudioActivity, 14f), 0, UiKit.dp(this@NeuralStudioActivity, 8f))
        })

        modulesContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contentCol.addView(modulesContainer)

        // Sandbox safety footer
        contentCol.addView(TextView(this).apply {
            text = "Песочница BlackExtension v1: без выполнения стороннего кода, без доступа к сети, строгая валидация URL (только https/http/tel/sms/mailto)."
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            setPadding(UiKit.dp(this@NeuralStudioActivity, 4f), UiKit.dp(this@NeuralStudioActivity, 14f), UiKit.dp(this@NeuralStudioActivity, 4f), 0)
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(contentCol)
        }
        root.addView(scroll)
        setContentView(root)

        lifecycleScope.launch {
            repo.neuralExtensions.collect { list ->
                renderModulesList(list)
            }
        }
    }

    override fun finish() {
        super.finish()
        WindowAnimationController.applyActivityCloseTransition(this, repo.prefs.value.windowAnimStyle)
    }

    private fun renderModulesList(list: List<NeuralExtension>) {
        modulesContainer.removeAllViews()
        val accent = repo.prefs.value.resolvedAccentColor

        if (list.isEmpty()) {
            modulesContainer.addView(TextView(this).apply {
                text = "Пока нет модулей. Введи описание выше, чтобы создать первую функцию."
                textSize = 13.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                setPadding(UiKit.dp(this@NeuralStudioActivity, 8f), UiKit.dp(this@NeuralStudioActivity, 12f), 0, 0)
            })
            return
        }

        for (ext in list) {
            val extAccent = com.blacklauncher.app.model.LauncherPrefs.parseHexColorOrNull(ext.accentHex) ?: accent
            val card = makeCard()

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = ext.title
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            })
            textCol.addView(TextView(this).apply {
                text = "${ext.kind.titleRu} · ${ext.subtitle}"
                textSize = 12f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                setPadding(0, UiKit.dp(this@NeuralStudioActivity, 2f), 0, 0)
            })

            val sw = SwitchCompat(this).apply {
                isChecked = ext.enabled
                UiKit.styleSwitch(this, extAccent)
                setOnCheckedChangeListener { _, checked ->
                    repo.toggleNeuralExtension(ext.id, checked)
                }
            }
            topRow.addView(textCol)
            topRow.addView(sw)
            card.addView(topRow)

            // Action chips row
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = UiKit.dp(this@NeuralStudioActivity, 8f) }
            }

            fun miniBtn(label: String, fg: Int, bg: Int = UiKit.COLOR_PILL, onClick: () -> Unit) {
                actions.addView(TextView(this).apply {
                    text = label
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(fg)
                    val ph = UiKit.dp(this@NeuralStudioActivity, 10f)
                    val pv = UiKit.dp(this@NeuralStudioActivity, 6f)
                    setPadding(ph, pv, ph, pv)
                    background = UiKit.rippleRounded(bg, UiKit.dp(this@NeuralStudioActivity, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = UiKit.dp(this@NeuralStudioActivity, 6f) }
                    setOnClickListener { onClick() }
                })
            }

            when (ext.kind) {
                ExtensionKind.MICRO_WIDGET -> {
                    miniBtn(
                        if (ext.pinnedToFocus) "На Фокусе ✓" else "На Фокус",
                        if (ext.pinnedToFocus) UiKit.COLOR_OLED_BLACK else extAccent,
                        if (ext.pinnedToFocus) extAccent else UiKit.COLOR_PILL
                    ) {
                        repo.setNeuralPinnedToFocus(ext.id, !ext.pinnedToFocus)
                    }
                    miniBtn("+ На стол", UiKit.COLOR_TEXT_PRIMARY) {
                        repo.addNeuralWidgetToDesktop(ext.id, preferredPage = 1)
                        Toast.makeText(this, "Виджет «${ext.title}» добавлен на рабочий стол", Toast.LENGTH_SHORT).show()
                    }
                }
                ExtensionKind.THEME_BLUEPRINT -> {
                    miniBtn("Применить тему", UiKit.COLOR_OLED_BLACK, extAccent) {
                        repo.applyThemeBlueprint(ext)
                        Toast.makeText(this, "Профиль «${ext.title}» применён", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> Unit
            }

            miniBtn("JSON", UiKit.COLOR_TEXT_SECONDARY) {
                val exported = ExtensionValidator.toJson(listOf(ext), pretty = true)
                copyToClipboard(ext.title, exported)
                Toast.makeText(this, "JSON модуля скопирован в буфер", Toast.LENGTH_SHORT).show()
            }
            miniBtn("Удалить", UiKit.COLOR_DANGER) {
                repo.deleteNeuralExtension(ext.id)
            }

            card.addView(actions)
            modulesContainer.addView(card)
        }
    }

    private fun showJsonImportDialog() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val prefill = if (clipText.contains("{")) clipText else ""

        val edit = EditText(this).apply {
            hint = "Вставь JSON от ChatGPT / Gemini / Claude или сайта Black Launcher…"
            setText(prefill)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            minLines = 6
            maxLines = 12
            gravity = Gravity.TOP or Gravity.START
        }
        val wrap = LinearLayout(this).apply {
            val p = UiKit.dp(this@NeuralStudioActivity, 16f)
            setPadding(p, UiKit.dp(this@NeuralStudioActivity, 8f), p, 0)
            addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Импорт JSON от нейросети")
            .setView(wrap)
            .setPositiveButton("Установить") { _, _ ->
                val raw = edit.text.toString()
                ExtensionValidator.parsePackOrSingle(raw)
                    .onSuccess { list ->
                        list.forEach { repo.upsertNeuralExtension(it) }
                        Toast.makeText(this, "Установлено модулей: ${list.size}", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(this, "Ошибка проверки: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun makeCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = UiKit.dp(this@NeuralStudioActivity, 14f)
        setPadding(p, p, p, p)
        background = UiKit.roundedBg(UiKit.COLOR_SURFACE, UiKit.dp(this@NeuralStudioActivity, 16f).toFloat(), UiKit.COLOR_BORDER, UiKit.dp(this@NeuralStudioActivity, 1f))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(this@NeuralStudioActivity, 10f) }
    }

    private fun makeActionBtn(label: String, bg: Int, fg: Int, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(fg)
        val pv = UiKit.dp(this@NeuralStudioActivity, 12f)
        setPadding(UiKit.dp(this@NeuralStudioActivity, 12f), pv, UiKit.dp(this@NeuralStudioActivity, 12f), pv)
        background = UiKit.rippleRounded(bg, UiKit.dp(this@NeuralStudioActivity, 13f).toFloat())
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = UiKit.dp(this@NeuralStudioActivity, 10f) }
        setOnClickListener { onClick() }
    }

    private fun makeHalfBtn(
        label: String,
        bg: Int,
        fg: Int,
        addStartMargin: Boolean,
        iconRes: Int? = null,
        iconTint: Int = fg,
        onClick: () -> Unit
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        background = UiKit.rippleRounded(bg, UiKit.dp(this@NeuralStudioActivity, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
        layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(this@NeuralStudioActivity, 44f), 1f).apply {
            if (addStartMargin) marginStart = UiKit.dp(this@NeuralStudioActivity, 8f)
        }
        val ph = UiKit.dp(this@NeuralStudioActivity, 10f)
        setPadding(ph, 0, ph, 0)
        if (iconRes != null) {
            addView(android.widget.ImageView(this@NeuralStudioActivity).apply {
                setImageDrawable(UiKit.tintedIcon(this@NeuralStudioActivity, iconRes, 14f, iconTint))
                layoutParams = LinearLayout.LayoutParams(
                    UiKit.dp(this@NeuralStudioActivity, 14f),
                    UiKit.dp(this@NeuralStudioActivity, 14f)
                ).apply { marginEnd = UiKit.dp(this@NeuralStudioActivity, 6f) }
            })
        }
        addView(TextView(this@NeuralStudioActivity).apply {
            text = label
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            setTextColor(fg)
        })
        setOnClickListener { onClick() }
    }
}
