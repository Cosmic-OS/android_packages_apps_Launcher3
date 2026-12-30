package app.cosmic.ui

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cosmic.base.toComponentKey
import app.cosmic.core.CosmicStore
import app.cosmic.core.LocalCosmic
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.uioverrides.QuickstepLauncher
import java.time.LocalDateTime

/** Asks once, on the first start, for a name and for the apps in the dock. Both can be left out. */
object Welcome {
    /** Whether it was shown since the launcher started. Left by going home, it waits for the next start. */
    private var shown = false

    /** False if there is something to ask, but not yet. */
    fun showOnce(launcher: QuickstepLauncher): Boolean {
        val store = CosmicStore.get(launcher)
        if (shown || store.state.value.welcomed) return true
        val ready = Settings.Secure.getInt(launcher.contentResolver, Settings.Secure.USER_SETUP_COMPLETE, 0) != 0 &&
            !launcher.isWorkspaceLoading && launcher.model.isModelLoaded() && launcher.hasWindowFocus() &&
            launcher.isInState(LauncherState.NORMAL) && AbstractFloatingView.getTopOpenView(launcher) == null
        if (ready) {
            shown = true
            show(launcher, store)
        }
        return ready
    }

    private fun show(launcher: QuickstepLauncher, store: CosmicStore) {
        CosmicOverlay.show(launcher, "welcome") { overlay, shown ->
            var dock by remember { mutableStateOf(false) }
            // Closed by choice it doesn't come back. Only going home, which may be an accident, leaves it for the next time.
            val finish = {
                store.update { it.copy(welcomed = true) }
                overlay.close(true)
            }
            overlay.onBack = {
                finish()
                true
            }
            OverlaySheet(overlay, shown, stringResource(if (dock) R.string.cosmic_welcome_dock else R.string.cosmic_welcome_name), finish) {
                if (dock) Dock(launcher, store, finish) else Name(store) { if (store.state.value.dockChosen) finish() else dock = true }
            }
        }
    }

    @Composable
    private fun Name(store: CosmicStore, onNext: () -> Unit) {
        var name by remember { mutableStateOf(store.state.value.name) }
        fun keep() {
            store.update { it.copy(name = name.trim()) }
            onNext()
        }
        SheetField(name, { name = it.take(LONGEST) }, stringResource(R.string.cosmic_name), onDone = ::keep)
        SheetNote(stringResource(R.string.cosmic_name_note))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetButton(stringResource(R.string.cosmic_skip), Modifier.weight(1f), primary = false, onClick = onNext)
            SheetButton(stringResource(R.string.cosmic_next), Modifier.weight(1f), onClick = ::keep)
        }
    }

    @Composable
    private fun Dock(launcher: QuickstepLauncher, store: CosmicStore, onDone: () -> Unit) {
        val edits = launcher.cosmicHome.edits
        val before = remember { edits.dockItems().mapNotNull { (it.tag as ItemInfo).componentKey?.toString() } }
        val chosen = remember { mutableStateListOf<String>().apply { addAll(before) } }
        SheetNote(stringResource(R.string.cosmic_welcome_dock_note, edits.dockSize))
        AppGrid(
            launcher, Modifier.heightIn(max = 380.dp),
            chosen = { app -> chosen.indexOf(app.toComponentKey().toString()).takeIf { it >= 0 }?.let { "${it + 1}" } },
        ) { app ->
            val key = app.toComponentKey().toString()
            if (!chosen.remove(key) && chosen.size < edits.dockSize) chosen += key
        }
        SheetButton(stringResource(R.string.cosmic_done)) {
            if (chosen.toList() != before) {
                // Other themes start with the same apps.
                store.update { it.copy(picked = chosen.toList()) }
                val all = edits.apps(all = true).associateBy { it.toComponentKey().toString() }
                edits.setDock(chosen.mapNotNull(all::get))
            }
            onDone()
        }
    }

    const val LONGEST = 24
}

/** "Good evening, Ada", for whoever has given a name. */
@Composable
fun greeting(now: LocalDateTime): String? {
    val name = nameOrNull() ?: return null
    val words = when (now.hour) {
        in 5..11 -> R.string.cosmic_good_morning
        in 12..16 -> R.string.cosmic_good_afternoon
        else -> R.string.cosmic_good_evening
    }
    return stringResource(words, name)
}

@Composable
fun nameOrNull(): String? {
    val state by LocalCosmic.current.store.state.collectAsState()
    return state.name.ifBlank { null }
}
