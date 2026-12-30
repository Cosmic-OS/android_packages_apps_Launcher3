package app.cosmic.home

import app.cosmic.core.DockStyle
import android.provider.Settings
import android.provider.AlarmClock
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Process
import android.provider.MediaStore
import app.cosmic.core.CosmicStore
import app.cosmic.core.CosmicTheme
import app.cosmic.core.CosmicThemes
import app.cosmic.core.Look
import app.cosmic.core.Skin
import app.cosmic.core.ThemePages
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.AutoInstallsLayout
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.pm.UserCache
import com.android.launcher3.provider.LauncherDbUtils.SQLiteTransaction
import com.android.launcher3.provider.LauncherDbUtils.tableExists
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.GridOccupancy
import com.android.launcher3.widget.LauncherWidgetHolder

/**
 * Fills a theme's home screen on the first visit: the dock from the apps chosen for one, or else this
 * phone's everyday apps, and a row on the second page with those that didn't fit.
 */
private class FirstHome(
    context: Context,
    holder: LauncherWidgetHolder,
    callback: LayoutParserCallback,
    private val skin: Skin,
    private val columns: Int,
    private val rows: Int,
) : AutoInstallsLayout(context, holder, callback, context.resources, 0, "") {

    override fun loadLayout(db: SQLiteDatabase): Int {
        val me = Process.myUserHandle()
        val everyday = everydayApps(mContext).map { ComponentKey(it, me) }
        val picked = CosmicStore.get(mContext).state.value.picked.mapNotNull { runCatching { ComponentKey.fromString(it) }.getOrNull() }
            .filter { it.user != me || isHere(it.componentName) }
        val style = skin.dock.style
        val chosen = picked.ifEmpty { everyday }
        val dock = chosen.take(minOf(style.slots, if (picked.isEmpty()) USUAL else style.slots))
        val row = (picked + everyday).distinct().filter { it !in dock }

        fun insert(app: ComponentKey, container: Int, screen: Int, x: Int, y: Int) {
            val values = ContentValues().apply {
                put(Favorites._ID, mCallback.generateNewItemId())
                put(Favorites.CONTAINER, container)
                put(Favorites.SCREEN, screen)
                put(Favorites.CELLX, x)
                put(Favorites.CELLY, y)
                put(Favorites.SPANX, 1)
                put(Favorites.SPANY, 1)
                put(Favorites.PROFILE_ID, UserCache.INSTANCE.get(mContext).getSerialNumberForUser(app.user))
                put(Favorites.ITEM_TYPE, Favorites.ITEM_TYPE_APPLICATION)
                put(Favorites.TITLE, titleOf(app.componentName))
                put(Favorites.INTENT, AppInfo.makeLaunchIntent(app.componentName).toUri(0))
            }
            mCallback.insertAndCheck(db, values)
        }
        // The dock keeps an app's place in the screen column.
        dock.forEachIndexed { rank, app -> insert(app, Favorites.CONTAINER_HOTSEAT, rank, rank, 0) }
        val left = ArrayDeque(row)
        // Fills the lowest row of a page that has room with the next apps.
        fun fill(page: Int) {
            val covered = ThemePages.covered(skin, page, columns, rows)
            val free = (rows - 1 downTo 0).firstNotNullOfOrNull { y ->
                (0 until columns).filter { covered?.get(it)?.get(y) != true }.map { it to y }.ifEmpty { null }
            }
            free?.forEach { (x, y) -> left.removeFirstOrNull()?.let { insert(it, Favorites.CONTAINER_DESKTOP, page, x, y) } }
        }
        // Launchpad's first page is mostly sky, with room for a row of apps.
        if (skin.theme.id == CosmicThemes.LAUNCHPAD) fill(0)
        fill(1)
        return dock.size + row.size - left.size
    }

    private fun isHere(app: ComponentName) = runCatching { mPackageManager.getActivityInfo(app, 0) }.isSuccess

    private fun titleOf(app: ComponentName) =
        runCatching { mPackageManager.getActivityInfo(app, 0).loadLabel(mPackageManager).toString() }.getOrDefault("")
}

/** How many everyday apps are in the dock of someone who didn't choose. */
private const val USUAL = 4

