package app.cosmic.ui

import app.cosmic.home.DiscoverSwipe
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.launcher3.util.SettingsCache
import com.android.launcher3.settings.SettingsUtils
import com.android.launcher3.notification.NotificationListener
import com.android.launcher3.SessionCommitReceiver
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.Flags
import app.cosmic.drawer.DrawerLook
import app.cosmic.drawer.CosmicDrawer
import app.cosmic.drawer.CategoriesOverlay
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.core.os.bundleOf
import androidx.compose.runtime.produceState
import android.provider.Settings
import android.content.Context
import android.content.ComponentName
import androidx.compose.foundation.layout.size
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.model.data.ItemInfo
import app.cosmic.sky.globe
import app.cosmic.motion.Movement
import app.cosmic.home.Travel
import app.cosmic.core.WallpaperKind
import app.cosmic.core.DockStyle
import app.cosmic.core.CosmicThemes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import android.content.Intent
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import app.cosmic.core.CosmicFont
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicSheet
import app.cosmic.core.IconChoice
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.Look
import app.cosmic.core.Palette
import app.cosmic.core.Skin
import app.cosmic.core.ThemePart
import app.cosmic.home.PieceKind
import com.android.launcher3.shapes.ShapesProvider
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.R
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Tab(val title: Int) {
    THEME(R.string.cosmic_tab_theme),
    LOOK(R.string.cosmic_tab_look),
    ICONS(R.string.cosmic_tab_icons),
    PARTS(R.string.cosmic_tab_parts),
    DOCK(R.string.cosmic_tab_dock),
    MORE(R.string.cosmic_tab_more),
}

/** How tall what is below the tabs is. */
private val BODY = 212.dp

/** Everything that can be changed about the home screen, which stands above and follows along. */
@Composable
fun CustomiseSheet(first: String, onClose: () -> Unit) {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    var tab by rememberSaveable {
        mutableStateOf(
            when (first) {
                CosmicSheet.Customise.ICONS -> Tab.ICONS
                CosmicSheet.Customise.DOCK -> Tab.DOCK
                CosmicSheet.Customise.PARTS -> Tab.PARTS
                CosmicSheet.Customise.LOOK -> Tab.LOOK
                CosmicSheet.Customise.MORE -> Tab.MORE
                else -> Tab.THEME
            },
        )
    }
    fun edit(block: (Look) -> Look) = env.store.updateLook(skin.theme.id, block)

    CompositionLocalProvider(LocalSheet provides SheetColors.onGlass(skin.palette)) {
        GlassSheet(onClose, BODY) {
            Tabs(tab) { tab = it }
            key(tab) {
                Column(
                    Modifier.height(BODY).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (tab) {
                        Tab.THEME -> ThemeTab(skin)
                        Tab.LOOK -> LookTab(skin, ::edit)
                        Tab.ICONS -> IconsTab(skin, ::edit)
                        Tab.PARTS -> PartsTab(skin, ::edit)
                        Tab.DOCK -> DockTab(skin, ::edit)
                        Tab.MORE -> MoreTab()
                    }
                }
            }
        }
    }
}

@Composable
private fun Tabs(now: Tab, onSelect: (Tab) -> Unit) {
    val colors = LocalSheet.current
    Row(Modifier.fillMaxWidth()) {
        Tab.entries.forEach { tab ->
            val on = tab == now
            Box(
                Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (on) colors.accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(tab) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) { Label(stringResource(tab.title), 14.5.sp, if (on) colors.onAccent else colors.ink, Modifier.shrinkToFit(), weight = FontWeight.Medium, tracking = 0.sp) }
        }
    }
}

