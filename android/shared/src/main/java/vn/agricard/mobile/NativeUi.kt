package vn.agricard.mobile

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Small native Android view toolkit matching the AgriCard web color palette. */
class NativeUi(val activity: Activity) {

    val green = Color.rgb(21, 128, 61)
    val dark = Color.rgb(20, 83, 45)
    val ink = Color.rgb(23, 43, 34)
    val muted = Color.rgb(103, 124, 113)
    val background = Color.rgb(247, 249, 245)
    val tint = Color.rgb(232, 243, 233)
    val borderColor = Color.rgb(220, 231, 218)

    fun dp(n: Int): Int = (n * activity.resources.displayMetrics.density).toInt()

    fun column(): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
    }

    fun shape(color: Int, radius: Int = 18, border: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (border) {
                setStroke(dp(1), borderColor)
            }
        }

    fun text(
        value: String,
        size: Float = 15f,
        color: Int = ink,
        bold: Boolean = false
    ): TextView = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) {
            setTypeface(typeface, Typeface.BOLD)
        }
        setLineSpacing(dp(3).toFloat(), 1f)
    }

    fun add(parent: LinearLayout, child: View, gap: Int = 12) {
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(gap)
        }
        parent.addView(child, params)
    }

    fun panel(parent: LinearLayout, tinted: Boolean = false): LinearLayout = column().apply {
        background = shape(if (tinted) tint else Color.WHITE, border = !tinted)
        setPadding(dp(20), dp(20), dp(20), dp(20))
        add(parent, this, 16)
    }

    fun button(label: String, secondary: Boolean = false, action: () -> Unit): Button =
        Button(activity).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            minHeight = dp(50)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(if (secondary) dark else Color.WHITE)
            background = shape(if (secondary) tint else green, 12)
            setOnClickListener { action() }
        }

    fun field(
        parent: LinearLayout,
        label: String,
        value: String = "",
        password: Boolean = false,
        numeric: Boolean = false
    ): EditText {
        add(parent, text(label, 13f, muted, bold = true), 6)
        return EditText(activity).apply {
            setText(value)
            textSize = 15f
            setTextColor(ink)
            setSingleLine(true)
            inputType = resolveInputType(password, numeric)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            background = shape(Color.WHITE, 10, border = true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = label
            add(parent, this, 16)
        }
    }

    private fun resolveInputType(password: Boolean, numeric: Boolean): Int = when {
        password && numeric -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        numeric -> InputType.TYPE_CLASS_NUMBER
        else -> InputType.TYPE_CLASS_TEXT
    }
}
