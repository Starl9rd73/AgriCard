package vn.agricard.kiosk.ui

import android.widget.LinearLayout
import vn.agricard.kiosk.R
import vn.agricard.mobile.model.ActionLogEntry
import vn.agricard.mobile.model.DateTimeFormatterUtil
import vn.agricard.mobile.model.SensorReading
import vn.agricard.mobile.model.SensorType

/** Typed views for Kiosk sensor trend history and area action audit logs. */
class HistoryPagesView(private val ui: KioskUi) {

    fun renderReadings(
        container: LinearLayout,
        allReadings: List<SensorReading>,
        selectedMetric: String,
        limit: Int,
        onSelectMetric: (String) -> Unit,
        onLoadMore: () -> Unit
    ) {
        for (pair in SensorType.entries.chunked(2)) {
            val row = ui.row()
            pair.forEachIndexed { idx, sensorType ->
                val isSelected = sensorType.code == selectedMetric
                val btn = ui.button(sensorType.displayName, filled = isSelected) {
                    onSelectMetric(sensorType.code)
                }.apply { this.isSelected = isSelected }
                ui.grow(row, btn, if (idx == 0) 0 else 8)
            }
            ui.add(container, row, 8)
        }

        val samples = allReadings.filter { it.type == selectedMetric }
        if (samples.isEmpty()) {
            ui.add(container, ui.text("Chưa có số đo.", tone = ui.muted), 16)
            return
        }

        renderTrendCard(container, samples, selectedMetric)
        ui.add(container, ui.heading("Các lần đo", 19), 8)
        for (entry in samples.take(limit)) {
            val row = ui.row()
            ui.pad(row, 2, 10)
            ui.grow(
                row,
                ui.text(DateTimeFormatterUtil.formatLocal(entry.measuredAt, includeSeconds = true), 15, ui.muted)
            )
            row.addView(ui.text(entry.formattedValue(), 16, ui.ink, bold = true))
            ui.add(container, row)
            ui.line(container)
        }
        if (samples.size > limit) {
            ui.add(container, ui.button("Xem thêm số đo", onClick = onLoadMore), 8)
        }
    }

    fun renderLogs(
        container: LinearLayout,
        entries: List<ActionLogEntry>,
        limit: Int,
        onLoadMore: () -> Unit
    ) {
        if (entries.isEmpty()) {
            ui.add(container, ui.text("Chưa có thao tác.", tone = ui.muted), 18)
        }
        for (entry in entries.take(limit)) {
            val panel = ui.column().apply {
                ui.pad(this, 14, 12)
                background = ui.shape(ui.surface, 12, ui.border)
            }
            val row = ui.row()
            ui.grow(row, ui.text(entry.actionDisplayLabel(), 17, ui.ink, bold = true), right = 8)

            val badgeTextColor = if (entry.isFailure) ui.color(R.color.k_danger) else ui.primary
            val badgeBgColor = if (entry.isFailure) ui.color(R.color.k_danger_bg) else ui.tint
            val statusBadge = ui.text(entry.statusDisplayLabel(), 13, badgeTextColor, bold = true).apply {
                background = ui.shape(badgeBgColor, 8)
                ui.pad(this, 8, 4)
            }
            row.addView(statusBadge)
            ui.add(panel, row, 6)

            entry.deviceName?.let { ui.add(panel, ui.text(it, 15), 2) }
            val meta = "${DateTimeFormatterUtil.formatLocal(entry.createdAt)} · ${entry.actorName}"
            ui.add(panel, ui.text(meta, 14, ui.muted))
            ui.add(container, panel, 8)
        }
        if (entries.size > limit) {
            ui.add(container, ui.button("Xem thêm thao tác", onClick = onLoadMore), 8)
        }
    }

    private fun renderTrendCard(
        container: LinearLayout,
        samples: List<SensorReading>,
        metricCode: String
    ) {
        val plot = ui.column().apply {
            background = ui.shape(ui.surface, 14, ui.border)
            ui.pad(this, 16)
        }
        val latest = samples.first()
        ui.add(plot, ui.text("Số đo gần nhất", 14, ui.muted))
        ui.add(plot, ui.heading(latest.formattedValue(), 28))
        ui.add(
            plot,
            ui.text(DateTimeFormatterUtil.formatLocal(latest.measuredAt, includeSeconds = true), 14, ui.muted),
            8
        )

        val recent = samples.filter { it.numericValue != null }.take(30)
        if (recent.size > 1) {
            val chart = ReadingTrendView(ui.ctx, recent).apply {
                contentDescription = "Biểu đồ ${SensorType.displayNameOf(metricCode)}, ${recent.size} số đo"
            }
            plot.addView(chart, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(88)))

            val rangeRow = ui.row()
            val startLabel = DateTimeFormatterUtil.formatLocal(recent.last().measuredAt, true).substringBefore(" ·")
            val endLabel = DateTimeFormatterUtil.formatLocal(recent.first().measuredAt, true).substringBefore(" ·")
            ui.grow(rangeRow, ui.text(startLabel, 13, ui.muted))
            rangeRow.addView(ui.text(endLabel, 13, ui.muted))
            ui.add(plot, rangeRow)
        }
        ui.add(container, plot, 20)
    }
}
