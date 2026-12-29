package app.cosmic.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import androidx.core.graphics.scale
import app.cosmic.core.CosmicFiles
import app.cosmic.core.LocalSkin
import app.cosmic.core.Skin
import app.cosmic.core.ThemePhoto
import app.cosmic.core.WallpaperKind
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where a picture is read from: the app's own assets, or a file the person picked. */
sealed interface PictureSource {
    data class Asset(val path: String) : PictureSource
    /** [name] is that of a file in [CosmicFiles]. */
    data class Stored(val name: String) : PictureSource

    companion object {
        /** What [skin] stands on, or null when that is not a picture of ours. */
        fun of(skin: Skin): PictureSource? = when (skin.wallpaper) {
            WallpaperKind.PHOTO -> skin.photo?.let { Asset(it.file) }
            WallpaperKind.PICTURE -> skin.look.wallpaper.picture?.let(::Stored)
            else -> null
        }
    }
}

/** A picture ready to draw. [top] is how light it is behind the status bar, from 0 to 1. */
class Picture(val bitmap: Bitmap, val top: Float) {
    val image: ImageBitmap = bitmap.asImageBitmap()

    /** How much to darken it for white text to be readable where the clock sits. */
    fun darken(): Float {
        var sum = 0f
        for (row in 0 until SAMPLES) {
            for (column in 0 until SAMPLES) {
                val x = (column * 2 + 1) * bitmap.width / (SAMPLES * 2)
                val y = bitmap.height * (0.08f + 0.5f * (row + 0.5f) / SAMPLES)
                val pixel = bitmap.getPixel(x, y.toInt())
                sum += pixel.red * 0.2126f + pixel.green * 0.7152f + pixel.blue * 0.0722f
            }
        }
        return ((sum / (255 * SAMPLES * SAMPLES) - 0.18f) * 0.9f).coerceIn(0.08f, 0.55f)
    }

    private companion object {
        const val SAMPLES = 16
    }
}

/**
 * Reads the middle of a picture at exactly the size it will be shown, so a large photo costs no more
 * memory than the screen. Null if it can't be read.
 */
suspend fun loadPicture(context: Context, source: PictureSource, width: Int, height: Int): Picture? =
    withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decode(context, source, width, height)
            } else {
                decodeOld(context, source, width, height)
            }
            bitmap.prepareToDraw()
            Picture(bitmap, topLightness(bitmap))
        }.onFailure { Log.w("CosmicPictures", "Could not read a picture", it) }.getOrNull()
    }

