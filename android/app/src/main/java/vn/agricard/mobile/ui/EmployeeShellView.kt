package vn.agricard.mobile.ui

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import vn.agricard.mobile.NativeUi
import vn.agricard.mobile.service.EmployeeTab

/** Owns the Employee app chrome: top bar, scrollable page header, status banner, and bottom tabs. */
class EmployeeShellView(
    private val activity: Activity,
    private val ui: NativeUi,
    private val onConfigureServer: () -> Unit,
    private val onSelectTab: (EmployeeTab) -> Unit
) {

    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var statusView: TextView

    fun render(screen: EmployeeScreen, authenticated: Boolean, activeTab: EmployeeTab) {
        root = ui.column().apply {
            setBackgroundColor(ui.background)
            fitsSystemWindows = true
        }
        root.addView(buildHeader())

        val scroll = ScrollView(activity).apply { isFillViewport = true }
        content = ui.column().apply { setPadding(ui.dp(20), ui.dp(24), ui.dp(20), ui.dp(24)) }
        ui.add(content, ui.text("AN NHIÊN FARM", 11f, ui.green, bold = true), 8)
        ui.add(content, ui.text(screen.title, 30f, ui.ink, bold = true), 8)
        ui.add(content, ui.text(screen.subtitle, 14f, ui.muted), 20)

        statusView = ui.text("", 14f).apply { visibility = View.GONE }
        ui.add(content, statusView)

        screen.render(content)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        if (screen.showNavigation && authenticated) {
            root.addView(buildBottomNav(activeTab))
        }

        activity.setContentView(root)
        applyLightSystemBars()
    }

    fun showMessage(text: String, error: Boolean = false) {
        statusView.text = text
        statusView.visibility = View.VISIBLE
        statusView.setTextColor(if (error) ERROR_COLOR else ui.green)
        if (error) {
            (content.parent as? ScrollView)?.smoothScrollTo(0, 0)
        }
    }

    fun clearMessage() {
        statusView.visibility = View.GONE
    }

    private fun buildHeader(): LinearLayout = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ui.dp(20), ui.dp(14), ui.dp(20), ui.dp(14))
        setBackgroundColor(Color.WHITE)
        val brand = ui.text("❧  AgriCard", 23f, ui.dark, bold = true).apply {
            setOnLongClickListener {
                onConfigureServer()
                true
            }
        }
        addView(
            brand,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
    }

    private fun buildBottomNav(activeTab: EmployeeTab): LinearLayout {
        val nav = LinearLayout(activity).apply {
            setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10))
            setBackgroundColor(Color.WHITE)
        }
        val items = listOf(
            EmployeeTab.HOME to "Trang chủ",
            EmployeeTab.CARD to "Thẻ của tôi",
            EmployeeTab.ACCOUNT to "Tài khoản"
        )
        for ((tab, label) in items) {
            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = ui.dp(3)
                marginEnd = ui.dp(3)
            }
            nav.addView(ui.button(label, secondary = activeTab != tab) { onSelectTab(tab) }, params)
        }
        return nav
    }

    @Suppress("DEPRECATION")
    private fun applyLightSystemBars() {
        root.post {
            if (Build.VERSION.SDK_INT >= 30) {
                val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                activity.window.insetsController?.setSystemBarsAppearance(flags, flags)
            } else {
                activity.window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
    }

    private companion object {
        val ERROR_COLOR = Color.rgb(166, 39, 39)
    }
}
