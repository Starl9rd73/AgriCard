package vn.agricard.mobile.ui

import android.widget.LinearLayout
import vn.agricard.mobile.NativeUi
import vn.agricard.mobile.model.CardStatus
import vn.agricard.mobile.model.EmployeeOverview

/** Employee home tab displaying card readiness, request progress, and assigned farm areas. */
class HomeScreen(
    private val ui: NativeUi,
    greetingName: String,
    private val overview: EmployeeOverview?,
    private val onBeginRequest: () -> Unit,
    private val onOpenCard: () -> Unit,
    private val onRefresh: () -> Unit
) : EmployeeScreen {

    override val title: String = "Xin chào,\n$greetingName"
    override val subtitle: String = "Một kết nối nhỏ, cùng chăm sóc trang trại xanh."

    override fun render(container: LinearLayout) {
        val latestRequest = overview?.latestRequest
        val activeCard = overview?.liveCard
        val canRequest = overview?.canSubmitRequest ?: true

        renderHeroPanel(container, activeCard != null, latestRequest?.status, canRequest)
        if (latestRequest != null) {
            renderRequestProgress(container, latestRequest.statusDisplayLabel(), latestRequest.note)
        }
        renderAssignedAreas(container)
        ui.add(container, ui.button("Làm mới", secondary = true, action = onRefresh))
    }

    private fun renderHeroPanel(
        container: LinearLayout,
        hasLiveCard: Boolean,
        latestRequestStatus: String?,
        canRequest: Boolean
    ) {
        val hero = ui.panel(container, tinted = true)
        val heroTitle = when {
            hasLiveCard -> "Sẵn sàng cho ngày mới."
            latestRequestStatus != null -> CardStatus.fromCode(latestRequestStatus)?.displayLabel ?: "Đang xử lý"
            else -> "Bắt đầu hành trình xanh."
        }
        val heroBody = if (hasLiveCard) {
            "Thẻ đã được cấp. Xác thực tại kiosk để thao tác trong khu vực được phân quyền."
        } else {
            "Gửi hồ sơ và PIN bạn chọn để admin duyệt, nạp thẻ và cấp quyền."
        }

        ui.add(hero, ui.text(heroTitle, 23f, ui.dark, bold = true))
        ui.add(hero, ui.text(heroBody, 14f, ui.dark))
        if (canRequest) {
            ui.add(hero, ui.button("Yêu cầu cấp thẻ", action = onBeginRequest))
        }
        if (hasLiveCard) {
            ui.add(hero, ui.button("Xem thẻ của tôi", action = onOpenCard))
        }
    }

    private fun renderRequestProgress(container: LinearLayout, statusLabel: String, note: String) {
        val panel = ui.panel(container)
        ui.add(panel, ui.text("Tiến trình cấp thẻ", 18f, ui.ink, bold = true))
        ui.add(panel, ui.text(statusLabel, 16f, ui.green, bold = true))
        ui.add(panel, ui.text("Gửi hồ sơ  →  Admin duyệt  →  Ghi thẻ  →  Hoàn tất", 13f, ui.muted))
        if (note.isNotBlank()) {
            ui.add(panel, ui.text(note, 14f))
        }
    }

    private fun renderAssignedAreas(container: LinearLayout) {
        ui.add(container, ui.text("Khu vực được cấp", 20f, ui.ink, bold = true))
        val areas = overview?.areas.orEmpty()
        if (areas.isEmpty()) {
            ui.add(
                container,
                ui.text("Chưa được gán khu vực. Quyền sẽ có sau khi admin cấp thẻ.", 14f, ui.muted)
            )
            return
        }
        for (area in areas) {
            val panel = ui.panel(container)
            ui.add(panel, ui.text(area.name, 18f, ui.dark, bold = true))
            ui.add(panel, ui.text(area.permissionSummary(), 13f, ui.muted))
        }
    }
}
