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
            // Somebody may have asked while there was no home screen.
            answer(launcher)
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
        val asked = Settings.Secure.getString(launcher.contentResolver, PhoneTheme.ASKED).orEmpty()
        if (asked.isEmpty()) return
        runCatching { Settings.Secure.putString(launcher.contentResolver, PhoneTheme.ASKED, "") }
        val theme = CosmicThemes.all.firstOrNull { it.id == asked } ?: return
        launcher.whenLoaded { Travel.to(launcher, theme) }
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
