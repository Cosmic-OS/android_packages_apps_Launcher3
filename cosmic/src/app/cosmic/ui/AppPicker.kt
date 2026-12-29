package app.cosmic.ui

import androidx.compose.runtime.collectAsState
import app.cosmic.base.CosmicPrefs
import app.cosmic.base.toComponentKey
import com.android.launcher3.allapps.AllAppsStore
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.cosmic.core.Jost
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.BubbleTextView
import com.android.launcher3.DragSource
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.touch.ItemLongClickListener

/** The list of apps to choose from, wherever one is asked for: what is used most, then all of them, with a search. */
object AppPicker {
    const val NAME = "apps"

    /** Puts apps on a page: a tap adds one, and holding one carries it. */
    fun showAdd(launcher: QuickstepLauncher) {
        CosmicOverlay.show(launcher, NAME) { overlay, shown ->
            OverlaySheet(overlay, shown, stringResource(R.string.cosmic_add_app)) {
                Label(stringResource(R.string.cosmic_add_note), 14.5.sp, LocalSheet.current.muted, maxLines = 2)
                AppGrid(launcher, Modifier.heightIn(max = 440.dp), carry = true) { app ->
                    overlay.close(true)
                    launcher.cosmicHome.edits.add(app)
                }
            }
        }
    }

    /** Chooses which apps the drawer leaves out. */
    fun showHidden(launcher: QuickstepLauncher) {
        val prefs = CosmicPrefs.getInstance(launcher)
        CosmicOverlay.show(launcher, NAME) { overlay, shown ->
            OverlaySheet(overlay, shown, stringResource(R.string.cosmic_set_hidden)) {
                val hidden by prefs.hiddenApps.get().collectAsState(prefs.hiddenApps.firstCached())
                AppGrid(launcher, Modifier.heightIn(max = 440.dp), all = true, chosen = { app -> "".takeIf { app.toComponentKey().toString() in hidden } }) { app ->
                    val key = app.toComponentKey().toString()
                    prefs.hiddenApps.setBlocking(if (key in hidden) hidden - key else hidden + key)
                }
            }
        }
    }

    /** Asks for one app. */
    fun show(launcher: QuickstepLauncher, title: String, onPick: (AppInfo) -> Unit) {
        CosmicOverlay.show(launcher, NAME) { overlay, shown ->
            OverlaySheet(overlay, shown, title) {
                AppGrid(launcher, Modifier.heightIn(max = 440.dp)) { app ->
                    overlay.close(true)
                    onPick(app)
                }
            }
        }
    }
}

/**
 * All apps in a grid of four, under a search field. [all] has the hidden ones too, [chosen] shows a mark on some of them, and [carry]
 * lets one be held and taken to a page.
 */
@Composable
fun AppGrid(
    launcher: QuickstepLauncher,
    modifier: Modifier = Modifier,
    carry: Boolean = false,
    all: Boolean = false,
    chosen: (AppInfo) -> String? = { null },
    onPick: (AppInfo) -> Unit,
) {
    val edits = launcher.cosmicHome.edits
    val colors = LocalSheet.current
    // The very first time, this can be open before the launcher knows the phone's apps.
    var loaded by remember { mutableIntStateOf(0) }
    DisposableEffect(launcher) {
        val store = launcher.appsView!!.appsStore
        val listener = AllAppsStore.OnUpdateListener { loaded++ }
        store.addUpdateListener(listener)
        onDispose { store.removeUpdateListener(listener) }
    }
    val apps = remember(loaded) { edits.apps(all) }
    val often = remember(loaded) { if (all) emptyList() else edits.mostUsed() }
    var query by remember { mutableStateOf("") }
    val words = query.trim()
    val found = remember(words) { if (words.isEmpty()) apps else search(apps, words) }

    SearchField(query, stringResource(R.string.cosmic_search_apps, apps.size)) { query = it }
    LazyVerticalGrid(
        GridCells.Fixed(4),
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (words.isEmpty() && often.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Label(stringResource(R.string.cosmic_used_most), 14.sp, colors.muted) }
            items(often, key = { "often ${it.toComponentKey()}" }) { AppTile(launcher, it, carry, chosen(it)) { onPick(it) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Label(stringResource(R.string.cosmic_all_your_apps), 14.sp, colors.muted, Modifier.padding(top = 8.dp))
            }
        }
        items(found, key = { it.toComponentKey().toString() }) { AppTile(launcher, it, carry, chosen(it)) { onPick(it) } }
        if (found.isEmpty() && words.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Label(stringResource(R.string.cosmic_no_app_found, words), 15.sp, colors.muted, Modifier.padding(vertical = 20.dp), maxLines = 2)
            }
        }
    }
}

