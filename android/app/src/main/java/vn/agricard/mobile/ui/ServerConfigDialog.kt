package vn.agricard.mobile.ui

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import vn.agricard.mobile.service.ServerConfigRepository

/** Modal dialog for configuring the AgriCard backend base URL. */
class ServerConfigDialog(
    private val context: Context,
    private val configRepository: ServerConfigRepository
) {

    fun show(currentServer: String, onSaved: (String) -> Unit) {
        val input = EditText(context).apply {
            setText(currentServer)
            setSingleLine(true)
            contentDescription = "Địa chỉ máy chủ"
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle("Máy chủ AgriCard")
            .setMessage(
                "Emulator: http://10.0.2.2:8180\n" +
                    "USB: http://127.0.0.1:8180\n" +
                    "Docker: dùng cổng WEB_PORT đã cấu hình."
            )
            .setView(input)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Kết nối", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val validated = configRepository.normalizeAndValidate(input.text.toString())
                if (validated == null) {
                    input.error = "Địa chỉ phải là http(s)://máy-chủ:cổng"
                    return@setOnClickListener
                }
                configRepository.saveServerUrl(validated)
                dialog.dismiss()
                onSaved(validated)
            }
        }
        dialog.show()
    }
}
