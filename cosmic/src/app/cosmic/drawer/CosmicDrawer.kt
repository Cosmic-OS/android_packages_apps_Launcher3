package app.cosmic.drawer

import kotlin.math.roundToInt
import com.android.launcher3.deviceprofile.AllAppsProfile
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.Utilities
import android.widget.LinearLayout
import android.view.ViewGroup.MarginLayoutParams
import app.cosmic.home.glass
import app.cosmic.glass.GlassKind
import androidx.core.view.children
import androidx.compose.ui.unit.dp
import android.widget.ImageView
import android.view.ViewGroup
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import app.cosmic.core.CosmicStore
import app.cosmic.core.IconChoice
import app.cosmic.home.HomeIcons
import app.cosmic.ui.readable
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.allapps.ActivityAllAppsContainerView
import com.android.launcher3.allapps.ActivityAllAppsContainerView.AdapterHolder
import com.android.launcher3.allapps.AppInfoComparator
import com.android.launcher3.appprediction.PredictionRowView
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.pm.UserCache
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.util.Themes
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * What Cosmic adds to the launcher's app drawer: the wheel of letters, the cards of groups, and the row of
 * categories. The grid, the list, search and the work tab are the launcher's own.
 */
class CosmicDrawer private constructor(
    private val appsView: ActivityAllAppsContainerView<*>,
    private val launcher: QuickstepLauncher,
) {
    private val store = CosmicStore.get(launcher)
    private val prefs2 = CosmicPrefs.getInstance(launcher)
    val categories = Categories.get(launcher)

    val bar = CategoryBar(launcher, this)
    private val wheel = LetterDrawer(launcher)
    private val groups = GroupDrawer(launcher, this)

    /** Suggested or favourite apps, above all others. */
    val row = AppRow(launcher)

    /** The views that take the place of the list. */
    val views: List<View> = listOf(wheel, groups)

    /** The category on show. Blank is all apps. */
    var category by mutableStateOf("")
        private set

    /** The categories that have apps, in order. */
    var shown by mutableStateOf(emptyList<String>())
        private set

    private var page = AdapterHolder.MAIN
    private var searching = false
    private val look get() = store.state.value.drawer
    private val layout get() = layoutOf(launcher)
    private var columns = 0

    /** Whether the wheel or the cards show, which is only for all of the personal apps. */
    private val ownView: View?
        get() = when {
            searching || page != AdapterHolder.MAIN || category == Categories.PRIVATE -> null
            layout == DrawerLook.WHEEL -> wheel
            category.isNotEmpty() -> null
            layout == DrawerLook.GROUPS -> groups
            else -> null
        }

    private fun attach() {
        val lists = listOf(AdapterHolder.MAIN, AdapterHolder.WORK).map { appsView!!.getAppsList(it) }
        lists.forEachIndexed { index, list -> list.setCosmic(Filter(index == AdapterHolder.MAIN)) }
        val header = appsView!!.indexOfChild(appsView!!.floatingHeaderView)
        views.forEach { appsView!!.addView(it, header) }
        appsView!!.addView(row, header)
        appsView!!.addView(bar, header)
        addMenu()
        appsView!!.findViewById<View>(R.id.bottom_sheet_handle)?.isVisible = false
        styleSearch()
        val scope = launcher.lifecycleScope
        store.state.map { it.drawer }.distinctUntilChanged().drop(1).onEach(::onLookChanged).launchIn(scope)
        combine(categories.sorted, prefs2.hiddenApps.get()) { sorted, hidden -> sorted to hidden }
            .distinctUntilChanged().onEach { refresh() }.launchIn(scope)
        store.skin.map { it.look.displayFont to it.palette }.distinctUntilChanged().drop(1).onEach {
            wheel.restyle()
            styleTabs()
            styleSearch()
        }.launchIn(scope)
        launcher.stateManager.addStateListener(object : StateManager.StateListener<LauncherState> {
            override fun onStateTransitionComplete(state: LauncherState) {
                if (state == LauncherState.NORMAL) onClosed()
            }
        })
    }

    /** What the launcher's own lists show. */
    inner class Filter(private val main: Boolean) {
        fun accepts(app: AppInfo): Boolean = when (category) {
            "" -> !(main && layout in OWN_VIEWS) && !(main && hasFolders && isSorted(app) && categories.sorted.value[Categories.keyOf(app)] in folders)
            Categories.PRIVATE -> false
            else -> !(main && layout == DrawerLook.WHEEL) && isIn(app, category)
        }

        /** Work and private apps have lists of their own, which categories leave alone. */
        fun shows(app: AppInfo): Boolean {
            if (Categories.keyOf(app) in prefs2.hiddenApps.firstCached()) return false
            return !isPersonal(app) || accepts(app)
        }

        /** How the launcher's own order by name is changed. */
        fun order(names: Comparator<AppInfo>): Comparator<AppInfo> = this@CosmicDrawer.order(names)

        val byName: Boolean get() = look.sort == DrawerLook.BY_NAME

        /** The folders in front of the apps. */
        val items: List<AdapterItem> get() = if (main && hasFolders && category.isEmpty()) cards.map(::FolderItem) else emptyList()

        val showsPrivateSpace: Boolean get() = category == Categories.PRIVATE || category.isEmpty() && layout !in OWN_VIEWS
    }

    private val hasFolders get() = look.folders && layout == DrawerLook.GRID
    private var cards = emptyList<GroupDrawer.Card>()
    private var folders = emptySet<String>()

    private fun order(names: Comparator<AppInfo>): Comparator<AppInfo> = when (look.sort) {
        DrawerLook.BY_USE -> {
            val use = AppUse.get(launcher)
            val now = System.currentTimeMillis()
            val scores = appsView!!.appsStore.apps.associate { Categories.keyOf(it).let { key -> key to use.scoreOf(key, now) } }
            compareByDescending<AppInfo> { scores[Categories.keyOf(it)] ?: 0f }.then(names)
        }

        DrawerLook.BY_AGE -> compareByDescending<AppInfo> { categories.installed[Categories.keyOf(it)] ?: 0L }.then(names)
        else -> names
    }

    private fun isSorted(app: AppInfo) = Categories.keyOf(app) in categories.sorted.value

    fun isIn(app: AppInfo, category: String): Boolean {
        val own = categories.sorted.value[Categories.keyOf(app)]
        return if (category == Categories.REST) own == null else own == category
    }

    /** The personal apps that aren't hidden, by name. */
    private fun apps(order: Comparator<AppInfo> = AppInfoComparator(launcher)): List<AppInfo> {
        val hidden = prefs2.hiddenApps.firstCached()
        return appsView!!.appsStore.apps.filter { isPersonal(it) && Categories.keyOf(it) !in hidden }.sortedWith(order)
    }

    private fun isPersonal(app: AppInfo): Boolean {
        val user = UserCache.INSTANCE.get(launcher).getUserInfo(app.user)
        return !user.isPrivate && !(look.workTab && user.isWork)
    }

    val showsWorkTab: Boolean get() = look.workTab

    /** The tabs of personal and work apps, as one pill in the theme's accent. Made anew whenever the lists are. */
    fun styleTabs() {
        // Below the tabs the list begins a little lower than its place, as the launcher's own do.
        val top = ((if (appsView!!.isUsingTabs) 22 else 4) * launcher.resources.displayMetrics.density).toInt()
        wheel.setPadding(0, top, 0, 0)
        groups.setPadding(groups.paddingLeft, top, groups.paddingRight, groups.paddingBottom)
        val palette = store.skin.value.palette
        val ink = Themes.getAttrColor(launcher, android.R.attr.textColorPrimary)
        fun pill(color: Int) = GradientDrawable().apply {
            cornerRadius = 99 * launcher.resources.displayMetrics.density
            setColor(color)
        }
        val tabs = listOf(R.id.tab_personal, R.id.tab_work).mapNotNull { appsView!!.findViewById<TextView>(it) }
        tabs.forEach { tab ->
            tab.background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_selected), pill(palette.accent.toArgb()))
                addState(intArrayOf(), pill(ColorUtils.setAlphaComponent(ink, 20)))
            }
            tab.setTextColor(
                ColorStateList(arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()), intArrayOf(palette.accent.readable().toArgb(), ink)),
            )
            tab.typeface = ResourcesCompat.getFont(launcher, R.font.cosmic_jost)
        }
    }

    fun onAppsUpdated() {
        categories.update(appsView!!.appsStore.apps.toList())
        refresh()
    }

    private var was = look

    private fun onLookChanged(now: DrawerLook) {
        val resized = now.iconSize != was.iconSize || now.names != was.names
        was = now
        // The launcher measures every icon of the drawer by its profile.
        if (resized) launcher.deviceProfile.inv.onConfigChanged()
        if (category.isNotEmpty() && !look.showCategories) category = ""
        appsView!!.rebindCosmic()
        refresh(rebuild = true)
    }

    fun onProfileChanged() = refresh(rebuild = true)

    /** Fills every view again. [rebuild] also makes the icons again. */
    private fun refresh(rebuild: Boolean = false) {
        val apps = apps()
        val used = apps.groupingBy { categories.sorted.value[Categories.keyOf(it)] ?: Categories.REST }.eachCount()
        val fewest = if (look.hideSingles) 2 else 1
        shown = categories.all().map { it.id }.filter { (used[it] ?: 0) >= fewest } +
            listOfNotNull(
                Categories.REST.takeIf { it in used && used.size > 1 },
                Categories.PRIVATE.takeIf { appsView!!.hasPrivateProfile() },
            )
        if (category.isNotEmpty() && category !in shown && category !in used) category = ""
        val own = if (category.isEmpty()) apps else apps.filter { isIn(it, category) }
        val shownCards = if (layout == DrawerLook.GROUPS || hasFolders) cards(apps(order(AppInfoComparator(launcher))), fewest) else emptyList()
        cards = if (hasFolders) shownCards.filter { it.category != Categories.REST } else emptyList()
        folders = cards.mapTo(HashSet()) { it.category }
        fillRow(apps)
        wheel.show(if (layout == DrawerLook.WHEEL) own else emptyList())
        groups.show(if (layout == DrawerLook.GROUPS) shownCards else emptyList())
        show(rebuild)
    }

    private fun fillRow(apps: List<AppInfo>) {
        if (apps.isEmpty()) return row.show(emptyList())
        // The launcher makes the drawer before its home screen, and when it starts anew it has its apps by then.
        if (launcher.rootView == null) {
            appsView!!.post { refresh() }
            return
        }
        val count = launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
        row.show(
            when (rowOf(launcher)) {
                DrawerLook.ROW_SUGGESTED -> launcher.cosmicHome.edits.mostUsed().filter { it in apps }.take(count)
                DrawerLook.ROW_FAVOURITES -> apps.associateBy(Categories::keyOf).let { all -> look.favourites.mapNotNull(all::get) }.take(count)
                else -> emptyList()
            },
        )
    }

    private fun cards(apps: List<AppInfo>, fewest: Int): List<GroupDrawer.Card> {
        val byCategory = apps.groupBy { categories.sorted.value[Categories.keyOf(it)] ?: Categories.REST }
        val cards = categories.all().map { it.id }.filter { (byCategory[it]?.size ?: 0) >= fewest }
        val rest = byCategory.filterKeys { it !in cards }.values.flatten().sortedWith(order(AppInfoComparator(launcher)))
        return cards.map { GroupDrawer.Card(it, categories.nameOf(it), byCategory.getValue(it)) } +
            listOfNotNull(rest.takeIf { it.isNotEmpty() }?.let { GroupDrawer.Card(Categories.REST, categories.nameOf(Categories.REST), it) })
    }

    /** Puts the right view in front, with the right number of columns. */
    private fun show(rebuild: Boolean = false) {
        val own = ownView
        views.forEach { it.isVisible = it === own }
        bar.isVisible = hasBar && !searching
        row.isVisible = !searching
        // The row or the bar may need another height than before.
        appsView!!.layOutCosmic()
        // Letters only lead somewhere in a list that goes by them.
        appsView!!.findViewById<View>(R.id.fast_scroller)?.run {
            val useful = own == null && (look.sort == DrawerLook.BY_NAME || page != AdapterHolder.MAIN)
            alpha = if (useful) 1f else 0f
            translationX = if (useful) 0f else width * 4f
        }
        val usual = launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
        val wanted = if (layout == DrawerLook.LIST && category.isEmpty()) 1 else if (look.columns > 0) look.columns else usual
        val changed = wanted != columns
        columns = wanted
        appsView!!.floatingHeaderView.findFixedRowByType(PredictionRowView::class.java)?.updateCosmic()
        appsView!!.refreshCosmic(wanted, rebuild || changed)
    }

    fun choose(id: String) {
        if (id == category) return
        category = id
        wheel.reset()
        refresh()
    }

    /** The launcher's own row of suggestions scrolls away with the list. [row] is there instead, in every layout. */
    val showsSuggestions: Boolean get() = false

    /** Whether search and the categories are above the apps rather than below them. */
    val onTop: Boolean get() = look.onTop

    val rowHeight: Int get() = if (row.isEmpty) 0 else launcher.deviceProfile.allAppsProfile.cellHeightPx + gap / 2

    private val hasBar get() = look.showCategories

    /** The room the row of categories takes above the search field. */
    val barHeight: Int get() = if (hasBar) ((CategoryBar.HEIGHT + GAP) * launcher.resources.displayMetrics.density).toInt() else 0

    /** Between the row of categories and what is above and below it. */
    val gap: Int get() = (GAP * launcher.resources.displayMetrics.density).toInt()

    /** Where the letters begin: close under the status bar, in a drawer that has no panel. */
    val top: Int get() = (launcher.deviceProfile.deviceProperties.heightPx * 56f / 844f).toInt()

    /** The three dots at the end of the search field, behind which everything about the drawer is. */
    private fun addMenu() {
        val field = appsView!!.searchView as? LinearLayout ?: return
        val size = (40 * launcher.resources.displayMetrics.density).toInt()
        val dots = ImageView(launcher).apply {
            setImageResource(R.drawable.cosmic_ic_dots)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = launcher.getString(R.string.cosmic_drawer_settings)
            setBackgroundResource(launcher.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).run {
                getResourceId(0, 0).also { recycle() }
            })
            setOnClickListener { DrawerSettings.show(launcher) }
        }
        // Easy to hit, without making the field any taller.
        field.addView(dots, LinearLayout.LayoutParams(size, size).apply { setMargins(0, -size / 4, 0, -size / 4) })
        hasMenu = true
    }

    /** Glass for the search field, whose text goes along with it. */
    fun styleSearch() {
        val field = appsView!!.searchView
        val skin = store.skin.value
        val dp = field.resources.displayMetrics.density
        field.background = skin.glass(field, 30.dp, GlassKind.SHEET)
        // As wide as the one on the home screen, which it takes the place of.
        (field.layoutParams as? MarginLayoutParams)?.let {
            it.marginStart = (17 * dp).toInt()
            it.marginEnd = (17 * dp).toInt()
            field.layoutParams = it
        }
        (field as? ViewGroup)?.children?.forEach {
            if (it is TextView) {
                it.setTextColor(skin.palette.ink.toArgb())
                it.setHintTextColor(skin.palette.ink.copy(alpha = 0.7f).toArgb())
                it.typeface = ResourcesCompat.getFont(launcher, R.font.cosmic_jost)
                it.textSize = 16f
            } else if (it is ImageView) {
                it.setPadding((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
                it.imageTintList = ColorStateList.valueOf(skin.palette.ink.toArgb())
            }
        }
    }

    /** The drawer has moved. The sky comes a little closer as it opens, and what glass shows has changed. */
    fun onMoved(open: Float) {
        appsView!!.searchView.invalidate()
        launcher.cosmicHome?.env?.sky?.near = open
    }

    fun onPage(page: Int) {
        if (page == AdapterHolder.SEARCH || page == this.page) return
        this.page = page
        views.forEach { it.isVisible = it === ownView }
    }

    /** Search takes over the whole drawer. */
    fun onSearch(on: Boolean) {
        searching = on
        val own = ownView
        views.forEach { it.isVisible = it === own }
        bar.isVisible = hasBar && !on
        row.isVisible = !on
    }

    private fun onClosed() {
        if (prefs2.rememberPosition.firstCached()) return
        choose("")
        wheel.reset()
        groups.scrollToPosition(0)
    }

    /** Back leaves a category first. */
    fun onBack(): Boolean {
        if (category.isEmpty() || searching) return false
        choose("")
        return true
    }

    /** Whether a pull may close the drawer. Null leaves it to the list. */
    fun shouldContainerScroll(event: MotionEvent): Boolean? {
        val own = ownView ?: return if (isOver(bar, event) || isOver(row, event)) true else null
        if (!isOver(own, event)) return true
        return own === groups && !groups.canScrollVertically(-1)
    }

    private fun isOver(view: View, event: MotionEvent) = view.isVisible && launcher.dragLayer.isEventOverView(view, event)

    companion object {
        private const val GAP = 10
        private val OWN_VIEWS = setOf(DrawerLook.WHEEL, DrawerLook.GROUPS)

        /** Null where the drawer isn't the home screen's. */
        @JvmStatic
        fun create(appsView: ActivityAllAppsContainerView<*>): CosmicDrawer? {
            val launcher = generateSequence(appsView!!.context) { (it as? ContextWrapper)?.baseContext }
                .firstNotNullOfOrNull { it as? QuickstepLauncher } ?: return null
            return CosmicDrawer(appsView, launcher).also { it.attach() }
        }

        /** Whether the drawer has a menu of its own. Without one its settings are in Customise. */
        var hasMenu = false
            private set

        fun rowOf(context: Context): String = CosmicStore.get(context).state.value.drawer.row
            ?: if (layoutOf(context) in OWN_VIEWS) DrawerLook.ROW_NONE else DrawerLook.ROW_SUGGESTED

        /** The drawer's measures with icons as large as chosen, and no room for names when there are none. */
        @JvmStatic
        fun sized(context: Context, stock: AllAppsProfile): AllAppsProfile {
            val look = CosmicStore.get(context).state.value.drawer
            if (look.iconSize == 100 && look.names) return stock
            val icon = (stock.iconSizePx * look.iconSize / 100f).roundToInt().coerceAtMost((stock.cellWidthPx * 0.92f).toInt())
            val text = Utilities.calculateTextHeight(stock.iconTextSizePx) * stock.maxAllAppsTextLineCount + stock.iconDrawablePaddingPx
            return stock.copy(
                iconSizePx = icon,
                cellHeightPx = stock.cellHeightPx + icon - stock.iconSizePx - if (look.names) 0 else text,
                iconTextSizePx = if (look.names) stock.iconTextSizePx else 0f,
                iconDrawablePaddingPx = if (look.names) stock.iconDrawablePaddingPx else 0,
            )
        }

        fun layoutOf(context: Context): String = CosmicStore.get(context).state.value.drawer.layout
            ?: DrawerLook.WHEEL

        /** Draws [original] as chosen for the drawer. */
        @JvmStatic
        fun icon(context: Context, info: ItemInfoWithIcon, original: FastBitmapDrawable): FastBitmapDrawable {
            val choice = CosmicStore.get(context).state.value.drawer.icons
            if (choice == IconChoice.SYSTEM) return original
            return HomeIcons.draw(context, info, original, choice, drawing = null, picture = null, style = null)
        }

        /** Whether search may find [app]. */
        @JvmStatic
        fun searches(context: Context, app: AppInfo): Boolean =
            Categories.keyOf(app) !in CosmicPrefs.getInstance(context).hiddenApps.firstCached() &&
                (CosmicStore.get(context).state.value.drawer.searchWork || !UserCache.INSTANCE.get(context).getUserInfo(app.user).isWork)
    }
}
