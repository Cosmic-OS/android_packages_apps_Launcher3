package app.cosmic.base

import android.content.Context
import android.content.SharedPreferences
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.graphics.ThemeManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Switches of the home screen that are not part of a theme's look. */
class CosmicPrefs private constructor(context: Context) {
    private val file: SharedPreferences = context.getSharedPreferences("cosmic_switches", Context.MODE_PRIVATE)

    /** One switch: its value now, and as it changes. */
    class Pref<T>(first: T, private val save: (T) -> Unit) {
        private val state = MutableStateFlow(first)

        fun get(): Flow<T> = state

        fun firstCached(): T = state.value

        fun setBlocking(value: T) {
            state.value = value
            save(value)
        }
    }

    private fun flag(key: String, standard: Boolean = false) =
        Pref(file.getBoolean(key, standard)) { file.edit().putBoolean(key, it).apply() }

    private fun word(key: String, standard: String) =
        Pref(file.getString(key, null) ?: standard) { file.edit().putString(key, it).apply() }

    private fun words(key: String) =
        Pref(file.getStringSet(key, null)?.toSet() ?: emptySet<String>()) { file.edit().putStringSet(key, it).apply() }

    /** What holding an empty spot opens: the ring around the finger, or the same as a list. */
    val homeMenuStyle = word("home_menu_style", "ring")

    /** What pinching a page opens. */
    val pinchGesture = word("pinch_gesture", "pages")

    val lockHomeScreen = flag("lock_home")

    /** Whether Google's Discover is left of the first page. */
    val discover = flag("discover", standard = true)

    val hiddenApps = words("hidden_apps")

    /** Whether the drawer opens where it was left. */
    val rememberPosition = flag("drawer_position")

    /** The pages' ids from left to right, with commas between them. It starts with a theme's own two and an empty one. */
    var screenOrder: String
        get() = file.getString("screen_order", null) ?: "0,1,2"
        set(value) = file.edit().putString("screen_order", value).apply()

    /** The place of the page that Home opens. */
    var mainPage: Int
        get() = file.getInt("main_page", 0)
        set(value) = file.edit().putInt("main_page", value).apply()

    /** The phone's own wallpaper when it was last looked at, by its number. */
    var phoneWallpaper: Int
        get() = file.getInt("phone_wallpaper", 0)
        set(value) = file.edit().putInt("phone_wallpaper", value).apply()

    /** The shape of the phone's icons, which the system's wallpaper and style page changes too. */
    var iconShape: String
        get() = shapes.get(ThemeManager.PREF_ICON_SHAPE)
        set(value) = shapes.put(ThemeManager.PREF_ICON_SHAPE, value)

    private val shapes = LauncherPrefs.get(context)

    companion object {
        @Volatile private var instance: CosmicPrefs? = null

        /** The one there is, for code that has no context. */
        val current: CosmicPrefs? get() = instance

        @JvmStatic
        fun getInstance(context: Context): CosmicPrefs =
            instance ?: synchronized(this) { instance ?: CosmicPrefs(context.applicationContext).also { instance = it } }
    }
}
