package app.cosmic.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import app.cosmic.core.CosmicStore
import app.cosmic.core.Place
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HourSlot(val time: String, val temp: Double, val code: Int, val isDay: Boolean)

@Serializable
data class DaySlot(val date: String, val max: Double, val min: Double, val code: Int)

@Serializable
data class WeatherReport(
    val place: Place,
    val fetchedAt: Long,
    val temp: Double,
    val feels: Double,
    val humidity: Int,
    val wind: Double,
    val code: Int,
    val isDay: Boolean,
    val fahrenheit: Boolean,
    val hourly: List<HourSlot>,
    val daily: List<DaySlot>,
) {
    /** The same forecast in the other units, so that choosing them needs no new one. */
    fun inUnits(fahrenheit: Boolean): WeatherReport {
        if (fahrenheit == this.fahrenheit) return this
        fun degrees(value: Double) = if (fahrenheit) value * 9 / 5 + 32 else (value - 32) * 5 / 9
        return copy(
            temp = degrees(temp),
            feels = degrees(feels),
            wind = if (fahrenheit) wind / KM_PER_MILE else wind * KM_PER_MILE,
            fahrenheit = fahrenheit,
            hourly = hourly.map { it.copy(temp = degrees(it.temp)) },
            daily = daily.map { it.copy(max = degrees(it.max), min = degrees(it.min)) },
        )
    }

    companion object {
        private const val KM_PER_MILE = 1.609344
        private val FAHRENHEIT_COUNTRIES = setOf("US", "LR", "BS", "BZ", "KY", "PW", "FM", "MH")

        /** What the phone is set to, under its regional preferences or else by its country. */
        fun phoneFahrenheit(locale: Locale = Locale.getDefault()): Boolean = when (locale.getUnicodeLocaleType("mu")) {
            "fahrenhe" -> true
            "celsius" -> false
            else -> locale.country in FAHRENHEIT_COUNTRIES
        }
    }
}

sealed interface WeatherState {
    /** No place chosen yet, so nothing has been requested. */
    data object NoPlace : WeatherState
    data object Loading : WeatherState
    data object Unavailable : WeatherState
    data class Ready(val report: WeatherReport) : WeatherState
}

/**
 * Forecasts from Open-Meteo. Requests go out only once the user has picked a place, and carry
 * coordinates rounded to about a kilometre and nothing else.
 */
