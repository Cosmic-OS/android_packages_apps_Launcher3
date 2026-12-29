package app.cosmic.core

import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.Backdrop
import com.android.launcher3.LauncherState
import android.speech.RecognizerIntent
import android.content.ComponentName
import app.cosmic.motion.SkyMotion
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.lifecycleScope
import app.cosmic.data.CalendarRepository
import app.cosmic.data.NowPlayingRepository
import app.cosmic.data.WeatherRepository
import app.cosmic.home.AtHome
import app.cosmic.ui.LocalFont
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.R
import com.android.launcher3.util.SystemUiController
import com.android.launcher3.util.Themes
import kotlinx.coroutines.launch

val LocalCosmic = staticCompositionLocalOf<CosmicEnv> { error("Only available inside CosmicSurface") }

/** The menus and dialogs Cosmic can show over the home screen. */
sealed interface CosmicSheet {
    data class Customise(val tab: String = "") : CosmicSheet {
        companion object {
            const val ICONS = "icons"
            const val DOCK = "dock"
            const val PARTS = "parts"
            const val LOOK = "look"
            const val MORE = "more"
        }
    }

    data object Wallpaper : CosmicSheet
    data object WeatherPlace : CosmicSheet
    data object Tasks : CosmicSheet
    data object Notes : CosmicSheet
}

/** What themes and built-in widgets can use: shared data, and the launcher actions behind it. */
@Stable
class CosmicEnv(val launcher: QuickstepLauncher) {

    private val app = launcher.applicationContext

    val store = CosmicStore.get(app)
    val weather = WeatherRepository(app, store)
    val calendar = CalendarRepository(app)
    val media = NowPlayingRepository(app)

    var sheet by mutableStateOf<CosmicSheet?>(null)

    /** The sky as glass sees it. */
    val backdrop = Backdrop()

    /** What the living wallpaper is doing. */
    val sky = SkyMotion(app)

    /** How far along the pages are, from 0 to 1, for a wallpaper that moves with them. */
    var pageOffset by mutableFloatStateOf(0f)

    /** How far a swipe towards Discover has come: 1 is far enough to open it. */
    var discoverPull by mutableFloatStateOf(0f)

    fun onResume() {
        AtHome.onResume(launcher)
        sky.refresh()
        sky.arrive(1.06f)
        weather.onResume()
        calendar.refresh()
        media.refresh()
    }

    fun close() {
        calendar.close()
        media.close()
    }

    /** What the wallpaper asks of the status bar's icons. Null leaves it to the launcher. */
    private var darkOnWallpaper: Boolean? = null

    /** What the person chose, see [BarIcons]. */
    private var chosenIcons = BarIcons.AUTO

    fun setDarkStatusIcons(dark: Boolean?) {
        darkOnWallpaper = dark
        updateStatusIcons()
    }

    fun chooseStatusIcons(choice: String) {
        chosenIcons = choice
        updateStatusIcons()
    }

    private fun updateStatusIcons() {
        val dark = when (chosenIcons) {
            BarIcons.LIGHT -> false
            BarIcons.DARK -> true
            else -> darkOnWallpaper ?: Themes.getAttrBoolean(launcher, R.attr.isWorkspaceDarkText)
        }
        launcher.systemUiController?.updateUiState(SystemUiController.UI_STATE_BASE_WINDOW, dark)
    }

    /** Opens the drawer with its search ready to be typed in. */
    fun search() {
        launcher.stateManager.goToState(LauncherState.ALL_APPS, true)
        launcher.appsView!!.searchUiManager.editText?.showKeyboard()
    }

    /** Whatever listens on this phone, or null. */
    fun voiceSearch(): Intent? = Intent(RecognizerIntent.ACTION_WEB_SEARCH).takeIf(::isAnswered)

    /** The camera search of whichever app has it, or null. */
    fun lens(): Intent? =
        Intent.makeMainActivity(ComponentName("com.google.ar.lens", "com.google.vr.apps.ornament.app.lens.LensLauncherActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).takeIf(::isAnswered)

    private fun isAnswered(intent: Intent) = app.packageManager.resolveActivity(intent, 0) != null

    fun openPhoneWallpaper() = open(Intent(Intent.ACTION_SET_WALLPAPER))

    fun openNotificationAccess() = open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openCalendarEvent(id: Long) = open(
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)),
    )

    fun openApp(packageName: String) {
        app.packageManager.getLaunchIntentForPackage(packageName)?.let(::open)
    }

    fun open(intent: Intent) = guard { launcher.startActivity(intent) }

    private inline fun guard(block: () -> Unit) {
        try {
            block()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(launcher, R.string.cosmic_cannot_open, Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(launcher, R.string.cosmic_cannot_open, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Gives [content] the active theme and the shared data. Everything Cosmic draws is inside one. */
@Composable
fun CosmicSurface(env: CosmicEnv, content: @Composable () -> Unit) {
    val skin by env.store.skin.collectAsState()
    CompositionLocalProvider(
        LocalCosmic provides env,
        LocalSkin provides skin,
        LocalFont provides skin.body.family,
        LocalBackdrop provides if (skin.wallpaper == WallpaperKind.PHONE) null else env.backdrop,
        content = content,
    )
}

/** The colour of the status bar's icons, as saved. */
object BarIcons {
    /** Whatever can be read on what is behind them. */
    const val AUTO = "auto"
    const val LIGHT = "light"
    const val DARK = "dark"
}