/** Names that start with the words come first, then those with a word that does, then the rest. */
private fun search(apps: List<AppInfo>, words: String): List<AppInfo> = apps.mapNotNull { app ->
    val name = app.title?.toString().orEmpty()
    val rank = when {
        name.startsWith(words, ignoreCase = true) -> 0
        name.split(' ', '-', '.').any { it.startsWith(words, ignoreCase = true) } -> 1
        name.contains(words, ignoreCase = true) -> 2
        else -> return@mapNotNull null
    }
    rank to app
}.sortedBy { it.first }.map { it.second }

@Composable
fun SearchField(query: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val colors = LocalSheet.current
    BasicTextField(
        query,
        onChange,
        modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(color = colors.ink, fontSize = 16.sp, fontFamily = Jost),
        cursorBrush = SolidColor(colors.accent),
        decorationBox = { field ->
            Row(
                Modifier.height(48.dp).clip(CircleShape).background(colors.raised).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Drawn("find", 19.dp, colors.muted)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Label(hint, 16.sp, colors.muted)
                    field()
                }
                if (query.isNotEmpty()) {
                    Box(Modifier.pressable { onChange("") }) {
                        Drawn("x", 16.dp, colors.muted, description = stringResource(R.string.cosmic_clear))
                    }
                }
            }
        },
    )
}

/** An app as the drawer shows it. A real launcher icon, so that it can be picked up like one. */
@SuppressLint("InflateParams")
@Composable
fun AppTile(launcher: QuickstepLauncher, app: AppInfo, carry: Boolean, mark: String?, onTap: () -> Unit) {
    val colors = LocalSheet.current
    Box(contentAlignment = Alignment.TopCenter) {
        AndroidView(
            factory = {
                (LayoutInflater.from(launcher).inflate(R.layout.cosmic_app_tile, null) as BubbleTextView).apply {
                    setTag(R.id.cosmic_no_menu, true)
                    if (carry) {
                        setOnLongClickListener { icon ->
                            if (!ItemLongClickListener.canStartDrag(launcher)) return@setOnLongClickListener false
                            launcher.workspace.beginDragShared(icon, NoSource, DragOptions())
                            true
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(TILE_HEIGHT),
            update = { icon ->
                if (icon.tag !== app) icon.applyFromApplicationInfo(app)
                icon.setTextColor(colors.ink.toArgb())
                icon.setOnClickListener { onTap() }
            },
        )
        if (mark != null) {
            Box(
                Modifier.offset(x = 22.dp, y = (-2).dp).size(MARK).clip(CircleShape)
                    .background(colors.ink).border(2.dp, colors.sheet, CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (mark.isEmpty()) Drawn("tick", 13.dp, colors.sheet, stroke = 2.4f) else Label(mark, 12.sp, colors.sheet, tracking = 0.sp) }
        }
    }
}

/** Nothing has to happen where a carried app came from. */
private object NoSource : DragSource {
    override fun onDropCompleted(target: View?, d: com.android.launcher3.DropTarget.DragObject?, success: Boolean) = Unit
}

private val TILE_HEIGHT: Dp = 94.dp
private val MARK = 22.dp

/** The colour of text on [this], when it may be anything. */
fun Color.readable(): Color = if (androidx.core.graphics.ColorUtils.calculateLuminance(toArgb()) > 0.45) Color(0xFF14181D) else Color.White
