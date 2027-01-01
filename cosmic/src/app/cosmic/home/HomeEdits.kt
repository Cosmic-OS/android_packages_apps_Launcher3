package app.cosmic.home

import app.cosmic.drawer.AppUse
import app.cosmic.base.toComponentKey
import android.appwidget.AppWidgetManager
import android.content.ContentValues
import android.database.DatabaseUtils
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.lifecycleScope
import app.cosmic.core.Look
import app.cosmic.core.ThemePages
import app.cosmic.core.ThemePart
import app.cosmic.ui.AppPicker
import app.cosmic.ui.CosmicOverlay
import app.cosmic.ui.IconMenu
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.CellLayout
import com.android.launcher3.DropTarget
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.Workspace
import com.android.launcher3.allapps.FloatingHeaderView
import com.android.launcher3.appprediction.PredictionRowView
import com.android.launcher3.dragndrop.DragController
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.model.data.LauncherAppWidgetInfo.CUSTOM_WIDGET_ID
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.MODEL_EXECUTOR
import com.android.launcher3.util.IntSet
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.views.Snackbar
import com.android.launcher3.widget.PendingAddWidgetInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Changes to the home screen that don't come from carrying something, and taking any change back. */
class HomeEdits(private val launcher: QuickstepLauncher) : DragController.DragListener {

    /** Every item and page as they were at one moment. */
    private class Snapshot(val rows: List<ContentValues>, val order: String, val mainPage: Int, val themeId: String, val look: Look?) {
        val byId = rows.associateBy { it.getAsInteger(Favorites._ID) }
    }

    private val workspace: Workspace<*> get() = launcher.workspace
    private val prefs = CosmicPrefs.getInstance(launcher)
    private val store get() = launcher.appsView!!.appsStore

    /** Whether something is in the air. */
    var carrying by mutableStateOf(false)
        private set

    /** Goes up whenever pages come, go or move, and when the dock changes. */
    var version by mutableIntStateOf(0)
        private set

    /** Whether the dock is being edited, also while an icon from it is carried about. */
    var editingDock = false
        set(value) {
            field = value
            layOutDock()
        }

    /** Whether the dock shows its free places, because something could go there. */
    val dockOpen: Boolean get() = editingDock || carryingApp

    private var carryingApp = false
        set(value) {
            field = value
            layOutDock()
        }

    private val themes get() = launcher.cosmicHome.env.store

    val isLocked: Boolean get() = prefs.lockHomeScreen.firstCached()

    private var before: Snapshot? = null
    private var carriedName = ""
    private var carries = 0
    private var noRoom: TextView? = null

    fun start() = launcher.dragController.addDragListener(this)

    // ---- Carrying -------------------------------------------------------------------------------

    override fun onDragStart(dragObject: DropTarget.DragObject, options: DragOptions) {
        carrying = true
        carryingApp = dragObject.dragInfo.let { it !is LauncherAppWidgetInfo && it !is PendingAddWidgetInfo }
        carries++
        carriedName = nameOf(dragObject.dragInfo)
        before = null
        val taken = snapshot()
        MODEL_EXECUTOR.execute { before = taken() }
        DockEditor.close(launcher)
        CosmicOverlay.find(launcher, AppPicker.NAME)?.close(true)
    }

    override fun onDragEnd() {
        carrying = false
        carryingApp = false
        showNoRoom(false)
        val mine = carries
        val name = carriedName
        // What was dropped is saved once it has landed.
        launcher.dragLayer.postDelayed({ if (mine == carries) offerUndo(name) }, LANDING_MS)
        if (editingDock) DockEditor.reopen(launcher)
        onPagesChanged()
    }

    private fun offerUndo(name: String) = MODEL_EXECUTOR.execute {
        val old = before ?: return@execute
        val message = describe(name, old.byId, rows()) ?: return@execute
        MAIN_EXECUTOR.execute { if (!carrying) say(message) { restore(old) } }
    }

