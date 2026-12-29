package vn.agricard.mobile.ui

import android.content.Context
import android.widget.ImageView
import android.widget.LinearLayout
import vn.agricard.mobile.NativeUi
import vn.agricard.mobile.Portrait
import vn.agricard.mobile.model.EmployeeCard

/** Displays the employee's provisioned Java Card portrait, serial, and status. */
class CardScreen(
    private val context: Context,
    private val ui: NativeUi,
    private val employeeName: String,
    private val cards: List<EmployeeCard>,
    private val canRequest: Boolean,
    private val onBeginRequest: () -> Unit,
    private val onRefresh: () -> Unit
) : EmployeeScreen {

    override val title: String = "Thẻ của tôi"
    override val subtitle: String = "Danh tính của bạn trong trang trại."

    override fun render(container: LinearLayout) {
        if (cards.isEmpty()) {
            ui.add(container, ui.text("Bạn chưa được cấp thẻ."))
            if (canRequest) {
                ui.add(container, ui.button("Yêu cầu cấp thẻ", action = onBeginRequest))
            }
        }
        for (card in cards) {
            renderCardPanel(container, card)
        }
        ui.add(container, ui.button("Làm mới", secondary = true, action = onRefresh))
    }

    private fun renderCardPanel(container: LinearLayout, card: EmployeeCard) {
        val panel = ui.panel(container, tinted = true)
        val photoView = ImageView(context).apply {
            contentDescription = "Ảnh nhân viên trên thẻ"
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(Portrait.decode(card.photo))
        }
        panel.addView(
            photoView,
            LinearLayout.LayoutParams(ui.dp(96), ui.dp(120)).apply { bottomMargin = ui.dp(16) }
        )
        ui.add(panel, ui.text(employeeName, 24f, ui.dark, bold = true))
        ui.add(panel, ui.text(card.serial, 15f, ui.dark))
        ui.add(panel, ui.text(card.statusDisplayLabel(), 15f, ui.green, bold = true))
        ui.add(
            panel,
            ui.text("PIN không hiển thị trong app. Đổi PIN tại kiosk bằng PIN hiện tại.", 13f, ui.muted)
        )
    }
}
