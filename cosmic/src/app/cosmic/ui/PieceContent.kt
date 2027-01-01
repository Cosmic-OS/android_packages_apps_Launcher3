package app.cosmic.ui

import app.cosmic.glass.GlassKind
import app.cosmic.glass.glass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import android.Manifest
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.data.Event
import app.cosmic.data.Track
import app.cosmic.data.WeatherState
import app.cosmic.home.PieceKind
import com.android.launcher3.R
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.foundation.interaction.MutableInteractionSource

/** One built-in widget, filling the space it has on the page. */
@Composable
fun Piece(kind: PieceKind) {
    val skin = LocalSkin.current
    val shadow = if (!skin.theme.plain && skin.overPicture && skin.palette.dark) PictureShadow else null
    CompositionLocalProvider(LocalTextShadow provides shadow) {
        Box(Modifier.fillMaxSize().padding(5.dp)) {
            when (kind) {
                PieceKind.CLOCK -> Clock()
                PieceKind.WEATHER -> WeatherPiece()
                PieceKind.TASKS -> TasksPiece()
                PieceKind.AGENDA -> AgendaPiece()
                PieceKind.MUSIC -> MusicPiece()
                PieceKind.NOTES -> NotesPiece()
                PieceKind.SEARCH -> SearchBar()
            }
        }
    }
}

@Composable
private fun Clock() {
    val skin = LocalSkin.current
    if (skin.theme.plain) {
        // Straight on an unknown wallpaper, bare text might not be readable.
        Box(Modifier.fillMaxSize().then(cardModifier()).padding(12.dp)) { skin.theme.Clock() }
    } else {
        skin.theme.Clock()
    }
}

/** The active theme's card: fill, hairline and corners. */
@Composable
private fun cardModifier(): Modifier {
    val skin = LocalSkin.current
    if (skin.theme.cardOpen) {
        val line = skin.palette.ink.copy(alpha = 0.5f)
        return Modifier.drawBehind { drawLine(line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
    }
    val shape = RoundedCornerShape(skin.theme.cardCorner)
    val fill = if (skin.theme.plain) {
        skin.palette.sheet.copy(alpha = 0.92f)
    } else {
        skin.theme.cardFill(skin.palette).let { it.copy(alpha = (it.alpha * skin.look.cardStrength).coerceIn(0f, 1f)) }
    }
    return Modifier.glass(skin.theme.cardCorner, skin.palette.sheet, thickness = skin.look.glass, plain = fill).clip(shape)
}

private val CardPadding = PaddingValues(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)

/**
 * A card with a heading when there is height for one. [content] gets the space that is left, so it
 * can decide how much to show: pieces never scroll, because vertical swipes belong to the launcher.
 */
@Composable
private fun PieceCard(
    heading: String,
    onClick: (() -> Unit)? = null,
    action: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable (height: Dp) -> Unit,
) {
    val tap = if (onClick == null) Modifier else Modifier.pressable(0.985f, onClick = onClick)
    BoxWithConstraints(Modifier.fillMaxSize().then(tap).then(cardModifier()).padding(CardPadding)) {
        val room = maxHeight
        val headed = room >= 84.dp
        Column(Modifier.fillMaxSize()) {
            if (headed) {
                Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    LocalSkin.current.theme.Heading(heading, Modifier.weight(1f))
                    action?.invoke(this)
                }
            }
            val left = if (headed) room - 28.dp else room
            Box(
                Modifier.fillMaxWidth().height(left),
                contentAlignment = if (headed) Alignment.TopStart else Alignment.CenterStart,
            ) { content(left) }
        }
    }
}

/** Why there is nothing to see. In the accent, tapping the card does what it says. */
@Composable
private fun Prompt(text: String, active: Boolean = false) {
    val palette = LocalSkin.current.palette
    Label(text, 13.5.sp, if (active) palette.accent else palette.muted, Modifier.padding(vertical = 4.dp), maxLines = 3)
}

/** As many of [items] as fit, and a count of the rest. */
@Composable
private fun <T> Rows(items: List<T>, room: Dp, height: Dp, row: @Composable (T) -> Unit) {
    // Large text needs taller rows, so fewer of them.
    val rowHeight = height * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val fits = (room / rowHeight).toInt().coerceAtLeast(1)
    // The count takes less height than a row, so it only costs one when it wouldn't otherwise fit.
    val shown = when {
        items.size <= fits -> items.size
        room - rowHeight * fits >= 16.dp || fits == 1 -> fits
        else -> fits - 1
    }
    Column {
        items.take(shown).forEach { Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) { row(it) } }
        if (shown < items.size && room - rowHeight * shown >= 16.dp) {
            Label(stringResource(R.string.cosmic_more, items.size - shown), 11.sp, LocalSkin.current.palette.muted)
        }
    }
}

