package vn.agricard.kiosk.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import vn.agricard.kiosk.R

/** Native Android View toolkit with AgriCard Kiosk tokens, typography, and touch targets. */
class KioskUi(val ctx: Context) {

    fun dp(n: Int): Int = (n * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun color(id: Int): Int = ctx.getColor(id)

    val bg: Int get() = color(R.color.k_background)
    val surface: Int get() = color(R.color.k_surface)
    val ink: Int get() = color(R.color.k_ink)
    val muted: Int get() = color(R.color.k_secondary)
    val primary: Int get() = color(R.color.k_primary)
    val tint: Int get() = color(R.color.k_tint)
    val border: Int get() = color(R.color.k_border)
    val forest: Int get() = color(R.color.k_forest)

    fun column(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    fun row(): LinearLayout = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }

    fun pad(view: View, x: Int, y: Int = x) = view.setPadding(dp(x), dp(y), dp(x), dp(y))

    fun shape(fill: Int, radius: Int = 12, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    fun text(value: String, size: Int = 15, tone: Int = ink, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(tone)
            typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
            includeFontPadding = true
            setLineSpacing(dp(1).toFloat(), 1f)
        }

    fun heading(value: String, size: Int = 25, tone: Int = ink): TextView =
        text(value, size, tone, bold = true).apply {
            typeface = Typeface.DEFAULT_BOLD
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }

    fun icon(resId: Int, tone: Int, size: Int = 24): ImageView = ImageView(ctx).apply {
        setImageResource(resId)
        setColorFilter(tone)
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun add(parent: LinearLayout, child: View, after: Int = 0) {
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(after) }
        parent.addView(child, params)
    }

    fun grow(row: LinearLayout, child: View, left: Int = 0, right: Int = 0) {
        val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(left)
            marginEnd = dp(right)
        }
        row.addView(child, params)
    }

    fun line(parent: LinearLayout) {
        parent.addView(
            View(ctx).apply { setBackgroundColor(border) },
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        )
    }

    fun clickable(
        view: View,
        fill: Int,
        radius: Int = 12,
        stroke: Int? = null,
        onClick: () -> Unit
    ) {
        view.background = RippleDrawable(
            ColorStateList.valueOf(RIPPLE_COLOR),
            shape(fill, radius, stroke),
            null
        )
        view.isFocusable = true
        view.setOnClickListener { onClick() }
    }

    fun button(label: String, filled: Boolean = false, onClick: () -> Unit): Button =
        Button(ctx).apply {
            text = label
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            minimumHeight = dp(48)
            setTextColor(if (filled) color(R.color.k_on_primary) else primary)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            stateListAnimator = null
            clickable(this, if (filled) primary else tint, 12, onClick = onClick)
            pad(this, 14, 8)
        }

    fun navRow(parent: LinearLayout, label: String, glyph: Int, onClick: () -> Unit) {
        val row = row()
        clickable(row, surface, 12, border, onClick)
        pad(row, 16, 12)
        row.minimumHeight = dp(52)
        row.addView(icon(glyph, primary, 22))
        grow(row, text(label, 16, ink, bold = true), 14, 6)
        row.addView(icon(R.drawable.k_next, muted, 18))
        add(parent, row, 8)
    }

    fun field(
        parent: LinearLayout,
        label: String,
        value: String = "",
        numeric: Boolean = false,
        password: Boolean = false
    ): EditText {
        val input = EditText(ctx).apply {
            id = View.generateViewId()
            isSingleLine = true
            inputType = when {
                password -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                numeric -> InputType.TYPE_CLASS_NUMBER
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
            setText(value)
            textSize = 18f
            setTextColor(ink)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            isSaveEnabled = false
            contentDescription = label
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), shape(surface, 10, primary))
                addState(intArrayOf(), shape(surface, 10, border))
            }
            minHeight = dp(52)
            pad(this, 14, 10)
        }
        add(parent, text(label, 14, ink, bold = true).apply { labelFor = input.id }, 5)
        add(parent, input, 18)
        return input
    }

    private companion object {
        const val RIPPLE_COLOR = 0x260F824E
    }
}
