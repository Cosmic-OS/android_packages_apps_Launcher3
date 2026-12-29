package app.cosmic.theme

import app.cosmic.ui.clockTime
import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.data.Event
import app.cosmic.data.WeatherState
import app.cosmic.ui.IconTap
import app.cosmic.ui.Label
import app.cosmic.ui.TickBox
import app.cosmic.ui.WeatherGlyph
import app.cosmic.ui.degrees
import app.cosmic.ui.pressable
import app.cosmic.ui.range
import app.cosmic.ui.rememberNow
import app.cosmic.ui.skyName
import com.android.launcher3.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Everything a moon has to tell, once you are there: alarm, weather, calendar, to-do or music. */
@Composable
internal fun MoonContent(moon: Int) = when (moon) {
    0 -> AlarmMoon()
    1 -> WeatherMoon()
    2 -> CalendarMoon()
    3 -> TodoMoon()
    else -> MusicMoon()
}

/** What comes next, for which something with an hour goes before something that takes all day. */
internal fun List<Event>.next(): Event? = firstOrNull { !it.allDay } ?: firstOrNull()

@Composable
private fun Big(text: String) =
    Label(text, 66.sp, LocalSkin.current.palette.ink, weight = FontWeight.ExtraLight, tracking = (-0.03).em, lineHeight = 1.05.em, snug = true)

@Composable
private fun Text(text: String) = Label(text, 16.sp, LocalSkin.current.palette.ink, Modifier.padding(bottom = 10.dp), maxLines = 3, lineHeight = 1.4.em)

@Composable
private fun Go(text: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier.padding(top = 10.dp).pressable(onClick = onClick).heightIn(min = 46.dp).clip(CircleShape).background(palette.sheet)
            .border(1.dp, palette.line, CircleShape).padding(horizontal = 20.dp),
        Alignment.Center,
    ) { Label(text, 15.sp, palette.accent) }
}

@Composable
private fun AlarmMoon() {
    val env = LocalCosmic.current
    val now by rememberNow()
    val alarm = env.launcher.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }?.takeIf { it.isAfter(now) }
    if (alarm == null) {
        Text(stringResource(R.string.cosmic_moon_no_alarm))
    } else {
        Big(clockTime(alarm))
        Text(alarm.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()))
    }
    Go(stringResource(R.string.cosmic_moon_alarms)) { env.open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
}

@Composable
private fun WeatherMoon() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val now by rememberNow()
    val report = (env.weather.state.collectAsState().value as? WeatherState.Ready)?.report
    if (report == null) {
        Go(stringResource(R.string.cosmic_place_set)) { env.sheet = CosmicSheet.WeatherPlace }
        return
    }
    Big(degrees(report.temp))
    val range = report.range(now.toLocalDate())
    val high = range?.let { stringResource(R.string.cosmic_high_low, degrees(it.first), degrees(it.second)) }
    Text(listOfNotNull(stringResource(skyName(report.code)), high).joinToString(". "))
    val days = report.daily.map { LocalDate.parse(it.date) to it }.filter { it.first.isAfter(now.toLocalDate()) }.take(5)
    val low = days.minOfOrNull { it.second.min } ?: return
    val span = (days.maxOf { it.second.max } - low).coerceAtLeast(1.0)
    days.forEach { (date, day) ->
        Row(Modifier.fillMaxWidth().height(30.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Label(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), 14.sp, palette.ink, Modifier.width(38.dp))
            WeatherGlyph(day.code, true, palette.ink, Modifier.size(18.dp), weight = 1.5f)
            Box(
                Modifier.weight(1f).height(5.dp).drawBehind {
                    val from = ((day.min - low) / span).toFloat() * size.width
                    val to = ((day.max - low) / span).toFloat() * size.width
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(app.cosmic.core.rgb(0x7FB3D8), palette.accent), from, to), Offset(from, 0f),
                        Size((to - from).coerceAtLeast(size.height), size.height), CornerRadius(size.height / 2),
                    )
                },
            )
            Label(degrees(day.max), 14.sp, palette.ink, Modifier.width(34.dp), align = TextAlign.End)
        }
    }
}

@Composable
private fun CalendarMoon() {
    val env = LocalCosmic.current
    val events by env.calendar.events.collectAsState()
    val all = events
    when {
        all == null -> Go(stringResource(R.string.cosmic_calendar_allow)) {
            CosmicRequests.permission(env.launcher, Manifest.permission.READ_CALENDAR) { env.calendar.refresh() }
        }

        all.isEmpty() -> Text(stringResource(R.string.cosmic_calendar_empty))
        else -> all.take(6).forEach { Plan(it) }
    }
}

@Composable
private fun Plan(event: Event) {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val day = event.start.toLocalDate().takeIf { it.isAfter(LocalDate.now()) }?.dayOfWeek?.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    val hour = if (event.allDay) stringResource(R.string.cosmic_all_day) else clockTime(event.start)
    Row(
        Modifier.fillMaxWidth().pressable(0.98f) { env.openCalendarEvent(event.id) }.height(52.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(3.dp, 32.dp).clip(CircleShape).background(palette.accent))
        Column {
            Label(event.title.ifBlank { stringResource(R.string.cosmic_untitled) }, 16.5.sp, palette.ink)
            Label(listOfNotNull(day, hour).joinToString(" "), 13.sp, palette.muted)
        }
    }
}

@Composable
private fun TodoMoon() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val state by env.store.state.collectAsState()
    state.todos.sortedBy { it.done }.take(6).forEach { todo ->
        Row(
            Modifier.fillMaxWidth().pressable(0.98f, Role.Checkbox) { env.store.toggleTodo(todo.id) }.height(44.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            TickBox(todo.done)
            Label(todo.text, 16.5.sp, if (todo.done) palette.muted else palette.ink, struck = todo.done)
        }
    }
    if (state.todos.isEmpty()) Text(stringResource(R.string.cosmic_moon_done))
    Go(stringResource(R.string.cosmic_add_task)) { env.sheet = CosmicSheet.Tasks }
}

@Composable
private fun MusicMoon() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val allowed by env.media.hasAccess.collectAsState()
    val track = env.media.track.collectAsState().value
    if (!allowed) return Go(stringResource(R.string.cosmic_media_allow), env::openNotificationAccess)
    if (track == null) return Text(stringResource(R.string.cosmic_media_empty))
    Row(Modifier.pressable(0.98f) { env.openApp(track.packageName) }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        remember(track.art) { track.art?.asImageBitmap() }?.let {
            Image(it, null, Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
        }
        Column {
            Label(track.title, 24.sp, palette.ink)
            Label(track.artist, 16.sp, palette.muted)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 26.dp), Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        IconTap(Icons.Rounded.SkipPrevious, stringResource(R.string.cosmic_previous), palette.ink, 30.dp, 52.dp, env.media::previous)
        val play = stringResource(if (track.playing) R.string.cosmic_pause else R.string.cosmic_play)
        Box(Modifier.clip(CircleShape).background(palette.accent)) {
            IconTap(if (track.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, play, palette.onAccent, 34.dp, 64.dp, env.media::toggle)
        }
        IconTap(Icons.Rounded.SkipNext, stringResource(R.string.cosmic_next), palette.ink, 30.dp, 52.dp, env.media::next)
    }
}