    /** What to call the last drop. Null when nothing is worth a word, as when something only moved. */
    private fun describe(name: String, old: Map<Int, ContentValues>, now: List<ContentValues>): String? {
        val byId = now.associateBy { it.getAsInteger(Favorites._ID) }
        val changed = now.filter { row ->
            val container = old[row.getAsInteger(Favorites._ID)]?.getAsInteger(Favorites.CONTAINER)
            container != row.getAsInteger(Favorites.CONTAINER)
        }
        fun ContentValues.isNew() = getAsInteger(Favorites._ID) !in old
        val inFolder = changed.firstOrNull { it.getAsInteger(Favorites.CONTAINER) >= 0 }
        if (inFolder != null) {
            val folder = byId[inFolder.getAsInteger(Favorites.CONTAINER)]?.getAsString(Favorites.TITLE)
            return launcher.getString(R.string.cosmic_in_folder, name, folder?.ifBlank { null } ?: launcher.getString(R.string.cosmic_folder))
        }
        if (changed.any { it.getAsInteger(Favorites.CONTAINER) == Favorites.CONTAINER_HOTSEAT }) {
            return launcher.getString(R.string.cosmic_in_dock, name)
        }
        if (changed.any { it.isNew() }) return launcher.getString(R.string.cosmic_added, name)
        return null
    }

