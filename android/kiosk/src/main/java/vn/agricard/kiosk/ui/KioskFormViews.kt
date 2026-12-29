package vn.agricard.kiosk.ui

import android.content.Context
import android.text.InputFilter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import vn.agricard.kiosk.R
import vn.agricard.kiosk.service.DeviceCommandRequest
import vn.agricard.mobile.model.FarmDevice
import vn.agricard.mobile.model.KioskCardOption

/** Typed native form views for Kiosk card picker, PIN auth/change, and irrigation configuration. */
class KioskFormViews(
    private val context: Context,
    private val ui: KioskUi,
    private val shell: KioskShellView
) {

    fun renderCardPicker(
        container: LinearLayout,
        cards: List<KioskCardOption>,
        loaded: Boolean,
        onSelectCard: (KioskCardOption) -> Unit,
        onRefresh: () -> Unit
    ) {
        shell.renderTitle(container, "Chọn thẻ ảo", "Chọn thẻ để xác thực bằng PIN.")
        if (loaded) {
            if (cards.isEmpty()) {
                ui.add(container, ui.text("Chưa có thẻ hoạt động."))
            }
            for (card in cards) {
                val row = ui.row()
                ui.clickable(row, ui.surface, 12, ui.border) { onSelectCard(card) }
                ui.pad(row, 16, 12)
                row.addView(ui.icon(R.drawable.k_card, ui.primary))

                val labels = ui.column()
                ui.add(labels, ui.text(card.fullName, 17, ui.ink, bold = true))
                ui.add(labels, ui.text(card.serial, 14, ui.muted))
                ui.grow(row, labels, 14, 8)
                row.addView(ui.icon(R.drawable.k_next, ui.muted, 18))
                ui.add(container, row, 8)
            }
        }
        ui.add(container, ui.button("Làm mới", onClick = onRefresh))
    }

    fun renderVerifyPin(
        container: LinearLayout,
        card: KioskCardOption,
        onSubmitPin: (String) -> Unit
    ) {
        shell.renderTitle(container, "Xác thực thẻ", "${card.fullName} · ${card.serial}")
        val pinInput = pinField(container, "PIN thẻ")
        shell.setPrimaryFooterAction("Xác thực") {
            val value = pinInput.text.toString()
            if (!value.matches(PIN_REGEX)) {
                pinInput.error = "Nhập PIN gồm 4–8 chữ số."
                return@setPrimaryFooterAction
            }
            onSubmitPin(value)
        }
    }

    fun renderChangePin(
        container: LinearLayout,
        employeeName: String,
        onSubmitChange: (oldPin: String, newPin: String) -> Unit
    ) {
        shell.renderTitle(container, "Đổi PIN thẻ", employeeName)
        val oldPin = pinField(container, "PIN hiện tại")
        val newPin = pinField(container, "PIN mới")
        val confirmPin = pinField(container, "Nhập lại PIN mới")

        shell.setPrimaryFooterAction("Lưu PIN") {
            val before = oldPin.text.toString()
            val after = newPin.text.toString()
            when {
                !before.matches(PIN_REGEX) -> oldPin.error = "Nhập PIN gồm 4–8 chữ số."
                !after.matches(PIN_REGEX) -> newPin.error = "Nhập PIN gồm 4–8 chữ số."
                after == before -> newPin.error = "PIN mới phải khác PIN hiện tại."
                after != confirmPin.text.toString() -> confirmPin.error = "PIN xác nhận chưa khớp."
                else -> onSubmitChange(before, after)
            }
        }
    }

    fun renderIrrigationForm(
        container: LinearLayout,
        areaName: String,
        device: FarmDevice,
        autoMode: Boolean,
        onSubmitCommand: (DeviceCommandRequest) -> Unit
    ) {
        shell.renderTitle(
            container,
            if (autoMode) "Cấu hình tưới tự động" else "Tưới hẹn giờ",
            "$areaName · ${device.name}"
        )

        val enabledCheck = CheckBox(context).apply {
            text = "Bật tưới tự động"
            minHeight = ui.dp(48)
            setTextColor(ui.ink)
            isChecked = device.autoEnabled
        }
        val thresholdInput = if (autoMode) {
            ui.add(container, enabledCheck)
            ui.field(
                container,
                "Ngưỡng độ ẩm đất (%)",
                device.threshold.toInt().toString(),
                numeric = true
            )
        } else {
            null
        }
        val durationInput = ui.field(
            container,
            "Thời gian tưới (giây)",
            if (autoMode) device.durationSeconds.toString() else "10",
            numeric = true
        )

        shell.setPrimaryFooterAction(if (autoMode) "Lưu cấu hình" else "Bắt đầu tưới") {
            val duration = durationInput.text.toString().toIntOrNull()
            val threshold = thresholdInput?.text?.toString()?.toIntOrNull()
            when {
                duration == null || duration !in 1..300 ->
                    durationInput.error = "Nhập từ 1 đến 300 giây."
                thresholdInput != null && (threshold == null || threshold !in 0..100) ->
                    thresholdInput.error = "Nhập từ 0 đến 100%."
                else -> {
                    val command = DeviceCommandRequest(
                        deviceId = device.id,
                        action = if (autoMode) "AUTO" else "IRRIGATE",
                        durationSeconds = duration,
                        autoEnabled = if (autoMode) enabledCheck.isChecked else null,
                        threshold = if (autoMode) threshold else null
                    )
                    onSubmitCommand(command)
                }
            }
        }
    }

    private fun pinField(parent: LinearLayout, label: String): EditText =
        ui.field(parent, label, password = true, numeric = true).apply {
            filters = arrayOf(InputFilter.LengthFilter(8))
            isSaveEnabled = false
        }

    private companion object {
        val PIN_REGEX = Regex("[0-9]{4,8}")
    }
}
