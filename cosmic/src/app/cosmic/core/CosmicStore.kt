package app.cosmic.core

import android.os.UserManager
import android.content.SharedPreferences
import app.cosmic.motion.Movement
import android.content.Context
import android.util.Log
import app.cosmic.drawer.DrawerLook
import app.cosmic.theme.UnderIce
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

@Serializable
data class Todo(val id: Long, val text: String, val done: Boolean = false)

@Serializable
data class Place(val name: String, val latitude: Double, val longitude: Double)

/**
 * Everything Cosmic remembers, apart from the layout, which is in the launcher's own database.
 *
 * Adding an entry with a default needs nothing further. Renaming one, or giving it another meaning,
 * needs a new [version] and a step in [StateMigration].
 */
@Serializable
data class CosmicState(
    val version: Int = StateMigration.VERSION,
    val themeId: String = CosmicThemes.LAUNCHPAD,
    /** The choices made in each theme, by its id. */
    val looks: Map<String, Look> = emptyMap(),
    /** Apps changed one by one for every theme. A theme's own [Look.apps] wins. */
    val apps: Map<String, AppLook> = emptyMap(),
    /** The order of each theme's pages while it isn't showing, as the launcher writes it. */
    val pages: Map<String, String> = emptyMap(),
    /** Whether a theme that is new to someone starts from the home screen they come from. */
    val keepHome: Boolean = false,
    /** Apps chosen for a first dock, most wanted first, as component keys. */
    val picked: List<String> = emptyList(),
    /** What someone wants to be called. Themes work it into their looks. */
    val name: String = "",
    /** Whether the name and the first dock were asked for. */
    val welcomed: Boolean = false,
    /** Whether the dock was already chosen while the phone was set up. */
    val dockChosen: Boolean = false,
    /** Whether the first home is to be filled once more, as it was made before anything was chosen. */
    val fillAgain: Boolean = false,
    val todos: List<Todo> = emptyList(),
    val notes: String = "",
    val place: Place? = null,
    /** Whether temperatures are in Fahrenheit. Null until chosen: the phone's own setting counts. */
    val fahrenheit: Boolean? = null,
    /** Whether weather cards show hours rather than days. Null until chosen: each theme starts its own way. */
    val hourly: Boolean? = null,
    /** What Europa hides. */
    val ice: UnderIce = UnderIce(),
    val drawer: DrawerLook = DrawerLook(),
    val movement: Movement = Movement.FULL,
    /** Whether cards are plain rather than glass. */
    val solid: Boolean = false,
    /** Whether living wallpapers stand still while the phone saves battery. */
    val restInSaver: Boolean = true,
)

class CosmicStore private constructor(private val context: Context, locked: Boolean = false) {

    /** Null until the phone is first unlocked after a restart, as nobody can read the file before that. */
    private val prefs = if (locked) null else context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<CosmicState> = _state.asStateFlow()

    private val _skin = MutableStateFlow(skinOf(_state.value))

    /** Also there on Launchpad, where only the built-in widgets use it. */
    val skin: StateFlow<Skin> = _skin.asStateFlow()

    @Synchronized
    fun update(block: (CosmicState) -> CosmicState) {
        val old = _state.value
        val next = block(old)
        if (next == old) return
        // The skin first: whoever hears about the new state may ask for it.
        if (next.themeId != old.themeId || next.looks != old.looks || next.apps != old.apps) {
            _skin.value = skinOf(next)
        }
        _state.value = next
        prefs?.edit()?.putString(KEY_STATE, json.encodeToString(CosmicState.serializer(), next))?.apply()
    }

    /** Drops the pictures and fonts that nothing uses any more. */
    fun sweepFiles() {
        flush()
        CosmicFiles.sweep(context, prefs?.getString(KEY_STATE, null) ?: return)
    }

    /** Waits until everything is in the file, for a backup that copies it. */
    fun flush() {
        prefs?.edit()?.commit()
    }

    fun updateLook(themeId: String, block: (Look) -> Look) = update { state ->
        state.copy(looks = state.looks + (themeId to block(state.looks[themeId] ?: Look())))
    }

    /** The wallpaper or dark mode may have changed since the skin was made. */
    @Synchronized
    fun refreshSkin() {
        if (_skin.value.look.palette == Palette.WALLPAPER || _skin.value.look.wallpaperAccent) _skin.value = skinOf(_state.value)
    }

    fun skinOf(theme: CosmicTheme): Skin =
        Skin.of(context, theme, _state.value.looks[theme.id] ?: Look())

    fun addTodo(text: String) {
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) update { it.copy(todos = it.todos + Todo(nextId(), trimmed)) }
    }

    fun toggleTodo(id: Long) = update { state ->
        state.copy(todos = state.todos.map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    fun removeTodo(id: Long) = update { state -> state.copy(todos = state.todos.filter { it.id != id }) }

    private fun nextId(): Long = System.currentTimeMillis() * 1000 + (System.nanoTime() / 1000) % 1000

    private fun skinOf(state: CosmicState): Skin {
        val theme = CosmicThemes.byId(state.themeId)
        return Skin.of(context, theme, state.looks[theme.id] ?: Look())
    }

    private fun load(): CosmicState {
        val file = prefs ?: return CosmicState()
        val saved = file.getString(KEY_STATE, null) ?: return CosmicState()
        return runCatching { read(file, saved) }
            .onFailure {
                Log.w(TAG, "Unreadable saved state, starting fresh", it)
                file.edit().putString(KEY_BEFORE, saved).commit()
            }
            .getOrDefault(CosmicState())
    }

    private fun read(file: SharedPreferences, saved: String): CosmicState {
        val tree = json.parseToJsonElement(saved).jsonObject
        if (StateMigration.isCurrent(tree)) return json.decodeFromJsonElement(CosmicState.serializer(), tree)
        val upgrade = StateMigration.upgrade(tree)
        val state = json.decodeFromJsonElement(CosmicState.serializer(), upgrade.state)
        upgrade.files.forEach { (path, name) -> CosmicFiles.adopt(context, path, name) }
        file.edit()
            .putString(KEY_BEFORE, saved)
            .putString(KEY_STATE, json.encodeToString(CosmicState.serializer(), state))
            .commit()
        return state
    }

    companion object {
        private const val TAG = "CosmicStore"
        private const val KEY_STATE = "state"

        /** The state as it was before the last upgrade, or the one that could not be read. */
        private const val KEY_BEFORE = "state_before"

        /** The preferences file, which backups include. */
        const val FILE = "cosmic"

        internal val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            // Written out in full, so that changing a default later never changes what someone already has.
            encodeDefaults = true
        }

        @Volatile
        private var instance: CosmicStore? = null

        /** The one there is, for code that has no context. */
        val current: CosmicStore? get() = instance

        @JvmStatic
        fun get(context: Context): CosmicStore = instance ?: synchronized(this) {
            instance ?: if (isLocked(context)) {
                // Not kept. What is made from it looks like stock and is made again after unlocking.
                CosmicStore(context, locked = true)
            } else {
                CosmicStore(context.applicationContext).also { instance = it }
            }
        }

        /** Whether the phone hasn't been unlocked since it started. Quickstep is running by then. */
        @JvmStatic
        fun isLocked(context: Context): Boolean =
            instance == null && context.getSystemService(UserManager::class.java)?.isUserUnlocked == false
    }
}
