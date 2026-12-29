package app.cosmic.drawer

import android.content.Context
import app.cosmic.core.CosmicStore
import app.cosmic.home.AppGroup
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.ComponentKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Which category each app is in: the one it was moved to by hand, or else the one that is worked out on this phone. */
class Categories private constructor(private val context: Context) {
    private val store = CosmicStore.get(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _sorted = MutableStateFlow(emptyMap<String, String>())
    private var apps = emptyList<AppInfo>()
    private var guesses = emptyMap<String, String>()
    private var job: Job? = null

    /** The category of each app that has one, by its component. */
    val sorted: StateFlow<Map<String, String>> = _sorted.asStateFlow()

    init {
        scope.launch {
            store.state.map { Triple(it.drawer.sortApps, it.drawer.moved, it.drawer.categories) }.distinctUntilChanged().collect {
                // What was moved by hand says something about the others too.
                guess()
            }
        }
    }

    fun update(all: List<AppInfo>) {
        apps = all
        job?.cancel()
        job = scope.launch {
            guess()
        }
    }

    @Synchronized
    private fun guess() {
        val all = apps
        if (all.isNotEmpty()) {
            val moved = store.state.value.drawer.moved
            val taught = all.mapNotNull { app -> moved[keyOf(app)]?.let { app.targetPackage.orEmpty() to it } }.toMap()
            val byPackage = AppSense.get(context).sort(all, taught)
            guesses = all.mapNotNull { app -> byPackage[app.targetPackage]?.let { keyOf(app) to it } }.toMap()
            installed = AppUse.installed(context, all)
        }
        publish()
    }

    /** When each app came onto the phone, by its component. */
    @Volatile var installed: Map<String, Long> = emptyMap()
        private set

    private fun publish() {
        val drawer = store.state.value.drawer
        val known = all().mapTo(HashSet()) { it.id }
        val found = if (drawer.sortApps) guesses + drawer.moved else drawer.moved
        _sorted.value = found.filterValues { it in known }
    }

    fun all(): List<Category> = store.state.value.drawer.categories ?: usual

    fun nameOf(category: Category): String =
        category.name ?: AppGroup.entries.firstOrNull { it.name == category.id }?.let { context.getString(it.label) } ?: category.id

    fun nameOf(id: String): String = when (id) {
        REST -> context.getString(R.string.cosmic_category_rest)
        PRIVATE -> context.getString(R.string.cosmic_category_private)
        else -> all().firstOrNull { it.id == id }?.let(::nameOf).orEmpty()
    }

    fun change(block: (List<Category>) -> List<Category>) = store.update { state ->
        state.copy(drawer = state.drawer.copy(categories = block(state.drawer.categories ?: usual)))
    }

    fun move(app: String, category: String) = store.update { state ->
        state.copy(drawer = state.drawer.copy(moved = state.drawer.moved + (app to category)))
    }

    /** Turning the sorting off keeps what it has done so far. */
    fun setSorting(on: Boolean) = store.update { state ->
        val drawer = state.drawer
        state.copy(drawer = drawer.copy(sortApps = on, moved = if (on) drawer.moved else guesses + drawer.moved))
    }

    companion object {
        /** The apps without a category. */
        const val REST = ":rest"
        const val PRIVATE = ":private"

        private val usual = AppGroup.entries.map { Category(it.name) }

        fun keyOf(info: ItemInfo): String = info.targetComponent?.let { ComponentKey(it, info.user).toString() }.orEmpty()

        @Volatile
        private var instance: Categories? = null

        fun get(context: Context): Categories = instance ?: synchronized(this) {
            instance ?: Categories(context.applicationContext).also { instance = it }
        }
    }
}
