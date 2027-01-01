package app.cosmic.core

import app.cosmic.ui.Welcome
import app.cosmic.ui.Stage
import kotlinx.coroutines.withContext
import app.cosmic.base.CosmicPrefs
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import android.app.WallpaperManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import com.android.launcher3.LauncherState
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.util.Themes
import com.android.launcher3.util.SystemUiController
import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.AbstractComposeView
import androidx.lifecycle.lifecycleScope
import app.cosmic.home.CosmicHome
import app.cosmic.home.HomeEdits
import app.cosmic.home.LockScreen
import app.cosmic.home.restyleDockButton
import app.cosmic.home.WholePhone
import app.cosmic.home.whenLoaded
import app.cosmic.home.whenSettled
import app.cosmic.ui.CosmicSheets
import app.cosmic.ui.DiscoverHint
import app.cosmic.ui.HomeWallpaper
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.launcher
import app.cosmic.sky.Scenery
import com.android.launcher3.BubbleTextView
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.folder.FolderIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The setup wizard of the phone, which shows its sky as the wallpaper until the phone is set up. */
private const val WIZARD = "com.cosmic.setupwizard"

/**
 * Sits behind the launcher's pages: draws the active theme's background and hosts Cosmic's menus.
 * Also passes theme changes on to the launcher's own views, see [CosmicHome].
 */
class CosmicHomeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AbstractComposeView(context, attrs) {

    val env by lazy(LazyThreadSafetyMode.NONE) { CosmicEnv(context.launcher) }

    /** Changes to what is on the pages and in the dock. */
    val edits by lazy(LazyThreadSafetyMode.NONE) { HomeEdits(context.launcher) }

    val isThemed: Boolean get() = !env.store.skin.value.theme.plain

    /** Whether the phone's own wallpaper is out of sight. */
    val coversWallpaper: Boolean get() = env.store.skin.value.wallpaper != WallpaperKind.PHONE

    private var dock: DockSpec? = null
    private var parts: Set<ThemePart> = emptySet()
    private var mark = true
    private var shownTheme: CosmicTheme? = null

