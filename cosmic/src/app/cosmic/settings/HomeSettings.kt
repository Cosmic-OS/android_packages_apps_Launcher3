package app.cosmic.settings

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.cosmic.pages.CosmicPages
import app.cosmic.pages.GalaxyPlanets
import app.cosmic.pages.Page
import app.cosmic.pages.PageBook
import app.cosmic.pages.Reading
import com.android.launcher3.R
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity

/** Everything about the home screen and the app drawer that belongs to no theme. Galaxy opens it as one of its planets. */
class HomeSettings : CollapsingToolbarBaseActivity(), PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        install(base.applicationContext as Application)
    }

    /** The page of SettingsLib wears a theme of its own when it is made, which has other dialogs. */
    override fun onApplyThemeResource(theme: Resources.Theme, resid: Int, first: Boolean) {
        super.onApplyThemeResource(theme, resid, first)
        theme.applyStyle(R.style.CosmicPageDialogs, true)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val page = intent.getStringExtra(PAGE)?.let { name -> Place.entries.firstOrNull { it.name == name } }
            ?: if (intent.action == DRAWER) Place.DRAWER else Place.HOME
        title = intent.getStringExtra(TITLE) ?: getString(page.title)
        if (state != null) return
        val fragment = page.make()
        fragment.arguments = Bundle().apply { putString(HomePage.ABOUT, intent.getStringExtra(HomePage.ABOUT)) }
        supportFragmentManager.beginTransaction().replace(com.android.settingslib.collapsingtoolbar.R.id.content_frame, fragment).commit()
    }

    /** Every page is a screen of its own, so that going back looks as it does in Settings. */
    override fun onPreferenceStartFragment(caller: PreferenceFragmentCompat, pref: Preference): Boolean {
        val page = Place.entries.firstOrNull { it.name == pref.fragment } ?: return false
        startActivity(
            Intent(this, HomeSettings::class.java).putExtra(PAGE, page.name).putExtra(TITLE, pref.title.toString())
                .putExtra(HomePage.ABOUT, pref.extras.getString(HomePage.ABOUT)),
        )
        return true
    }

    internal enum class Place(val title: Int, val make: () -> Fragment) {
        HOME(R.string.cosmic_home_settings, ::HomeScreenPage),
        DRAWER(R.string.cosmic_set_drawer, ::DrawerPage),
        FAVOURITES(R.string.cosmic_set_favourites, ::FavouritesPage),
        HIDDEN(R.string.cosmic_set_hidden, ::HiddenPage),
        CATEGORIES(R.string.cosmic_set_categories, ::CategoriesPage),
        CATEGORY(R.string.cosmic_set_categories, ::CategoryPage),
    }

    private object Book : PageBook {
        override fun isPlain(activity: Activity) = activity !is HomeSettings

        override fun pageOf(activity: Activity, fragment: Fragment): Page? = when (fragment) {
            is HomeScreenPage -> Page(GalaxyPlanets.ORBIT) { Reading("", null, it.getString(R.string.cosmic_home_settings_line)) }
            is DrawerPage -> Page(GalaxyPlanets.ORBIT) { Reading("", null, it.getString(R.string.cosmic_drawer_settings_line)) }
            else -> null
        }

        override fun planetOf(activity: Activity, fragment: Fragment?) = GalaxyPlanets.ORBIT
    }

    companion object {
        private const val DRAWER = "com.cosmic.launcher.DRAWER_SETTINGS"
        private const val PAGE = "page"
        private const val TITLE = "title"
        private var isInstalled = false

        /** The home screen itself needs none of it, so it waits for the first page. */
        private fun install(app: Application) {
            if (isInstalled) return
            isInstalled = true
            CosmicPages.install(app, Book)
        }

        fun home(context: Context) = open(context, Place.HOME)
        fun drawer(context: Context) = open(context, Place.DRAWER)

        private fun open(context: Context, page: Place) =
            context.startActivity(Intent(context, HomeSettings::class.java).putExtra(PAGE, page.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
}
