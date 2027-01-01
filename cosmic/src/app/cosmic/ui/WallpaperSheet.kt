package app.cosmic.ui

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicRequests
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.Look
import app.cosmic.core.Skin
import app.cosmic.core.ThemePhotos
import app.cosmic.core.Wallpaper
import app.cosmic.core.WallpaperKind
import app.cosmic.home.LockScreen
import com.android.launcher3.R
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Only the wallpaper, for the home screen's long-press menu. */
@Composable
fun WallpaperSheet(onClose: () -> Unit) {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    BottomSheet(onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetTitle(stringResource(R.string.cosmic_wallpaper_for, stringResource(skin.theme.nameRes)), Modifier.weight(1f))
            IconTap(Icons.Rounded.Close, stringResource(R.string.cosmic_close), LocalSheet.current.muted, 18.dp, 36.dp, onClose)
        }
        WallpaperPicker(skin) { env.store.updateLook(skin.theme.id, it) }
    }
}

/**
 * Chooses what the active theme stands on: its living wallpaper, the person's picture, the phone's wallpaper, a plain colour
 * or a photo. Each theme remembers its own choice, and how dark and blurred it is.
 */
@Composable
fun WallpaperPicker(skin: Skin, onlyTiles: Boolean = false, edit: ((Look) -> Look) -> Unit) {
    val env = LocalCosmic.current
    val scope = rememberCoroutineScope()
    val paper = skin.look.wallpaper
    val own = paper.picture
    val photos = remember(skin.theme) { ThemePhotos.all(env.launcher, skin.theme) }
    fun change(block: (Wallpaper) -> Wallpaper) = edit { it.copy(wallpaper = block(it.wallpaper)) }

    /** As [edit], for another kind of wallpaper. Leaving the living one says what that means for the theme. */
    fun choose(block: (Look) -> Look) {
        val stage = skin.theme.stage?.takeIf { paper.kind == WallpaperKind.LIVING }
        edit(block)
        env.sky.arrive(1.25f)
        if (stage != null) {
            StageCard.show(env, skin.theme, stage, back = { edit { it.copy(wallpaper = paper) } }) { keep -> change { it.copy(keepCentrepiece = keep) } }
        }
    }

    /** Shows a picture, darkened just enough for the clock to be read on it. */
    fun show(source: PictureSource, block: (Look, darken: Float) -> Look) {
        scope.launch {
            val still = loadPicture(env.launcher, source, STILL_WIDTH, STILL_HEIGHT)
            if (still == null) {
                env.launcher.cosmicHome.edits.say(R.string.cosmic_picture_unreadable)
                return@launch
            }
            choose { look -> block(look, still.darken()) }
        }
    }
    fun showOwn(name: String) = show(PictureSource.Stored(name)) { look, darken ->
        look.copy(wallpaper = look.wallpaper.copy(kind = WallpaperKind.PICTURE, picture = name, darken = darken))
    }
    val pick = {
        val metrics = env.launcher.resources.displayMetrics
        CosmicRequests.image(env.launcher, "${skin.theme.id}_picture", metrics.widthPixels, metrics.heightPixels) { name ->
            if (name == null) env.launcher.cosmicHome.edits.say(R.string.cosmic_picture_unreadable) else showOwn(name)
        }
    }

    // Opens with the photo in use in view. The four tiles before the photos come with it if there is room.
    val at = photos.indexOf(skin.photo)
    val list = rememberLazyListState(if (at > 0) at + FIXED_TILES - 1 else 0)
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Tile(stringResource(R.string.cosmic_wallpaper_living), skin.wallpaper == WallpaperKind.LIVING, {
                change { it.copy(kind = WallpaperKind.LIVING, darken = null, keepCentrepiece = false) }
                env.sky.arrive(1.25f)
            }) {
                val still = remember(skin.theme, skin.look.palette) { LockScreen.living(env.launcher, skin, 252, 420).asImageBitmap() }
                Image(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        item {
            Tile(stringResource(R.string.cosmic_wallpaper_own), skin.wallpaper == WallpaperKind.PICTURE, {
                if (own == null || skin.wallpaper == WallpaperKind.PICTURE) pick() else showOwn(own)
            }) {
                if (own == null) TileIcon("plus") else Still(PictureSource.Stored(own), Modifier.fillMaxSize())
            }
        }
        item {
            Tile(stringResource(R.string.cosmic_wallpaper_phone), skin.wallpaper == WallpaperKind.PHONE, {
                choose { it.copy(wallpaper = paper.copy(kind = WallpaperKind.PHONE, darken = null, lockToo = false)) }
            }) { TileIcon("screen") }
        }
        item {
            Tile(stringResource(R.string.cosmic_wallpaper_plain), skin.wallpaper == WallpaperKind.PLAIN, {
                choose { it.copy(wallpaper = paper.copy(kind = WallpaperKind.PLAIN)) }
            }) {
                val colour = paper.colour?.let(::Color)
                val brushes = remember(skin.theme, skin.palette) { skin.theme.plainWallpaper(skin.palette) }
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        if (colour != null) drawRect(colour) else brushes.forEach { drawRect(it) }
                    },
                )
            }
        }
        items(photos, key = { it.name }) { photo ->
            val name = photo.title.ifEmpty { photo.name.replace('-', ' ') }
            Tile(photo.title, skin.photo == photo, {
                show(PictureSource.Asset(photo.file)) { look, darken ->
                    look.copy(wallpaper = look.wallpaper.copy(kind = WallpaperKind.PHOTO, photo = photo.name, darken = photo.darken ?: darken))
                }
            }, description = name) { PhotoStill(photo, Modifier.fillMaxSize()) }
        }
    }

    if (onlyTiles) return
    when (skin.wallpaper) {
        WallpaperKind.PICTURE -> SheetRow(stringResource(R.string.cosmic_wallpaper_another), onClick = pick)
        WallpaperKind.PHONE -> SheetRow(stringResource(R.string.cosmic_wallpaper_phone_change), onClick = env::openPhoneWallpaper)
        WallpaperKind.PLAIN -> PlainColours(skin) { colour -> change { it.copy(kind = WallpaperKind.PLAIN, colour = colour) } }
        WallpaperKind.PHOTO, WallpaperKind.LIVING -> Unit
    }
    val keep = skin.theme.stage?.keep
    if (keep != null && skin.wallpaper != WallpaperKind.LIVING) {
        SheetSwitch(stringResource(keep), paper.keepCentrepiece) { on -> change { it.copy(keepCentrepiece = on) } }
    }
    if (skin.overPicture) {
        val title = stringResource(R.string.cosmic_wallpaper_darken)
        SheetHeading(title, "${(skin.tint * 100).roundToInt()}%")
        SheetSlider(title, skin.tint / MAX_DARKEN) { level -> change { it.copy(darken = level * MAX_DARKEN) } }
    }
    if (skin.wallpaper == WallpaperKind.PHOTO || skin.wallpaper == WallpaperKind.PICTURE) {
        val title = stringResource(R.string.cosmic_wallpaper_blur)
        SheetHeading(title, "${(paper.blur * MAX_BLUR.value).roundToInt()}")
        SheetSlider(title, paper.blur) { level -> change { it.copy(blur = level) } }
    }
    if (LockScreen.canFollow(skin)) {
        SheetHeading(stringResource(R.string.cosmic_wallpaper_use))
        Segments(
            listOf(false to stringResource(R.string.cosmic_wallpaper_home), true to stringResource(R.string.cosmic_wallpaper_both)),
            paper.lockToo,
        ) { both -> change { it.copy(lockToo = both) } }
    }
}

