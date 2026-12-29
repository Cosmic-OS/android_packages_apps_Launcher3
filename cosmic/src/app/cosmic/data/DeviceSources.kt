package app.cosmic.data

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.android.launcher3.notification.NotificationListener
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class Event(
    val id: Long,
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean,
)

/** Events from now until the end of tomorrow. Null means the calendar permission is missing. */
class CalendarRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observing = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    private val _events = MutableStateFlow<List<Event>?>(null)
    val events: StateFlow<List<Event>?> = _events.asStateFlow()

    /** From the start of today until the end of the fourth day after it. */
    private val _days = MutableStateFlow<List<Event>?>(null)
    val days: StateFlow<List<Event>?> = _days.asStateFlow()

    fun hasAccess() =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun refresh() {
        if (!hasAccess()) {
            _events.value = null
            _days.value = null
            return
        }
        if (!observing) {
            observing = true
            context.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
        }
        scope.launch {
            val days = runCatching { query() }.getOrDefault(emptyList())
            _days.value = days
            val now = LocalDateTime.now()
            val until = LocalDate.now().plusDays(2).atStartOfDay()
            _events.value = days.filter { it.end.isAfter(now) && it.start.isBefore(until) }.take(12)
        }
    }

    fun close() {
        if (observing) context.contentResolver.unregisterContentObserver(observer)
        observing = false
    }

    private fun query(): List<Event> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = today.plusDays(5).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, until)
        }.build()
        val columns = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        return buildList {
            context.contentResolver.query(
                uri,
                columns,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext() && size < 60) {
                    val allDay = cursor.getInt(4) == 1
                    // All-day events are stored as UTC midnights.
                    val eventZone = if (allDay) ZoneOffset.UTC else zone
                    add(
                        Event(
                            id = cursor.getLong(0),
                            title = cursor.getString(1).orEmpty(),
                            start = LocalDateTime.ofInstant(Instant.ofEpochMilli(cursor.getLong(2)), eventZone),
                            end = LocalDateTime.ofInstant(Instant.ofEpochMilli(cursor.getLong(3)), eventZone),
                            allDay = allDay,
                        ),
                    )
                }
            }
        }
    }
}

data class Track(val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val packageName: String)

/** What is playing, through the launcher's notification access. */
class NowPlayingRepository(private val context: Context) {

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, NotificationListener::class.java)
    private var controller: MediaController? = null
    private var registered = false

    private val _track = MutableStateFlow<Track?>(null)
    val track: StateFlow<Track?> = _track.asStateFlow()

    private val _hasAccess = MutableStateFlow(false)
    val hasAccess: StateFlow<Boolean> = _hasAccess.asStateFlow()

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    fun refresh() {
        try {
            if (!registered) {
                manager.addOnActiveSessionsChangedListener(sessionsChanged, listener)
                registered = true
            }
            follow(manager.getActiveSessions(listener))
            _hasAccess.value = true
        } catch (_: SecurityException) {
            // Notification access has not been granted, or was taken away.
            registered = false
            _hasAccess.value = false
            follow(emptyList())
        }
    }

    private fun follow(sessions: List<MediaController>) {
        val next = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.metadata != null }
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = next
            next?.registerCallback(callback, Handler(Looper.getMainLooper()))
        }
        publish()
    }

    private fun publish() {
        val active = controller
        val metadata = active?.metadata
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        _track.value = if (active == null || title.isNullOrBlank()) {
            null
        } else {
            Track(
                title = title,
                artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART),
                playing = active.playbackState?.state == PlaybackState.STATE_PLAYING,
                packageName = active.packageName,
            )
        }
    }

    fun toggle() {
        val controls = controller?.transportControls ?: return
        if (track.value?.playing == true) controls.pause() else controls.play()
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    fun close() {
        controller?.unregisterCallback(callback)
        controller = null
        if (registered) manager.removeOnActiveSessionsChangedListener(sessionsChanged)
        registered = false
    }
}
