package dev.sks.tvlauncher

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.widget.HorizontalScrollView

/** Row scroller that keeps the screen-edge margin when bringing a focused tile into view. */
class Shelf(context: Context, attrs: AttributeSet?) : HorizontalScrollView(context, attrs) {
    private val margin = (56 * resources.displayMetrics.density).toInt()

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int =
        super.computeScrollDeltaToGetChildRectOnScreen(Rect(rect).apply { inset(-margin, 0) })
}
