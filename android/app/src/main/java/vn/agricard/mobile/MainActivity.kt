package vn.agricard.mobile

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import vn.agricard.mobile.service.AsyncTaskRunner
import vn.agricard.mobile.service.EmployeeService
import vn.agricard.mobile.service.EmployeeSession
import vn.agricard.mobile.service.EmployeeTab
import vn.agricard.mobile.service.ServerConfigRepository
import vn.agricard.mobile.ui.AccountScreen
import vn.agricard.mobile.ui.CardScreen
import vn.agricard.mobile.ui.EmployeeScreen
import vn.agricard.mobile.ui.EmployeeShellView
import vn.agricard.mobile.ui.HomeScreen
import vn.agricard.mobile.ui.LoginScreen
import vn.agricard.mobile.ui.RequestCardScreen
import vn.agricard.mobile.ui.ServerConfigDialog

/**
 * Thin Android Activity coordinator for the Employee app.
 *
 * <p>Delegates persistence, REST calls, session state, async execution, and UI rendering to
 * dedicated service and screen classes.
 */
class MainActivity : Activity() {

    private lateinit var ui: NativeUi
    private lateinit var configRepository: ServerConfigRepository
    private lateinit var employeeService: EmployeeService
    private lateinit var shellView: EmployeeShellView
    private lateinit var taskRunner: AsyncTaskRunner

    private val session = EmployeeSession()
    private var activeRequestScreen: RequestCardScreen? = null

    private val pollOverview = object : Runnable {
        override fun run() {
            val pollableTab = session.currentTab in listOf(EmployeeTab.HOME, EmployeeTab.CARD)
            if (employeeService.isAuthenticated && !taskRunner.isBusy && pollableTab) {
                refreshOverview()
            }
            taskRunner.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = NativeUi(this)
        configRepository = ServerConfigRepository(getPreferences(0))
        employeeService = EmployeeService(ApiClient(configRepository.loadServerUrl()))
        taskRunner = AsyncTaskRunner { isDestroyed }
        shellView = EmployeeShellView(
            activity = this,
            ui = ui,
            onConfigureServer = ::openServerConfig,
            onSelectTab = ::switchTab
        )

        configureWindow()
        showLogin()
        requestLocalNetworkPermission()

        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { navigateBack() }
        }
    }

    override fun onResume() {
        super.onResume()
        taskRunner.postDelayed(pollOverview, POLL_INTERVAL_MS)
    }

    override fun onPause() {
        taskRunner.removeCallbacks(pollOverview)
        super.onPause()
    }

    override fun onDestroy() {
        taskRunner.shutdown()
        super.onDestroy()
    }