/** All themes, each as its world. The home screen above goes there at once. */
@Composable
private fun ThemeTab(skin: Skin) {
    val env = LocalCosmic.current
    val colors = LocalSheet.current
    CosmicThemes.all.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { theme ->
                val on = theme.id == skin.theme.id
                Column(
                    Modifier.weight(1f).height(98.dp).pressable(0.95f, Role.RadioButton) { Travel.to(env.launcher, theme) }
                        .clip(RoundedCornerShape(18.dp)).background(if (on) colors.ink.copy(alpha = 0.15f) else Color.Transparent)
                        .semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.padding(top = 8.dp, bottom = 7.dp).size(54.dp)) {
                        env.sky.time
                        globe(theme.globe, center, size.width / 2 * ThemeRing.share(theme.globe) * 0.94f, spin = env.sky.time * 0.2f)
                    }
                    Label(stringResource(theme.nameRes), 13.sp, colors.ink, tracking = 0.sp)
                }
            }
        }
    }
}

@Composable
private fun LookTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val env = LocalCosmic.current
    val look = skin.look
    val paper = look.wallpaper
    val state by env.store.state.collectAsState()
    Palettes(skin, edit)
    Segments(
        listOf(false to stringResource(R.string.cosmic_letters_theme), true to stringResource(R.string.cosmic_letters_plain)),
        skin.display.key == CosmicFonts.JOST && skin.body.key == CosmicFonts.JOST && skin.theme.displayFont != CosmicFonts.JOST || look.displayFont == CosmicFonts.JOST,
    ) { plain ->
        val font = CosmicFonts.JOST.takeIf { plain }
        edit { it.copy(displayFont = font, bodyFont = font) }
    }
    val phone = skin.wallpaper == WallpaperKind.PHONE
    Segments(
        listOf(0 to stringResource(R.string.cosmic_sky_home), 1 to stringResource(R.string.cosmic_sky_lock), 2 to stringResource(R.string.cosmic_sky_both)),
        if (phone) { if (paper.lockToo) 1 else -1 } else if (skin.wallpaper == WallpaperKind.LIVING) { if (paper.lockToo) 2 else 0 } else -1,
    ) { where ->
        edit { it.copy(wallpaper = it.wallpaper.copy(kind = if (where == 1) WallpaperKind.PHONE else WallpaperKind.LIVING, darken = null, lockToo = where != 0)) }
        if (where != 1 && phone) env.sky.arrive(1.25f)
    }
    Segments(
        listOf(
            Movement.FULL to stringResource(R.string.cosmic_full_movement), Movement.CALM to stringResource(R.string.cosmic_calm),
            Movement.STILL to stringResource(R.string.cosmic_still),
        ),
        state.movement,
    ) { movement ->
        env.store.update { it.copy(movement = movement) }
        env.sky.refresh()
    }
    SheetHeading(stringResource(R.string.cosmic_wallpaper))
    WallpaperPicker(skin, edit = edit)
    TextTab(skin, edit)
    OwnColours(skin, edit)
}

/** The theme's own looks, and the phone's colours. */
@Composable
private fun Palettes(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val env = LocalCosmic.current
    val colors = LocalSheet.current
    val look = skin.look
    val own = look.background != null || look.ink != null || look.accent != null
    val wallpaper = remember { Palette.wallpaper(env.launcher) }
    val chosen = Skin.paletteOf(env.launcher, skin.theme, look.palette).key
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        (skin.theme.palettes + listOfNotNull(wallpaper)).forEach { palette ->
            val on = !own && palette.key == chosen
            Row(
                Modifier.pressable(0.94f, Role.RadioButton) { edit { it.copy(palette = palette.key, background = null, ink = null, accent = null) } }
                    .height(44.dp).semantics { selected = on },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(38.dp).border(2.dp, if (on) colors.ink else Color.Transparent, CircleShape).padding(4.dp).clip(CircleShape).background(palette.accent))
                Label(stringResource(palette.nameRes), 15.sp, colors.ink, tracking = 0.sp)
            }
        }
    }
}

private enum class Part { BACKGROUND, INK, ACCENT }

