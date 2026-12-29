package app.cosmic.theme

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicEnv
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalCosmic
import app.cosmic.data.WeatherState
import app.cosmic.ui.Label
import app.cosmic.ui.LocalSheet
import app.cosmic.ui.PictureSource
import app.cosmic.ui.SheetField
import app.cosmic.ui.SheetHeading
import app.cosmic.ui.SheetNote
import app.cosmic.ui.SheetRow
import app.cosmic.ui.clockTime
import app.cosmic.ui.degrees
import app.cosmic.ui.loadPicture
import app.cosmic.ui.pressable
import app.cosmic.ui.rememberNow
import app.cosmic.ui.skyName
import com.android.launcher3.R
import java.time.LocalDateTime
import kotlinx.serialization.Serializable

/** What the ice on Europa hides, and what was written or chosen for it. */
@Serializable
data class UnderIce(val kind: String = CALENDAR, val note: String = "", val photo: String? = null) {
    companion object {
        const val CALENDAR = "calendar"
        const val QUOTE = "quote"
        const val TASKS = "tasks"
        const val NOTE = "note"
        const val PHOTO = "photo"
        const val MUSIC = "music"
        const val FORECAST = "forecast"
        const val SURPRISE = "surprise"

        internal val kinds = listOf(
            CALENDAR to R.string.cosmic_ice_kind_calendar, QUOTE to R.string.cosmic_ice_kind_quote, TASKS to R.string.cosmic_ice_kind_tasks,
            NOTE to R.string.cosmic_ice_kind_note, PHOTO to R.string.cosmic_ice_kind_photo, MUSIC to R.string.cosmic_ice_kind_music,
            FORECAST to R.string.cosmic_ice_kind_forecast, SURPRISE to R.string.cosmic_ice_kind_surprise,
        )
    }
}

/** One thing under the ice: what shows through while it is frozen, and what is there once it has melted. */
internal class Secret(
    /** Through the ice: a small word, what matters and a last detail. */
    val hint: String?,
    val short: String,
    val detail: String? = null,
    val title: String? = null,
    val text: String? = null,
    val lines: List<Pair<String, String>> = emptyList(),
    val photo: ImageBitmap? = null,
    /** Whether there is anything to see, rather than a way to get something. */
    val isReady: Boolean = true,
    val tap: (() -> Unit)? = null,
)

/** [turn] counts how often the ice was melted: some things are different each time. */
@Composable
internal fun secret(env: CosmicEnv, turn: Int): Secret {
    val state by env.store.state.collectAsState()
    val ice = state.ice
    if (ice.kind != UnderIce.SURPRISE) return secretOf(ice.kind, env, turn)
    val events by env.calendar.events.collectAsState()
    val track by env.media.track.collectAsState()
    val weather by env.weather.state.collectAsState()
    val there = buildList {
        add(UnderIce.QUOTE)
        if (!events.isNullOrEmpty()) add(UnderIce.CALENDAR)
        if (ice.note.isNotBlank()) add(UnderIce.NOTE)
        if (state.todos.any { !it.done }) add(UnderIce.TASKS)
        if (ice.photo != null) add(UnderIce.PHOTO)
        if (weather is WeatherState.Ready) add(UnderIce.FORECAST)
        if (track != null) add(UnderIce.MUSIC)
    }
    val found = secretOf(there[turn % there.size], env, turn)
    return Secret(
        null, stringResource(R.string.cosmic_ice_frozen), title = found.title, text = found.text, lines = found.lines, photo = found.photo, tap = found.tap,
    )
}

