package app.cosmic.settings

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.UserHandle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreferenceCompat
import androidx.recyclerview.widget.RecyclerView
import app.cosmic.base.CosmicPrefs
import app.cosmic.core.CosmicState
import app.cosmic.core.CosmicStore
import app.cosmic.pages.ChoicePreference
import com.android.launcher3.R
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.ComponentKey
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import java.text.Collator
import java.util.concurrent.Executors

/** A page of the launcher's settings, which [build] puts together and [read] brings up to date. */
abstract class HomePage : SettingsBasePreferenceFragment() {
    protected val store by lazy { CosmicStore.get(requireContext()) }
    protected val prefs by lazy { CosmicPrefs.getInstance(requireContext()) }
    protected val state: CosmicState get() = store.state.value

    /** What the page is about, if there is more than one like it. */
    protected val about: String get() = arguments?.getString(ABOUT).orEmpty()

    override fun onCreatePreferences(saved: Bundle?, root: String?) {
        val screen = preferenceManager.createPreferenceScreen(preferenceManager.context)
        preferenceScreen = screen
        screen.build()
        read()
    }

    protected abstract fun PreferenceGroup.build()

    /** Shows what is chosen now. */
    protected open fun read() = Unit

    override fun onResume() {
        super.onResume()
        read()
    }

    override fun onCreateRecyclerView(inflater: LayoutInflater, parent: ViewGroup, saved: Bundle?): RecyclerView {
        val list = super.onCreateRecyclerView(inflater, parent, saved)
        ViewCompat.setOnApplyWindowInsetsListener(list) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, view.paddingTop, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        return list
    }

    protected fun <T : Preference> of(key: String): T = findPreference<T>(key)!!

    protected fun show(key: String, isShown: Boolean) {
        of<Preference>(key).isVisible = isShown
    }

    protected fun PreferenceGroup.group(key: String, title: Int, block: PreferenceGroup.() -> Unit) {
        val group = PreferenceCategory(context)
        group.key = key
        group.setTitle(title)
        // Only what is in a screen can be added to.
        addPreference(group)
        group.block()
    }

    protected fun <T : Preference> PreferenceGroup.put(row: T, key: String, title: CharSequence, line: CharSequence? = null): T {
        row.key = key
        row.title = title
        row.isPersistent = false
        if (line != null) row.summary = line
        addPreference(row)
        return row
    }

    protected fun PreferenceGroup.row(key: String, title: Int, line: Int = 0, onClick: () -> Unit) {
        put(Preference(context), key, getString(title), if (line == 0) null else getString(line)).setOnPreferenceClickListener {
            onClick()
            true
        }
    }

    /** Opens another page. */
    internal fun PreferenceGroup.way(key: String, title: CharSequence, to: HomeSettings.Place, line: CharSequence? = null, about: String? = null) =
        put(Preference(context), key, title, line).apply {
            fragment = to.name
            extras.putString(ABOUT, about)
        }

    protected fun PreferenceGroup.switch(key: String, title: Int, line: Int = 0, onSwitch: (Boolean) -> Unit) {
        put(SwitchPreferenceCompat(context), key, getString(title), if (line == 0) null else getString(line)).setOnPreferenceChangeListener { _, on ->
            onSwitch(on as Boolean)
            true
        }
    }

    protected fun PreferenceGroup.choice(key: String, title: Int, choices: List<Pair<String, CharSequence>>, onChoose: (String) -> Unit) {
        val row = ChoicePreference(context)
        row.names = choices.map { it.second }
        row.values = choices.map { it.first }
        put(row, key, getString(title)).setOnPreferenceChangeListener { _, value ->
            onChoose(value as String)
            // What else there is to choose may depend on it.
            listView?.post { if (isAdded) read() }
            true
        }
    }

    protected fun tick(key: String, on: Boolean) {
        of<SwitchPreferenceCompat>(key).isChecked = on
    }

    protected fun choose(key: String, value: String?) {
        of<ChoicePreference>(key).value = value
    }

    companion object {
        const val ABOUT = "about"
    }
}

/** An app as it stands in a list of them. */
class PhoneApp(val key: String, val name: CharSequence, val icon: Drawable)

/** A page with a switch for every app of the phone. */
abstract class AppsPage : HomePage() {
    private var apps: List<PhoneApp> = emptyList()

    /** Those that are switched on, which come first. */
    protected abstract fun chosen(): Collection<String>
    protected abstract fun turn(app: String, on: Boolean)
    protected open fun lineOf(app: String): CharSequence? = null

    override fun onCreatePreferences(saved: Bundle?, root: String?) {
        super.onCreatePreferences(saved, root)
        val context = requireContext().applicationContext
        val size = (ICON * resources.displayMetrics.density).toInt()
        reader.execute {
            val found = load(context, size)
            context.mainExecutor.execute { if (isAdded) list(found) }
        }
    }

    private fun list(found: List<PhoneApp>) {
        apps = found
        val first = chosen().toList()
        preferenceScreen.group(APPS, R.string.cosmic_all_your_apps) {
            found.sortedBy { app -> first.indexOf(app.key).let { if (it < 0) first.size else it } }.forEach { app ->
                val row = SwitchPreferenceCompat(context)
                row.icon = app.icon
                row.setOnPreferenceChangeListener { _, on ->
                    turn(app.key, on as Boolean)
                    listView?.post { if (isAdded) read() }
                    true
                }
                put(row, app.key, app.name)
            }
        }
        read()
    }

    override fun read() {
        val now = chosen()
        apps.forEach { app ->
            tick(app.key, app.key in now)
            of<Preference>(app.key).summary = lineOf(app.key)
        }
    }

    private companion object {
        const val APPS = "apps"

        /** In dp. */
        const val ICON = 38
        val reader = Executors.newSingleThreadExecutor { Thread(it, "HomeSettings") }

        fun load(context: Context, size: Int): List<PhoneApp> {
            val users = UserCache.INSTANCE.get(context)
            val launcher = context.getSystemService(LauncherApps::class.java)
            val order = Collator.getInstance()
            return users.userProfiles.filter { !users.getUserInfo(it).isPrivate }.flatMap { user: UserHandle ->
                runCatching { launcher.getActivityList(null, user) }.getOrDefault(emptyList()).map {
                    PhoneApp(ComponentKey(it.componentName, user).toString(), it.label, BitmapDrawable(context.resources, it.getBadgedIcon(0).toBitmap(size, size)))
                }
            }.sortedWith { a, b -> order.compare(a.name.toString(), b.name.toString()) }
        }
    }
}
