package vn.agricard.mobile.ui

import android.widget.LinearLayout
import vn.agricard.mobile.NativeUi

/** Employee login screen rendered when no active session exists. */
class LoginScreen(
    private val ui: NativeUi,
    private val initialUsername: String,
    private val onSubmit: (username: String, password: String, clearPassword: () -> Unit) -> Unit
) : EmployeeScreen {

    override val title: String = "Chào ngày mới."
    override val subtitle: String = "Đăng nhập để quản lý hồ sơ và thẻ nhân viên."
    override val showNavigation: Boolean = false

    override fun render(container: LinearLayout) {
        val panel = ui.panel(container)
        val userField = ui.field(panel, "Tên đăng nhập", initialUsername)
        val passwordField = ui.field(panel, "Mật khẩu", password = true)
        ui.add(panel, ui.button("Đăng nhập") {
            onSubmit(
                userField.text.toString().trim(),
                passwordField.text.toString()
            ) { passwordField.text.clear() }
        })
        ui.add(
            container,
            ui.text("Mật khẩu dùng cho app. PIN dùng xác thực thẻ tại kiosk.", 13f, ui.muted)
        )
    }
}
