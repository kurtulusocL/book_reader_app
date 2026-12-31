package com.kurtulusocl.bookreader.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import android.view.KeyEvent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import androidx.core.content.ContextCompat
import com.kurtulusocl.bookreader.BookReaderApplication
import com.kurtulusocl.bookreader.MainActivity
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.PlaybackStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import com.kurtulusocl.bookreader.speech.PlaybackState as ReaderPlaybackState

/**
 * Keeps the book playing when the screen is off or the app is in the background, and shows the
 * notification with play, pause, previous page, next page and stop. The same controls work from the
 * lock screen and from headset buttons through the media session.
 *
 * The reading itself is done by the app-wide [PlaybackController]; this service only mirrors its
 * state and passes the user's commands on.
 */
class PlaybackService : Service() {

    private lateinit var playback: PlaybackController
    private lateinit var session: MediaSession
    private lateinit var notificationManager: NotificationManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private var settingsJob: Job? = null
    private val settings: AppSettings by lazy { (application as BookReaderApplication).container.appSettings }
    private val buttonLog by lazy { HeadsetButtonLog.create(this) }
    private var inForeground = false
    private var wasPlaying = false
    private val silentAudio by lazy {
        SilentAudioPlayer(
            sampleRateHz = resources.getInteger(R.integer.silent_audio_sample_rate_hz),
            loopMs = resources.getInteger(R.integer.silent_audio_loop_ms),
        )
    }
    private var lastRendered: RenderKey? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val channelId by lazy { getString(R.string.playback_channel_id) }
    private val notificationId by lazy { resources.getInteger(R.integer.playback_notification_id) }

    /** The parts of the state that show in the notification; the highlighted sentence does not. */
    private data class RenderKey(
        val bookId: String?,
        val pageIndex: Int,
        val playing: Boolean,
        val speechRate: Float,
    )

    /** A headset button: one press plays or pauses, two go to the next sentence, three to the previous one. */
    private val headsetButton by lazy {
        HeadsetButtonDetector(
            scope = scope,
            windowMs = { settings.headsetPressWindowMs.value.toLong() },
            onSinglePress = { buttonLog.write { "press group: single" }; togglePlayback() },
            onDoublePress = { buttonLog.write { "press group: double" }; playback.nextSentence() },
            onTriplePress = { buttonLog.write { "press group: triple" }; playback.previousSentence() },
        )
    }

    private val transportCallback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val event = IntentCompat.getParcelableExtra(mediaButtonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            return if (event != null && handleKeyEvent(event)) true else super.onMediaButtonEvent(mediaButtonIntent)
        }

        // Many phones pass a headset's button to the session as a ready-made command instead of a key event. The
        // headset picks "play" or "pause" by what it believes is going on, so both count as a press of its one button.
        override fun onPlay() {
            buttonLog.write { "session command: play" }
            onHeadsetPress()
        }

        override fun onPause() {
            buttonLog.write { "session command: pause" }
            onHeadsetPress()
        }

        override fun onStop() {
            buttonLog.write { "session command: stop" }
            playback.stop()
        }

        override fun onSkipToNext() {
            buttonLog.write { "session command: next" }
            playback.nextSentence()
        }