@Composable
private fun OwnColours(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    var part by rememberSaveable { mutableStateOf(Part.ACCENT) }
    val look = skin.look
    val own = look.background != null || look.ink != null || look.accent != null
    SheetHeading(stringResource(R.string.cosmic_own_colours))
    Segments(
        listOf(
            Part.ACCENT to stringResource(R.string.cosmic_part_accent),
            Part.INK to stringResource(R.string.cosmic_part_text),
            Part.BACKGROUND to stringResource(R.string.cosmic_part_background),
        ),
        part,
    ) { part = it }
    val color = when (part) {
        Part.BACKGROUND -> skin.palette.base
        Part.INK -> skin.palette.ink
        Part.ACCENT -> skin.palette.accent
    }
    ColourPicker(color, key = part to skin.palette.key) { picked ->
        edit {
            when (part) {
                Part.BACKGROUND -> it.copy(background = picked.toArgb())
                Part.INK -> it.copy(ink = picked.toArgb())
                Part.ACCENT -> it.copy(accent = picked.toArgb())
            }
        }
    }
    if (contrast(skin.palette.ink, skin.palette.base) < 3f) SheetNote(stringResource(R.string.cosmic_low_contrast))
    if (own) {
        SheetButton(stringResource(R.string.cosmic_reset_colours), primary = false) {
            edit { it.copy(background = null, ink = null, accent = null) }
        }
    }
}

/** [key] says which colour is being picked, so that a new one resets the sliders. */
@Composable
private fun ColourPicker(color: Color, key: Any, onPick: (Color) -> Unit) {
    val colors = LocalSheet.current
    // Hue has no meaning for greys, so the sliders remember where they were left.
    var hue by remember(key) { mutableFloatStateOf(0f) }
    var saturation by remember(key) { mutableFloatStateOf(0f) }
    var value by remember(key) { mutableFloatStateOf(0f) }
    var last by remember(key) { mutableStateOf<Int?>(null) }
    var hex by remember(key) { mutableStateOf("") }

    fun read(argb: Int) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(argb, hsv)
        if (hsv[1] > 0f && hsv[2] > 0f) hue = hsv[0] / 360f
        if (hsv[2] > 0f) saturation = hsv[1]
        value = hsv[2]
        last = argb
    }

    val argb = color.copy(alpha = 1f).toArgb()
    if (last != argb) {
        read(argb)
        hex = "%06X".format(argb and 0xFFFFFF)
    }

    fun pick() {
        val next = Color.hsv(hue.coerceIn(0f, 1f) * 360f % 360f, saturation, value)
        last = next.toArgb()
        hex = "%06X".format(next.toArgb() and 0xFFFFFF)
        onPick(next)
    }

    val pure = Color.hsv(hue * 360f % 360f, 1f, 1f)
    SheetSlider(stringResource(R.string.cosmic_hue), hue, List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }) {
        hue = it
        // Moving the hue of a grey should do something.
        if (saturation < 0.05f) saturation = 0.4f
        if (value < 0.05f) value = 0.4f
        pick()
    }
    SheetSlider(stringResource(R.string.cosmic_saturation), saturation, listOf(Color.hsv(0f, 0f, value.coerceAtLeast(0.3f)), pure)) {
        saturation = it
        pick()
    }
    SheetSlider(
        stringResource(R.string.cosmic_brightness), value, listOf(Color.Black, Color.hsv(hue * 360f % 360f, saturation, 1f)),
    ) {
        value = it
        pick()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SwatchBox(color, color, active = false, size = 42.dp)
        Label("#", 15.sp, colors.muted)
        SheetField(
            hex,
            { typed ->
                hex = typed.filter { it.isDigit() || it.uppercaseChar() in 'A'..'F' }.take(6).uppercase()
                hex.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { rgb ->
                    val next = 0xFF000000.toInt() or rgb.toInt()
                    read(next)
                    onPick(Color(next))
                }
            },
            "D3C6AA",
            Modifier.widthIn(max = 140.dp),
            autoFocus = false,
        )
    }
}