/** Whatever this phone uses to call, text, mail, browse, plan and take pictures. */
internal fun everydayApps(context: Context): List<ComponentName> = listOf(
    Intent(Intent.ACTION_DIAL),
    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
    Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MAPS),
    Intent(AlarmClock.ACTION_SHOW_ALARMS),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_FILES),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR),
    Intent(Settings.ACTION_SETTINGS),
).mapNotNull { intent ->
    val packageName = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
    packageName?.let(context.packageManager::getLaunchIntentForPackage)?.component
}.distinct()

/**
 * Every theme has a home of its own. The launcher only knows its table of favorites, so that holds the
 * home of the theme that is showing, and the others wait in tables of their own.
 */
object HomeLayouts {
    /** The home of the theme whose id follows. */
    private const val HOME = "cosmic_home_"

    /** Says whose home the favorites are. Not named like the tables that hold one. */
    private const val OPEN_TABLE = "cosmicopen"

    /** The dock on its way from one theme to the next, and what the last one had no room for. */
    private const val DOCK = "cosmic_dock"
    private const val SPARE = "cosmic_spare"

    /** The home as it was before themes drew their parts themselves. Kept in case it is missed. */
    private const val BEFORE_PARTS = "cosmic_before_parts"

    /** Null on Launchpad, which starts the way stock does. */
    @JvmStatic
    fun loader(
        context: Context,
        holder: LauncherWidgetHolder,
        callback: AutoInstallsLayout.LayoutParserCallback,
        columns: Int,
        rows: Int,
    ): AutoInstallsLayout? = CosmicHome.skin(context)?.let { FirstHome(context, holder, callback, it, columns, rows) }

    /**
     * Before the launcher reads its favorites: makes them the home of the theme that is showing, and puts
     * away the one that was there. [empty] says that the launcher has just started a new database. True
     * means that there is nothing in this home yet.
     */
    @JvmStatic
    fun open(context: Context, db: SQLiteDatabase, empty: Boolean): Boolean {
        val store = CosmicStore.get(context)
        val theme = CosmicThemes.byId(store.state.value.themeId)
        val again = store.state.value.fillAgain
        SQLiteTransaction(db).use { change ->
            val before = opened(db)
            val table = HOME + theme.id
            val fill = when {
                empty || again -> {
                    listOf(DOCK, SPARE).forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
                    true
                }

                before == null -> {
                    if (!theme.plain) takeParts(change, store, theme)
                    false
                }

                before == theme.id -> false

                else -> {
                    takeDock(db)
                    copy(change, Favorites.TABLE_NAME, HOME + before)
                    when {
                        tableExists(db, table) -> {
                            db.delete(Favorites.TABLE_NAME, null, null)
                            copyRows(db, db, table, Favorites.TABLE_NAME)
                            db.execSQL("DROP TABLE $table")
                            false
                        }

                        else -> !store.state.value.keepHome
                    }
                }
            }
            markOpen(db, theme.id)
            change.commit()
            if (again) store.update { it.copy(fillAgain = false) }
            return fill
        }
    }

    private fun opened(db: SQLiteDatabase): String? = if (!tableExists(db, OPEN_TABLE)) {
        null
    } else {
        db.rawQuery("SELECT theme FROM $OPEN_TABLE", null).use { if (it.moveToFirst()) it.getString(0) else null }
    }

    private fun markOpen(db: SQLiteDatabase, theme: String) {
        db.execSQL("CREATE TABLE IF NOT EXISTS $OPEN_TABLE (theme TEXT)")
        db.delete(OPEN_TABLE, null, null)
        db.insertOrThrow(OPEN_TABLE, null, ContentValues().apply { put("theme", theme) })
    }