        override fun onSkipToPrevious() {
            buttonLog.write { "session command: previous" }
            playback.previousSentence()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Carries out a button of a headset; false if it is not one the app uses. */
    private fun handleKeyEvent(event: KeyEvent): Boolean {
        buttonLog.key("key event", event)
        // Holding a button repeats its key down event; only the first one is a press.
        val pressed = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        when (event.keyCode) {
            in HEADSET_BUTTON_KEYS -> if (pressed) onHeadsetPress()
            KeyEvent.KEYCODE_MEDIA_NEXT -> if (pressed) playback.nextSentence()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> if (pressed) playback.previousSentence()
            KeyEvent.KEYCODE_MEDIA_STOP -> if (pressed) playback.stop()
            else -> return false
        }
        return true
    }

    private fun mediaButtonReceiverIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            this,
            0,
            Intent(Intent.ACTION_MEDIA_BUTTON).setClass(this, MediaButtonReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

    private fun togglePlayback() {
        if (playback.state.value.status == PlaybackStatus.PLAYING) playback.pause() else playback.play()
    }

    /**
     * A press of the headset's one button. It is counted as a single, double or triple press; if the user turned the
     * headset buttons off in the settings, it simply plays or pauses at once.
     */
    private fun onHeadsetPress() {
        if (settings.headsetButtonsEnabled.value) headsetButton.onPress() else togglePlayback()
    }

    // Before Android 12 a media session only receives headset buttons and lock screen controls when it asks for them
    // with these flags; later versions ignore them.
    @Suppress("DEPRECATION")
    override fun onCreate() {
        super.onCreate()
        running = true
        playback = (application as BookReaderApplication).container.playback
        notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                channelId,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, getString(R.string.wake_lock_tag))
            .apply { setReferenceCounted(false) }
        session = MediaSession(this, SESSION_TAG).apply {
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(transportCallback)
            setMediaButtonReceiver(mediaButtonReceiverIntent())
            isActive = true
        }
        buttonLog.write {
            "service ready: headset buttons=${settings.headsetButtonsEnabled.value}, window=${settings.headsetPressWindowMs.value} ms"
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A service started with startForegroundService must show its notification at once.
        if (intent?.action == ACTION_START) {
            enterForeground(buildNotification(playback.state.value))
        }
        when (intent?.action) {
            ACTION_MEDIA_BUTTON ->
                intent?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) }?.let(::handleKeyEvent)
            ACTION_PLAY -> playback.play()
            ACTION_PAUSE -> playback.pause()
            ACTION_STOP -> playback.stop()
            ACTION_NEXT -> playback.nextSentence()
            ACTION_PREVIOUS -> playback.previousSentence()
        }
        if (collectJob == null) {
            collectJob = scope.launch { playback.state.collect { render(it) } }
        }
        if (settingsJob == null) {
            // Turning the headset buttons on or off takes effect at once, not at the next sentence.
            settingsJob = scope.launch { settings.headsetButtonsEnabled.drop(1).collect { render(playback.state.value) } }
        }
        return START_NOT_STICKY
    }

    /** The user swiped the app away: a paused book ends its session, a playing one keeps going. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (playback.state.value.status != PlaybackStatus.PLAYING) playback.stop()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        silentAudio.stop()
        releaseWakeLock()
        playback.pause()
        scope.cancel()
        // Let go of the headset buttons completely: the other player of the user gets them back, and a press
        // while this app is closed does not wake it up.
        session.setMediaButtonReceiver(null)
        session.isActive = false
        session.release()
        super.onDestroy()
    }

    private fun render(state: ReaderPlaybackState) {
        if (!state.sessionActive) {
            shutDown()
            return
        }
        val playing = state.status == PlaybackStatus.PLAYING
        // The system hands the headset buttons to the app that played sound last (see SilentAudioPlayer). Every time
        // reading starts, this app takes them again, whatever another app has done in the meantime.
        // With the headset buttons turned off in the settings the app does not take them.
        if (!settings.headsetButtonsEnabled.value) {
            silentAudio.stop()
        } else if (playing && !wasPlaying) {
            silentAudio.restart()
        } else {
            silentAudio.start()
        }
        wasPlaying = playing
        if (playing) holdWakeLock() else releaseWakeLock()
        val key = RenderKey(state.bookId, state.pageIndex, playing, state.speechRate)
        if (key == lastRendered) return
        lastRendered = key

        updateSession(state, playing)
        val notification = buildNotification(state)
        if (playing) {
            enterForeground(notification)
        } else {
            leaveForeground()
            notificationManager.notify(notificationId, notification)
        }
    }

    private fun updateSession(state: ReaderPlaybackState, playing: Boolean) {
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, state.bookName)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, pageLabel(state))
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(TRANSPORT_ACTIONS)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (playing) state.speechRate else 0f,
                )
                .build(),
        )
    }

    private fun buildNotification(state: ReaderPlaybackState): Notification {
        val playing = state.status == PlaybackStatus.PLAYING
        return Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(state.bookName)
            .setContentText(pageLabel(state))
            .setContentIntent(openAppIntent())
            .setDeleteIntent(commandIntent(ACTION_STOP))
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(R.drawable.ic_skip_previous, R.string.action_previous_sentence, ACTION_PREVIOUS))
            .addAction(
                if (playing) {
                    action(R.drawable.ic_pause, R.string.action_pause, ACTION_PAUSE)
                } else {
                    action(R.drawable.ic_play, R.string.action_play, ACTION_PLAY)
                },
            )
            .addAction(action(R.drawable.ic_skip_next, R.string.action_next_sentence, ACTION_NEXT))
            .addAction(action(R.drawable.ic_stop, R.string.action_stop, ACTION_STOP))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            .build()
    }

    private fun action(@DrawableRes icon: Int, @StringRes title: Int, action: String): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(this, icon), getString(title), commandIntent(action))
            .build()

    private fun commandIntent(action: String): PendingIntent =
        PendingIntent.getService(
            this,
            action.hashCode(),
            Intent(this, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun pageLabel(state: ReaderPlaybackState): String =
        getString(R.string.page_label, state.pageIndex + 1, state.pageCount)

    private fun enterForeground(notification: Notification) {
        try {
            ServiceCompat.startForeground(
                this,
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
            inForeground = true
        } catch (error: IllegalStateException) {
            // Android 12 and later refuse to start a foreground service from the background (for
            // example a headset button pressed while the service is idle). The notification is still
            // shown, and the book keeps playing as long as the system lets the app run.
            notificationManager.notify(notificationId, notification)
        }
    }

    /** A paused book keeps its notification (so it can be resumed) but no longer needs to run in the foreground. */
    private fun leaveForeground() {
        if (!inForeground) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        inForeground = false
    }

