package app.cosmic.ui

import app.cosmic.hue.ColourDialog
import app.cosmic.hue.planetOf
import app.cosmic.theme.UnderIceChoice
import app.cosmic.theme.EuropaTheme
import androidx.compose.foundation.layout.size
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.model.data.ItemInfo
import app.cosmic.core.WallpaperKind
import app.cosmic.core.DockStyle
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import app.cosmic.core.CosmicFont
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.Look
import app.cosmic.core.Palette
import app.cosmic.core.Skin
import app.cosmic.core.ThemePart
import app.cosmic.home.PieceKind
import com.android.launcher3.R
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Tab(val title: Int) {
    COLOUR(R.string.cosmic_tab_colour),
    WALLPAPER(R.string.cosmic_wallpaper),
    LETTERS(R.string.cosmic_tab_letters),
    ICONS(R.string.cosmic_tab_icons),
    PARTS(R.string.cosmic_tab_page),
    DOCK(R.string.cosmic_tab_dock),
}

/** How tall what is below the title and the tabs is. */
private val BODY = 268.dp
private val TITLE = 26.dp

/** How tall the sheet is, but for its frame. */
val CustomiseRoom = BODY + TITLE + 12.dp

/** What can be changed about the theme that is worn. The home screen stands above and follows along. */
@Composable
fun CustomiseSheet(first: String, onClose: () -> Unit) {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    var tab by rememberSaveable {
        mutableStateOf(
            when (first) {
                CosmicSheet.Customise.ICONS -> Tab.ICONS
                CosmicSheet.Customise.PARTS -> Tab.PARTS
                else -> Tab.COLOUR
            },
        )
    }
    fun edit(block: (Look) -> Look) = env.store.updateLook(skin.theme.id, block)

    CompositionLocalProvider(LocalSheet provides SheetColors.onGlass(skin.palette)) {
        GlassSheet(onClose, CustomiseRoom) {
            Label(stringResource(skin.theme.nameRes), 19.sp, LocalSheet.current.ink, Modifier.height(TITLE).align(Alignment.CenterHorizontally), weight = FontWeight.Medium, tracking = 0.sp)
            Tabs(tab) { tab = it }
            key(tab) {
                Column(
                    Modifier.height(BODY).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (tab) {
                        Tab.COLOUR -> ColourTab(skin, ::edit)
                        Tab.WALLPAPER -> WallpaperTab(skin, ::edit)
                        Tab.LETTERS -> LettersTab(skin, ::edit)
                        Tab.ICONS -> IconsTab(skin, ::edit)
                        Tab.PARTS -> PartsTab(skin, ::edit)
                        Tab.DOCK -> DockTab(skin, ::edit)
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
            val name = stringResource(tab.title)
            Box(
                // Long words get more room, so that all are written in the same size.
                Modifier.weight(name.length + 3f).height(40.dp).clip(CircleShape).background(if (on) colors.accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(tab) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) { Label(name, 14.5.sp, if (on) colors.onAccent else colors.ink, Modifier.shrinkToFit(), weight = FontWeight.Medium, tracking = 0.sp) }
        }
    }
}

@Composable
private fun ColourTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    Palettes(skin, edit)
    OwnColours(skin, edit)
}

@Composable
private fun WallpaperTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val env = LocalCosmic.current
    val paper = skin.look.wallpaper
    val phone = skin.wallpaper == WallpaperKind.PHONE
    WallpaperPicker(skin, edit = edit)
    Segments(
        listOf(0 to stringResource(R.string.cosmic_sky_home), 1 to stringResource(R.string.cosmic_sky_lock), 2 to stringResource(R.string.cosmic_sky_both)),
        if (phone) { if (paper.lockToo) 1 else -1 } else if (skin.wallpaper == WallpaperKind.LIVING) { if (paper.lockToo) 2 else 0 } else -1,
    ) { where ->
        edit { it.copy(wallpaper = it.wallpaper.copy(kind = if (where == 1) WallpaperKind.PHONE else WallpaperKind.LIVING, darken = null, lockToo = where != 0)) }
        if (where != 1 && phone) env.sky.arrive(1.25f)
    }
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

/** A colour of one's own for each part of the theme, picked with the picker of the phone. */
@Composable
private fun OwnColours(skin: Skin, edit: ((Look) -> Look) -> Unit) {
    val launcher = LocalCosmic.current.launcher
    val colors = LocalSheet.current
    val look = skin.look
    SheetHeading(stringResource(R.string.cosmic_own_colours))
    Row(Modifier.fillMaxWidth()) {
        listOf<Triple<Int, Color, (Look, Int) -> Look>>(
            Triple(R.string.cosmic_part_accent, skin.palette.accent) { now, picked -> now.copy(accent = picked) },
            Triple(R.string.cosmic_part_text, skin.palette.ink) { now, picked -> now.copy(ink = picked) },
            Triple(R.string.cosmic_part_background, skin.palette.base) { now, picked -> now.copy(background = picked) },
        ).forEach { (title, color, put) ->
            val name = stringResource(title)
            Column(
                Modifier.weight(1f).pressable(0.95f, Role.Button) {
                    ColourDialog(launcher, name, color.copy(alpha = 1f).toArgb()) { picked -> edit { put(it, picked) } }.show()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(46.dp).planetOf(color.copy(alpha = 1f)))
                Label(name, 13.5.sp, colors.ink, tracking = 0.sp)
            }
        }
    }
    if (contrast(skin.palette.ink, skin.palette.base) < 3f) SheetNote(stringResource(R.string.cosmic_low_contrast))
    if (look.background != null || look.ink != null || look.accent != null) {
        SheetButton(stringResource(R.string.cosmic_reset_colours), primary = false) {
            edit { it.copy(background = null, ink = null, accent = null) }
        }
    }
}

private fun contrast(first: Color, second: Color): Float {
    val a = first.compositeOver(second).luminance()
    val b = second.luminance()
    return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
}

@Composable
private fun LettersTab(skin: Skin, edit: ((Look) -> Look) -> Unit) {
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
    val sample = remember {
        val edits = env.launcher.cosmicHome.edits
        val camera = env.launcher.packageManager.resolveActivity(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)
        edits.apps().firstOrNull { it.targetPackage == camera?.activityInfo?.packageName } ?: edits.mostUsed().firstOrNull()
    }
    val colors = LocalSheet.current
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
    if (skin.theme == EuropaTheme && look.mark) UnderIceChoice()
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
