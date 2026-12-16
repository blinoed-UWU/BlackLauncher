package com.blacklauncher.app.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.widgets.AppWidgetController

/**
 * Handles system pin requests (Chrome PWAs, Telegram chat shortcuts, external widget pins)
 * via android.content.pm.action.CONFIRM_PIN_SHORTCUT & CONFIRM_PIN_APPWIDGET.
 */
class PinRequestActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val request = launcherApps?.getPinItemRequest(intent)
        if (request == null || !request.isValid) {
            finish()
            return
        }

        val repo = LauncherRepository.get(this)
        val accent = repo.prefs.value.accentTheme.colorInt

        when (request.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> {
                val info = request.shortcutInfo
                if (info == null) {
                    finish()
                    return
                }
                val label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: info.longLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: info.`package`
                showConfirmSheet(
                    title = "Добавить ярлык на рабочий стол?",
                    subtitle = "$label (${info.`package`})",
                    accent = accent,
                    onConfirm = {
                        if (request.accept()) {
                            repo.addPinnedShortcutToDesktop(info.`package`, info.id, label)
                            Toast.makeText(this, "Ярлык «$label» добавлен", Toast.LENGTH_SHORT).show()
                        }
                        finish()
                    }
                )
            }
            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> {
                val providerInfo = request.getAppWidgetProviderInfo(this)
                if (providerInfo == null) {
                    finish()
                    return
                }
                val widgetLabel = providerInfo.loadLabel(packageManager)?.takeIf { it.isNotBlank() }
                    ?: providerInfo.provider.shortClassName
                showConfirmSheet(
                    title = "Добавить виджет на рабочий стол?",
                    subtitle = widgetLabel,
                    accent = accent,
                    onConfirm = {
                        val controller = AppWidgetController(this)
                        val widgetId = controller.allocateWidgetId()
                        val extras = Bundle().apply {
                            putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        }
                        if (request.accept(extras)) {
                            val density = resources.displayMetrics.density
                            val spanX = ((providerInfo.minWidth / density) / 80f).toInt().coerceIn(2, repo.prefs.value.gridCols)
                            val spanY = ((providerInfo.minHeight / density) / 80f).toInt().coerceIn(1, 3)
                            repo.addWidgetItem(
                                appWidgetId = widgetId,
                                provider = providerInfo.provider.flattenToShortString(),
                                page = 1,
                                spanX = spanX,
                                spanY = spanY,
                                isFocusSlot = false
                            )
                            Toast.makeText(this, "Виджет «$widgetLabel» добавлен", Toast.LENGTH_SHORT).show()
                        } else {
                            controller.deleteWidgetId(widgetId)
                        }
                        finish()
                    }
                )
            }
            else -> finish()
        }
    }

    private fun showConfirmSheet(
        title: String,
        subtitle: String,
        accent: Int,
        onConfirm: () -> Unit
    ) {
        val sheet = OledBottomSheetDialog(this, accent)
        sheet.setOnCancelListener { finish() }

        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(this).apply {
            text = title
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        })
        box.addView(TextView(this).apply {
            text = subtitle
            textSize = 13.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(this@PinRequestActivity, 6f), 0, UiKit.dp(this@PinRequestActivity, 16f))
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancelBtn = TextView(this).apply {
            text = "Отмена"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            val p = UiKit.dp(this@PinRequestActivity, 12f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(this@PinRequestActivity, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                sheet.dismiss()
                finish()
            }
        }
        val okBtn = TextView(this).apply {
            text = "Добавить"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_OLED_BLACK)
            val p = UiKit.dp(this@PinRequestActivity, 12f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(accent, UiKit.dp(this@PinRequestActivity, 12f).toFloat(), accent, 1)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
            setOnClickListener {
                sheet.dismiss()
                onConfirm()
            }
        }
        row.addView(cancelBtn)
        row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@PinRequestActivity, 10f), 1) })
        row.addView(okBtn)
        box.addView(row)

        sheet.setSheetContent(box)
        sheet.show()
    }
}
