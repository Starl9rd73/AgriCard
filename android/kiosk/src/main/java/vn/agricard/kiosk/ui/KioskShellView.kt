package vn.agricard.kiosk.ui

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import vn.agricard.kiosk.R
import vn.agricard.kiosk.service.KioskPage
import vn.agricard.mobile.model.FarmArea
import vn.agricard.mobile.model.FarmDevice
import vn.agricard.mobile.model.SensorType

/** Navigation callbacks exposed from KioskShellView to KioskActivity. */
interface KioskDashboardCallbacks {
    fun onConnectCard()
    fun onLogout()
    fun onChangePin()
    fun onNavigateBack()
    fun onOpenArea(areaId: Long)
    fun onOpenSensorHistory()
    fun onOpenActionLogs()
    fun onToggleDevice(device: FarmDevice)
    fun onOpenIrrigation(device: FarmDevice, autoMode: Boolean)
}

/** Owns the Kiosk shell chrome (header, status banner, scrollable content, footer) and typed dashboard views. */
class KioskShellView(
    private val activity: Activity,
    private val ui: KioskUi,
    private val callbacks: KioskDashboardCallbacks
) {

    private val root = ui.column()
    private val header = ui.row()
    private val scroll = ScrollView(activity)
    private val content = ui.column()
    private val footer = ui.column()
    private val status = ui.text("", 14)

    private var currentPage = KioskPage.AREAS
    private val scrollOffsets = mutableMapOf<KioskPage, Int>()
    private var offsetGeneration = 0
    private val hideStatusRunnable = Runnable { status.visibility = View.GONE }

    init {
        root.fitsSystemWindows = true
        root.setBackgroundColor(ui.bg)

        ui.pad(header, 16, 6)
        header.minimumHeight = ui.dp(60)
        header.setBackgroundColor(ui.surface)
        ui.add(root, header)
        ui.line(root)

        ui.pad(status, 20, 8)
        status.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        status.visibility = View.GONE
        ui.add(root, status)

        content.isFocusableInTouchMode = true
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        footer.setBackgroundColor(ui.surface)
        ui.add(root, footer)

        root.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) {
                val sidePadding = maxOf(ui.dp(18), (r - l - ui.dp(800)) / 2)
                content.setPadding(sidePadding, ui.dp(20), sidePadding, ui.dp(20))
                footer.setPadding(sidePadding, ui.dp(10), sidePadding, ui.dp(10))
            }
        }
        activity.setContentView(root)
    }

    fun enterPage(next: KioskPage, signedIn: Boolean, returning: Boolean) {
        scrollOffsets[currentPage] = scroll.scrollY
        offsetGeneration++
        activity.currentFocus?.let { focused ->
            activity.getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(focused.windowToken, 0)
        }
        content.requestFocus()
        currentPage = next

        header.removeAllViews()
        footer.removeAllViews()
        footer.visibility = View.GONE
        showMessage()

        if (next == KioskPage.AREAS) {
            renderRootHeader(signedIn)
        } else {
            renderSubpageHeader()
        }

        scroll.scrollTo(0, 0)
        val savedOffset = if (returning) scrollOffsets[next] ?: 0 else 0
        if (savedOffset > 0) {
            restoreScroll(savedOffset)
        }
    }

    fun clearScrollOffsets() = scrollOffsets.clear()

    fun setPrimaryFooterAction(label: String, action: () -> Unit) {
        footer.removeAllViews()
        footer.visibility = View.VISIBLE
        ui.add(footer, ui.button(label, filled = true, onClick = action))
    }

    fun showMessage(text: String = "", error: Boolean = false, transient: Boolean = false) {
        status.removeCallbacks(hideStatusRunnable)
        status.text = text
        status.setBackgroundColor(if (error) ui.color(R.color.k_danger_bg) else ui.tint)
        status.setTextColor(if (error) ui.color(R.color.k_danger) else ui.ink)
        status.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        if (transient) {
            status.postDelayed(hideStatusRunnable, 5000)
        }
    }

    fun renderBody(preserveScroll: Boolean = false, build: (LinearLayout) -> Unit) {
        val currentY = scroll.scrollY
        content.removeAllViews()
        build(content)
        if (preserveScroll && currentY > 0) {
            restoreScroll(currentY)
        }
    }

    fun renderTitle(container: LinearLayout, title: String, subtitle: String = "") {
        ui.add(container, ui.heading(title, 28), if (subtitle.isEmpty()) 18 else 3)
        if (subtitle.isNotEmpty()) {
            ui.add(container, ui.text(subtitle, 15, ui.muted), 18)
        }
    }

    fun renderSectionHeader(container: LinearLayout, label: String) {
        ui.add(container, ui.heading(label, 19), 10)
    }

    // -------------------------------------------------------------------------
    // Typed dashboard screens
    // -------------------------------------------------------------------------

    fun renderAreasOverview(
        container: LinearLayout,
        areas: List<FarmArea>,
        employeeName: String?,
        loading: Boolean
    ) {
        val hero = ui.column().apply {
            background = ui.shape(ui.forest, 18)
            ui.pad(this, 22, 20)
        }
        val heroHeading = if (employeeName == null) "Trang trại thông minh" else "Khu vực được cấp"
        ui.add(hero, ui.heading(heroHeading, 28, Color.WHITE), 6)
        ui.add(hero, ui.text(employeeName ?: "Trang trại An nhiên", 15, ui.color(R.color.k_mist), bold = true), 4)
        if (!loading) {
            ui.add(hero, ui.text("${areas.size} khu vực", 15, ui.color(R.color.k_lime)))
        }
        ui.add(container, hero, 22)

        renderSectionHeader(container, "Danh sách khu vực")
        if (areas.isEmpty()) {
            val emptyMessage = when {
                loading -> "Đang tải khu vực…"
                employeeName == null -> "Chưa có khu vực."
                else -> "Bạn chưa được cấp khu vực."
            }
            ui.add(container, ui.text(emptyMessage, tone = ui.muted))
        }

        val columns = if (activity.resources.configuration.screenWidthDp >= 650) 2 else 1
        for (group in areas.chunked(columns)) {
            val row = ui.row().apply { gravity = Gravity.TOP }
            group.forEachIndexed { idx, area ->
                ui.grow(row, buildAreaCard(area), if (idx == 0) 0 else 12)
            }
            if (group.size < columns) {
                ui.grow(row, View(activity), 12)
            }
            ui.add(container, row, 12)
        }
    }

    fun renderAreaDetail(container: LinearLayout, area: FarmArea, signedIn: Boolean) {
        renderTitle(container, area.name)
        renderCurrentSensors(container, area)

        ui.navRow(container, "Lịch sử cảm biến", R.drawable.k_chart, callbacks::onOpenSensorHistory)
        if (signedIn) {
            ui.navRow(container, "Lịch sử thao tác", R.drawable.k_log, callbacks::onOpenActionLogs)
        }

        renderSectionHeader(container, "Thiết bị")
        if (area.devices.isEmpty()) {
            ui.add(container, ui.text("Khu vực này chưa có thiết bị.", tone = ui.muted))
        }
        for (device in area.devices) {
            ui.add(container, buildDeviceTile(area, device, signedIn), 8)
        }
    }

    // -------------------------------------------------------------------------
    // Internal chrome & tile builders
    // -------------------------------------------------------------------------

    private fun renderRootHeader(signedIn: Boolean) {
        header.addView(ui.icon(R.drawable.k_leaf, ui.primary))
        ui.grow(header, ui.heading("AgriCard Kiosk", 20), 8, 8)
        if (signedIn) {
            header.addView(ui.button("Đổi PIN", onClick = callbacks::onChangePin))
        }
        setPrimaryFooterAction(
            label = if (signedIn) "Hoàn tất" else "Kết nối thẻ ảo",
            action = if (signedIn) callbacks::onLogout else callbacks::onConnectCard
        )
    }

    private fun renderSubpageHeader() {
        val backButton = ui.row()
        ui.clickable(backButton, ui.surface, onClick = callbacks::onNavigateBack)
        backButton.minimumHeight = ui.dp(48)
        backButton.addView(ui.icon(R.drawable.k_back, ui.primary, 20))
        backButton.addView(ui.text("Quay lại", 15, ui.primary, bold = true))
        backButton.contentDescription = "Quay lại"
        header.addView(backButton)
        ui.grow(header, ui.text("AgriCard Kiosk", 16, ui.muted, bold = true).apply { gravity = Gravity.END })
    }

    private fun restoreScroll(offset: Int) {
        val targetGeneration = offsetGeneration
        scroll.post {
            if (targetGeneration == offsetGeneration) {
                scroll.scrollTo(0, offset)
            }
        }
    }

    private fun buildAreaCard(area: FarmArea): View {
        val card = ui.column()
        ui.clickable(card, ui.surface, 14, ui.border) { callbacks.onOpenArea(area.id) }
        ui.pad(card, 16, 14)

        val top = ui.row()
        val (glyph, roleColor, tintColor) = when {
            area.name.contains("kính", ignoreCase = true) ->
                Triple(R.drawable.k_house, R.color.k_primary, R.color.k_tint)
            area.name.contains("cây", ignoreCase = true) ->
                Triple(R.drawable.k_orchard, R.color.k_soil, R.color.k_sand)
            else ->
                Triple(R.drawable.k_field, R.color.k_water, R.color.k_aqua)
        }
        val badge = ui.row().apply {
            background = ui.shape(ui.color(tintColor), 10)
            ui.pad(this, 8)
        }
        badge.addView(ui.icon(glyph, ui.color(roleColor), 24))
        top.addView(badge)
        ui.grow(top, ui.heading(area.name, 19), 12, 4)
        top.addView(ui.icon(R.drawable.k_next, ui.muted, 18))
        ui.add(card, top, 12)
        ui.line(card)

        val metricsRow = ui.row().apply { setPadding(0, ui.dp(10), 0, 0) }
        for (sensorType in listOf(SensorType.TEMP, SensorType.SOIL)) {
            val block = ui.column()
            ui.add(block, ui.text(sensorType.displayName, 13, ui.muted))
            ui.add(block, ui.text(area.readingFor(sensorType.code)?.formattedValue() ?: "—", 17, ui.ink, bold = true))
            ui.grow(metricsRow, block)
        }
        ui.add(card, metricsRow)
        return card
    }

    private fun renderCurrentSensors(container: LinearLayout, area: FarmArea) {
        renderSectionHeader(container, "Cảm biến hiện tại")
        for (pair in SensorType.entries.chunked(2)) {
            val row = ui.row()
            pair.forEachIndexed { idx, sensorType ->
                val metricCard = ui.column().apply {
                    background = ui.shape(ui.tint)
                    ui.pad(this, 13, 10)
                }
                ui.add(metricCard, ui.text(sensorType.displayName, 13, ui.muted))
                val formatted = area.readingFor(sensorType.code)?.formattedValue() ?: "—"
                ui.add(metricCard, ui.text(formatted, 22, ui.ink, bold = true))
                ui.grow(row, metricCard, if (idx > 0) 8 else 0)
            }
            ui.add(container, row, 8)
        }
    }

    private fun buildDeviceTile(area: FarmArea, device: FarmDevice, signedIn: Boolean): LinearLayout {
        val tile = ui.column().apply {
            background = ui.shape(ui.surface, 12, ui.border)
            ui.pad(this, 14)
        }
        val row = ui.row()
        row.addView(ui.icon(if (device.isPump) R.drawable.k_pump else R.drawable.k_light, ui.primary))

        val desc = ui.column()
        ui.add(desc, ui.text(device.name, 16, ui.ink, bold = true))
        ui.add(desc, ui.text(device.statusDescription(), 14, ui.muted))
        ui.grow(row, desc, 12, 5)

        if (signedIn && area.hasPermission(device.type)) {
            val toggleLabel = if (device.stateOn) "Tắt" else "Bật"
            row.addView(
                ui.button(toggleLabel) { callbacks.onToggleDevice(device) }.apply {
                    isEnabled = device.online
                    alpha = if (device.online) 1f else 0.5f
                    contentDescription = "$toggleLabel ${device.name}"
                }
            )
        }
        ui.add(tile, row)

        if (signedIn && device.isPump) {
            fun addPumpAction(label: String, autoMode: Boolean) {
                val btn = ui.button(label) { callbacks.onOpenIrrigation(device, autoMode) }.apply {
                    isEnabled = device.online
                    alpha = if (device.online) 1f else 0.5f
                }
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = ui.dp(8) }
                tile.addView(btn, params)
            }
            if (area.hasPermission("PUMP")) addPumpAction("Tưới hẹn giờ", false)
            if (area.hasPermission("AUTO")) addPumpAction("Cấu hình tưới tự động", true)
        }
        return tile
    }
}
