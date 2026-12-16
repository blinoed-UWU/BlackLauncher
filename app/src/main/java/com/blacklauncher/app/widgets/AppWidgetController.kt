package com.blacklauncher.app.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.SizeF
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

class BlackWidgetHostView(context: Context) : AppWidgetHostView(context) {

    var onWidgetLongPress: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var triggered = false

    private val longPressRunnable = Runnable {
        triggered = true
        onWidgetLongPress?.invoke()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                triggered = false
                handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    handler.removeCallbacks(longPressRunnable)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                if (triggered) {
                    triggered = false
                    return true
                }
            }
        }
        return false
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longPressRunnable)
        super.onDetachedFromWindow()
    }
}

class BlackAppWidgetHost(context: Context, hostId: Int) : AppWidgetHost(context, hostId) {
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView = BlackWidgetHostView(context)
}

class AppWidgetController(private val context: Context) {

    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context.applicationContext)
    val appWidgetHost: BlackAppWidgetHost = BlackAppWidgetHost(context.applicationContext, HOST_ID)

    fun startListening() {
        runCatching { appWidgetHost.startListening() }
    }

    fun stopListening() {
        runCatching { appWidgetHost.stopListening() }
    }

    fun getInstalledProviders(): List<AppWidgetProviderInfo> =
        runCatching {
            appWidgetManager.installedProviders.sortedBy {
                it.loadLabel(context.packageManager).lowercase()
            }
        }.getOrDefault(emptyList())

    fun findProvider(flattenedComponent: String): AppWidgetProviderInfo? {
        val target = ComponentName.unflattenFromString(flattenedComponent) ?: return null
        return getInstalledProviders().firstOrNull { it.provider == target }
    }

    fun allocateWidgetId(): Int = appWidgetHost.allocateAppWidgetId()

    fun deleteWidgetId(appWidgetId: Int) {
        if (appWidgetId >= 0) {
            runCatching { appWidgetHost.deleteAppWidgetId(appWidgetId) }
        }
    }

    fun bindIfAllowed(appWidgetId: Int, provider: ComponentName): Boolean =
        runCatching { appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider) }
            .getOrDefault(false)

    fun createBindIntent(appWidgetId: Int, provider: ComponentName): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        }

    fun startConfigureIfNeeded(
        activity: Activity,
        appWidgetId: Int,
        providerInfo: AppWidgetProviderInfo,
        requestCode: Int
    ): Boolean {
        if (providerInfo.configure == null) return false
        return runCatching {
            appWidgetHost.startAppWidgetConfigureActivityForResult(
                activity,
                appWidgetId,
                0,
                requestCode,
                null
            )
            true
        }.getOrDefault(false)
    }

    fun createHostView(
        activityContext: Context,
        appWidgetId: Int,
        widthDp: Int,
        heightDp: Int,
        onLongPress: () -> Unit
    ): BlackWidgetHostView? {
        val info = appWidgetManager.getAppWidgetInfo(appWidgetId) ?: return null
        val view = runCatching {
            appWidgetHost.createView(activityContext, appWidgetId, info) as? BlackWidgetHostView
        }.getOrNull() ?: return null
        view.setAppWidget(appWidgetId, info)
        view.onWidgetLongPress = onLongPress
        updateWidgetSize(view, widthDp, heightDp)
        return view
    }

    fun updateWidgetSize(view: AppWidgetHostView, widthDp: Int, heightDp: Int) {
        val w = widthDp.coerceAtLeast(64)
        val h = heightDp.coerceAtLeast(48)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(Bundle.EMPTY, listOf(SizeF(w.toFloat(), h.toFloat())))
            } else {
                @Suppress("DEPRECATION")
                view.updateAppWidgetSize(null, w, h, w, h)
            }
        }
    }

    companion object {
        const val HOST_ID = 1024
        const val REQ_BIND_WIDGET = 4101
        const val REQ_CONFIGURE_WIDGET = 4102
    }
}