@Suppress("NewApi")
private fun decode(context: Context, source: PictureSource, width: Int, height: Int): Bitmap {
    val input = when (source) {
        is PictureSource.Asset -> ImageDecoder.createSource(context.assets, source.path)
        is PictureSource.Stored -> ImageDecoder.createSource(CosmicFiles.of(context, source.name))
    }
    return ImageDecoder.decodeBitmap(input) { decoder, info, _ ->
        val scale = max(width / info.size.width.toFloat(), height / info.size.height.toFloat())
        val fullWidth = ceil(info.size.width * scale).toInt().coerceAtLeast(width)
        val fullHeight = ceil(info.size.height * scale).toInt().coerceAtLeast(height)
        decoder.setTargetSize(fullWidth, fullHeight)
        val left = (fullWidth - width) / 2
        val top = (fullHeight - height) / 2
        decoder.crop = Rect(left, top, left + width, top + height)
        // The graphics memory variant can't be read back, which topLightness has to do.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}

/** Android 8 has no ImageDecoder. This gets the size roughly right and leaves the cropping to the view. */
private fun decodeOld(context: Context, source: PictureSource, width: Int, height: Int): Bitmap {
    fun read(options: BitmapFactory.Options): Bitmap? = when (source) {
        is PictureSource.Asset -> context.assets.open(source.path)
        is PictureSource.Stored -> CosmicFiles.of(context, source.name).inputStream()
    }.use { BitmapFactory.decodeStream(it, null, options) }

    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    read(options)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (options.outWidth / (options.inSampleSize * 2) >= width && options.outHeight / (options.inSampleSize * 2) >= height) {
        options.inSampleSize *= 2
    }
    return requireNotNull(read(options)) { "Not a picture" }
}

/**
 * Rewrites a picked picture so that it is no larger than it takes to cover [width] by [height]. False if
 * it isn't a picture this phone can read. Android 8 only checks it.
 */
fun shrinkPicture(file: File, width: Int, height: Int): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return options.outWidth > 0
    }
    return runCatching {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val scale = max(width / info.size.width.toFloat(), height / info.size.height.toFloat())
            if (scale < 1f) {
                decoder.setTargetSize(ceil(info.size.width * scale).toInt(), ceil(info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        @Suppress("DEPRECATION")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP, 92, it) }
    }.onFailure { Log.w("CosmicPictures", "Not a picture", it) }.getOrDefault(false)
}

/**
 * A blurred copy for a radius in pixels. It is smaller than the original: a blur leaves no detail to lose,
 * and this way it costs little however strong it is.
 */
fun soften(bitmap: Bitmap, radius: Float): Bitmap {
    val step = (radius / 3f).coerceIn(2f, 8f)
    val width = (bitmap.width / step).toInt().coerceAtLeast(1)
    val height = (bitmap.height / step).toInt().coerceAtLeast(1)
    val small = bitmap.scale(width, height)
    var from = IntArray(width * height).also { small.getPixels(it, 0, width, 0, 0, width, height) }
    var to = IntArray(width * height)
    val reach = (radius / step).roundToInt().coerceAtLeast(1)
    // Three passes of an average look like a real blur. Each one turns the picture on its side.
    repeat(3) {
        averageRows(from, to, width, height, reach)
        averageRows(to, from, height, width, reach)
    }
    return Bitmap.createBitmap(from, width, height, Bitmap.Config.ARGB_8888)
}

/** Averages every pixel with [reach] neighbours to each side and writes rows as columns. */
private fun averageRows(from: IntArray, to: IntArray, width: Int, height: Int, reach: Int) {
    val count = reach * 2 + 1
    for (y in 0 until height) {
        val row = y * width
        var red = 0
        var green = 0
        var blue = 0
        for (i in -reach..reach) {
            val pixel = from[row + i.coerceIn(0, width - 1)]
            red += pixel.red
            green += pixel.green
            blue += pixel.blue
        }
        for (x in 0 until width) {
            to[x * height + y] = Color.rgb(red / count, green / count, blue / count)
            val gone = from[row + (x - reach).coerceAtLeast(0)]
            val next = from[row + (x + reach + 1).coerceAtMost(width - 1)]
            red += next.red - gone.red
            green += next.green - gone.green
            blue += next.blue - gone.blue
        }
    }
}

private fun topLightness(bitmap: Bitmap): Float {
    val across = 12
    val down = 3
    var sum = 0f
    for (row in 0 until down) {
        for (column in 0 until across) {
            val x = (column * 2 + 1) * bitmap.width / (across * 2)
            val y = (row * 2 + 1) * bitmap.height / (down * 2 * 25)
            sum += ColorUtils.calculateLuminance(bitmap.getPixel(x, y)).toFloat()
        }
    }
    return sum / (across * down)
}

/** The small version of a theme's photo, for menus. */
@Composable
fun PhotoStill(photo: ThemePhoto, modifier: Modifier) {
    Still(PictureSource.Asset(photo.file), modifier)
}

@Composable
fun Still(source: PictureSource, modifier: Modifier) {
    val context = LocalContext.current
    val still by produceState<Picture?>(null, source) { value = loadPicture(context, source, STILL_WIDTH, STILL_HEIGHT) }
    Box(modifier) {
        still?.let { Image(it.image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

const val STILL_WIDTH = 240
const val STILL_HEIGHT = 436

/** What the active theme stands on, small enough for the gallery. */
@Composable
fun WallpaperStill(modifier: Modifier) {
    val skin = LocalSkin.current
    Box(modifier.drawBehind { skin.theme.plainWallpaper(skin.palette).forEach { drawRect(it) } }) {
        skin.photo?.let { PhotoStill(it, Modifier.fillMaxSize()) }
    }
}
