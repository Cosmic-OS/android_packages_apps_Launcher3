package app.cosmic.drawer

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.ui.CosmicOverlay
import app.cosmic.ui.Drawn
import app.cosmic.ui.Label
import app.cosmic.ui.LocalSheet
import app.cosmic.ui.OverlaySheet
import app.cosmic.ui.pressable
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.popup.SystemShortcut

/** What holding an app in the drawer offers, before the launcher's own entries. */
object DrawerMenu {
    val entries: List<SystemShortcut.Factory<QuickstepLauncher>> = listOf(
        entry(R.drawable.cosmic_ic_plus, R.string.cosmic_drawer_to_home, changesLayout = true) { launcher, app ->
            launcher.stateManager.goToState(LauncherState.NORMAL)
            launcher.cosmicHome.edits.add(app)
        },
        entry(R.drawable.cosmic_ic_dock, R.string.cosmic_drawer_to_dock, changesLayout = true) { launcher, app ->
            val edits = launcher.cosmicHome.edits
            if (edits.isInDock(app)) edits.say(launcher.getString(R.string.cosmic_already_in_dock, edits.nameOf(app))) else edits.toggleInDock(app)
        },
        entry(R.drawable.cosmic_ic_star, R.string.cosmic_drawer_favourite) { launcher, app ->
            val isIn = Favourites.toggle(launcher, Categories.keyOf(app))
            val edits = launcher.cosmicHome.edits
            edits.say(launcher.getString(if (isIn) R.string.cosmic_favourite_added else R.string.cosmic_favourite_removed, edits.nameOf(app)))
        },
        entry(R.drawable.cosmic_ic_parts, R.string.cosmic_drawer_category) { launcher, app -> chooseCategory(launcher, app) },
        entry(R.drawable.cosmic_ic_moon, R.string.cosmic_drawer_hide) { launcher, app -> hide(launcher, app) },
    )

    private fun entry(icon: Int, name: Int, changesLayout: Boolean = false, action: (QuickstepLauncher, AppInfo) -> Unit) =
        SystemShortcut.Factory { launcher: QuickstepLauncher, info: ItemInfo, view: View ->
            val app = info as? AppInfo ?: info.componentKey?.let(launcher.appsView!!.appsStore::getApp)
            val isKept = changesLayout && (CosmicPrefs.getInstance(launcher).lockHomeScreen.firstCached() || (app != null && app.runtimeStatusFlags and ItemInfoWithIcon.FLAG_NOT_PINNABLE != 0))
            if (app == null || isKept) null else Entry(icon, name, launcher, info, view) { action(launcher, app) }
        }

    /** Always has its name beside it: nobody would know these by their drawings alone. */
    private class Entry(icon: Int, name: Int, launcher: QuickstepLauncher, info: ItemInfo, view: View, private val action: () -> Unit) :
        SystemShortcut<QuickstepLauncher>(icon, name, launcher, info, view, false) {
        override fun onClick(view: View) {
            AbstractFloatingView.closeAllOpenViews(mTarget)
            action()
        }
    }

    private fun hide(launcher: QuickstepLauncher, app: AppInfo) {
        val hidden = CosmicPrefs.getInstance(launcher).hiddenApps
        val key = Categories.keyOf(app)
        hidden.setBlocking(hidden.firstCached() + key)
        val edits = launcher.cosmicHome.edits
        edits.say(launcher.getString(R.string.cosmic_app_hidden, edits.nameOf(app))) { hidden.setBlocking(hidden.firstCached() - key) }
    }

    private fun chooseCategory(launcher: QuickstepLauncher, app: AppInfo) {
        val categories = Categories.get(launcher)
        val key = Categories.keyOf(app)
        CosmicOverlay.show(launcher, "category") { overlay, shown ->
            OverlaySheet(overlay, shown, stringResource(R.string.cosmic_category_of, launcher.cosmicHome.edits.nameOf(app))) {
                val sorted by categories.sorted.collectAsState()
                val colors = LocalSheet.current
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(categories.all().map { it.id } + "") { id ->
                        val on = sorted[key].orEmpty() == id
                        Row(
                            Modifier.fillMaxWidth().pressable(0.98f, Role.RadioButton) {
                                categories.move(key, id)
                                overlay.close(true)
                            }.heightIn(min = 52.dp).padding(horizontal = 4.dp),
                            Arrangement.SpaceBetween,
                            Alignment.CenterVertically,
                        ) {
                            Label(
                                if (id.isEmpty()) stringResource(R.string.cosmic_category_none) else categories.nameOf(id),
                                16.5.sp, colors.ink, weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            // The accent alone may be the colour of what is behind the glass.
                            if (on) {
                                Box(Modifier.size(26.dp).clip(CircleShape).background(colors.accent), Alignment.Center) {
                                    Drawn("tick", 15.dp, colors.onAccent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
