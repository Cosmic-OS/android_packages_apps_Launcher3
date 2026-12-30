package app.cosmic.home

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import app.cosmic.core.CosmicThemes
import app.cosmic.core.Skin
import app.cosmic.data.WeatherState
import app.cosmic.ui.degrees
import app.cosmic.ui.skyName
import app.cosmic.world.PhoneTheme
import app.cosmic.world.PhoneWeather
import app.cosmic.world.Worlds
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/** Tells the rest of the phone which theme is worn and what the weather is, and changes it when the drawer's row of planets asks for another. */
object WholePhone {
    suspend fun follow(launcher: QuickstepLauncher): Nothing = coroutineScope {
        val resolver = launcher.contentResolver
        // Somebody may have asked while there was no home screen. Before anything is told, or the phone would hear of the old theme once more.
        answer(launcher)
        launch {
            launcher.cosmicHome.env.store.skin.map(::worn).distinctUntilChanged().collect { theme ->
                UI_HELPER_EXECUTOR.execute {
                    runCatching { Settings.Secure.putString(resolver, PhoneTheme.WORN, theme.toString()) }
                        .onFailure { Log.w("CosmicWholePhone", "The phone can't be told", it) }
                }
            }
        }
        launch {
            launcher.cosmicHome.env.weather.state.mapNotNull { told(launcher, it) }.distinctUntilChanged().collect { weather ->
                UI_HELPER_EXECUTOR.execute {
                    runCatching { Settings.Secure.putString(resolver, PhoneWeather.SETTING, weather) }
                        .onFailure { Log.w("CosmicWholePhone", "The weather can't be told", it) }
                }
            }
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = answer(launcher)
        }
        resolver.registerContentObserver(Settings.Secure.getUriFor(PhoneTheme.ASKED), false, observer)
        try {
            awaitCancellation()
        } finally {
            resolver.unregisterContentObserver(observer)
        }
    }

    /** The weather in a few words, nothing if there is none, and null while that isn't known yet. */
    private fun told(launcher: QuickstepLauncher, state: WeatherState): String? = when (state) {
        is WeatherState.Ready -> state.report.run { PhoneWeather(fetchedAt, "${degrees(temp)} ${launcher.getString(skyName(code))}").toString() }
        WeatherState.Loading -> null
        else -> ""
    }

    private fun answer(launcher: QuickstepLauncher) {
        val resolver = launcher.contentResolver
        val store = launcher.cosmicHome.env.store
        val dock = Settings.Secure.getString(resolver, PhoneTheme.DOCK_ASKED).orEmpty()
        val asked = Settings.Secure.getString(resolver, PhoneTheme.ASKED).orEmpty()
        val theme = CosmicThemes.all.firstOrNull { it.id == asked }
        val picked = dock.split(PhoneTheme.DOCK_SEPARATOR).mapNotNull { runCatching { ComponentKey.fromString(it) }.getOrNull() }

        // Only setting the phone up asks about the dock. The launcher runs by then and has filled a home nobody has seen.
        if (dock.isNotEmpty() && store.state.value.run { !welcomed && pages.isEmpty() }) {
            store.update { state ->
                state.copy(
                    themeId = theme?.id ?: state.themeId,
                    picked = picked.map { it.toString() }.ifEmpty { state.picked },
                    dockChosen = true,
                    fillAgain = true,
                )
            }
            answered(launcher, PhoneTheme.ASKED, asked)
            answered(launcher, PhoneTheme.DOCK_ASKED, dock)
            Travel.show(launcher, Travel.firstOrder(CosmicThemes.byId(store.state.value.themeId)), 0)
            launcher.model.forceReload("Cosmic")
            return
        }
        // The home screen may be made again before this is done, and then has to find it still asked for.
        if (asked.isNotEmpty()) launcher.whenLoaded {
            theme?.let { Travel.to(launcher, it) }
            answered(launcher, PhoneTheme.ASKED, asked)
        }
        if (dock.isNotEmpty()) launcher.whenLoaded {
            if (picked.isNotEmpty()) launcher.cosmicHome.edits.setDock(picked, undo = false)
            answered(launcher, PhoneTheme.DOCK_ASKED, dock)
        }
    }

    /** Forgets what was [asked] for in [setting], unless it is something else by now. */
    private fun answered(launcher: QuickstepLauncher, setting: String, asked: String) {
        if (asked.isEmpty() || Settings.Secure.getString(launcher.contentResolver, setting) != asked) return
        runCatching { Settings.Secure.putString(launcher.contentResolver, setting, "") }
    }

    private fun worn(skin: Skin): PhoneTheme {
        val world = Worlds.byId(skin.theme.id)
        val gas = world.gas != null
        return PhoneTheme(
            world,
            skin.palette.accent,
            shell = skin.palette.glow.takeIf { gas },
            heart = skin.palette.ember.takeIf { gas },
            glass = skin.look.glass,
        )
    }
}
