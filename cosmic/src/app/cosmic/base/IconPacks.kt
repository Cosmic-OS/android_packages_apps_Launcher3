package app.cosmic.base

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.annotation.WorkerThread
import java.io.IOException
import java.time.LocalDate
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

/** Reads icon packs made for launchers: an app with a list, appfilter, of which drawing goes with which app. */
object IconPacks {
    private const val TAG = "IconPacks"

    /** What packs answer to. */
    val intents =
        listOf(
            Intent("com.novalauncher.THEME"),
            Intent("org.adw.launcher.icons.ACTION_PICK_ICON"),
            Intent("com.dlto.atom.launcher.THEME"),
            Intent(Intent.ACTION_MAIN).addCategory("com.anddoes.launcher.THEME"),
        )

    private class Pack(val resources: Resources, val name: String, val icons: Map<ComponentName, String>, val days: Map<ComponentName, String>)

    private val packs = HashMap<String, Pack?>()

    @WorkerThread
    fun icon(context: Context, packageName: String, app: ComponentName): Drawable? {
        val pack = synchronized(packs) { packs.getOrPut(packageName) { read(context, packageName) } } ?: return null
        val name = pack.days[app]?.let { it + LocalDate.now().dayOfMonth } ?: pack.icons[app] ?: return null
        val id = pack.resources.getIdentifier(name, "drawable", pack.name)
        if (id == 0) return null
        return try {
            pack.resources.getDrawableForDensity(id, context.resources.configuration.densityDpi, null)
        } catch (e: Resources.NotFoundException) {
            null
        }
    }

    /** Forgets a pack that was changed or removed. */
    fun forget(packageName: String) {
        synchronized(packs) { packs.remove(packageName) }
    }

    private fun read(context: Context, packageName: String): Pack? =
        try {
            val resources = context.packageManager.getResourcesForApplication(packageName)
            val icons = HashMap<ComponentName, String>()
            val days = HashMap<ComponentName, String>()
            val id = resources.getIdentifier("appfilter", "xml", packageName)
            if (id != 0) {
                resources.getXml(id).use { fill(it, icons, days) }
            } else {
                resources.assets.open("appfilter.xml").use { file ->
                    fill(XmlPullParserFactory.newInstance().newPullParser().apply { setInput(file, "UTF-8") }, icons, days)
                }
            }
            Pack(resources, packageName, icons, days)
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
            null
        } catch (e: IOException) {
            Log.w(TAG, "No list in $packageName", e)
            null
        } catch (e: XmlPullParserException) {
            Log.w(TAG, "Broken list in $packageName", e)
            null
        }

    private fun fill(list: XmlPullParser, icons: MutableMap<ComponentName, String>, days: MutableMap<ComponentName, String>) {
        while (list.next() != XmlPullParser.END_DOCUMENT) {
            if (list.eventType != XmlPullParser.START_TAG) continue
            val changesDaily = list.name == "calendar"
            if (!changesDaily && list.name != "item") continue
            val app = list.getAttributeValue(null, "component")?.removePrefix("ComponentInfo{")?.removeSuffix("}")
            val drawing = list.getAttributeValue(null, if (changesDaily) "prefix" else "drawable") ?: continue
            val component = app?.let(ComponentName::unflattenFromString) ?: continue
            if (changesDaily) days[component] = drawing else icons[component] = drawing
        }
    }
}