@Composable
private fun secretOf(kind: String, env: CosmicEnv, turn: Int): Secret {
    val state by env.store.state.collectAsState()
    val choose = { env.sheet = CosmicSheet.Customise(CosmicSheet.Customise.PARTS) }
    return when (kind) {
        UnderIce.QUOTE -> {
            val now by rememberNow()
            val quotes = stringArrayResource(R.array.cosmic_ice_quotes)
            val (words, who) = quotes[(now.dayOfYear + turn) % quotes.size].split('|')
            Secret(null, stringResource(R.string.cosmic_ice_thought), text = words, title = who)
        }

        UnderIce.NOTE -> if (state.ice.note.isBlank()) {
            Secret(null, stringResource(R.string.cosmic_ice_write), isReady = false, tap = choose)
        } else {
            // Nothing gives away that it is a note.
            Secret(null, stringResource(R.string.cosmic_ice_frozen), text = state.ice.note)
        }

        UnderIce.PHOTO -> {
            val name = state.ice.photo
            val context = LocalContext.current
            val photo by produceState<ImageBitmap?>(null, name) {
                value = name?.let { loadPicture(context, PictureSource.Stored(it), PHOTO_SIZE, PHOTO_SIZE)?.bitmap?.asImageBitmap() }
            }
            if (name == null) {
                Secret(null, stringResource(R.string.cosmic_ice_choose_photo), isReady = false, tap = choose)
            } else {
                Secret(null, stringResource(R.string.cosmic_ice_frozen), photo = photo)
            }
        }

        UnderIce.TASKS -> {
            val open = state.todos.filter { !it.done }
            val tasks = { env.sheet = CosmicSheet.Tasks }
            if (open.isEmpty()) {
                Secret(null, stringResource(R.string.cosmic_ice_no_tasks), isReady = false, tap = tasks)
            } else {
                Secret(
                    stringResource(R.string.cosmic_next_up), open.first().text, title = stringResource(R.string.cosmic_ice_to_do),
                    lines = open.take(4).map { "\u2013" to it.text }, tap = tasks,
                )
            }
        }

        UnderIce.MUSIC -> {
            val allowed by env.media.hasAccess.collectAsState()
            val track by env.media.track.collectAsState()
            val now = track
            when {
                !allowed -> Secret(null, stringResource(R.string.cosmic_media_allow), isReady = false, tap = env::openNotificationAccess)
                now == null -> Secret(null, stringResource(R.string.cosmic_ice_silence), isReady = false)
                else -> Secret(
                    stringResource(if (now.playing) R.string.cosmic_ice_playing else R.string.cosmic_ice_paused), now.title, now.artist,
                    title = now.artist.ifBlank { null }, text = now.title, photo = remember(now.art) { now.art?.asImageBitmap() }, tap = env.media::toggle,
                )
            }
        }

        UnderIce.FORECAST -> {
            val weather by env.weather.state.collectAsState()
            val place = { env.sheet = CosmicSheet.WeatherPlace }
            val report = (weather as? WeatherState.Ready)?.report
            if (report == null) {
                Secret(null, stringResource(R.string.cosmic_place_set), isReady = false, tap = place)
            } else {
                val now by rememberNow()
                val hours = report.hourly.map { LocalDateTime.parse(it.time) to it }.filter { it.first.isAfter(now) }
                Secret(
                    null, degrees(report.temp), stringResource(skyName(report.code)), title = stringResource(R.string.cosmic_ice_hours),
                    lines = hours.filterIndexed { i, _ -> i % 2 == 0 }.take(4).map { (time, slot) ->
                        clockTime(time) to "${degrees(slot.temp)} ${stringResource(skyName(slot.code)).lowercase()}"
                    },
                )
            }
        }

        else -> {
            val events by env.calendar.events.collectAsState()
            val found = events
            val next = found?.next()
            when {
                found == null -> Secret(
                    null, stringResource(R.string.cosmic_ice_calendar), isReady = false, title = stringResource(R.string.cosmic_under_ice),
                    text = stringResource(R.string.cosmic_calendar_allow),
                    tap = { CosmicRequests.permission(env.launcher, Manifest.permission.READ_CALENDAR) { env.calendar.refresh() } },
                )
                next == null -> Secret(
                    null, stringResource(R.string.cosmic_moon_free), title = stringResource(R.string.cosmic_under_ice), text = stringResource(R.string.cosmic_calendar_empty),
                )
                else -> Secret(
                    stringResource(R.string.cosmic_next_up), next.title.ifBlank { stringResource(R.string.cosmic_untitled) }, hourOf(next),
                    title = stringResource(R.string.cosmic_under_ice),
                    lines = found.take(4).map { hourOf(it) to it.title.ifBlank { stringResource(R.string.cosmic_untitled) } },
                )
            }
        }
    }
}

/** As wide as the hole gets, on a dense screen. */
private const val PHOTO_SIZE = 900

/** Chooses what is hidden, in Customise. */
@Composable
fun UnderIceChoice() {
    val env = LocalCosmic.current
    val colors = LocalSheet.current
    val state by env.store.state.collectAsState()
    val ice = state.ice
    fun change(block: (UnderIce) -> UnderIce) = env.store.update { it.copy(ice = block(it.ice)) }
    fun choosePhoto() = CosmicRequests.image(env.launcher, "ice", PHOTO_SIZE, PHOTO_SIZE) { name ->
        if (name != null) change { it.copy(kind = UnderIce.PHOTO, photo = name) }
    }

    SheetHeading(stringResource(R.string.cosmic_under_ice))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        UnderIce.kinds.forEach { (kind, name) ->
            val on = kind == ice.kind
            Box(
                Modifier.pressable(0.95f, Role.RadioButton) {
                    if (kind == UnderIce.PHOTO && ice.photo == null) choosePhoto() else change { it.copy(kind = kind) }
                }.height(44.dp).clip(CircleShape).background(if (on) colors.accent else colors.raised).padding(horizontal = 17.dp).semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) { Label(stringResource(name), 15.sp, if (on) colors.onAccent else colors.ink, tracking = 0.sp) }
        }
    }
    if (ice.kind == UnderIce.SURPRISE) SheetNote(stringResource(R.string.cosmic_ice_surprise_note))
    if (ice.kind == UnderIce.NOTE || ice.kind == UnderIce.SURPRISE) {
        SheetField(
            ice.note, { text -> change { it.copy(note = text.take(MOST_WORDS)) } }, stringResource(R.string.cosmic_ice_note_hint), singleLine = false, autoFocus = false,
        )
    }
    if (ice.kind == UnderIce.PHOTO || ice.kind == UnderIce.SURPRISE) {
        SheetRow(stringResource(if (ice.photo == null) R.string.cosmic_ice_photo_choose else R.string.cosmic_ice_photo_other)) { choosePhoto() }
    }
}

/** More than this would not fit into the hole. */
private const val MOST_WORDS = 140
