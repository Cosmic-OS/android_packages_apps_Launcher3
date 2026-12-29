package app.cosmic.drawer

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.util.Themes

/** A card for each category, with its first three apps. The rest are behind a small one. */
@SuppressLint("ViewConstructor")
class GroupDrawer(private val launcher: QuickstepLauncher, private val drawer: CosmicDrawer) : RecyclerView(launcher) {
    class Card(val category: String, val name: String, val apps: List<AppInfo>)

    private val dp = resources.displayMetrics.density
    private var cards = emptyList<Card>()
    private val grid = GridLayoutManager(launcher, 2)

    init {
        layoutManager = grid
        clipToPadding = false
        itemAnimator = null
        adapter = Cards()
        val side = (13 * dp).toInt()
        setPadding(side, (4 * dp).toInt(), side, (90 * dp).toInt())
    }

    @SuppressLint("NotifyDataSetChanged")
    fun show(cards: List<Card>) {
        this.cards = cards
        adapter?.notifyDataSetChanged()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Wide screens fit more than two.
        post { grid.spanCount = (w / (190 * dp)).toInt().coerceAtLeast(2) }
    }

    private inner class Cards : Adapter<ViewHolder>() {
        override fun getItemCount() = cards.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : ViewHolder(CardView()) {}

        override fun onBindViewHolder(holder: ViewHolder, position: Int) = (holder.itemView as CardView).show(cards[position])

        override fun onViewRecycled(holder: ViewHolder) = (holder.itemView as CardView).clear()
    }

    private inner class CardView : ViewGroup(launcher) {
        private val plate = Paint(Paint.ANTI_ALIAS_FLAG)
        private val name = TextView(launcher).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            maxLines = 1
            typeface = ResourcesCompat.getFont(launcher, R.font.cosmic_jost)
        }

        init {
            setWillNotDraw(false)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        fun show(card: Card) {
            clear()
            val ink = Themes.getAttrColor(context, android.R.attr.textColorPrimary)
            plate.color = ColorUtils.setAlphaComponent(ink, 18)
            name.setTextColor(ink)
            name.text = card.name
            addView(name)
            val more = card.apps.size > 4
            card.apps.take(if (more) 3 else 4).forEach { app ->
                val icon = drawerIcon(launcher, this, R.layout.cosmic_group_icon, app)
                icon.setContainerTextVisibility(false)
                icon.setPadding(0, (6 * dp).toInt(), 0, 0)
                addView(icon)
            }
            if (more) addView(More(card))
            launcher.appsView!!.appsStore.registerIconContainer(this)
            requestLayout()
        }

        fun clear() {
            launcher.appsView!!.appsStore.unregisterIconContainer(this)
            removeAllViews()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(width, ((PLATE + 44) * dp).toInt())
            val slot = MeasureSpec.makeMeasureSpec(((width - 34 * dp) / 2).toInt(), MeasureSpec.EXACTLY)
            for (i in 1 until childCount) getChildAt(i).measure(slot, MeasureSpec.makeMeasureSpec((62 * dp).toInt(), MeasureSpec.EXACTLY))
            name.measure(MeasureSpec.makeMeasureSpec((width - 14 * dp).toInt(), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            for (i in 1 until childCount) {
                val child = getChildAt(i)
                val x = (17 * dp).toInt() + (i - 1) % 2 * child.measuredWidth
                val y = (8 * dp).toInt() + (i - 1) / 2 * child.measuredHeight
                child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
            }
            val top = ((PLATE + 7) * dp).toInt()
            name.layout((7 * dp).toInt(), top, (7 * dp).toInt() + name.measuredWidth, top + name.measuredHeight)
        }

        override fun onDraw(canvas: Canvas) = canvas.drawRoundRect(7 * dp, 0f, width - 7 * dp, PLATE * dp, 26 * dp, 26 * dp, plate)
    }

    /** The fourth app and those after it, small. Opens the whole category. */
    private inner class More(card: Card) : View(launcher) {
        private val icons = card.apps.drop(3).take(4).map { CosmicDrawer.icon(context, it, it.newIcon(context, 0)) }

        init {
            contentDescription = context.getString(R.string.cosmic_category_all, card.name)
            icons.forEach { it.callback = this }
            setOnClickListener { drawer.choose(card.category) }
        }

        override fun verifyDrawable(who: android.graphics.drawable.Drawable) = who in icons || super.verifyDrawable(who)

        override fun onDraw(canvas: Canvas) {
            val size = (23 * dp).toInt()
            val gap = (4 * dp).toInt()
            val left = width / 2 - size - gap / 2
            val top = height / 2 - size - gap / 2
            icons.forEachIndexed { i, icon ->
                val x = left + i % 2 * (size + gap)
                val y = top + i / 2 * (size + gap)
                icon.bounds = Rect(x, y, x + size, y + size)
                icon.draw(canvas)
            }
        }
    }

    private companion object {
        const val PLATE = 140
    }
}
