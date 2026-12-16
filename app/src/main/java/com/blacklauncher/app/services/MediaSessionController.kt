package com.blacklauncher.app.services

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MediaSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val packageName: String
)

/**
 * Passive, callback-driven MediaSession observer for the OLED Now-Playing Bar.
 * Uses zero polling and activates only when the user has enabled BlackNotificationListener.
 */
class MediaSessionController(private val context: Context) {

    private val _state = MutableStateFlow<MediaSnapshot?>(null)
    val state: StateFlow<MediaSnapshot?> = _state.asStateFlow()

    private val sessionManager =
        context.applicationContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val listenerComponent = ComponentName(context.applicationContext, BlackNotificationListener::class.java)

    private var activeController: MediaController? = null
    private var listening = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishFrom(activeController)
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishFrom(activeController)
        override fun onSessionDestroyed() = refreshActiveSessions()
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    fun start() {
        val mgr = sessionManager ?: return
        if (listening) return
        if (!BlackNotificationListener.isEnabled(context)) {
            _state.value = null
            return
        }
        runCatching {
            mgr.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
            listening = true
            refreshActiveSessions()
        }
    }

    fun stop() {
        val mgr = sessionManager
        if (listening && mgr != null) {
            runCatching { mgr.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            listening = false
        }
        detachController()
    }

    fun refreshActiveSessions() {
        val mgr = sessionManager
        if (mgr == null || !BlackNotificationListener.isEnabled(context)) {
            detachController()
            _state.value = null
            return
        }
        val list = runCatching { mgr.getActiveSessions(listenerComponent) }.getOrDefault(emptyList())
        bindBestController(list)
    }

    fun togglePlayPause() {
        val c = activeController ?: return
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        runCatching {
            if (playing) c.transportControls.pause() else c.transportControls.play()
        }
    }

    fun skipNext() {
        runCatching { activeController?.transportControls?.skipToNext() }
    }

    fun skipPrevious() {
        runCatching { activeController?.transportControls?.skipToPrevious() }
    }

    fun openPlayer() {
        val c = activeController ?: return
        runCatching {
            val pi = c.sessionActivity
            if (pi != null) {
                pi.send()
            } else {
                val launch = context.packageManager.getLaunchIntentForPackage(c.packageName)
                if (launch != null) {
                    launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                }
            }
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            val st = it.playbackState?.state
            st == PlaybackState.STATE_PAUSED || st == PlaybackState.STATE_BUFFERING
        }

        if (best?.sessionToken == activeController?.sessionToken) {
            publishFrom(best)
            return
        }

        detachController()
        activeController = best
        if (best != null) {
            runCatching { best.registerCallback(controllerCallback) }
            publishFrom(best)
        } else {
            _state.value = null
        }
    }

    private fun detachController() {
        activeController?.let { c ->
            runCatching { c.unregisterCallback(controllerCallback) }
        }
        activeController = null
    }

    private fun publishFrom(controller: MediaController?) {
        if (controller == null) {
            _state.value = null
            return
        }
        val meta = controller.metadata ?: run {
            _state.value = null
            return
        }
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
        if (title == null) {
            _state.value = null
            return
        }
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        _state.value = MediaSnapshot(title, artist, isPlaying, controller.packageName)
    }
}