    /**
     * Before themes had pages, their clock, weather and so on were widgets. The theme now draws one of each
     * itself, so those on its two pages go, and the ones that were there are the ones it shows.
     */
    private fun takeParts(change: SQLiteTransaction, store: CosmicStore, theme: CosmicTheme) {
        val db = change.db
        if (!tableExists(db, BEFORE_PARTS)) copy(change, Favorites.TABLE_NAME, BEFORE_PARTS)
        val columns = arrayOf(Favorites._ID, Favorites.APPWIDGET_PROVIDER)
        val where = "${Favorites.ITEM_TYPE} = ${Favorites.ITEM_TYPE_CUSTOM_APPWIDGET} AND " +
            "${Favorites.CONTAINER} = ${Favorites.CONTAINER_DESKTOP} AND ${Favorites.SCREEN} < ${ThemePages.COUNT}"
        val found = db.query(Favorites.TABLE_NAME, columns, where, null, null, null, Favorites.SCREEN).use { cursor ->
            List(cursor.count) {
                cursor.moveToNext()
                val kind = cursor.getString(1)?.let(ComponentName::unflattenFromString)?.let(PieceKind::of)
                cursor.getInt(0) to kind
            }
        }.filter { it.second != null }.distinctBy { it.second }
        found.forEach { (id, _) -> db.delete(Favorites.TABLE_NAME, "${Favorites._ID} = $id", null) }
        store.update { state ->
            // Until now every dock showed names unless told not to, so this was no choice.
            val looks = state.looks.mapValues { (_, look) -> if (look.dockNames == true) look.copy(dockNames = null) else look }
            val look = (looks[theme.id] ?: Look()).copy(parts = found.mapNotNull { it.second?.part }.toSet())
            state.copy(looks = looks + (theme.id to look))
        }
    }

    /** Before the favorites are used: nothing may be where the theme has something, or the launcher would drop it. */
    @JvmStatic
    fun settleOpen(context: Context, db: SQLiteDatabase, columns: Int, rows: Int) {
        val skin = CosmicHome.skin(context)
        SQLiteTransaction(db).use { change ->
            bringDock(db, skin?.dock?.slots ?: InvariantDeviceProfile.INSTANCE.get(context).numDatabaseHotseatIcons)
            if (skin != null) settle(context, db, Favorites.TABLE_NAME, skin, columns, rows)
            change.commit()
        }
    }

    private const val IN_DOCK = "${Favorites.CONTAINER} = ${Favorites.CONTAINER_HOTSEAT}"

    /** What is in the dock of [table], and in its folders. */
    private fun dockOf(table: String) = "$IN_DOCK OR ${Favorites.CONTAINER} IN (SELECT ${Favorites._ID} FROM $table WHERE $IN_DOCK)"

    /** One dock for the whole phone: takes it out of the home that is being left. */
    private fun takeDock(db: SQLiteDatabase) {
        val home = Favorites.TABLE_NAME
        db.execSQL("DROP TABLE IF EXISTS $DOCK")
        db.execSQL("CREATE TABLE $DOCK AS SELECT * FROM $home WHERE ${dockOf(home)}")
        db.delete(home, dockOf(home), null)
        if (!tableExists(db, SPARE)) return
        copyRows(db, db, SPARE, DOCK)
        db.execSQL("DROP TABLE $SPARE")
    }