    /**
     * Keeps the processor awake while reading aloud (some phones put it to sleep with the screen off and cut
     * the speech). Called with every new sentence, so the time limit only matters if reading silently stalls.
     */
    private fun holdWakeLock() {
        val minutes = resources.getInteger(R.integer.wake_lock_timeout_minutes).toLong()
        wakeLock?.acquire(TimeUnit.MINUTES.toMillis(minutes))
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    private fun shutDown() {
        silentAudio.stop()
        wasPlaying = false
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        inForeground = false
        notificationManager.cancel(notificationId)
        stopSelf()
    }

    companion object {
        @Volatile
        private var running = false

        private const val SESSION_TAG = "BookReaderPlayback"
        private const val ACTION_START = "com.kurtulusocl.bookreader.action.START"
        private const val ACTION_PLAY = "com.kurtulusocl.bookreader.action.PLAY"
        private const val ACTION_PAUSE = "com.kurtulusocl.bookreader.action.PAUSE"
        private const val ACTION_STOP = "com.kurtulusocl.bookreader.action.STOP"
        private const val ACTION_NEXT = "com.kurtulusocl.bookreader.action.NEXT"
        private const val ACTION_PREVIOUS = "com.kurtulusocl.bookreader.action.PREVIOUS"
        private const val ACTION_MEDIA_BUTTON = "com.kurtulusocl.bookreader.action.MEDIA_BUTTON"

        /**
         * The keys a headset sends for its one button. Many Bluetooth headsets send "play" or "pause" by what they
         * believe is going on instead of "play/pause", so all of them count as a press of the same button.
         */
        private val HEADSET_BUTTON_KEYS = setOf(
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
        )

        private const val TRANSPORT_ACTIONS = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS

        /** Passes a headset button the system broadcast to the app on to the running service. */
        fun forwardMediaButton(context: Context, buttonIntent: Intent) {
            HeadsetButtonLog.create(context).key(
                if (running) "broadcast" else "broadcast ignored, no reading going on",
                IntentCompat.getParcelableExtra(buttonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java),
            )
            // With no reading going on the button is not for this app; it must not wake it up.
            if (!running) return
            val command = Intent(context, PlaybackService::class.java)
                .setAction(ACTION_MEDIA_BUTTON)
                .putExtras(buttonIntent)
            try {
                context.startService(command)
            } catch (error: IllegalStateException) {
                // The app is not allowed to start a service from the background; with no reading going on there is nothing to control.
            }
        }

        /** Starts the service (and its notification); call it right after playback has started. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, PlaybackService::class.java).setAction(ACTION_START),
            )
        }
    }
}