@Composable
private fun TasksPiece() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val state by env.store.state.collectAsState()
    val open = { env.sheet = CosmicSheet.Tasks }
    PieceCard(
        stringResource(R.string.cosmic_kind_todo),
        open,
        action = { IconTap(Icons.Rounded.Add, stringResource(R.string.cosmic_add_task), palette.accent, 16.dp, 28.dp, open) },
    ) { room ->
        if (state.todos.isEmpty()) {
            Prompt(stringResource(R.string.cosmic_todo_hint))
        } else {
            Rows(state.todos.sortedBy { it.done }, room, 32.dp) { todo ->
                Row(
                    Modifier.fillMaxWidth().pressable(0.98f, Role.Checkbox) { env.store.toggleTodo(todo.id) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    TickBox(todo.done)
                    Label(todo.text, 13.5.sp, if (todo.done) palette.muted else palette.ink, struck = todo.done)
                }
            }
        }
    }
}

@Composable
fun TickBox(done: Boolean) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(17.dp)
            .clip(CircleShape)
            .background(if (done) palette.accent else Color.Transparent)
            .border(1.2.dp, if (done) palette.accent else palette.muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Rounded.Check, null, Modifier.size(12.dp), tint = palette.onAccent)
    }
}

@Composable
private fun AgendaPiece() {
    val env = LocalCosmic.current
    val events by env.calendar.events.collectAsState()
    val current = events
    val allow = { CosmicRequests.permission(env.launcher, Manifest.permission.READ_CALENDAR) { env.calendar.refresh() } }
    PieceCard(stringResource(R.string.cosmic_kind_calendar), onClick = if (current == null) allow else null) { room ->
        when {
            current == null -> Prompt(stringResource(R.string.cosmic_calendar_allow), active = true)

            current.isEmpty() -> Prompt(stringResource(R.string.cosmic_calendar_empty))

            else -> Rows(current, room, 36.dp) { EventRow(it) }
        }
    }
}

@Composable
private fun EventRow(event: Event) {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val start = event.start.toLocalDate()
    val day = if (start.isAfter(LocalDate.now())) {
        start.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    } else {
        null
    }
    val hour = if (event.allDay) stringResource(R.string.cosmic_all_day) else clockTime(event.start)
    Row(
        Modifier.fillMaxWidth().pressable(0.98f) { env.openCalendarEvent(event.id) },
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(2.5.dp, 26.dp).clip(CircleShape).background(palette.accent))
        Column {
            Label(event.title.ifBlank { stringResource(R.string.cosmic_untitled) }, 13.sp, palette.ink)
            Label(listOfNotNull(day, hour).joinToString(" "), 10.5.sp, palette.muted)
        }
    }
}

@Composable
private fun NotesPiece() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val state by env.store.state.collectAsState()
    PieceCard(stringResource(R.string.cosmic_kind_notes), { env.sheet = CosmicSheet.Notes }) { room ->
        Label(
            state.notes.ifEmpty { stringResource(R.string.cosmic_notes_hint) },
            13.5.sp,
            if (state.notes.isEmpty()) palette.muted else palette.ink,
            Modifier.fillMaxWidth(),
            maxLines = (room / 20.dp).toInt().coerceAtLeast(1),
        )
    }
}

@Composable
private fun WeatherPiece() {
    val env = LocalCosmic.current
    val weather by env.weather.state.collectAsState()
    val choosePlace = { env.sheet = CosmicSheet.WeatherPlace }
    when (val state = weather) {
        is WeatherState.Ready ->
            Box(Modifier.fillMaxSize().then(cardModifier()).padding(CardPadding)) {
                LocalSkin.current.theme.Forecast(state.report)
            }

        WeatherState.NoPlace -> PieceCard(stringResource(R.string.cosmic_kind_weather), choosePlace) {
            Prompt(stringResource(R.string.cosmic_place_set), active = true)
        }

        WeatherState.Loading -> PieceCard(stringResource(R.string.cosmic_kind_weather)) {
            Prompt(stringResource(R.string.cosmic_weather_loading))
        }

        else -> PieceCard(stringResource(R.string.cosmic_kind_weather), env.weather::onResume) {
            Prompt(stringResource(R.string.cosmic_weather_unavailable), active = true)
        }
    }
}

@Composable
private fun MusicPiece() {
    val env = LocalCosmic.current
    val allowed by env.media.hasAccess.collectAsState()
    val track by env.media.track.collectAsState()
    val current = track
    if (allowed && current != null) {
        BoxWithConstraints(Modifier.fillMaxSize().then(cardModifier()).padding(10.dp)) {
            Playing(current, tall = maxHeight >= 128.dp, wide = maxWidth >= 230.dp)
        }
    } else {
        PieceCard(stringResource(R.string.cosmic_kind_media), onClick = if (allowed) null else env::openNotificationAccess) {
            Prompt(stringResource(if (allowed) R.string.cosmic_media_empty else R.string.cosmic_media_allow), active = !allowed)
        }
    }
}