/** The palette's own background and a few colours to use instead. */
@Composable
private fun PlainColours(skin: Skin, onPick: (Int?) -> Unit) {
    val colors = LocalSheet.current
    val context = LocalContext.current
    val chosen = skin.look.wallpaper.colour
    val own = remember(skin.theme, skin.look.palette) { Skin.paletteOf(context, skin.theme, skin.look.palette).base }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
        (listOf<Int?>(null) + PLAIN).forEach { value ->
            val colour = value?.let(::Color) ?: own
            val active = value == chosen
            val name = stringResource(R.string.cosmic_colour_named, "#%06x".format(colour.toArgb() and 0xFFFFFF))
            Box(
                Modifier
                    .pressable(0.92f, Role.RadioButton) { onPick(value) }
                    .semantics {
                        selected = active
                        contentDescription = name
                    }
                    .size(40.dp).clip(CircleShape).background(colour)
                    .border(if (active) 3.dp else 1.dp, if (active) colors.accent else colors.ring, CircleShape),
            )
        }
    }
}

@Composable
private fun Tile(
    label: String?,
    active: Boolean,
    onClick: () -> Unit,
    description: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalSheet.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .width(84.dp)
            .pressable(0.96f, Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = active
                description?.let { contentDescription = it }
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(84.dp, 140.dp).clip(shape).background(colors.raised)
                .border(if (active) 2.dp else 1.dp, if (active) colors.accent else colors.ring, shape),
        ) {
            content()
            if (active) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp).clip(CircleShape).background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = colors.onAccent) }
            }
        }
        Label(label.orEmpty(), 11.5.sp, if (active) colors.ink else colors.muted, Modifier.fillMaxWidth(), maxLines = 2, align = TextAlign.Center)
    }
}

@Composable
private fun BoxScope.TileIcon(drawing: String) =
    Box(Modifier.align(Alignment.Center)) { Drawn(drawing, 26.dp, LocalSheet.current.ink) }

private const val FIXED_TILES = 4
private const val MAX_DARKEN = 0.8f

/** Night blue, coal, wine, pine, plum and sand. */
private val PLAIN = listOf(0xFF1D2A36, 0xFF10131A, 0xFF5B2A2A, 0xFF274534, 0xFF3B2F55, 0xFFB98A57).map { it.toInt() }