private fun contrast(first: Color, second: Color): Float {
    val a = first.compositeOver(second).luminance()
    val b = second.luminance()
    return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
}

@Composable
private fun TextTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val look = skin.look
    FontRow(stringResource(R.string.cosmic_clock_font), "12:48", "${skin.theme.id}_clock_font", skin.display) { key ->
        edit { it.copy(displayFont = key.takeIf { key != skin.theme.displayFont }) }
    }
    FontRow(stringResource(R.string.cosmic_text_font), "Aa", "${skin.theme.id}_text_font", skin.body) { key ->
        edit { it.copy(bodyFont = key.takeIf { key != skin.theme.bodyFont }) }
    }
    StepOption(stringResource(R.string.cosmic_clock_size), look.clockSize) { size -> edit { it.copy(clockSize = size) } }
}

@Composable
private fun FontRow(title: String, sample: String, fileName: String, selected: CosmicFont, onSelect: (String) -> Unit) {
    val context = LocalCosmic.current.launcher
    val fonts = remember(selected) {
        val all = CosmicFonts.all(context)
        if (all.any { it.key == selected.key }) all else listOf(selected) + all
    }
    SheetHeading(title, selected.name)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fonts.forEach { font ->
            FontTile(font.name, font.key == selected.key, { onSelect(font.key) }) { color ->
                Label(sample, 22.sp, color, font = font.family, tracking = 0.sp)
            }
        }
        FontTile(stringResource(R.string.cosmic_font_file), active = false, {
            CosmicRequests.font(context, fileName, ::isFont) { name ->
                if (name != null) {
                    onSelect(CosmicFonts.keyOfFile(name))
                } else {
                    Toast.makeText(context, R.string.cosmic_font_unusable, Toast.LENGTH_LONG).show()
                }
            }
        }) { color -> Label("+", 22.sp, color) }
    }
}

@Composable
private fun FontTile(name: String, active: Boolean, onClick: () -> Unit, sample: @Composable (Color) -> Unit) {
    val colors = LocalSheet.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.pressable(0.94f, onClick = onClick).widthIn(min = 72.dp).clip(shape).background(colors.raised)
            .border(if (active) 2.dp else 1.dp, if (active) colors.accent else colors.ring, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.height(32.dp), verticalArrangement = Arrangement.Center) { sample(colors.ink) }
        Label(name, 11.sp, if (active) colors.ink else colors.muted)
    }
}

/** Typeface.createFromFile quietly falls back to the default font, so the file is parsed first. */
private fun isFont(file: File): Boolean = runCatching {
    Font.Builder(file).build()
    Typeface.createFromFile(file)
}.isSuccess

@Composable
private fun DockTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val launcher = LocalCosmic.current.launcher
    val look = skin.look
    val dock = skin.dock
    if (skin.theme.dock != DockStyle.BAR) {
        Segments(
            listOf(false to stringResource(R.string.cosmic_dock_of, stringResource(skin.theme.nameRes)), true to stringResource(R.string.cosmic_dock_plain)),
            look.plainDock,
        ) { plain -> edit { it.copy(plainDock = plain) } }
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    DockSlots { choosing = true }
    SheetButton(stringResource(if (choosing) R.string.cosmic_done else R.string.cosmic_dock_change), Modifier.fillMaxWidth(), primary = false) { choosing = !choosing }
    if (choosing) {
        val edits = launcher.cosmicHome.edits
        AppGrid(launcher, Modifier.height(420.dp), chosen = { app -> "".takeIf { edits.isInDock(app) } }) { edits.toggleInDock(it) }
        return
    }
    SheetNote(stringResource(R.string.cosmic_dock_stays))
    if (dock.nameable) SheetSwitch(stringResource(R.string.cosmic_app_names), dock.names) { names -> edit { it.copy(dockNames = names) } }
    if (dock.rail) {
        Segments(
            listOf(true to stringResource(R.string.cosmic_left), false to stringResource(R.string.cosmic_right)),
            look.dockLeft,
        ) { left -> edit { it.copy(dockLeft = left) } }
    } else if (dock.searchable) {
        SheetSwitch(stringResource(R.string.cosmic_dock_search), dock.ownSearch, stringResource(R.string.cosmic_dock_search_note)) { on ->
            edit { it.copy(dockSearch = on) }
        }
    }
    StepOption(stringResource(R.string.cosmic_app_size), look.dockSize) { size -> edit { it.copy(dockSize = size) } }
}

