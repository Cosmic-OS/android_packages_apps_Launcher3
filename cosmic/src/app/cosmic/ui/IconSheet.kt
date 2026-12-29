package app.cosmic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.AppLook
import app.cosmic.core.CosmicRequests
import app.cosmic.core.CosmicThemes
import app.cosmic.core.IconChoice
import app.cosmic.core.Jost
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.home.CosmicHome
import app.cosmic.home.HomeIcons
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.R
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import app.cosmic.base.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Another icon or name for one app, here or in every theme. */
object IconSheet {

    fun show(launcher: QuickstepLauncher, info: ItemInfo) {
        val app = info as? ItemInfoWithIcon ?: return
        val key = HomeIcons.keyOf(info) ?: return
        CosmicOverlay.show(launcher, "icon") { overlay, shown ->
            OverlaySheet(overlay, shown, title = null) { Sheet(launcher, overlay, app, key) }
        }
    }

    @Composable
    private fun Sheet(launcher: QuickstepLauncher, overlay: CosmicOverlay, app: ItemInfoWithIcon, key: String) {
        val env = LocalCosmic.current
        val colors = LocalSheet.current
        val skin = LocalSkin.current
        val state by env.store.state.collectAsState()
        val usual = app.title?.toString().orEmpty()
        val own = skin.look.apps[key] ?: state.apps[key]
        val everywhere = own != null && key !in skin.look.apps
        val theme = stringResource(skin.theme.nameRes)
        fun change(block: (AppLook) -> AppLook) = HomeIcons.change(launcher, key, block)

        var name by remember { mutableStateOf(own?.name ?: usual) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            AppIcon(app, own?.style ?: skin.look.homeIcons, own?.drawing, own?.picture, 66.dp)
            Column(Modifier.weight(1f)) {
                Label(stringResource(R.string.cosmic_icon_name), 13.5.sp, colors.muted)
                BasicTextField(
                    name,
                    { typed ->
                        name = typed.take(24)
                        change { it.copy(name = name.trim().takeIf { text -> text.isNotEmpty() && text != usual }) }
                    },
                    Modifier.fillMaxWidth().padding(top = 3.dp),
                    singleLine = true,
                    textStyle = TextStyle(color = colors.ink, fontSize = 20.sp, fontFamily = Jost),
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { field ->
                        Box(
                            Modifier.height(38.dp).drawBehind {
                                drawLine(colors.ring, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx())
                            },
                            contentAlignment = Alignment.CenterStart,
                        ) { field() }
                    },
                )
            }
            RoundTap("x", stringResource(R.string.cosmic_close)) { overlay.close(true) }
        }
        Column(
            Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Label(stringResource(R.string.cosmic_icon_style), 14.sp, colors.muted)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                iconStyles().forEach { (choice, title) ->
                    StyleTile(title, own?.picture == null && choice == (own?.style ?: skin.look.homeIcons), Modifier.width(98.dp), {
                        change { it.copy(style = choice.takeIf { choice != skin.look.homeIcons }, picture = null) }
                    }) { AppIcon(app, choice, own?.drawing, null, 50.dp) }
                }
            }
            Label(stringResource(R.string.cosmic_icon_drawing), 14.sp, colors.muted)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawingTile(own?.picture != null, stringResource(R.string.cosmic_icon_picture), {
                    CosmicRequests.image(launcher, "icon", ICON_PICTURE, ICON_PICTURE) { file ->
                        if (file == null) launcher.cosmicHome.edits.say(R.string.cosmic_picture_unreadable) else change { it.copy(picture = file) }
                    }
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Drawn("photo", 22.dp, colors.ink)
                        Label("+", 15.sp, colors.ink)
                    }
                }
                DrawingTile(own?.picture == null && own?.drawing == null, usual, {
                    change { it.copy(drawing = null, picture = null) }
                }) { AppIcon(app, IconChoice.SYSTEM, null, null, 30.dp) }
                Drawings.forApps.forEach { drawing ->
                    DrawingTile(own?.picture == null && own?.drawing == drawing, drawing, {
                        change { it.copy(drawing = drawing, picture = null) }
                    }) { Drawn(drawing, 24.dp, colors.ink) }
                }
            }
            SheetSwitch(stringResource(R.string.cosmic_icon_everywhere), everywhere) { on ->
                if (own != null) HomeIcons.setEverywhere(launcher, key, on)
            }
            Label(
                (if (own == null && !skin.theme.plain) stringResource(R.string.cosmic_icon_new_ones, theme) + " " else "") +
                    stringResource(R.string.cosmic_icon_drawer_note),
                13.5.sp, colors.muted, maxLines = 4,
            )
            if (own != null) {
                val back = stringResource(R.string.cosmic_icon_back, usual)
                SheetButton(
                    if (skin.theme.plain) stringResource(R.string.cosmic_icon_reset_phone) else stringResource(R.string.cosmic_icon_reset, theme),
                    primary = false,
                ) {
                    val undo = HomeIcons.reset(launcher, key)
                    overlay.close(true)
                    launcher.cosmicHome.edits.say(back, undo)
                }
            }
        }
    }

    @Composable
    private fun DrawingTile(on: Boolean, name: String, onClick: () -> Unit, content: @Composable () -> Unit) {
        val colors = LocalSheet.current
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier.pressable(0.92f, onClick = onClick).size(52.dp).clip(shape).background(colors.raised)
                .border(2.dp, if (on) colors.accent else androidx.compose.ui.graphics.Color.Transparent, shape)
                .semantics {
                    selected = on
                    contentDescription = name
                },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** The ways icons can look here, and what each is called: the theme's own, the phone's, packs, then other themes'. */
@Composable
fun iconStyles(): List<Pair<String, String>> {
    val launcher = LocalCosmic.current.launcher
    val skin = LocalSkin.current
    val packs by produceState(emptyList<HomeIcons.Pack>()) {
        value = withContext(Dispatchers.IO) { HomeIcons.packs(launcher) }
    }
    // The theme's own goes along when the theme is changed.
    val ours = CosmicThemes.all.map { theme ->
        val choice = if (theme.id == skin.theme.id) IconChoice.THEME else if (theme.drawsIcons) theme.id else IconChoice.SYSTEM
        choice to stringResource(PACK_NAMES.getValue(theme.id))
    }
    return ours + packs.map { IconChoice.PACK + it.packageName to it.name }
}

private val PACK_NAMES = mapOf(
    "launchpad" to R.string.cosmic_pack_launchpad, "lyra" to R.string.cosmic_pack_lyra, "umbra" to R.string.cosmic_pack_umbra,
    "cassini" to R.string.cosmic_pack_cassini, "europa" to R.string.cosmic_pack_europa, "voyager" to R.string.cosmic_pack_voyager,
    "cygnus" to R.string.cosmic_pack_cygnus, "olympus" to R.string.cosmic_pack_olympus,
)

/** [app]'s icon as a style and drawing would have it, or as a [picture]. */
@Composable
fun AppIcon(app: ItemInfoWithIcon, style: String, drawing: String?, picture: String?, size: Dp) {
    val context = LocalCosmic.current.launcher
    val skin = LocalSkin.current
    val icon = remember(app, style, drawing, picture, skin) {
        val plate = if (skin.theme.plain) null else CosmicHome.iconStyle(context)
        HomeIcons.draw(context, app, app.newIcon(context, 0), style, drawing, picture, plate)
    }
    Image(rememberDrawablePainter(icon), null, Modifier.size(size))
}

@Composable
fun StyleTile(name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, icons: @Composable () -> Unit) {
    val colors = LocalSheet.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.pressable(0.96f, onClick = onClick).clip(shape).background(if (on) colors.raised else androidx.compose.ui.graphics.Color.Transparent)
            .border(2.dp, if (on) colors.accent else androidx.compose.ui.graphics.Color.Transparent, shape)
            .semantics { selected = on }
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { icons() }
        Label(name, 13.5.sp, colors.ink, maxLines = 1, align = TextAlign.Center)
    }
}

/** Large enough for the largest icon on the sharpest screen, in pixels. */
private const val ICON_PICTURE = 432
