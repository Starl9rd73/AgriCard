package vn.agricard.kiosk.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.View
import vn.agricard.kiosk.R
import vn.agricard.mobile.model.DateTimeFormatterUtil
import vn.agricard.mobile.model.SensorReading
import java.text.NumberFormat
import kotlin.math.ceil
import kotlin.math.floor

/** Plots chronological sensor readings (API returns newest-first) preserving relative time gaps. */
class ReadingTrendView(context: Context, latestFirst: List<SensorReading>) : View(context) {

    private val samples = latestFirst.asReversed()
    private val values = samples.map { it.numericValue ?: 0.0 }
    private val times = samples.map { DateTimeFormatterUtil.parseEpochMillis(it.measuredAt) }
    private val unit = samples.first().unit
    private val isPercent = unit == "%"
    private val low = if (isPercent) minOf(0.0, floor(values.min())) else floor(values.min())
    private val high = if (isPercent) maxOf(100.0, ceil(values.max())) else maxOf(low + 1, ceil(values.max()))
    private val numberFormat = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    private val upperLabel = "${numberFormat.format(high)} $unit"
    private val lowerLabel = "${numberFormat.format(low)} $unit"
    private val density = resources.displayMetrics.density

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.k_primary)
        strokeWidth = 2.5f * density
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    }
    private val rulePaint = Paint().apply {
        color = context.getColor(R.color.k_border)
        strokeWidth = density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.k_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
    }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = maxOf(labelPaint.measureText(upperLabel), labelPaint.measureText(lowerLabel)) + 8 * density
        val right = width - 2 * density
        val top = labelPaint.textSize / 2 + density
        val bottom = height - top
        if (right <= left || top >= bottom) return

        val baselineOffset = (labelPaint.ascent() + labelPaint.descent()) / 2
        canvas.drawText(upperLabel, 0f, top - baselineOffset, labelPaint)
        canvas.drawText(lowerLabel, 0f, bottom - baselineOffset, labelPaint)
        for (y in listOf(top, (bottom + top) / 2, bottom)) {
            canvas.drawLine(left, y, right, y, rulePaint)
        }

        val startTime = times.first()
        val endTime = times.last()
        path.reset()
        values.forEachIndexed { index, value ->
            val timestamp = times[index]
            val fraction = if (timestamp != null && startTime != null && endTime != null && endTime > startTime) {
                (timestamp - startTime).toDouble() / (endTime - startTime)
            } else {
                index.toDouble() / values.lastIndex
            }
            val x = left + (right - left) * fraction.toFloat().coerceIn(0f, 1f)
            val y = bottom - (bottom - top) * ((value - low) / (high - low)).toFloat()
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, linePaint)
    }
}