/** What belongs to no theme: the grid, the app drawer, and what the launcher's settings page has. */
@Composable
private fun MoreTab() {
    val env = LocalCosmic.current
    val launcher = env.launcher
    val prefs = CosmicPrefs.getInstance(launcher)
    val state by env.store.state.collectAsState()
    val drawer = state.drawer
    fun drawer(block: (DrawerLook) -> DrawerLook) = env.store.update { it.copy(drawer = block(it.drawer)) }
    fun leaveFor(open: () -> Unit) {
        env.sheet = null
        open()
    }

    val profile = launcher.deviceProfile.inv
    val grids = remember {
        profile.parseAllGridOptions(launcher).distinctBy { it.numColumns to it.numRows }.sortedWith(compareBy({ it.numColumns }, { it.numRows }))
    }
    if (grids.size > 1) {
        SheetHeading(stringResource(R.string.cosmic_set_home_grid))
        val now = grids.firstOrNull { it.numColumns == profile.numColumns && it.numRows == profile.numRows }
        Segments(grids.map { it to stringResource(R.string.cosmic_set_grid_of, it.numColumns, it.numRows) }, now) { grid ->
            grid?.let { profile.setCurrentGrid(it.name) }
        }
        SheetNote(stringResource(R.string.cosmic_set_grid_note))
    }
    val locked by prefs.lockHomeScreen.get().collectAsState(prefs.lockHomeScreen.firstCached())
    SheetSwitch(stringResource(R.string.cosmic_set_lock), locked, stringResource(R.string.cosmic_set_lock_note)) { prefs.lockHomeScreen.setBlocking(it) }
    if (launcher.packageManager.getLaunchIntentForPackage(DiscoverSwipe.GOOGLE) != null) {
        val discover by prefs.discover.get().collectAsState(prefs.discover.firstCached())
        SheetSwitch(stringResource(R.string.cosmic_set_discover), discover, stringResource(R.string.cosmic_set_discover_note)) { on ->
            prefs.discover.setBlocking(on)
            launcher.recreateOverlay()
        }
    }
    var adds by remember { mutableStateOf(SessionCommitReceiver.isEnabled(launcher, android.os.Process.myUserHandle())) }
    SheetSwitch(stringResource(R.string.auto_add_shortcuts_label), adds, stringResource(R.string.auto_add_shortcuts_description)) { on ->
        adds = on
        LauncherPrefs.getPrefs(launcher).edit().putBoolean(SessionCommitReceiver.ADD_ICON_PREFERENCE_KEY, on).apply()
    }
    val menu by prefs.homeMenuStyle.get().collectAsState(prefs.homeMenuStyle.firstCached())
    SheetHeading(stringResource(R.string.cosmic_menu_style))
    Segments(listOf(HomeMenu.RING to stringResource(R.string.cosmic_menu_ring), HomeMenu.LIST to stringResource(R.string.cosmic_menu_list)), menu) {
        prefs.homeMenuStyle.setBlocking(it)
    }

    SheetHeading(stringResource(R.string.cosmic_set_drawer))
    Segments(
        listOf(
            DrawerLook.WHEEL to stringResource(R.string.cosmic_set_wheel),
            DrawerLook.GRID to stringResource(R.string.cosmic_set_grid),
            DrawerLook.LIST to stringResource(R.string.cosmic_set_list),
            DrawerLook.GROUPS to stringResource(R.string.cosmic_set_groups),
        ),
        CosmicDrawer.layoutOf(launcher),
    ) { layout -> drawer { it.copy(layout = layout) } }
    if (CosmicDrawer.layoutOf(launcher) == DrawerLook.GRID) {
        val usual = launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
        SheetStepper(stringResource(R.string.cosmic_set_columns), if (drawer.columns > 0) drawer.columns else usual, 3..6) { columns ->
            drawer { it.copy(columns = columns) }
        }
    }
    SheetSwitch(stringResource(R.string.cosmic_set_cat_show), drawer.showCategories, stringResource(R.string.cosmic_set_cat_show_note)) { on ->
        drawer { it.copy(showCategories = on) }
    }
    SheetRow(stringResource(R.string.cosmic_set_cat_edit), stringResource(R.string.cosmic_set_cat_edit_note)) { leaveFor { CategoriesOverlay.show(launcher) } }
    val hidden by prefs.hiddenApps.get().collectAsState(prefs.hiddenApps.firstCached())
    SheetRow(
        stringResource(R.string.cosmic_set_hidden),
        if (hidden.isEmpty()) stringResource(R.string.cosmic_set_hidden_none) else hidden.size.toString(),
    ) { leaveFor { AppPicker.showHidden(launcher) } }

    if (launcher.resources.getBoolean(R.bool.config_notification_dots_enabled)) {
        val lifecycle = LocalLifecycleOwner.current
        val dots by produceState(Dots.of(launcher), lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { value = Dots.of(launcher) }
        }
        SheetRow(stringResource(R.string.notification_dots_title), stringResource(dots.note)) {
            if (dots == Dots.NO_ACCESS) env.openNotificationAccess() else env.open(Dots.settings())
        }
    }
    if (Flags.enableFixedQsbAtBottom()) {
        SheetRow(stringResource(R.string.search_bar_settings)) {
            env.open(
                Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(launcher.packageName)
                    .putExtra(SettingsUtils.EXTRA_FRAGMENT_ROOT_KEY, "home_search_bar_settings"),
            )
        }
    }
}