    fun showNoRoom(show: Boolean) {
        if (!show) {
            noRoom?.let { (it.parent as? ViewGroup)?.removeView(it) }
            noRoom = null
            return
        }
        if (noRoom != null || !carrying) return
        val dp = launcher.resources.displayMetrics.density
        noRoom = TextView(launcher).apply {
            setText(R.string.cosmic_no_room_here)
            setTextColor(IconMenu.ink(launcher) ?: 0xFFFFFFFF.toInt())
            typeface = ResourcesCompat.getFont(launcher, R.font.cosmic_jost)
            textSize = 14.5f
            gravity = Gravity.CENTER
            setPadding((16 * dp).toInt(), (9 * dp).toInt(), (16 * dp).toInt(), (9 * dp).toInt())
            background = IconMenu.pill(this) ?: GradientDrawable().apply {
                setColor(0xE614181D.toInt())
                cornerRadius = 18 * dp
            }
            launcher.dragLayer.addView(
                this,
                BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    topMargin = launcher.dropTargetBar.bottom + (10 * dp).toInt()
                    leftMargin = (30 * dp).toInt()
                    rightMargin = leftMargin
                },
            )
        }
    }

    // ---- Undoing ----------------------------------------------------------------------------------

    fun say(message: String, undo: (() -> Unit)? = null) {
        if (undo == null) {
            Snackbar.show(launcher, message, null)
        } else {
            Snackbar.show(launcher, message, R.string.undo, null, undo)
        }
    }

    fun say(@StringRes message: Int) = say(launcher.getString(message))

    /**
     * Makes a change that one tap can take back. Not for removing widgets, which [removePage] shows how to do.
     * If it [reloads] the home screen, that would take the message away, so it comes afterwards.
     */
    fun change(message: String, reloads: Boolean = false, block: () -> Unit) {
        val taken = snapshot()
        MODEL_EXECUTOR.execute {
            val old = taken()
            MAIN_EXECUTOR.execute {
                block()
                if (reloads) launcher.whenLoaded { say(message) { restore(old) } } else say(message) { restore(old) }
            }
        }
    }

    /** Everything as it is now. The database part has to be asked for on the model's thread. */
    private fun snapshot(): () -> Snapshot {
        val order = order()
        val mainPage = workspace.defaultPage
        val state = themes.state.value
        return { Snapshot(rows(), order, mainPage, state.themeId, state.looks[state.themeId]) }
    }

    private fun order() = prefs.screenOrder

    private fun rows(): List<ContentValues> = launcher.model.modelDbController.query(null, null, null, null).use { cursor ->
        List(cursor.count) {
            cursor.moveToNext()
            ContentValues().also { DatabaseUtils.cursorRowToContentValues(cursor, it) }
        }
    }

    private fun restore(old: Snapshot) {
        if (old.themeId != themes.state.value.themeId) return
        restorePages(old.order, old.mainPage)
        themes.update { state ->
            state.copy(looks = if (old.look == null) state.looks - old.themeId else state.looks + (old.themeId to old.look))
        }
        MODEL_EXECUTOR.execute {
            launcher.model.modelDbController.newTransaction().use { change ->
                change.db.delete(Favorites.TABLE_NAME, null, null)
                old.rows.forEach { change.db.insertOrThrow(Favorites.TABLE_NAME, null, it) }
                change.commit()
            }
            MAIN_EXECUTOR.execute { launcher.model.forceReload("Cosmic") }
        }
    }

    private fun restorePages(order: String, mainPage: Int) {
        launcher.setPagesToBindSynchronously(workspace.currentPageScreenIds)
        prefs.screenOrder = order
        workspace.defaultPage = mainPage
    }

    // ---- Adding -------------------------------------------------------------------------------------

    /** Every app that isn't hidden, by name. */
    fun apps(all: Boolean = false): List<AppInfo> {
        val hidden = if (all) emptySet() else prefs.hiddenApps.firstCached()
        return store.apps.filter { it.toComponentKey().toString() !in hidden }
            .sortedBy { it.title?.toString()?.lowercase().orEmpty() }
    }

    /** What the phone expects to be opened, then its everyday apps, for as long as there are fewer than eight. */
    fun mostUsed(): List<AppInfo> {
        val row = launcher.appsView!!.findViewById<FloatingHeaderView>(R.id.all_apps_header)
            ?.findFixedRowByType(PredictionRowView::class.java)
        val expected = row?.predictedApps.orEmpty()
            .mapNotNull { info -> info.targetComponent?.let { store.getApp(ComponentKey(it, info.user)) } }
        val everyday = everydayApps(launcher).mapNotNull { store.getApp(ComponentKey(it, android.os.Process.myUserHandle())) }
        val hidden = prefs.hiddenApps.firstCached()
        val used = AppUse.get(launcher).most(store.apps.toList())
        return (used + expected + everyday).distinctBy { it.toComponentKey() }.filter { it.toComponentKey().toString() !in hidden }.take(8)
    }

    /** Tapping an app in a list puts it on the page in view, or the next that has room. */
    fun add(app: AppInfo) = change(launcher.getString(R.string.cosmic_added, nameOf(app))) {
        place(app.makeWorkspaceItem(launcher), workspace.nextPage)
    }

    /** A sensible page: two widgets that aren't out yet, and what is used most and isn't on the home screen. */
    fun fill(screenId: Int) = change(launcher.getString(R.string.cosmic_filled)) {
        val here = HashSet<ComponentKey>()
        val pieces = HashSet<PieceKind>()
        workspace.mapOverItems { info, _ ->
            when (info) {
                is FolderInfo -> info.getContents().forEach { item -> item.componentKey?.let(here::add) }
                is LauncherAppWidgetInfo -> info.providerName?.let(PieceKind::of)?.let(pieces::add)
                else -> info?.componentKey?.let(here::add)
            }
            false
        }
        themes.skin.value.parts.mapTo(pieces, PieceKind::of)
        val page = workspace.getPageIndexForScreenId(screenId)
        listOf(PieceKind.AGENDA, PieceKind.TASKS, PieceKind.NOTES).filter { it !in pieces }.take(2)
            .forEach { kind -> place(widget(kind), page, onlyHere = true) }
        mostUsed().filter { it.toComponentKey() !in here }
            .forEach { app -> place(app.makeWorkspaceItem(launcher), page, onlyHere = true) }
    }

    private fun widget(kind: PieceKind) = LauncherAppWidgetInfo(CUSTOM_WIDGET_ID - kind.ordinal, kind.component(launcher)).apply {
        spanX = minOf(kind.width, launcher.deviceProfile.inv.numColumns)
        spanY = minOf(kind.height, launcher.deviceProfile.inv.numRows)
    }

    private fun place(info: ItemInfo, from: Int, onlyHere: Boolean = false) {
        val spot = IntArray(2)
        val pages = if (onlyHere) from..from else from until workspace.childCount
        val page = pages.firstOrNull { index ->
            !isExtra(workspace.getScreenIdForPageIndex(index)) &&
                (workspace.getPageAt(index) as CellLayout).findCellForSpan(spot, info.spanX, info.spanY)
        }
        val screen = when {
            page != null -> workspace.getScreenIdForPageIndex(page)
            onlyHere -> return
            else -> newPage()?.also { workspace.getScreenWithId(it).findCellForSpan(spot, info.spanX, info.spanY) } ?: return
        }
        launcher.modelWriter.addItemToDatabase(info, Favorites.CONTAINER_DESKTOP, screen, spot[0], spot[1])
        launcher.modelCallbacks.bindItems(listOf(info), true)
        workspace.snapToPage(workspace.getPageIndexForScreenId(screen))
    }

    // ---- The dock -----------------------------------------------------------------------------------------

    private fun layOutDock() {
        if (launcher.deviceProfile.cosmicDock != null) listOf(launcher.hotseat).forEach { it.shortcutsAndWidgets.requestLayout() }
    }

    /** What the person has put in the dock, in order. */
    fun dockItems(): List<View> = listOf(launcher.hotseat).flatMap { page ->
        val icons = page.shortcutsAndWidgets
        List(icons.childCount, icons::getChildAt)
    }.filter { (it.tag as? ItemInfo)?.container == Favorites.CONTAINER_HOTSEAT }.sortedBy { (it.tag as ItemInfo).screenId }

    val dockSize: Int get() = launcher.deviceProfile.hotseatProfile.numShownIcons

    fun isInDock(app: AppInfo): Boolean = inDock(app) != null

    private fun inDock(app: AppInfo) = dockItems().firstOrNull { (it.tag as ItemInfo).componentKey == app.toComponentKey() }

    fun takeOutOfDock(rank: Int) {
        dockItems().firstOrNull { (it.tag as ItemInfo).screenId == rank }?.let(::takeOutOfDock)
    }

    /** Takes an app out of the dock, or puts it in the first free place. */
    fun toggleInDock(app: AppInfo) {
        inDock(app)?.let { return takeOutOfDock(it) }
        val used = dockItems().map { (it.tag as ItemInfo).screenId }
        val rank = (0 until dockSize).firstOrNull { it !in used } ?: return say(R.string.cosmic_dock_full)
        addToDock(app, rank)
    }

    /** Fills the dock with [apps] and nothing else. */
    fun setDock(apps: List<AppInfo>) = change(launcher.getString(R.string.cosmic_dock_set)) {
        dockItems().forEach { launcher.activityComponent.itemDeleteHandler.removeItem(it.tag as ItemInfo, true, "chosen another dock") }
        apps.take(dockSize).forEachIndexed(::putInDock)
        onPagesChanged()
    }

    /** Puts [app] in the dock's place [rank], instead of [old] if that is there. */
    fun addToDock(app: AppInfo, rank: Int, old: View? = null) {
        if (isInDock(app)) return say(launcher.getString(R.string.cosmic_already_in_dock, nameOf(app)))
        change(launcher.getString(R.string.cosmic_in_dock, nameOf(app))) {
            old?.let { launcher.activityComponent.itemDeleteHandler.removeItem(it.tag as ItemInfo, true, "swapped in the dock") }
            putInDock(rank, app)
            onPagesChanged()
        }
    }

    private fun putInDock(rank: Int, app: AppInfo) {
        val dock = launcher.hotseat
        val x = dock.getCellXFromOrder(rank)
        val y = dock.getCellYFromOrder(rank)
        // A suggested app may be standing there.
        dock.getChildAt(x, y)?.let(dock::removeView)
        val info = app.makeWorkspaceItem(launcher)
        // The launcher works the place out from the dock's page and cell.
        launcher.modelWriter.addItemToDatabase(info, Favorites.CONTAINER_HOTSEAT, rank, x, y)
        launcher.modelCallbacks.bindItems(listOf(info), true)
    }

    /** Makes these the dock's apps, in this order. Folders and shortcuts in it stay. */
    fun setDock(keys: List<ComponentKey>, undo: Boolean) {
        val old = dockItems().filter { (it.tag as ItemInfo).isApp }
        val room = dockSize - (dockItems().size - old.size)
        val apps = keys.mapNotNull(store::getApp).take(room.coerceAtLeast(0))
        // None of them is known, which may only be because the apps haven't been read yet.
        if (apps.isEmpty()) return
        if (apps.map { it.toComponentKey() } == old.map { (it.tag as ItemInfo).componentKey }) return
        val block = {
            old.forEach { launcher.activityComponent.itemDeleteHandler.removeItem(it.tag as ItemInfo, true, "another dock was chosen") }
            val dock = launcher.hotseat
            val used = dockItems().map { (it.tag as ItemInfo).screenId }
            val infos = apps.zip((0 until dockSize) - used.toSet()).map { (app, rank) ->
                val x = dock.getCellXFromOrder(rank)
                val y = dock.getCellYFromOrder(rank)
                val page = dock
                page.getChildAt(x, y)?.let(page::removeView)
                app.makeWorkspaceItem(launcher).also {
                    launcher.modelWriter.addItemToDatabase(it, Favorites.CONTAINER_HOTSEAT, rank, x, y)
                }
            }
            launcher.modelCallbacks.bindItems(infos, false)
            onPagesChanged()
        }
        if (undo) change(launcher.getString(R.string.cosmic_dock_changed), block = block) else block()
    }

    fun takeOutOfDock(view: View) {
        val info = view.tag as ItemInfo
        change(launcher.getString(R.string.cosmic_out_of_dock, nameOf(info))) {
            launcher.activityComponent.itemDeleteHandler.removeItem(info, true, "taken out of the dock")
            onPagesChanged()
        }
    }

    // ---- Pages ---------------------------------------------------------------------------------------------

    /** The pages in view order, without the one that appears while something is carried. */
    fun pages(): List<Int> = workspace.screenOrder.toArray().filterNot(::isExtra)

    /** Whether the page belongs to the theme, and so keeps its place. */
    fun isThemePage(screenId: Int) = !themes.skin.value.theme.plain && screenId in 0 until ThemePages.COUNT

    /** The launcher's strip of today's date stands on the first page, so that can't go either. */
    fun canRemove(screenId: Int) = pages().size > 1 && !isThemePage(screenId) &&
        !(screenId == Workspace.FIRST_SCREEN_ID && CosmicHome.hasGlance(launcher))

    fun canMoveLeft(screenId: Int) = pages().indexOf(screenId).let { it > 0 && !isThemePage(pages()[it - 1]) }

    fun newPage(): Int? {
        workspace.addExtraEmptyScreens()
        val made = workspace.commitExtraEmptyScreens()
        onPagesChanged()
        return if (made.isEmpty) null else made.array[0]
    }

    fun movePage(from: Int, to: Int) {
        workspace.movePage(from, to)
        onPagesChanged()
    }

    fun setMainPage(index: Int) {
        workspace.defaultPage = index
        onPagesChanged()
    }

    fun removePage(screenId: Int) {
        val page = workspace.getScreenWithId(screenId) ?: return
        val order = order()
        val mainPage = workspace.defaultPage
        val undo = launcher.undoDeleteController
        undo.prepareToUndoDelete()
        val items = page.shortcutsAndWidgets
        List(items.childCount) { items.getChildAt(it) }.forEach { view ->
            (view.tag as? ItemInfo)?.let { launcher.activityComponent.itemDeleteHandler.removeItem(it, true, "its page was removed") }
        }
        workspace.removePage(screenId)
        onPagesChanged()
        Snackbar.show(launcher, launcher.getString(R.string.cosmic_page_removed), R.string.undo, undo::commit) {
            restorePages(order, mainPage)
            launcher.setPagesToBindSynchronously(IntSet.wrap(screenId))
            undo.abort()
        }
    }

    /** Gives every empty page its prompt. */
    fun onPagesChanged() {
        launcher.dragLayer.post {
            version++
            if (launcher.isWorkspaceLoading) return@post
            pages().forEach { id ->
                val page = workspace.getScreenWithId(id) ?: return@forEach
                if (!isThemePage(id) && page.shortcutsAndWidgets.childCount == 0 && page.cosmicPrompt == null) {
                    page.setCosmicPrompt(EmptyPageView(launcher, id))
                }
            }
        }
    }

    // ---- The theme --------------------------------------------------------------------------------------------

    /** Shows or hides one of the theme's parts. What stands where it goes makes room. */
    fun showPart(part: ThemePart, show: Boolean) {
        val name = launcher.getString(PieceKind.of(part).label)
        change(launcher.getString(if (show) R.string.cosmic_part_shown else R.string.cosmic_part_hidden, name), reloads = show) {
            val skin = themes.skin.value
            themes.updateLook(skin.theme.id) { it.copy(parts = if (show) skin.parts + part else skin.parts - part) }
        }
    }

    /** After the parts have changed: the pages learn which cells are free now. */
    fun onPartsChanged() {
        val skin = themes.skin.value
        if (skin.theme.plain || launcher.isWorkspaceLoading) return
        val grid = launcher.deviceProfile.inv
        val clash = (0 until ThemePages.COUNT).map { screen ->
            workspace.getScreenWithId(screen)?.setThemeCells(ThemePages.covered(skin, screen, grid.numColumns, grid.numRows)) == false
        }
        if (clash.none { it }) return
        launcher.setPagesToBindSynchronously(workspace.currentPageScreenIds)
        launcher.model.forceReload("Cosmic")
    }

    /** Puts the theme back to how it arrived, with one tap to change one's mind. */
    fun resetTheme() {
        val theme = themes.skin.value.theme
        change(launcher.getString(R.string.cosmic_theme_reset_done, launcher.getString(theme.nameRes)), reloads = true) {
            themes.update { it.copy(looks = it.looks - theme.id) }
            Travel.show(launcher, Travel.firstOrder(theme), 0)
            // The model fills an emptied database when it next loads.
            MODEL_EXECUTOR.execute {
                launcher.model.modelDbController.createEmptyDB()
                MAIN_EXECUTOR.execute { launcher.model.forceReload("Cosmic") }
            }
        }
    }

    private fun isExtra(screenId: Int) =
        screenId == Workspace.EXTRA_EMPTY_SCREEN_ID || screenId == Workspace.EXTRA_EMPTY_SCREEN_SECOND_ID

    // ---- Names -----------------------------------------------------------------------------------------------

    fun nameOf(info: ItemInfo): String = when (info) {
        is LauncherAppWidgetInfo -> PieceKind.of(info.providerName)?.let { launcher.getString(it.label) }
            ?: AppWidgetManager.getInstance(launcher).getAppWidgetInfo(info.appWidgetId)?.loadLabel(launcher.packageManager)

        is PendingAddWidgetInfo -> info.info?.label

        else -> (CosmicHome.label(launcher, info) ?: info.title)?.toString()?.ifBlank { null }
            ?: if (info is FolderInfo) launcher.getString(R.string.cosmic_folder) else null
    } ?: launcher.getString(R.string.cosmic_widget)

    /** Calls a new folder after what its two apps have in common. */
    fun nameFolder(icon: FolderIcon, first: ItemInfo, second: ItemInfo) {
        launcher.lifecycleScope.launch {
            val apps = listOf(first, second).mapNotNull { info -> info.componentKey?.let(store::getApp) }
            val groups = withContext(Dispatchers.Default) { runCatching { AppGroup.sort(launcher, apps) }.getOrNull() }.orEmpty()
            val shared = apps.map { groups[it] }.distinct().singleOrNull()
            val folder = icon.mInfo
            if (apps.size < 2 || !folder.title.isNullOrEmpty()) return@launch
            folder.setTitle(launcher.getString(shared?.label ?: R.string.cosmic_folder), launcher.modelWriter)
            icon.onTitleChanged(folder.title)
        }
    }

    private companion object {
        /** After a drop, how long until everything about it has been saved. */
        const val LANDING_MS = 900L
    }
}

/** Runs [block] once the launcher is back to showing its pages, if that is soon. */
internal fun QuickstepLauncher.whenSettled(tries: Int = 25, block: () -> Unit) {
    dragLayer.postDelayed({
        when {
            isInState(LauncherState.NORMAL) && !workspace.isSwitchingState && !dragController.isDragging -> block()
            tries > 0 -> whenSettled(tries - 1, block)
        }
    }, 80)
}

/** Runs [block] once a reload that is about to start, if any, is over. */
internal fun QuickstepLauncher.whenLoaded(tries: Int = 25, block: () -> Unit) {
    dragLayer.postDelayed({
        val done = !isWorkspaceLoading && model.isModelLoaded()
        if (done || tries == 0) whenSettled(block = block) else whenLoaded(tries - 1, block)
    }, 200)
}

internal val ItemInfo.isApp: Boolean get() = this is WorkspaceItemInfo && itemType == Favorites.ITEM_TYPE_APPLICATION