class WeatherRepository(private val context: Context, private val store: CosmicStore) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("cosmic_weather", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _state = MutableStateFlow<WeatherState>(WeatherState.NoPlace)
    val state: StateFlow<WeatherState> = _state.asStateFlow()

    init {
        scope.launch {
            store.state.map { it.place to it.fahrenheit }.distinctUntilChanged().collect { (place, _) ->
                if (place == null) {
                    prefs.edit().clear().apply()
                    _state.value = WeatherState.NoPlace
                } else {
                    refresh(force = false)
                }
            }
        }
    }

    /** Called when home comes back into view; does nothing while the forecast is still fresh. */
    fun onResume() {
        scope.launch { refresh(force = false) }
    }

    private suspend fun refresh(force: Boolean) = mutex.withLock {
        val place = store.state.value.place ?: return@withLock
        val fahrenheit = store.state.value.fahrenheit ?: WeatherReport.phoneFahrenheit()
        val cached = cached()?.takeIf { it.place == place }?.inUnits(fahrenheit)
        if (cached != null) _state.value = WeatherState.Ready(cached)
        val age = System.currentTimeMillis() - (cached?.fetchedAt ?: 0L)
        if (!force && cached != null && age in 0 until FRESH_MS) return@withLock
        if (cached == null) _state.value = WeatherState.Loading
        val report = runCatching { fetch(place, fahrenheit) }.getOrNull()
        when {
            report != null -> {
                prefs.edit().putString(KEY, CosmicStore.json.encodeToString(WeatherReport.serializer(), report)).apply()
                _state.value = WeatherState.Ready(report)
            }

            // Keep showing an old forecast for a while rather than nothing.
            cached == null || age > STALE_MS -> _state.value = WeatherState.Unavailable
        }
    }

    private fun cached(): WeatherReport? = prefs.getString(KEY, null)?.let {
        runCatching { CosmicStore.json.decodeFromString(WeatherReport.serializer(), it) }.getOrNull()
    }

    private fun fetch(place: Place, fahrenheit: Boolean): WeatherReport {
        val url = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
            .appendQueryParameter("latitude", place.latitude.toString())
            .appendQueryParameter("longitude", place.longitude.toString())
            .appendQueryParameter(
                "current",
                "temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code,is_day",
            )
            .appendQueryParameter("hourly", "temperature_2m,weather_code,is_day")
            .appendQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min")
            .appendQueryParameter("timezone", "auto")
            .appendQueryParameter("forecast_days", "7")
            .appendQueryParameter("temperature_unit", if (fahrenheit) "fahrenheit" else "celsius")
            .appendQueryParameter("wind_speed_unit", if (fahrenheit) "mph" else "kmh")
            .build().toString()
        val dto = CosmicStore.json.decodeFromString(ForecastDto.serializer(), get(url))
        return WeatherReport(
            place = place,
            fetchedAt = System.currentTimeMillis(),
            temp = dto.current.temp,
            feels = dto.current.feels,
            humidity = dto.current.humidity,
            wind = dto.current.wind,
            code = dto.current.code,
            isDay = dto.current.isDay == 1,
            fahrenheit = fahrenheit,
            hourly = dto.hourly.time.indices.map {
                HourSlot(dto.hourly.time[it], dto.hourly.temp[it], dto.hourly.code[it], dto.hourly.isDay[it] == 1)
            },
            daily = dto.daily.time.indices.map {
                DaySlot(dto.daily.time[it], dto.daily.max[it], dto.daily.min[it], dto.daily.code[it])
            },
        )
    }

    suspend fun search(query: String): Result<List<Place>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = Uri.parse("https://geocoding-api.open-meteo.com/v1/search").buildUpon()
                .appendQueryParameter("name", query.trim())
                .appendQueryParameter("count", "8")
                .appendQueryParameter("language", Locale.getDefault().language)
                .build().toString()
            CosmicStore.json.decodeFromString(SearchDto.serializer(), get(url)).results.map {
                Place(listOfNotNull(it.name, it.region.takeIf { region -> region != it.name }, it.country).joinToString(", "), coarse(it.latitude), coarse(it.longitude))
            }.distinctBy { it.name to (it.latitude to it.longitude) }
        }
    }

    /** The phone's last known position. Needs the coarse location permission; null when it has none. */
    @SuppressLint("MissingPermission")
    suspend fun devicePlace(): Place? = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(LocationManager::class.java)
        val location = runCatching {
            manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull() ?: return@withContext null
        val latitude = coarse(location.latitude)
        val longitude = coarse(location.longitude)
        @Suppress("DEPRECATION")
        val address = runCatching { Geocoder(context).getFromLocation(latitude, longitude, 1)?.firstOrNull() }.getOrNull()
        val name = listOfNotNull(address?.locality ?: address?.subAdminArea, address?.countryName).joinToString(", ")
        Place(name.ifEmpty { "$latitude, $longitude" }, latitude, longitude)
    }

    private fun coarse(value: Double) = round(value * 100) / 100

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        return try {
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val KEY = "report"
        const val FRESH_MS = 30 * 60_000L
        const val STALE_MS = 6 * 60 * 60_000L
    }
}

@Serializable
private data class ForecastDto(val current: CurrentDto, val hourly: HourlyDto, val daily: DailyDto)

@Serializable
private data class CurrentDto(
    @SerialName("temperature_2m") val temp: Double,
    @SerialName("apparent_temperature") val feels: Double,
    @SerialName("relative_humidity_2m") val humidity: Int,
    @SerialName("wind_speed_10m") val wind: Double,
    @SerialName("weather_code") val code: Int,
    @SerialName("is_day") val isDay: Int,
)

@Serializable
private data class HourlyDto(
    val time: List<String>,
    @SerialName("temperature_2m") val temp: List<Double>,
    @SerialName("weather_code") val code: List<Int>,
    @SerialName("is_day") val isDay: List<Int>,
)

@Serializable
private data class DailyDto(
    val time: List<String>,
    @SerialName("weather_code") val code: List<Int>,
    @SerialName("temperature_2m_max") val max: List<Double>,
    @SerialName("temperature_2m_min") val min: List<Double>,
)

@Serializable
private data class SearchDto(val results: List<SearchResultDto> = emptyList())

@Serializable
private data class SearchResultDto(
    val name: String,
    val country: String? = null,
    @SerialName("admin1") val region: String? = null,
    val latitude: Double,
    val longitude: Double,
)