/** Notification dots belong to the phone. This is where they stand. */
private enum class Dots(val note: Int) {
    ON(R.string.notification_dots_desc_on),
    OFF(R.string.notification_dots_desc_off),
    NO_ACCESS(R.string.title_missing_notification_access);

    companion object {
        fun of(context: Context): Dots {
            if (!SettingsCache.INSTANCE.get(context).getValue(SettingsCache.NOTIFICATION_BADGING_URI)) return OFF
            val listeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val ours = ComponentName(context, NotificationListener::class.java)
            return if (listeners.split(':').any { ComponentName.unflattenFromString(it) == ours }) ON else NO_ACCESS
        }

        fun settings() = Intent("android.settings.NOTIFICATION_SETTINGS")
            .putExtra(":settings:show_fragment_args", bundleOf(":settings:fragment_args_key" to "notification_badging"))
    }
}

/** The dock's places in order. An app comes out with a tap, and a free one asks for an app. */
@Composable
private fun DockSlots(add: () -> Unit) {
    val launcher = LocalCosmic.current.launcher
    val colors = LocalSheet.current
    val edits = launcher.cosmicHome.edits
    edits.version
    val items = edits.dockItems().map { it.tag as ItemInfo }.associateBy { it.screenId }
    val choice = LocalSkin.current.look.homeIcons
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        repeat(edits.dockSize) { rank ->
            val item = items[rank]
            val app = item as? ItemInfoWithIcon
            if (item == null) {
                Canvas(Modifier.pressable(0.92f, onClick = add).size(54.dp)) {
                    drawCircle(colors.ink, size.width / 2 - 1.dp.toPx(), alpha = 0.45f, style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                }
            } else {
                val name = stringResource(R.string.cosmic_dock_take_out, edits.nameOf(item))
                Box(Modifier.pressable(0.92f) { edits.takeOutOfDock(rank) }.size(54.dp).semantics { contentDescription = name }, Alignment.Center) {
                    if (app != null) AppIcon(app, choice, null, null, 52.dp) else Drawn("folder", 26.dp, colors.ink)
                }
            }
        }
    }
}

