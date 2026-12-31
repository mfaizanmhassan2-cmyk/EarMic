package com.example.earmic

import android.content.Context
import android.view.View
import android.view.ViewGroup

// Puts children side by side and wraps to a new line when the next one does not fit
class FlowLayout(c: Context) : ViewGroup(c) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val maxW = MeasureSpec.getSize(widthSpec)
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            if (v.visibility == View.GONE) continue
            v.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val lp = v.layoutParams as MarginLayoutParams
            val w = v.measuredWidth + lp.marginEnd
            val h = v.measuredHeight + lp.topMargin
            if (x > 0 && x + w > maxW) { y += rowH; x = 0; rowH = 0 }
            x += w
            if (h > rowH) rowH = h
        }
        setMeasuredDimension(maxW, y + rowH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val maxW = r - l
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            if (v.visibility == View.GONE) continue
            val lp = v.layoutParams as MarginLayoutParams
            val w = v.measuredWidth + lp.marginEnd
            val h = v.measuredHeight + lp.topMargin
            if (x > 0 && x + w > maxW) { y += rowH; x = 0; rowH = 0 }
            val top = y + lp.topMargin
            v.layout(x, top, x + v.measuredWidth, top + v.measuredHeight)
            x += w
            if (h > rowH) rowH = h
        }
    }

    override fun generateLayoutParams(attrs: android.util.AttributeSet?): LayoutParams =
        MarginLayoutParams(context, attrs)

    override fun generateDefaultLayoutParams(): LayoutParams =
        MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun generateLayoutParams(p: LayoutParams?): LayoutParams =
        MarginLayoutParams(p)

    override fun checkLayoutParams(p: LayoutParams?): Boolean = p is MarginLayoutParams
}
