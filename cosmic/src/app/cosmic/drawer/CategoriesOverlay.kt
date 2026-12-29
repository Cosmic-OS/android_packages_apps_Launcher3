package app.cosmic.drawer

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.base.rememberDrawablePainter
import app.cosmic.core.CosmicStore
import app.cosmic.ui.CosmicOverlay
import app.cosmic.ui.Drawn
import app.cosmic.ui.Label
import app.cosmic.ui.LocalSheet
import app.cosmic.ui.OverlaySheet
import app.cosmic.ui.RoundTap
import app.cosmic.ui.SearchField
import app.cosmic.ui.SheetButton
import app.cosmic.ui.SheetNote
import com.android.launcher3.R
import com.android.launcher3.uioverrides.QuickstepLauncher

/** The drawer's categories: add, reorder, rename, remove, and which apps are in each. */
object CategoriesOverlay {
    fun show(launcher: QuickstepLauncher) =
        CosmicOverlay.show(launcher, "categories") { overlay, shown ->
            var open by remember { mutableStateOf<String?>(null) }
            val categories = remember { Categories.get(launcher) }
            val state by CosmicStore.get(launcher).state.collectAsState()
            val sorted by categories.sorted.collectAsState()
            val here = open
            val title =
                if (here == null) stringResource(R.string.cosmic_set_cat_edit)
                else remember(state.drawer.categories, here) { categories.nameOf(here) }
            OverlaySheet(overlay, shown, title) {
                if (here == null) All(launcher, categories, sorted, remember(state.drawer.categories) { categories.all() }) { open = it }
                else One(launcher, categories, sorted, here) { open = null }
            }
        }

    @Composable
    private fun All(launcher: QuickstepLauncher, categories: Categories, sorted: Map<String, String>, all: List<Category>, open: (String) -> Unit) {
        val colors = LocalSheet.current
        val counts = remember(sorted) { sorted.values.groupingBy { it }.eachCount() }
        SheetNote(stringResource(R.string.cosmic_categories_intro))
        LazyColumn(Modifier.heightIn(max = 400.dp)) {
            itemsIndexed(all, key = { _, it -> it.id }) { at, category ->
                fun shift(by: Int) =
                    categories.change { list -> list.toMutableList().apply { add((at + by).coerceIn(0, size - 1), removeAt(at)) } }
                Row(
                    Modifier.animateItem().fillMaxWidth().clickable(role = Role.Button) { open(category.id) }.heightIn(min = 62.dp),
                    Arrangement.spacedBy(8.dp),
                    Alignment.CenterVertically,
                ) {
                    val name = categories.nameOf(category)
                    val count = counts[category.id] ?: 0
                    Column(Modifier.weight(1f)) {
                        Label(name, 16.5.sp, colors.ink)
                        Label(pluralStringResource(R.plurals.cosmic_apps_count, count, count), 13.5.sp, colors.muted)
                    }
                    if (at > 0) RoundTap("up", stringResource(R.string.cosmic_move_up, name)) { shift(-1) }
                    if (at < all.lastIndex) RoundTap("down", stringResource(R.string.cosmic_move_down, name)) { shift(1) }
                    RoundTap("x", stringResource(R.string.cosmic_remove_named, name)) {
                        categories.change { list -> list.filter { it.id != category.id } }
                        launcher.cosmicHome.edits.say(launcher.getString(R.string.cosmic_category_removed, name)) {
                            categories.change { list -> list.toMutableList().apply { add(at.coerceAtMost(size), category) } }
                        }
                    }
                }
            }
        }
        SheetButton(stringResource(R.string.cosmic_category_add), primary = false) {
            val id = "own" + System.currentTimeMillis()
            categories.change { it + Category(id, launcher.getString(R.string.cosmic_category_new)) }
            open(id)
        }
    }

    @Composable
    private fun One(launcher: QuickstepLauncher, categories: Categories, sorted: Map<String, String>, id: String, back: () -> Unit) {
        val colors = LocalSheet.current
        // Those that are in it now come first, and stay there while they are changed.
        val list = remember {
            launcher.cosmicHome.edits.apps().sortedByDescending { categories.sorted.value[Categories.keyOf(it)] == id }
        }
        var typed by remember { mutableStateOf(categories.nameOf(id)) }
        SearchField(typed, stringResource(R.string.cosmic_category_name), Modifier.padding(vertical = 8.dp)) { text ->
            typed = text
            categories.change { all -> all.map { if (it.id == id) it.copy(name = text.trim().ifEmpty { null }) else it } }
        }
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(list, key = Categories::keyOf) { app ->
                val key = Categories.keyOf(app)
                val here = sorted[key] == id
                Row(
                    Modifier.fillMaxWidth().toggleable(here, role = Role.Checkbox) { categories.move(key, if (it) id else "") }
                        .heightIn(min = 60.dp),
                    Arrangement.spacedBy(16.dp),
                    Alignment.CenterVertically,
                ) {
                    Image(rememberDrawablePainter(remember(app) { app.newIcon(launcher) }), null, Modifier.size(38.dp))
                    Column(Modifier.weight(1f)) {
                        Label(launcher.cosmicHome.edits.nameOf(app), 16.sp, colors.ink)
                        sorted[key]?.takeIf { it != id }?.let { Label(categories.nameOf(it), 13.sp, colors.muted) }
                    }
                    if (here) Drawn("tick", 22.dp, colors.accent)
                }
            }
        }
        SheetButton(stringResource(R.string.cosmic_done)) { back() }
    }
}
