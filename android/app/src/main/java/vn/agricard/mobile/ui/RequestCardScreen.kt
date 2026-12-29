package vn.agricard.mobile.ui

import android.app.DatePickerDialog
import android.content.Context
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import vn.agricard.mobile.NativeUi
import vn.agricard.mobile.Portrait
import vn.agricard.mobile.model.CardRequestSubmission
import vn.agricard.mobile.service.CardRequestDraft

/** Card issuance request screen encapsulating portrait preview, profile inputs, and validation. */
class RequestCardScreen(
    private val context: Context,
    private val ui: NativeUi,
    private var draft: CardRequestDraft,
    private val onPickPhoto: () -> Unit,
    private val onValidationError: (String) -> Unit,
    private val onSubmit: (submission: CardRequestSubmission, clearPins: () -> Unit) -> Unit,
    private val onBack: () -> Unit
) : EmployeeScreen {

    override val title: String = "Yêu cầu cấp thẻ"
    override val subtitle: String = "Hồ sơ sẽ được admin kiểm tra trước khi cấp thẻ."
    override val showNavigation: Boolean = false

    private var nameInput: EditText? = null
    private var dobInput: EditText? = null
    private var cccdInput: EditText? = null
    private var photoPreview: ImageView? = null

    override fun render(container: LinearLayout) {
        val panel = ui.panel(container)
        val preview = ImageView(context).apply {
            contentDescription = "Ảnh chân dung đã chọn"
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(Portrait.decode(draft.portraitDataUrl))
            setBackgroundColor(ui.tint)
        }
        photoPreview = preview
        panel.addView(
            preview,
            LinearLayout.LayoutParams(ui.dp(96), ui.dp(120)).apply { bottomMargin = ui.dp(12) }
        )

        ui.add(panel, ui.button("Chọn ảnh", secondary = true, action = onPickPhoto))
        ui.add(
            panel,
            ui.text("Ảnh tự cắt 160 × 200, nén JPEG dưới 12 KB để lưu trực tiếp trên thẻ.", 12f, ui.muted)
        )

        val nameField = ui.field(panel, "Họ và tên", draft.fullName)
        val dobField = ui.field(panel, "Ngày sinh (yyyy-MM-dd)", draft.dob).apply {
            isFocusable = false
            setOnClickListener { openDatePicker(this) }
        }
        val cccdField = ui.field(panel, "CCCD (12 chữ số)", draft.cccd, numeric = true)
        val pinField = ui.field(panel, "PIN thẻ (4–8 chữ số)", password = true, numeric = true)
        val confirmPinField = ui.field(panel, "Nhập lại PIN", password = true, numeric = true)

        nameInput = nameField
        dobInput = dobField
        cccdInput = cccdField

        ui.add(
            panel,
            ui.text("Đây là PIN chính thức của thẻ do bạn tự chọn. Admin không xem được PIN.", 13f, ui.muted)
        )
        ui.add(panel, ui.button("Gửi yêu cầu cấp thẻ") {
            submitForm(nameField, dobField, cccdField, pinField, confirmPinField)
        })
        ui.add(container, ui.button("Quay lại", secondary = true, action = onBack))
    }

    fun captureDraft(): CardRequestDraft {
        draft = draft.copy(
            fullName = nameInput?.text?.toString() ?: draft.fullName,
            dob = dobInput?.text?.toString() ?: draft.dob,
            cccd = cccdInput?.text?.toString() ?: draft.cccd
        )
        return draft
    }

    fun updatePortrait(encodedPortrait: String) {
        draft = draft.copy(portraitDataUrl = encodedPortrait)
        photoPreview?.setImageBitmap(Portrait.decode(encodedPortrait))
    }

    private fun openDatePicker(targetField: EditText) {
        val dialog = DatePickerDialog(
            context,
            { _, year, month, day ->
                targetField.setText("%04d-%02d-%02d".format(year, month + 1, day))
            },
            2000,
            0,
            15
        )
        dialog.datePicker.maxDate = System.currentTimeMillis()
        dialog.show()
    }

    private fun submitForm(
        nameField: EditText,
        dobField: EditText,
        cccdField: EditText,
        pinField: EditText,
        confirmPinField: EditText
    ) {
        val fullName = nameField.text.toString().trim()
        val dob = dobField.text.toString()
        val cccd = cccdField.text.toString()
        val pin = pinField.text.toString()
        val confirmPin = confirmPinField.text.toString()

        val error = validate(draft.portraitDataUrl, fullName, dob, cccd, pin, confirmPin)
        if (error != null) {
            onValidationError(error)
            return
        }

        val submission = CardRequestSubmission(
            fullName = fullName,
            dob = dob,
            cccd = cccd,
            photo = draft.portraitDataUrl,
            pin = pin
        )
        onSubmit(submission) {
            pinField.text.clear()
            confirmPinField.text.clear()
        }
    }

    private fun validate(
        portrait: String,
        fullName: String,
        dob: String,
        cccd: String,
        pin: String,
        confirmPin: String
    ): String? = when {
        portrait.isBlank() -> "Vui lòng chọn ảnh chân dung."
        fullName.isBlank() || fullName.length > 80 -> "Họ tên cần từ 1 đến 80 ký tự."
        dob.isBlank() -> "Vui lòng chọn ngày sinh."
        !cccd.matches(CCCD_REGEX) -> "CCCD phải có đúng 12 chữ số."
        !pin.matches(PIN_REGEX) -> "PIN gồm 4 đến 8 chữ số."
        pin != confirmPin -> "Hai mã PIN chưa trùng nhau."
        else -> null
    }

    private companion object {
        val CCCD_REGEX = Regex("[0-9]{12}")
        val PIN_REGEX = Regex("[0-9]{4,8}")
    }
}
