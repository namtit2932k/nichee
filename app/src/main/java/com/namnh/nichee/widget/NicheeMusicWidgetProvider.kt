package com.namnh.nichee.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.namnh.nichee.R
import com.namnh.nichee.app.MainActivity
import com.namnh.nichee.playback.PlaybackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Pure RemoteViews Home Screen Widget:
 * - Reads lightweight snapshot from [WidgetStateStore] and NEVER starts or keeps [PlaybackService]
 *   running when playback is idle.
 * - Downsamples embedded cover art to <=144x144px off-thread to stay safely below the 1 MB binder limit.
 * - Connects a short-lived MediaController only when the user explicitly taps Play/Pause, Next, or Prev.
 */
class NicheeMusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                val snapshot = WidgetStateStore.load(appContext)
                renderWidgetsSafely(appContext, appWidgetManager, appWidgetIds, snapshot)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    companion object {
        private const val TAG = "NicheeMusicWidget"
        private const val RESTART_THRESHOLD_MS = 3_000L
        private const val TRANSPORT_TIMEOUT_MS = 8_000L

        const val ACTION_PLAY_PAUSE = "com.namnh.nichee.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.namnh.nichee.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.namnh.nichee.widget.ACTION_PREV"

        @OptIn(ExperimentalCoroutinesApi::class)
        private val widgetRenderDispatcher = Dispatchers.IO.limitedParallelism(1)
        private val widgetScope = CoroutineScope(SupervisorJob() + widgetRenderDispatcher)
        private val transportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var activeRenderJob: Job? = null

        internal fun dispatchTransportAsync(
            context: Context,
            action: String,
            pendingResult: BroadcastReceiver.PendingResult,
        ) {
            val appContext = context.applicationContext
            transportScope.launch {
                try {
                    withTimeout(TRANSPORT_TIMEOUT_MS) {
                        dispatchTransportCommand(appContext, action)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Widget transport action $action failed or timed out", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }

        private suspend fun dispatchTransportCommand(context: Context, action: String) {
            var controller: MediaController? = null
            try {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val activeController = withContext(Dispatchers.Main) {
                    MediaController.Builder(context, token).buildAsync().await()
                }
                controller = activeController
                withContext(Dispatchers.Main) {
                    val c = activeController
                    when (action) {
                        ACTION_PLAY_PAUSE -> {
                            if (c.isPlaying) {
                                c.pause()
                            } else if (c.mediaItemCount > 0) {
                                if (c.playbackState == Player.STATE_IDLE) {
                                    c.prepare()
                                }
                                c.play()
                            } else {
                                c.sendCustomCommand(
                                    SessionCommand(PlaybackService.COMMAND_WIDGET_RESUME_LAST, Bundle.EMPTY),
                                    Bundle.EMPTY,
                                ).await()
                            }
                        }

                        ACTION_NEXT -> {
                            if (c.mediaItemCount > 0 && c.hasNextMediaItem()) {
                                c.seekToNextMediaItem()
                            } else if (c.mediaItemCount == 0) {
                                c.sendCustomCommand(
                                    SessionCommand(PlaybackService.COMMAND_WIDGET_RESUME_LAST, Bundle.EMPTY),
                                    Bundle.EMPTY,
                                ).await()
                            }
                        }

                        ACTION_PREV -> {
                            if (c.mediaItemCount > 0) {
                                if (c.currentPosition > RESTART_THRESHOLD_MS) {
                                    c.seekTo(0L)
                                } else if (c.hasPreviousMediaItem()) {
                                    c.seekToPreviousMediaItem()
                                } else {
                                    c.seekTo(0L)
                                }
                            } else {
                                c.sendCustomCommand(
                                    SessionCommand(PlaybackService.COMMAND_WIDGET_RESUME_LAST, Bundle.EMPTY),
                                    Bundle.EMPTY,
                                ).await()
                            }
                        }
                    }
                }
            } finally {
                controller?.let { active ->
                    withContext(NonCancellable + Dispatchers.Main) {
                        active.release()
                    }
                }
            }
        }

        fun updateFromPlayback(
            context: Context,
            title: String,
            artist: String,
            contentUri: String,
            isPlaying: Boolean,
        ) {
            val appContext = context.applicationContext
            val snapshot = WidgetPlaybackSnapshot(
                title = title,
                artist = artist,
                contentUri = contentUri,
                isPlaying = isPlaying,
            )
            // Serialize & conflate rapid track-skip updates off Main so slower artwork decodes
            // can never overwrite a newer track on the home widget.
            activeRenderJob?.cancel()
            activeRenderJob = widgetScope.launch {
                try {
                    WidgetStateStore.save(appContext, snapshot)
                    val manager = AppWidgetManager.getInstance(appContext)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(appContext, NicheeMusicWidgetProvider::class.java),
                    )
                    if (ids.isEmpty()) return@launch
                    renderWidgetsSafely(appContext, manager, ids, snapshot)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Widget playback update failed", e)
                }
            }
        }

        private fun renderWidgetsSafely(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            snapshot: WidgetPlaybackSnapshot,
        ) {
            try {
                renderWidgets(context, manager, appWidgetIds, snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Widget render failed", e)
            }
        }

        private fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            snapshot: WidgetPlaybackSnapshot,
        ) {
            val bitmap = if (snapshot.contentUri.isNotBlank()) {
                WidgetArtworkLoader.loadRoundedThumbnail(context, snapshot.contentUri)
            } else {
                null
            }
            val views = RemoteViews(context.packageName, R.layout.widget_nichee_player)
            val displayTitle = snapshot.title.ifBlank { context.getString(R.string.widget_idle_title) }
            val displayArtist = if (snapshot.hasTrack) {
                snapshot.artist.ifBlank { context.getString(R.string.unknown_artist) }
            } else {
                context.getString(R.string.widget_idle_subtitle)
            }

            views.setTextViewText(R.id.widget_title, displayTitle)
            views.setTextViewText(R.id.widget_artist, displayArtist)
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, bitmap)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_widget_music_note)
            }
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setContentDescription(
                R.id.widget_btn_play_pause,
                context.getString(if (snapshot.isPlaying) R.string.player_pause else R.string.player_play),
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, snapshot.hasTrack)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                REQ_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_artwork, openPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_text_container, openPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_btn_prev, actionPendingIntent(context, ACTION_PREV, REQ_PREV))
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE),
            )
            views.setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, ACTION_NEXT, REQ_NEXT))

            manager.updateAppWidget(appWidgetIds, views)
        }

        private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, NicheeWidgetActionReceiver::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private const val REQ_OPEN_APP = 1001
        private const val REQ_PREV = 1002
        private const val REQ_PLAY_PAUSE = 1003
        private const val REQ_NEXT = 1004
    }
}

/**
 * Non-exported broadcast receiver dedicated to home widget transport buttons (`S-01`).
 * App-created PendingIntents still deliver here while blocking forged intents from third-party apps.
 */
class NicheeWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (
            action == NicheeMusicWidgetProvider.ACTION_PLAY_PAUSE ||
            action == NicheeMusicWidgetProvider.ACTION_NEXT ||
            action == NicheeMusicWidgetProvider.ACTION_PREV
        ) {
            NicheeMusicWidgetProvider.dispatchTransportAsync(context, action, goAsync())
        }
    }
}
