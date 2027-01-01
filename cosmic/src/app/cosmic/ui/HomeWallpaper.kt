package app.cosmic.ui

import kotlin.math.abs
import android.view.ViewTreeObserver
import androidx.compose.ui.graphics.Color
import kotlin.math.min
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.core.CosmicSheet
import app.cosmic.core.CosmicEnv
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import app.cosmic.glass.keepFor
import app.cosmic.sky.LivingSky
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.WallpaperKind
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The strongest blur, and how much wider than the screen a picture is so that it can move with the pages. */
val MAX_BLUR = 24.dp
private const val PARALLAX = 0.08f

/** What every page is drawn on. The phone's own wallpaper is only darkened. */
@Composable
fun HomeWallpaper() {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val source = PictureSource.of(skin)
    val brushes = remember(skin.theme, palette) { skin.theme.plainWallpaper(palette) }
    val glass = if (skin.wallpaper == WallpaperKind.PHONE) Modifier else Modifier.keepFor(env.backdrop, LocalView.current) {
        env.sky.run {
            frame
            time
            page
            zoom
        }
        env.pageOffset
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(glass)) {
        val width = (constraints.maxWidth * (1 + PARALLAX)).toInt()
        val height = (constraints.maxHeight * (1 + PARALLAX)).toInt()
        // Keeps the last picture until the next one has been read, so changing it never flashes.
        val picture by produceState<Picture?>(null, source, width, height) {
            value = if (source == null || width == 0 || height == 0) null else loadPicture(env.launcher, source, width, height)
        }
        val shown = picture.takeIf { source != null }
        val radius = with(LocalDensity.current) { MAX_BLUR.toPx() } * skin.look.wallpaper.blur
        val soft by produceState<ImageBitmap?>(null, shown, radius) {
            value = if (shown == null || radius < 1f) null else withContext(Dispatchers.Default) { soften(shown.bitmap, radius).asImageBitmap() }
        }

        // Dark status bar icons where it is light behind them. Only the launcher knows about the phone's wallpaper.
        val darkIcons = when {
            skin.wallpaper == WallpaperKind.PHONE -> null
            shown != null -> shown.top * (1 - skin.tint) + skin.cover.luminance() * skin.tint > 0.4f
            else -> !palette.dark
        }
        DisposableEffect(env, darkIcons) {
            env.setDarkStatusIcons(darkIcons)
            onDispose { env.setDarkStatusIcons(null) }
        }

        val lifecycle = LocalLifecycleOwner.current
        val moves = skin.wallpaper == WallpaperKind.LIVING || skin.keepsCentrepiece || skin.theme.turns
        LaunchedEffect(lifecycle, moves) {
            if (moves) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { env.sky.run() }
        }
        val focused = LocalWindowInfo.current.isWindowFocused
        SideEffect { env.sky.covered = !focused }
        val now by rememberNow()
        LaunchedEffect(now) {
            env.sky.refresh()
            env.sky.poke(0.1f)
        }
        if (skin.wallpaper == WallpaperKind.LIVING) {
            LivingSky(skin, env.sky)
        } else if (skin.wallpaper != WallpaperKind.PHONE) {
            Box(Modifier.fillMaxSize().drawBehind { brushes.forEach { drawRect(it) } })
        }
        val fade by animateFloatAsState(if (shown == null) 0f else 1f, tween(260), label = "picture")
        shown?.let {
            Image(
                soft ?: it.image,
                contentDescription = null,
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = fade
                    scaleX = 1 + PARALLAX
                    scaleY = scaleX
                    translationX = (0.5f - env.pageOffset) * PARALLAX * size.width
                },
                contentScale = ContentScale.Crop,
            )
        }
        if (skin.overPicture && skin.tint > 0f) Box(Modifier.fillMaxSize().background(skin.cover.copy(alpha = skin.tint)))
        if (skin.keepsCentrepiece || skin.wallpaper != WallpaperKind.LIVING && skin.theme.sky.any { it.near }) {
            LivingSky(skin, env.sky) { it.near || it.centrepiece && skin.keepsCentrepiece }
        }
    }
}