    /** Puts it into the home that has been opened. What finds no place among [slots] waits for a dock with more. */
    private fun bringDock(db: SQLiteDatabase, slots: Int) {
        if (!tableExists(db, DOCK)) return
        val home = Favorites.TABLE_NAME
        db.delete(home, dockOf(home), null)
        val columns = arrayOf(Favorites._ID, Favorites.SCREEN)
        val apps = db.query(DOCK, columns, IN_DOCK, null, null, null, Favorites.SCREEN).use { cursor ->
            List(cursor.count) { cursor.moveToNext().let { cursor.getInt(0) to cursor.getInt(1) } }
        }
        val placed = mutableMapOf<Int, Int>()
        apps.forEach { (id, rank) -> if (rank in 0 until slots && rank !in placed.values) placed[id] = rank }
        val free = ((0 until slots) - placed.values.toSet()).toMutableList()
        apps.forEach { (id, _) -> if (id !in placed) free.removeFirstOrNull()?.let { placed[id] = it } }
        placed.forEach { (id, rank) ->
            val values = ContentValues().apply {
                put(Favorites.SCREEN, rank)
                put(Favorites.CELLX, rank)
                put(Favorites.CELLY, 0)
            }
            db.update(DOCK, values, "${Favorites._ID} = $id", null)
        }
        val ids = placed.keys.joinToString()
        val fits = "($IN_DOCK AND ${Favorites._ID} IN ($ids)) OR ${Favorites.CONTAINER} IN ($ids)"
        db.query(DOCK, null, fits, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val row = ContentValues().also { DatabaseUtils.cursorRowToContentValues(cursor, it) }
                db.insertOrThrow(home, null, row)
            }
        }
        db.delete(DOCK, fits, null)
        db.execSQL("DROP TABLE IF EXISTS $SPARE")
        if (DatabaseUtils.queryNumEntries(db, DOCK) > 0) db.execSQL("ALTER TABLE $DOCK RENAME TO $SPARE") else db.execSQL("DROP TABLE $DOCK")
    }

    /** Whether a theme that isn't showing has the widget [id], so that it must not be thrown away. */
    @JvmStatic
    fun isKept(db: SQLiteDatabase, id: Int): Boolean = id in savedWidgetIds(db)

    /** After a backup came back to a phone where a profile has another number. */
    @JvmStatic
    fun renumberProfile(db: SQLiteDatabase, old: Long, new: Long) = tables(db).forEach { table ->
        db.execSQL("UPDATE $table SET ${Favorites.PROFILE_ID} = $new WHERE ${Favorites.PROFILE_ID} = $old")
    }

    /** Widgets in layouts that are not showing, which must survive the launcher's clean-up of unused ones. */
    @JvmStatic
    fun savedWidgetIds(db: SQLiteDatabase): IntArray = tables(db).flatMap { table ->
        db.rawQuery("SELECT ${Favorites.APPWIDGET_ID} FROM $table WHERE ${Favorites.ITEM_TYPE} = ${Favorites.ITEM_TYPE_APPWIDGET}", null)
            .use { cursor -> List(cursor.count) { cursor.moveToNext().let { cursor.getInt(0) } } }
    }.toIntArray()

    /**
     * After a backup came back: marks the items of layouts that are not showing just as the launcher
     * marks those that are, so their widgets are set up again when they are next shown.
     */
    @JvmStatic
    fun markRestored(db: SQLiteDatabase, itemFlags: Int, widgetFlags: Int) = tables(db).forEach { table ->
        db.execSQL(
            "UPDATE $table SET ${Favorites.RESTORED} = CASE ${Favorites.ITEM_TYPE} " +
                "WHEN ${Favorites.ITEM_TYPE_APPWIDGET} THEN $widgetFlags ELSE $itemFlags END",
        )
    }

    /** Every layout Cosmic keeps beside the one that is showing. */
    private fun tables(db: SQLiteDatabase): List<String> =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name GLOB 'cosmic_*'", null)
            .use { cursor -> List(cursor.count) { cursor.moveToNext().let { cursor.getString(0) } } }

    /**
     * Copies every home into the file of another grid, and moves whatever has no place there to the next
     * free one.
     */
    @JvmStatic
    fun carryOver(context: Context, from: SQLiteDatabase, to: SQLiteDatabase, columns: Int, rows: Int) {
        require(from.path != to.path) { "A layout file can't be copied onto itself" }
        val store = CosmicStore.get(context)
        val open = opened(from)
        SQLiteTransaction(to).use { change ->
            to.delete(Favorites.TABLE_NAME, null, null)
            copyRows(from, to, Favorites.TABLE_NAME, Favorites.TABLE_NAME)
            settle(context, to, Favorites.TABLE_NAME, store.skinOf(CosmicThemes.byId(open ?: store.state.value.themeId)), columns, rows)
            tables(to).forEach { to.execSQL("DROP TABLE $it") }
            tables(from).forEach { name ->
                to.execSQL("CREATE TABLE $name AS SELECT * FROM ${Favorites.TABLE_NAME} WHERE 0")
                copyRows(from, to, name, name)
                if (!name.startsWith(HOME)) return@forEach
                val theme = CosmicThemes.byId(name.removePrefix(HOME))
                settle(context, to, name, store.skinOf(theme), columns, rows)
            }
            if (open != null) markOpen(to, open) else to.execSQL("DROP TABLE IF EXISTS $OPEN_TABLE")
            change.commit()
        }
    }

    private fun copyRows(from: SQLiteDatabase, to: SQLiteDatabase, source: String, target: String) =
        from.query(source, null, null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val row = ContentValues().also { DatabaseUtils.cursorRowToContentValues(cursor, it) }
                to.insertOrThrow(target, null, row)
            }
        }

    private class Item(val id: Int, val screen: Int, val x: Int, val y: Int, val width: Int, val height: Int)

    /**
     * What has no place moves to the next free one, and nothing is ever lost. That happens after a change
     * of grid, when a theme shows another part, and when its dock holds fewer apps.
     */
    private fun settle(context: Context, db: SQLiteDatabase, table: String, skin: Skin, columns: Int, rows: Int) {
        // The launcher's own strip of date and weather takes the first page's top row.
        val strip = false
        // Someone may have allowed widgets to lie on top of each other.
        val overlap = false
        val used = sortedMapOf<Int, GridOccupancy>()
        fun page(screen: Int) = used.getOrPut(screen) {
            GridOccupancy(columns, rows).apply {
                setFixed(ThemePages.covered(skin, screen, columns, rows))
                if (strip && screen == 0) markCells(0, 0, columns, 1, true)
            }
        }
        val columnsRead = arrayOf(
            Favorites._ID, Favorites.SCREEN, Favorites.CELLX, Favorites.CELLY, Favorites.SPANX, Favorites.SPANY,
        )
        fun items(container: Int) = db.query(
            table, columnsRead, "${Favorites.CONTAINER} = $container", null, null, null,
            "${Favorites.SCREEN}, ${Favorites.CELLY}, ${Favorites.CELLX}",
        ).use { cursor ->
            List(cursor.count) {
                cursor.moveToNext()
                val (id, screen, x, y) = List(4, cursor::getInt)
                Item(id, screen, x, y, cursor.getInt(4), cursor.getInt(5))
            }
        }

        fun place(item: Item, container: Int, screen: Int, x: Int, y: Int, width: Int, height: Int) {
            val values = ContentValues().apply {
                put(Favorites.CONTAINER, container)
                put(Favorites.SCREEN, screen)
                put(Favorites.CELLX, x)
                put(Favorites.CELLY, y)
                put(Favorites.SPANX, width)
                put(Favorites.SPANY, height)
            }
            db.update(table, values, "${Favorites._ID} = ${item.id}", null)
        }

        val moving = mutableListOf<Item>()
        items(Favorites.CONTAINER_DESKTOP).forEach { item ->
            val width = item.width.coerceIn(1, columns)
            val height = item.height.coerceIn(1, rows)
            val page = page(item.screen)
            val inside = item.x >= 0 && item.y >= 0 && item.x + width <= columns && item.y + height <= rows
            val stays = inside && if (overlap) {
                !page.touchesFixed(item.x, item.y, width, height)
            } else {
                page.isRegionVacant(item.x, item.y, width, height)
            }
            if (!stays) {
                moving += item
                return@forEach
            }
            page.markCells(item.x, item.y, width, height, true)
            if (width != item.width || height != item.height) {
                place(item, Favorites.CONTAINER_DESKTOP, item.screen, item.x, item.y, width, height)
            }
        }
        if (!skin.theme.plain) {
            val dock = items(Favorites.CONTAINER_HOTSEAT)
            val free = ((0 until skin.dock.slots) - dock.map { it.screen }.toSet()).toMutableList()
            dock.filter { it.screen >= skin.dock.slots }.forEach { item ->
                val rank = free.removeFirstOrNull()
                if (rank != null) place(item, Favorites.CONTAINER_HOTSEAT, rank, rank, 0, 1, 1) else moving += Item(item.id, 1, -1, -1, 1, 1)
            }
        }
        val spot = IntArray(2)
        moving.forEach { item ->
            val width = item.width.coerceIn(1, columns)
            val height = item.height.coerceIn(1, rows)
            page(item.screen)
            // A page nobody has used yet comes last.
            val screen = (used.keys.filter { it >= item.screen } + generateSequence(used.lastKey() + 1) { it + 1 }.take(ThemePages.COUNT + 1))
                .first { page(it).findVacantCell(spot, width, height) }
            page(screen).markCells(spot[0], spot[1], width, height, true)
            place(item, Favorites.CONTAINER_DESKTOP, screen, spot[0], spot[1], width, height)
        }
    }

    private fun copy(change: SQLiteTransaction, from: String, to: String) {
        change.db.execSQL("DROP TABLE IF EXISTS $to")
        change.db.execSQL("CREATE TABLE $to AS SELECT * FROM $from")
    }
}
