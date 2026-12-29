package app.cosmic.drawer

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.WorkerThread
import app.cosmic.base.AppKinds
import app.cosmic.home.AppGroup
import com.android.launcher3.model.data.AppInfo
import java.util.Locale
import kotlin.math.ln

/**
 * Works out which category an app belongs to, on this phone and with nothing sent anywhere.
 *
 * Everything known about an app is a clue: the list of known apps, what it says of itself, what it can
 * open, what it asks permission for and the words in its name. Each clue speaks for a category with a
 * weight. Apps that were moved by hand teach it: their clues then speak for the category they were put
 * in, also when that is one of someone's own. An app is only sorted if one category is clearly ahead.
 */
class AppSense(private val context: Context) {
    private val packages = context.packageManager

    /** The clues about one app. */
    private class Clues(val known: AppGroup?, val traits: Set<String>)

    private val seen = HashMap<String, Clues>()
    private var answers: Map<String, Set<String>>? = null

    /** The category of each package that has a clear one. [taught] are those that were chosen by hand. */
    @WorkerThread
    @Synchronized
    fun sort(apps: List<AppInfo>, taught: Map<String, String> = emptyMap()): Map<String, String> {
        val names = apps.mapNotNullTo(LinkedHashSet()) { it.targetPackage }
        val fresh = names - seen.keys
        if (fresh.isNotEmpty()) {
            answers = null
            val known = HashMap<String, AppGroup>()
            val kinds = AppKinds.get(context)
            AppGroup.entries.forEach { group ->
                group.pots.forEach { pot -> kinds.of(pot, apps).forEach { app -> app.targetPackage?.let { known.putIfAbsent(it, group) } } }
            }
            val titles = apps.associate { it.targetPackage to it.title?.toString().orEmpty() }
            fresh.forEach { seen[it] = Clues(known[it], traits(it, titles[it].orEmpty())) }
        }
        seen.keys.retainAll(names)
        val lessons = Lessons(taught.mapNotNull { (name, category) -> seen[name]?.let { it.traits to category } })
        return names.mapNotNull { name -> decide(seen.getValue(name), lessons)?.let { name to it } }.toMap()
    }

    private fun decide(clues: Clues, lessons: Lessons): String? {
        val votes = HashMap<String, Float>()
        clues.known?.let { votes.merge(it.name, KNOWN, Float::plus) }
        clues.traits.forEach { trait -> WEIGHTS[trait]?.let { (group, weight) -> votes.merge(group.name, weight, Float::plus) } }
        lessons.vote(clues.traits, votes)
        val ranked = votes.entries.sortedByDescending { it.value }
        val best = ranked.firstOrNull() ?: return null
        val next = ranked.getOrNull(1)?.value ?: 0f
        return best.key.takeIf { best.value >= ENOUGH && best.value - next >= CLEAR }
    }

    /** What the apps that were moved by hand have in common, category by category. */
    private class Lessons(examples: List<Pair<Set<String>, String>>) {
        private val total = examples.groupingBy { it.second }.eachCount()
        private val with = HashMap<String, HashMap<String, Int>>()

        init {
            examples.forEach { (traits, category) -> traits.forEach { with.getOrPut(it) { HashMap() }.merge(category, 1, Int::plus) } }
        }

        fun vote(traits: Set<String>, votes: HashMap<String, Float>) {
            if (total.isEmpty()) return
            val all = total.values.sum()
            traits.forEach { trait ->
                val here = with[trait] ?: return@forEach
                val often = here.values.sum()
                here.forEach { (category, times) ->
                    if (category.isEmpty()) return@forEach
                    // How much likelier the trait makes the category than it is anyway, smoothed as examples are few.
                    val given = (times + 0.5f) / (often + 1f)
                    val anyway = (total.getValue(category) + 0.5f) / (all + 1f)
                    val says = ln(given / anyway).coerceIn(0f, 2f) + if (often == times) 0.4f * times.coerceAtMost(4) else 0f
                    votes.merge(category, says * if (trait.startsWith("maker:")) 1.4f else 1f, Float::plus)
                }
            }
        }
    }