@Composable
private fun IconsTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val env = LocalCosmic.current
    val prefs = remember { CosmicPrefs.getInstance(env.launcher) }
    val sample = remember {
        val edits = env.launcher.cosmicHome.edits
        val camera = env.launcher.packageManager.resolveActivity(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)
        edits.apps().firstOrNull { it.targetPackage == camera?.activityInfo?.packageName } ?: edits.mostUsed().firstOrNull()
    }
    val colors = LocalSheet.current
    val state by env.store.state.collectAsState()
    iconStyles().chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            row.forEach { (choice, name) ->
                val on = skin.look.homeIcons == choice
                Column(
                    Modifier.weight(1f).height(80.dp).pressable(0.95f, Role.RadioButton) { edit { it.copy(homeIcons = choice) } }
                        .clip(RoundedCornerShape(18.dp)).background(if (on) colors.ink.copy(alpha = 0.17f) else Color.Transparent).semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.padding(top = 8.dp, bottom = 6.dp).size(40.dp)) { sample?.let { AppIcon(it, choice, null, null, 40.dp) } }
                    Label(name, 12.5.sp, colors.ink, tracking = 0.sp)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Segments(
        listOf(IconChoice.SYSTEM to stringResource(R.string.cosmic_drawer_own), IconChoice.THEME to stringResource(R.string.cosmic_drawer_same)),
        state.drawer.icons,
    ) { icons -> env.store.update { it.copy(drawer = it.drawer.copy(icons = icons)) } }
    SheetHeading(stringResource(R.string.cosmic_icons_shape))
    var shape by remember { mutableStateOf(prefs.iconShape) }
    Segments(
        listOf(
            ShapesProvider.CIRCLE_KEY to stringResource(R.string.cosmic_shape_circle),
            ShapesProvider.SQUARE_KEY to stringResource(R.string.cosmic_shape_squircle),
            ShapesProvider.FOUR_SIDED_COOKIE_KEY to stringResource(R.string.cosmic_shape_square),
        ),
        shape,
    ) {
        shape = it
        prefs.iconShape = it
    }
    SheetButton(stringResource(R.string.cosmic_icons_more), primary = false) {
        env.open(Intent(Intent.ACTION_VIEW, "market://search?q=icon+pack&c=apps".toUri()))
    }
    SheetNote(stringResource(R.string.cosmic_icons_note))
}

/** What the theme puts on its two pages. */
@Composable
private fun PartsTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val env = LocalCosmic.current
    val look = skin.look
    val colors = LocalSheet.current
    SheetSwitch(stringResource(skin.theme.markRes), look.mark, stringResource(skin.theme.markNoteRes)) { on -> edit { it.copy(mark = on) } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES, ThemePart.SEARCH).forEach { part ->
            val on = part in skin.parts
            Box(
                Modifier.pressable(0.95f, Role.Switch) { env.launcher.cosmicHome.edits.showPart(part, !on) }.height(44.dp).clip(CircleShape)
                    .background(if (on) colors.accent else colors.raised).padding(horizontal = 17.dp).semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) { Label(stringResource(PieceKind.of(part).label), 15.sp, if (on) colors.onAccent else colors.ink, tracking = 0.sp) }
        }
    }
    val solid = stringResource(R.string.cosmic_card_opacity)
    SheetHeading(solid, "${(look.cardStrength * 100).roundToInt()}%")
    SheetSlider(solid, look.cardStrength / MAX_CARD_STRENGTH) { level -> edit { it.copy(cardStrength = level * MAX_CARD_STRENGTH) } }
}

private const val MAX_CARD_STRENGTH = 2f
