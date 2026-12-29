package app.cosmic.home

import android.content.Context
import androidx.annotation.StringRes
import app.cosmic.drawer.AppSense
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo

/** The kinds of app Cosmic tells apart. Each gathers some of the kinds in [AppKinds]. */
enum class AppGroup(@StringRes val label: Int, vararg val pots: String) {
    TALK(R.string.cosmic_group_talk, "COMMUNICATION", "SOCIAL", "DATING"),
    MEDIA(R.string.cosmic_group_media, "MUSIC", "VIDEO", "ENTERTAINMENT", "PHOTOGRAPHY", "ART_AND_DESIGN"),
    WORK(R.string.cosmic_group_work, "PRODUCTIVITY", "BUSINESS", "EVENTS"),
    TRAVEL(R.string.cosmic_group_travel, "MAPS_AND_NAVIGATION", "AUTO_AND_VEHICLES"),
    MONEY(R.string.cosmic_group_money, "FINANCE", "SHOPPING"),
    HEALTH(R.string.cosmic_group_health, "HEALTH_AND_FITNESS", "MEDICAL", "BEAUTY", "SPORTS"),
    READ(R.string.cosmic_group_read, "BOOKS_AND_REFERENCE", "NEWS", "COMICS", "EDUCATION"),
    PLAY(R.string.cosmic_group_play, "GAME"),
    HOME(R.string.cosmic_group_home, "HOUSE_AND_HOME", "FOOD_AND_DRINK", "LIFESTYLE", "PARENTING"),
    TOOLS(R.string.cosmic_group_tools, "TOOLS", "PERSONALIZATION", "WEATHER", "LIBRARIES_AND_DEMO"),
    ;

    companion object {
        /** The group of each of [apps] that belongs to one. Slow the first time: call it away from the screen's thread. */
        fun sort(context: Context, apps: List<AppInfo>): Map<AppInfo, AppGroup> {
            val found = AppSense(context).sort(apps)
            return apps.mapNotNull { app -> found[app.targetPackage]?.let { name -> app to valueOf(name) } }.toMap()
        }
    }
}
