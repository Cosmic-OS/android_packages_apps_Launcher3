package app.cosmic.home

import app.cosmic.core.CosmicTheme
import app.cosmic.core.Look
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.AbstractFloatingView
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.util.IntSet

/** Going from one theme to another. Each has its own pages, dock and main page, and gets them back. */
object Travel {
    /** A theme's own two pages, and an empty one to fill. */
    private const val FIRST_ORDER = "0,1,2"

    fun firstOrder(theme: CosmicTheme) = if (theme.plain) "" else FIRST_ORDER

    fun to(launcher: QuickstepLauncher, theme: CosmicTheme) {
        val store = launcher.cosmicHome.env.store
        val state = store.state.value
        val old = state.themeId
        if (old == theme.id) return
        val prefs = CosmicPrefs.getInstance(launcher)
        val workspace = launcher.workspace
        val order = prefs.screenOrder
        val mainPage = workspace.defaultPage
        val keep = state.keepHome && theme.id !in state.pages
        DockEditor.finish(launcher)
        // An undo from before would bring back the wrong home.
        AbstractFloatingView.closeOpenViews(launcher, false, AbstractFloatingView.TYPE_SNACKBAR)
        val newOrder = if (keep) order else state.pages[theme.id] ?: firstOrder(theme)
        val newMain = if (keep) mainPage else state.looks[theme.id]?.mainPage ?: 0
        show(launcher, newOrder, newMain)
        store.update {
            it.copy(
                themeId = theme.id,
                pages = it.pages + (old to order),
                looks = it.looks + (old to (it.looks[old] ?: Look()).copy(mainPage = mainPage)),
            )
        }
        // The database follows when it is next read, see [HomeLayouts.open].
        launcher.model.forceReload("Cosmic")
    }

    /** Before pages are loaded again: puts them in this order and opens the main one. */
    fun show(launcher: QuickstepLauncher, order: String, mainPage: Int) {
        CosmicPrefs.getInstance(launcher).screenOrder = order
        launcher.workspace.defaultPage = mainPage
        if (mainPage < launcher.workspace.pageCount) launcher.workspace.currentPage = mainPage
        val screen = order.split(",").getOrNull(mainPage)?.trim()?.toIntOrNull() ?: 0
        launcher.setPagesToBindSynchronously(IntSet.wrap(screen))
    }
}