    fun start(launcher: QuickstepLauncher) {
        Scenery.keepHomes()
        env.store.refreshSkin()
        edits.start()
        // Sideways, or with the dock turned off, the profile has none whatever the theme says.
        dock = launcher.deviceProfile.cosmicDock ?: CosmicHome.dock(launcher)
        parts = env.store.skin.value.parts
        mark = env.store.skin.value.look.mark
        shownTheme = env.store.skin.value.theme
        tintPageDots(launcher)
        launcher.lifecycleScope.launch { env.store.skin.collect { onSkin(launcher) } }
        launcher.lifecycleScope.launch { followOnLockScreen(launcher) }
        launcher.lifecycleScope.launch { followPhoneWallpaper(launcher) }
        launcher.lifecycleScope.launch { WholePhone.follow(launcher) }
        launcher.lifecycleScope.launch {
            launcher.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                repeat(20) {
                    delay(700)
                    if (Welcome.showOnce(launcher)) return@repeatOnLifecycle
                }
            }
        }
        launcher.lifecycleScope.launch(Dispatchers.IO) { env.store.sweepFiles() }
    }

    /** Keeps the lock screen in step for themes that ask for it, once a choice has settled. */
    @OptIn(FlowPreview::class)
    private suspend fun followOnLockScreen(launcher: QuickstepLauncher) {
        env.store.skin.distinctUntilChangedBy { it.theme.id to it.look.wallpaper }.drop(1).debounce(1500).collect {
            if (!it.look.wallpaper.lockToo || !LockScreen.canFollow(it)) return@collect
            if (!LockScreen.set(launcher, it)) edits.say(R.string.cosmic_lock_failed)
        }
    }

    /** Whoever chooses a wallpaper in Android's own settings wants to see it, whatever the theme draws. */
    private suspend fun followPhoneWallpaper(launcher: QuickstepLauncher) = launcher.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        val prefs = CosmicPrefs.getInstance(launcher)
        val now = withContext(Dispatchers.IO) {
            runCatching {
                val wallpaper = WallpaperManager.getInstance(launcher)
                // The sky of the setup is still there, and goes by itself. Nobody has chosen what comes after it.
                if (wallpaper.wallpaperInfo?.packageName == WIZARD) 0 else wallpaper.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            }.getOrDefault(0)
        }
        val before = prefs.phoneWallpaper
        if (now == before) return@repeatOnLifecycle
        prefs.phoneWallpaper = now
        if (before == 0 || now <= 0) return@repeatOnLifecycle
        env.store.run {
            updateLook(skin.value.theme.id) { it.copy(wallpaper = it.wallpaper.copy(kind = WallpaperKind.PHONE, darken = null, lockToo = false)) }
        }
    }

    private fun onSkin(launcher: QuickstepLauncher) {
        val wanted = CosmicHome.dock(launcher)
        if (shownTheme != env.store.skin.value.theme) {
            shownTheme = env.store.skin.value.theme
            env.sky.arrive(1.25f)
            launcher.rotationHelper.onCosmicThemeChanged()
        }
        matchNight(launcher)
        val shown = env.store.skin.value.parts
        val marked = env.store.skin.value.look.mark
        if (shown != parts || marked != mark) {
            parts = shown
            mark = marked
            edits.onPartsChanged()
        }
        if (wanted == dock) {
            restyle(launcher)
        } else {
            // A different dock changes where everything goes, so the pages are laid out afresh.
            dock = wanted
            InvariantDeviceProfile.INSTANCE.get(launcher).onConfigChanged()
            tintPageDots(launcher)
        }
    }

    /**
     * Light and dark colours are read when the launcher is made, so going from one to the other makes it
     * again. That waits until nothing is open, or it would close what the change was made in.
     */
    private fun matchNight(launcher: QuickstepLauncher) {
        nightJob?.cancel()
        if (CosmicHome.wantsNight(launcher) == launcher.madeForNight) return
        nightJob = launcher.lifecycleScope.launch {
            var quiet = 0
            while (quiet < 3) {
                delay(120)
                val busy = env.sheet != null || AbstractFloatingView.getTopOpenView(launcher) != null ||
                    !launcher.isInState(LauncherState.NORMAL) || launcher.dragController.isDragging
                quiet = if (busy) 0 else quiet + 1
            }
            launcher.recreate()
        }
    }

    private var nightJob: Job? = null

    /** Recolours what is already on the home screen. */
    private fun restyle(launcher: QuickstepLauncher) {
        launcher.workspace.mapOverItems { info, view ->
            CosmicHome.style(view, inDock = info?.container == Favorites.CONTAINER_HOTSEAT)
            when (view) {
                is BubbleTextView -> if (!isThemed) view.refreshCosmicIcon()

                is FolderIcon -> {
                    view.updatePreviewItems { true }
                    view.folder?.mapOverItems { _, item ->
                        (item as? BubbleTextView)?.refreshCosmicIcon()
                        false
                    }
                }
            }
            false
        }
        launcher.hotseat.onCosmicSkinChanged()
        launcher.hotseat.dockButton?.restyleDockButton()
        tintPageDots(launcher)
    }

    private fun tintPageDots(launcher: QuickstepLauncher) {
        val darkIcons = if (isThemed) CosmicHome.isBright(launcher) else Themes.getAttrBoolean(launcher, R.attr.isWorkspaceDarkText)
        launcher.systemUiController?.updateUiState(SystemUiController.UI_STATE_BASE_WINDOW, darkIcons)
        val dots = launcher.workspace.pageIndicator
        dots.setPaintColor(CosmicHome.ink(launcher))
        (dots as View).invalidate()
    }

    @Composable
    override fun Content() = CosmicSurface(env) {
        HomeWallpaper()
        Stage(env)
        DiscoverHint()
        CosmicSheets()
    }
}