    private fun traits(name: String, title: String): Set<String> {
        val traits = HashSet<String>()
        runCatching { packages.getPackageInfo(name, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())) }.getOrNull()?.let { info ->
            info.applicationInfo?.category?.let { if (it != ApplicationInfo.CATEGORY_UNDEFINED) traits += "says:$it" }
            info.requestedPermissions?.forEach { traits += "asks:" + it.substringAfterLast('.').let { p -> if ("health" in it) "HEALTH" else p } }
        }
        (answers ?: abilities().also { answers = it }).forEach { (ability, able) -> if (name in able) traits += "opens:$ability" }
        name.split('.').takeIf { it.size > 2 }?.let { traits += "maker:${it[0]}.${it[1]}" }
        words("$title ${name.substringAfter('.')}").forEach { word -> traits += "word:" + (STEMS.firstOrNull { word.startsWith(it) } ?: word) }
        return traits
    }

    /** "myBank" and "my_bank" are the same two words. */
    private fun words(text: String) =
        text.replace(Regex("(\\p{Ll})(\\p{Lu})"), "$1 $2").lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 && it !in EMPTY }

    /** Which packages can open what. Asked once for all apps. */
    private fun abilities(): Map<String, Set<String>> {
        fun activities(intent: Intent) = packages.queryIntentActivities(intent, 0).mapTo(HashSet()) { it.activityInfo.packageName }
        fun services(action: String) = packages.queryIntentServices(Intent(action), 0).mapTo(HashSet()) { it.serviceInfo.packageName }
        fun view(link: String) = activities(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        fun open(type: String) = activities(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://any/any"), type))
        fun main(category: String) = activities(Intent(Intent.ACTION_MAIN).addCategory(category))
        return mapOf(
            "sms" to activities(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))),
            "mail" to activities(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))),
            "call" to activities(Intent(Intent.ACTION_DIAL)),
            "calls" to services("android.telecom.ConnectionService"),
            "place" to view("geo:0,0"),
            "taxi" to view("google.navigation:q=a"),
            "pay" to view("upi://pay"),
            "tap" to services("android.nfc.cardemulation.action.HOST_APDU_SERVICE"),
            "song" to open("audio/mpeg"),
            "film" to open("video/mp4"),
            "photo" to open("image/jpeg"),
            "player" to services("android.media.browse.MediaBrowserService"),
            "book" to open("application/epub+zip"),
            "paper" to open("application/pdf"),
            "table" to open("text/csv"),
            "date" to main(Intent.CATEGORY_APP_CALENDAR),
            "files" to main(Intent.CATEGORY_APP_FILES),
            "sum" to main(Intent.CATEGORY_APP_CALCULATOR),
            "web" to activities(Intent(Intent.ACTION_VIEW, Uri.parse("http:")).addCategory(Intent.CATEGORY_BROWSABLE)),
            "search" to activities(Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)),
            "keys" to services("android.view.InputMethod"),
            "vpn" to services("android.net.VpnService"),
            "device" to services("android.service.controls.ControlsProviderService"),
        )
    }

    companion object {
        /** An app on the list of known ones is only moved by a lot of clues, or a clear lesson. */
        private const val KNOWN = 6f
        private const val ENOUGH = 2.5f
        private const val CLEAR = 0.75f

        private val EMPTY = setOf("app", "apps", "android", "com", "google", "mobile", "the", "for", "and", "org", "net", "main", "lite", "pro", "free", "my")

        private val WEIGHTS: Map<String, Pair<AppGroup, Float>> = HashMap<String, Pair<AppGroup, Float>>().apply {
            fun of(group: AppGroup, weight: Float, prefix: String, vararg traits: String) = traits.forEach { put("$prefix:$it", group to weight) }
            fun says(group: AppGroup, weight: Float, vararg kinds: Int) = kinds.forEach { put("says:$it", group to weight) }
            says(AppGroup.PLAY, 8f, ApplicationInfo.CATEGORY_GAME)
            says(AppGroup.MEDIA, 3.5f, ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE)
            says(AppGroup.TALK, 3.5f, ApplicationInfo.CATEGORY_SOCIAL)
            says(AppGroup.READ, 3.5f, ApplicationInfo.CATEGORY_NEWS)
            says(AppGroup.TRAVEL, 3.5f, ApplicationInfo.CATEGORY_MAPS)
            says(AppGroup.WORK, 2.5f, ApplicationInfo.CATEGORY_PRODUCTIVITY)
            says(AppGroup.TOOLS, 2.5f, ApplicationInfo.CATEGORY_ACCESSIBILITY)
            of(AppGroup.TALK, 3f, "opens", "sms", "call", "calls")
            of(AppGroup.TALK, 2f, "opens", "mail")
            of(AppGroup.TRAVEL, 2.5f, "opens", "place", "taxi")
            of(AppGroup.MONEY, 4f, "opens", "pay")
            of(AppGroup.MONEY, 1.5f, "opens", "tap")
            of(AppGroup.MEDIA, 2f, "opens", "song", "film", "player")
            of(AppGroup.MEDIA, 1.2f, "opens", "photo")
            of(AppGroup.READ, 2.5f, "opens", "book")
            of(AppGroup.WORK, 1.2f, "opens", "paper", "table")
            of(AppGroup.WORK, 2.5f, "opens", "date")
            of(AppGroup.TOOLS, 2.5f, "opens", "files", "sum", "keys", "vpn", "web", "search")
            of(AppGroup.HOME, 3f, "opens", "device")
            fun asks(group: AppGroup, weight: Float, vararg names: String) = names.forEach { put("asks:" + it.substringAfterLast('.'), group to weight) }
            asks(AppGroup.HEALTH, 2f, Manifest.permission.BODY_SENSORS)
            asks(AppGroup.HEALTH, 1f, Manifest.permission.ACTIVITY_RECOGNITION)
            put("asks:HEALTH", AppGroup.HEALTH to 2.5f)
            asks(AppGroup.TALK, 1f, Manifest.permission.MANAGE_OWN_CALLS, Manifest.permission.READ_CALL_LOG)
            asks(AppGroup.WORK, 0.6f, Manifest.permission.WRITE_CALENDAR)
            asks(AppGroup.TOOLS, 1f, Manifest.permission.WRITE_SETTINGS, Manifest.permission.KILL_BACKGROUND_PROCESSES)
            fun words(group: AppGroup, vararg words: String) = of(group, 2.6f, "word", *words)
            words(AppGroup.TALK, "chat", "messag", "mail", "call", "phone", "dialer", "contact", "social", "meet", "talk", "sms", "dating", "voip", "messenger")
            words(AppGroup.MEDIA, "music", "video", "photo", "gallery", "camera", "player", "movie", "film", "stream", "podcast", "radio", "tv", "song", "audio", "recorder", "draw", "paint", "audiofx", "cinema")
            words(AppGroup.WORK, "note", "calendar", "office", "docs", "sheet", "slides", "document", "scan", "pdf", "task", "todo", "work", "team", "project", "meeting", "job", "resume")
            words(AppGroup.TRAVEL, "map", "navigat", "travel", "flight", "hotel", "taxi", "cab", "ride", "train", "rail", "bus", "metro", "airline", "trip", "booking", "parking", "fuel", "car", "drive")
            words(AppGroup.MONEY, "bank", "pay", "wallet", "money", "finance", "invest", "stock", "crypto", "loan", "insur", "tax", "upi", "shop", "store", "market", "sale", "deal", "bill", "budget", "trading", "mutual")
            words(AppGroup.HEALTH, "health", "fitness", "workout", "gym", "yoga", "doctor", "medic", "pharm", "period", "sleep", "diet", "calorie", "steps", "run", "sport", "cricket", "football", "medit")
            words(AppGroup.READ, "news", "book", "read", "comic", "learn", "school", "course", "exam", "dictionary", "translat", "language", "kindle", "magazine", "study", "university", "wiki", "library", "educat")
            words(AppGroup.PLAY, "game", "puzzle", "chess", "ludo", "racing", "quiz", "arcade", "casino", "poker", "rummy", "solitaire", "sudoku")
            words(AppGroup.HOME, "home", "food", "recipe", "kitchen", "grocery", "deliver", "restaurant", "cook", "baby", "parent", "pet", "garden", "light", "smart", "thermostat", "furniture")
            words(AppGroup.TOOLS, "setting", "calculat", "clock", "alarm", "file", "clean", "vpn", "keyboard", "launcher", "wallpaper", "weather", "browser", "compass", "torch", "flashlight", "backup", "battery", "authenticat", "password", "remote", "update", "terminal", "manager", "tool", "util")
        }

        /** Beginnings that stand for the whole word. */
        private val STEMS = WEIGHTS.keys.filter { it.startsWith("word:") }.map { it.removePrefix("word:") }.filter { it.length > 3 }.sortedByDescending { it.length }

        @Volatile private var instance: AppSense? = null

        fun get(context: Context): AppSense =
            instance ?: synchronized(this) { instance ?: AppSense(context.applicationContext).also { instance = it } }
    }
}
