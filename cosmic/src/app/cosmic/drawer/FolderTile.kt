package app.cosmic.drawer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import app.cosmic.core.CosmicStore
import com.android.launcher3.R
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.util.Themes

/** A folder in the launcher's own grid of apps. */
class FolderItem(val card: GroupDrawer.Card) : AdapterItem(BaseAllAppsAdapter.VIEW_TYPE_COSMIC_FOLDER) {
    override fun isSameAs(other: AdapterItem?) = other is FolderItem && other.card.category == card.category

    override fun isContentSame(other: AdapterItem?) =
        other is FolderItem && other.card.name == card.name && other.card.apps.map(Categories::keyOf) == card.apps.map(Categories::keyOf)
}

/** A category as a folder: its first apps on a plate, and its name where apps have theirs. */
@SuppressLint("ViewConstructor")
class FolderTile private constructor(private val launcher: QuickstepLauncher) : View(launcher) {
    private val profile get() = launcher.deviceProfile.allAppsProfile
    private val plate = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(launcher, R.font.cosmic_jost)
    }
    private var name = ""
    private var icons = emptyList<FastBitmapDrawable>()

    fun show(item: AdapterItem) {
        val card = (item as? FolderItem)?.card ?: return
        name = card.name
        contentDescription = resources.getQuantityString(R.plurals.cosmic_apps_count, card.apps.size, card.apps.size).let { "$name, $it" }
        icons = card.apps.take(4).map { CosmicDrawer.icon(context, it, it.newIcon(context, 0)) }
        icons.forEach { it.callback = this }
        plate.color = CosmicStore.get(context).skin.value.palette.ink.copy(alpha = 0.13f).toArgb()
        text.color = Themes.getAttrColor(context, android.R.attr.textColorPrimary)
        text.textSize = profile.iconTextSizePx
        setOnClickListener { launcher.appsView?.cosmic?.choose(card.category) }
        invalidate()
    }

    override fun verifyDrawable(who: Drawable) = who in icons || super.verifyDrawable(who)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), profile.cellHeightPx)

    override fun onDraw(canvas: Canvas) {
        val size = profile.iconSizePx.toFloat()
        val names = profile.iconTextSizePx > 0
        val tall = size + if (names) profile.iconDrawablePaddingPx + text.fontMetrics.run { descent - ascent } else 0f
        val left = (width - size) / 2
        val top = (height - tall) / 2
        canvas.drawRoundRect(left, top, left + size, top + size, size * 0.3f, size * 0.3f, plate)
        val small = size * 0.34f
        val gap = size * 0.08f
        val edge = (size - 2 * small - gap) / 2
        icons.forEachIndexed { i, icon ->
            val x = left + edge + i % 2 * (small + gap)
            val y = top + edge + i / 2 * (small + gap)
            icon.bounds = Rect(x.toInt(), y.toInt(), (x + small).toInt(), (y + small).toInt())
            icon.draw(canvas)
        }
        if (names) {
            val shown = TextUtils.ellipsize(name, text, width * 0.92f, TextUtils.TruncateAt.END)
            canvas.drawText(shown, 0, shown.length, width / 2f, top + size + profile.iconDrawablePaddingPx - text.fontMetrics.ascent, text)
        }
    }

    companion object {
        /** For the launcher's adapter, which only has folders to show in the home screen's drawer. */
        @JvmStatic
        fun create(context: Context): FolderTile =
            FolderTile(generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.firstNotNullOf { it as? QuickstepLauncher })
    }
}