@Composable
private fun Playing(track: Track, tall: Boolean, wide: Boolean) {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val controls: @Composable RowScope.() -> Unit = {
        if (wide || tall) IconTap(Icons.Rounded.SkipPrevious, stringResource(R.string.cosmic_previous), palette.ink, 22.dp, 38.dp, env.media::previous)
        Box(Modifier.clip(CircleShape).background(palette.accent)) {
            val icon = if (track.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
            val name = stringResource(if (track.playing) R.string.cosmic_pause else R.string.cosmic_play)
            IconTap(icon, name, palette.onAccent, 20.dp, 38.dp, env.media::toggle)
        }
        if (wide || tall) IconTap(Icons.Rounded.SkipNext, stringResource(R.string.cosmic_next), palette.ink, 22.dp, 38.dp, env.media::next)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).pressable(0.98f) { env.openApp(track.packageName) },
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(track)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Label(track.title, 14.sp, palette.ink, weight = FontWeight.Medium)
                    Label(track.artist, 11.5.sp, palette.muted)
                }
            }
            if (!tall) controls()
        }
        if (tall) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = controls,
            )
        }
    }
}

@Composable
private fun Cover(track: Track) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(palette.line),
        contentAlignment = Alignment.Center,
    ) {
        val art = remember(track.art) { track.art?.asImageBitmap() }
        if (art != null) {
            Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.MusicNote, null, Modifier.size(20.dp), tint = palette.muted)
        }
    }
}

/** Search in the theme's colours, as a widget or above the dock. Too narrow for a bar, it is a button. */
@Composable
fun SearchBar(modifier: Modifier = Modifier) {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val voice = remember { env.voiceSearch() }
    val lens = remember { env.lens() }
    val description = stringResource(R.string.cosmic_piece_search)
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val narrow = maxWidth < 130.dp
        val roomForLens = maxWidth > 200.dp
        val fill = if (skin.theme.plain) palette.sheet else palette.fill
        val touch = remember { MutableInteractionSource() }
        Row(
            Modifier
                .pressable(1f, touch = touch) { env.search() }
                .semantics { contentDescription = description }
                .then(if (narrow) Modifier.size(minOf(maxWidth, maxHeight, 52.dp)) else Modifier.fillMaxWidth().heightIn(max = 50.dp).height(50.dp))
                .glass(25.dp, palette.sheet, GlassKind.CHIP, skin.look.glass, plain = fill, touch = touch)
                .clip(CircleShape)
                .padding(start = if (narrow) 0.dp else 16.dp, end = if (narrow) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (narrow) Arrangement.Center else Arrangement.Start,
        ) {
            Icon(anyIcon(R.drawable.ic_allapps_search), null, Modifier.size(20.dp), tint = palette.accent)
            if (!narrow) {
                Label(stringResource(R.string.cosmic_search_hint), 14.sp, palette.muted, Modifier.padding(start = 12.dp).weight(1f))
                if (voice != null) {
                    BarButton(anyIcon(R.drawable.cosmic_ic_mic), stringResource(R.string.cosmic_search_voice)) { env.open(voice) }
                }
                if (lens != null && roomForLens) {
                    BarButton(anyIcon(R.drawable.cosmic_ic_lens), stringResource(R.string.cosmic_search_lens)) { env.open(lens) }
                }
            }
        }
    }
}

@Composable
private fun BarButton(icon: Painter, description: String, onClick: () -> Unit) {
    Box(Modifier.pressable(0.88f, onClick = onClick).size(38.dp), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(19.dp), tint = LocalSkin.current.palette.ink)
    }
}

/** Days or hours, for a weather card. The choice is remembered; until there is one, [startHourly] decides. */
@Composable
fun rememberHourly(startHourly: Boolean): Pair<Boolean, (Boolean) -> Unit> {
    val store = LocalCosmic.current.store
    val state by store.state.collectAsState()
    return (state.hourly ?: startHourly) to { chosen -> store.update { it.copy(hourly = chosen) } }
}

/** A small two-way switch in a capsule. */
@Composable
fun <T> CapsuleSwitch(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val palette = LocalSkin.current.palette
    Row(Modifier.clip(CircleShape).background(palette.fill).border(1.dp, palette.line, CircleShape).padding(2.5.dp)) {
        options.forEach { (value, name) ->
            val active = value == selected
            Box(
                Modifier
                    .pressable(0.94f, Role.RadioButton) { onSelect(value) }
                    .clip(CircleShape)
                    .background(if (active) palette.accent else Color.Transparent)
                    .widthIn(min = 46.dp)
                    .padding(horizontal = 11.dp, vertical = 3.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalTextShadow provides LocalTextShadow.current.takeIf { !active }) {
                    Label(name, 10.sp, if (active) palette.onAccent else palette.muted)
                }
            }
        }
    }
}

/** Takes up whatever is left in a column. */
@Composable
fun androidx.compose.foundation.layout.ColumnScope.Fill() = Spacer(Modifier.weight(1f))