    // -------------------------------------------------------------------------
    // Android platform callbacks
    // -------------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun configureWindow() {
        window.statusBarColor = ui.dark
        window.navigationBarColor = Color.WHITE
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun requestLocalNetworkPermission() {
        if (Build.VERSION.SDK_INT >= 37
            && checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(LOCAL_NETWORK_PERMISSION), REQ_LOCAL_NETWORK)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCAL_NETWORK && grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            shellView.showMessage(
                "Cần cho phép mạng nội bộ để kết nối máy chủ. Bấm Máy chủ để thử lại.",
                error = true
            )
        }
    }

    @Deprecated("Native document picker callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_PHOTO && resultCode == RESULT_OK && data?.data != null) {
            activeRequestScreen?.let { session.draft = it.captureDraft() }
            runAsync({ Portrait.fromUri(this, data.data!!) }) { encoded ->
                session.draft = session.draft.copy(portraitDataUrl = encoded)
                activeRequestScreen?.updatePortrait(encoded)
                shellView.showMessage("Đã chọn ảnh, sẵn sàng nạp thẻ.")
            }
        }
    }

    @Deprecated("Native back navigation")
    override fun onBackPressed() {
        navigateBack()
    }

    // -------------------------------------------------------------------------
    // Navigation & screen rendering
    // -------------------------------------------------------------------------

    private fun render(screen: EmployeeScreen) {
        activeRequestScreen = screen as? RequestCardScreen
        shellView.render(screen, employeeService.isAuthenticated, session.currentTab)
    }

    private fun switchTab(tab: EmployeeTab) {
        if (taskRunner.isBusy) return
        session.currentTab = tab
        renderCurrentTab()
    }

    private fun renderCurrentTab() {
        when (session.currentTab) {
            EmployeeTab.HOME -> showHome()
            EmployeeTab.CARD -> showCard()
            EmployeeTab.ACCOUNT -> showAccount()
            EmployeeTab.REQUEST -> showRequestForm()
        }
    }

    private fun showLogin() {
        render(LoginScreen(ui, session.username) { username, password, clearPassword ->
            if (username.isEmpty() || password.isEmpty()) {
                shellView.showMessage("Nhập tên đăng nhập và mật khẩu.", error = true)
                return@LoginScreen
            }
            requestLocalNetworkPermission()
            runAsync({ employeeService.login(username, password) }) { auth ->
                session.username = username
                session.employeeName = auth.fullName
                clearPassword()
                session.currentTab = EmployeeTab.HOME
                refreshOverview()
            }
        })
    }

    private fun showHome() {
        render(
            HomeScreen(
                ui = ui,
                greetingName = session.shortGreetingName(),
                overview = session.overview,
                onBeginRequest = ::beginCardRequest,
                onOpenCard = { switchTab(EmployeeTab.CARD) },
                onRefresh = ::refreshOverview
            )
        )
    }

    private fun showCard() {
        val overview = session.overview
        render(
            CardScreen(
                context = this,
                ui = ui,
                employeeName = session.employeeName,
                cards = overview?.cards.orEmpty(),
                canRequest = overview?.canSubmitRequest ?: true,
                onBeginRequest = ::beginCardRequest,
                onRefresh = ::refreshOverview
            )
        )
    }

    private fun beginCardRequest() {
        if (taskRunner.isBusy) return
        session.startDraftFromLatest()
        session.currentTab = EmployeeTab.REQUEST
        showRequestForm()
    }

    private fun showRequestForm() {
        render(
            RequestCardScreen(
                context = this,
                ui = ui,
                draft = session.draft,
                onPickPhoto = {
                    if (!taskRunner.isBusy) {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            type = "image/*"
                            addCategory(Intent.CATEGORY_OPENABLE)
                        }
                        @Suppress("DEPRECATION")
                        startActivityForResult(intent, REQ_PICK_PHOTO)
                    }
                },
                onValidationError = { shellView.showMessage(it, error = true) },
                onSubmit = { submission, clearPins ->
                    runAsync({ employeeService.submitCardRequest(submission) }) {
                        clearPins()
                        session.clearDraftPortrait()
                        session.employeeName = submission.fullName
                        session.currentTab = EmployeeTab.HOME
                        Toast.makeText(this, "Đã gửi yêu cầu cấp thẻ.", Toast.LENGTH_LONG).show()
                        refreshOverview()
                    }
                },
                onBack = {
                    if (!taskRunner.isBusy) {
                        session.clearDraftPortrait()
                        session.currentTab = EmployeeTab.HOME
                        showHome()
                    }
                }
            )
        )
    }

    private fun showAccount() {
        render(
            AccountScreen(
                ui = ui,
                employeeName = session.employeeName,
                username = session.username,
                onValidationError = { shellView.showMessage(it, error = true) },
                onSavePassword = { oldPassword, newPassword, clearInputs ->
                    runAsync({ employeeService.changePassword(oldPassword, newPassword) }) {
                        clearInputs()
                        shellView.showMessage("Đã đổi mật khẩu.")
                    }
                },
                onLogout = {
                    if (!taskRunner.isBusy) {
                        runAsync({ employeeService.logout() }) {
                            employeeService.clearToken()
                            session.clearSession()
                            showLogin()
                        }
                    }
                }
            )
        )
    }

    private fun openServerConfig() {
        if (taskRunner.isBusy) return
        ServerConfigDialog(this, configRepository).show(employeeService.serverUrl) { newServer ->
            employeeService.updateServerUrl(newServer)
            session.clearSession()
            showLogin()
            requestLocalNetworkPermission()
            shellView.showMessage("Đã lưu máy chủ. Vui lòng đăng nhập lại.")
        }
    }

    private fun navigateBack() {
        if (taskRunner.isBusy) return
        if (employeeService.isAuthenticated && session.currentTab != EmployeeTab.HOME) {
            session.clearDraftPortrait()
            session.currentTab = EmployeeTab.HOME
            showHome()
        } else {
            finish()
        }
    }

    // -------------------------------------------------------------------------
    // Service invocation helper
    // -------------------------------------------------------------------------

    private fun refreshOverview() {
        runAsync({ employeeService.fetchOverview() }) { overview ->
            session.overview = overview
            renderCurrentTab()
        }
    }

    private fun <T> runAsync(work: () -> T, onSuccess: (T) -> Unit) {
        taskRunner.execute(
            work = work,
            onStart = { shellView.showMessage("Đang xử lý…") },
            onSuccess = { value ->
                shellView.clearMessage()
                onSuccess(value)
            },
            onError = { e ->
                if (e is ApiFailure && e.status == 401 && employeeService.isAuthenticated) {
                    employeeService.clearToken()
                    session.clearSession()
                    showLogin()
                }
                val message = if (e is ApiFailure || e is IllegalArgumentException) {
                    e.message.orEmpty()
                } else {
                    "Không kết nối được máy chủ. Kiểm tra mạng và địa chỉ trong Máy chủ."
                }
                shellView.showMessage(message, error = true)
            }
        )
    }

    private companion object {
        const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
        const val REQ_PICK_PHOTO = 71
        const val REQ_LOCAL_NETWORK = 72
        const val POLL_INTERVAL_MS = 15_000L
    }
}
