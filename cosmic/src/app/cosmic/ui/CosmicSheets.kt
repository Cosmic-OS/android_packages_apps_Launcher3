package app.cosmic.ui

import app.cosmic.data.WeatherReport
import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicSheet
import app.cosmic.core.Jost
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.Place
import com.android.launcher3.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whichever menu or dialog is open. */
@Composable
fun CosmicSheets() {
    val env = LocalCosmic.current
    val sheet = env.sheet ?: return
    val close = { if (env.sheet === sheet) env.sheet = null }
    CompositionLocalProvider(LocalFont provides Jost) {
        when (sheet) {
            is CosmicSheet.Customise -> CustomiseSheet(sheet.tab, close)

            CosmicSheet.Wallpaper -> WallpaperSheet(close)

            else -> CompositionLocalProvider(LocalSheet provides SheetColors.onGlass(LocalSkin.current.palette)) {
                when (sheet) {
                    CosmicSheet.WeatherPlace -> PlacePicker(close)
                    CosmicSheet.Tasks -> TasksDialog(close)
                    else -> NotesDialog(close)
                }
            }
        }
    }
}

@Composable
private fun TasksDialog(onClose: () -> Unit) {
    val env = LocalCosmic.current
    val colors = LocalSheet.current
    val state by env.store.state.collectAsState()
    var text by remember { mutableStateOf("") }
    val add = {
        env.store.addTodo(text)
        text = ""
    }
    CosmicDialog(onClose) {
        SheetTitle(stringResource(R.string.cosmic_kind_todo))
        SheetField(text, { text = it }, stringResource(R.string.cosmic_todo_composer), autoFocus = state.todos.isEmpty(), onDone = add)
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            state.todos.sortedBy { it.done }.forEach { todo ->
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).pressable(0.98f, Role.Checkbox) { env.store.toggleTodo(todo.id) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TickBox(todo.done)
                        Label(todo.text, 15.sp, if (todo.done) colors.muted else colors.ink, maxLines = 2, struck = todo.done)
                    }
                    IconTap(Icons.Rounded.Close, stringResource(R.string.cosmic_remove), colors.muted, 16.dp, 40.dp) {
                        env.store.removeTodo(todo.id)
                    }
                }
            }
        }
        if (text.isBlank()) {
            SheetButton(stringResource(R.string.cosmic_done), onClick = onClose)
        } else {
            SheetButton(stringResource(R.string.cosmic_add_task), onClick = add)
        }
    }
}

@Composable
private fun NotesDialog(onClose: () -> Unit) {
    val env = LocalCosmic.current
    var text by remember { mutableStateOf(env.store.state.value.notes) }
    // Closing any way keeps what was written.
    val save = {
        env.store.update { it.copy(notes = text.trim()) }
        onClose()
    }
    CosmicDialog(save) {
        SheetTitle(stringResource(R.string.cosmic_kind_notes))
        SheetField(
            text, { text = it }, stringResource(R.string.cosmic_notes_hint),
            Modifier.heightIn(min = 180.dp, max = 360.dp), singleLine = false,
        )
        SheetButton(stringResource(R.string.cosmic_save), onClick = save)
    }
}

@Composable
private fun PlacePicker(onDismiss: () -> Unit) {
    val env = LocalCosmic.current
    val scope = rememberCoroutineScope()
    val state by env.store.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var message by remember { mutableStateOf<Int?>(null) }

    fun choose(place: Place) {
        env.store.update { it.copy(place = place) }
        onDismiss()
    }

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        env.weather.search(query)
            .onSuccess {
                results = it
                message = if (it.isEmpty()) R.string.cosmic_place_none else null
            }
            .onFailure { message = R.string.cosmic_place_offline }
    }

    CosmicDialog(onDismiss) {
        SheetTitle(stringResource(R.string.cosmic_place_title))
        SheetField(query, { query = it }, stringResource(R.string.cosmic_place_hint), imeAction = ImeAction.Search)
        message?.let { SheetNote(stringResource(it)) }
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            results.forEach { place -> SheetRow(place.name) { choose(place) } }
        }
        SheetRow(
            stringResource(R.string.cosmic_place_device),
            stringResource(R.string.cosmic_place_device_note),
            leading = { Icon(Icons.Rounded.MyLocation, null, Modifier.size(20.dp), tint = LocalSheet.current.accent) },
        ) {
            CosmicRequests.permission(env.launcher, Manifest.permission.ACCESS_COARSE_LOCATION) { granted ->
                scope.launch {
                    val place = if (granted) env.weather.devicePlace() else null
                    if (place != null) choose(place) else message = R.string.cosmic_place_no_position
                }
            }
        }
        Segments(
            listOf(false to stringResource(R.string.cosmic_celsius), true to stringResource(R.string.cosmic_fahrenheit)),
            state.fahrenheit ?: WeatherReport.phoneFahrenheit(),
        ) { chosen -> env.store.update { it.copy(fahrenheit = chosen) } }
        SheetNote(stringResource(R.string.cosmic_place_privacy))
    }
}