/** Shows what a swipe past the first page is about to open. */
@Composable
fun DiscoverHint() {
    val pull = LocalCosmic.current.discoverPull
    if (pull <= 0.02f) return
    val palette = LocalSkin.current.palette
    val ready = pull >= 1f
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        Column(
            Modifier.offset(x = (pull * 26 - 6).dp).graphicsLayer { alpha = pull },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.size((34 + 14 * pull).dp).clip(CircleShape).background(if (ready) palette.accent else palette.sheet),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    anyIcon(R.drawable.ic_allapps_search),
                    contentDescription = null,
                    Modifier.size(20.dp),
                    tint = if (ready) palette.onAccent else palette.ink,
                )
            }
            Label(stringResource(R.string.cosmic_discover), 11.sp, palette.ink)
        }
    }
}

/** While the home screen is being changed it stands further back, above the sheet, in a frame of its own. */
@Composable
fun Stage(env: CosmicEnv) {
    val open = env.sheet is CosmicSheet.Customise
    val step = remember { Animatable(0f) }
    LaunchedEffect(open) { step.animateTo(if (open) 1f else 0f, Springs.spatial()) }
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxHeight - GlassSheetGap - GlassSheetFrame - CustomiseRoom - nav
        val size = min(0.56f, (room - TOP) / maxHeight)
        val lift = 0.5f - (room + TOP) / 2 / maxHeight
        LaunchedEffect(size, lift) {
            snapshotFlow { step.value }.collect { now ->
                env.sky.backSize = size
                env.sky.backLift = lift
                if (env.sky.back != now) env.sky.back = now
                stepBack(env.launcher, now, size, lift)
            }
        }
        // Laid out again for another theme, the pages forget where they stood.
        DisposableEffect(size, lift) {
            val pages = env.launcher.workspace
            val watch = ViewTreeObserver.OnPreDrawListener {
                val now = step.value
                if (now > 0.001f && abs(pages.scaleX - (1 + (size - 1) * now)) > 0.001f) stepBack(env.launcher, now, size, lift)
                true
            }
            pages.viewTreeObserver.addOnPreDrawListener(watch)
            onDispose { pages.viewTreeObserver.removeOnPreDrawListener(watch) }
        }
        if (step.value <= 0.001f) return@BoxWithConstraints
        val ink = LocalSkin.current.palette.run { if (dark) Color.White else ink }
        val veil = if (LocalSkin.current.palette.dark) Color.Black.copy(alpha = 0.42f) else Color(0x80E2ECF3)
        Canvas(Modifier.fillMaxSize()) {
            val now = step.value
            val by = 1 + (size - 1) * now
            val wide = this.size.width * by
            val high = this.size.height * by
            val at = Offset((this.size.width - wide) / 2, (this.size.height - high) / 2 - this.size.height * lift * now)
            val round = CornerRadius(54.dp.toPx() * by)
            val frame = Path().apply { addRoundRect(RoundRect(Rect(at, Size(wide, high)), round)) }
            clipPath(frame, ClipOp.Difference) { drawRect(veil, alpha = now.coerceIn(0f, 1f)) }
            drawPath(frame, ink, alpha = 0.25f * now.coerceIn(0f, 1f), style = Stroke(1.2.dp.toPx()))
        }
    }
}

/** Below the status bar. */
private val TOP = 56.dp

/** The launcher's own views go along with the sky. Nothing of this is left once they are back. */
private fun stepBack(launcher: QuickstepLauncher, now: Float, size: Float, lift: Float) {
    val layer = launcher.dragLayer
    val by = 1 + (size - 1) * now
    listOf<View>(launcher.workspace, launcher.hotseat, launcher.workspace.pageIndicator as View).forEach { view ->
        if (now == 0f) {
            if (view.getTag(R.id.cosmic_home) == null) return@forEach
            view.setTag(R.id.cosmic_home, null)
            view.resetPivot()
            view.scaleX = 1f
            view.scaleY = 1f
            view.translationY = 0f
            view.clipBounds = null
        } else {
            view.setTag(R.id.cosmic_home, true)
            view.pivotX = layer.width / 2f - view.left
            view.pivotY = layer.height / 2f - view.top
            view.scaleX = by
            view.scaleY = by
            view.translationY = -layer.height * lift * now
            // The pages beside this one would stand next to the frame, and a rail goes on beyond the screen.
            val cut = view === launcher.workspace || launcher.deviceProfile.cosmicDock?.rail == true && view === launcher.hotseat
            view.clipBounds = if (cut) android.graphics.Rect(0, 0, view.width, view.height) else null
        }
    }
}
