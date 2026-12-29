package app.cosmic.home

import app.cosmic.sky.paint
import app.cosmic.motion.SkyMotion
import android.graphics.Picture
import android.os.Build
import androidx.compose.ui.graphics.Canvas as NativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import app.cosmic.core.Skin
import app.cosmic.core.WallpaperKind
import app.cosmic.ui.MAX_BLUR
import app.cosmic.ui.PictureSource
import app.cosmic.ui.loadPicture
import app.cosmic.ui.soften
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Puts a theme's wallpaper on the lock screen too, as a still. */
object LockScreen {

    /** Whether [skin] has something to put there. With the phone's wallpaper at home, that is the theme's sky. */
    fun canFollow(skin: Skin): Boolean = !skin.theme.plain

    /** False if this phone doesn't let an app do it. */
    suspend fun set(context: Context, skin: Skin): Boolean = withContext(Dispatchers.IO) {
        val manager = WallpaperManager.getInstance(context)
        if (!manager.isWallpaperSupported || !manager.isSetWallpaperAllowed) return@withContext false
        runCatching { manager.setBitmap(still(context, skin), null, true, WallpaperManager.FLAG_LOCK) != 0 }
            .onFailure { Log.w("CosmicLockScreen", "Could not set the lock screen", it) }
            .getOrDefault(false)
    }

    /** What [skin] stands on, drawn once at the size of the screen. */
    suspend fun still(context: Context, skin: Skin): Bitmap {
        val metrics = context.resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        if (skin.wallpaper == WallpaperKind.LIVING || skin.wallpaper == WallpaperKind.PHONE) return living(context, skin, width, height)
        val result = createBitmap(width, height)
        val picture = PictureSource.of(skin)?.let { loadPicture(context, it, width, height) }
        val radius = MAX_BLUR.value * metrics.density * skin.look.wallpaper.blur
        val image = picture?.let { if (radius < 1f) it.bitmap else soften(it.bitmap, radius) }
        CanvasDrawScope().draw(
            Density(metrics.density),
            LayoutDirection.Ltr,
            Canvas(result.asImageBitmap()),
            Size(width.toFloat(), height.toFloat()),
        ) {
            skin.theme.plainWallpaper(skin.palette).forEach { drawRect(it) }
            image?.let {
                drawImage(it.asImageBitmap(), dstSize = IntSize(width, height))
                drawRect(skin.cover, alpha = skin.tint)
            }
            if (skin.keepsCentrepiece) drawImage(living(context, skin, width, height, onlyCentrepiece = true).asImageBitmap())
        }
        return result
    }

    /** One moment of the living wallpaper. Shaders only draw on hardware, which hands back a picture of its own kind. */
    fun living(context: Context, skin: Skin, width: Int, height: Int, onlyCentrepiece: Boolean = false): Bitmap {
        val motion = SkyMotion(context).apply { refresh() }
        fun DrawScope.sky() = skin.theme.sky.forEach { if (!it.near && (it.centrepiece || !onlyCentrepiece)) it.paint(this, motion, skin) }
        val size = Size(width.toFloat(), height.toFloat())
        val density = Density(width / 390f)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            // No shaders here, so nothing needs the hardware.
            return createBitmap(width, height).also {
                CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(it.asImageBitmap()), size) { sky() }
            }
        }
        val picture = Picture()
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, NativeCanvas(picture.beginRecording(width, height)), size) { sky() }
        picture.endRecording()
        return Bitmap.createBitmap(picture, width, height, Bitmap.Config.HARDWARE).let { it.copy(Bitmap.Config.ARGB_8888, false) ?: it }
    }
}
