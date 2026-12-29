package vn.agricard.mobile.ui

import android.widget.LinearLayout
import vn.agricard.mobile.NativeUi

/** Employee account screen supporting password updates and sign-out. */
class AccountScreen(
    private val ui: NativeUi,
    private val employeeName: String,
    private val username: String,
    private val onValidationError: (String) -> Unit,
    private val onSavePassword: (oldPassword: String, newPassword: String, clearInputs: () -> Unit) -> Unit,
    private val onLogout: () -> Unit
) : EmployeeScreen {

    override val title: String = "Tài khoản của tôi"
    override val subtitle: String = "Quản lý đăng nhập ứng dụng."

    override fun render(container: LinearLayout) {
        val panel = ui.panel(container)
        ui.add(panel, ui.text(employeeName, 22f, ui.dark, bold = true))
        ui.add(panel, ui.text("@$username · Nhân viên", 14f, ui.muted))

        val oldField = ui.field(panel, "Mật khẩu hiện tại", password = true)
        val newField = ui.field(panel, "Mật khẩu mới", password = true)
        val confirmField = ui.field(panel, "Nhập lại mật khẩu mới", password = true)

        ui.add(panel, ui.button("Lưu mật khẩu") {
            val newPassword = newField.text.toString()
            if (newPassword.length !in 8..100 || newPassword != confirmField.text.toString()) {
                onValidationError("Mật khẩu mới cần 8–100 ký tự và nhập lại trùng khớp.")
                return@button
            }
            onSavePassword(oldField.text.toString(), newPassword) {
                oldField.text.clear()
                newField.text.clear()
                confirmField.text.clear()
            }
        })
        ui.add(container, ui.button("Đăng xuất", secondary = true, action = onLogout))
    }
}
