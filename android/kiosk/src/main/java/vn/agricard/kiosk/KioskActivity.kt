package vn.agricard.kiosk

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import vn.agricard.kiosk.service.DeviceCommandRequest
import vn.agricard.kiosk.service.IdleSessionController
import vn.agricard.kiosk.service.KioskPage
import vn.agricard.kiosk.service.KioskServerConfig
import vn.agricard.kiosk.service.KioskService
import vn.agricard.kiosk.service.KioskSessionState
import vn.agricard.kiosk.service.NavigationStack
import vn.agricard.kiosk.service.PendingCommand
import vn.agricard.kiosk.ui.HistoryPagesView
import vn.agricard.kiosk.ui.KioskDashboardCallbacks
import vn.agricard.kiosk.ui.KioskFormViews
import vn.agricard.kiosk.ui.KioskShellView
import vn.agricard.kiosk.ui.KioskUi
import vn.agricard.mobile.ApiClient
import vn.agricard.mobile.ApiFailure
import vn.agricard.mobile.model.FarmDevice
import vn.agricard.mobile.model.KioskCardOption
import java.util.concurrent.Executors

/**
 * Thin Android Activity coordinator for the Farm Gate Kiosk app.
 *
 * <p>Delegates networking to {@link KioskService}, state/navigation to {@link KioskSessionState}
 * and {@link NavigationStack}, inactivity enforcement to {@link IdleSessionController}, and all
 * rendering to typed UI view classes.
 */
class KioskActivity : Activity(), KioskDashboardCallbacks {

    private lateinit var ui: KioskUi
    private lateinit var service: KioskService
    private lateinit var shell: KioskShellView
    private lateinit var forms: KioskFormViews
    private lateinit var historyViews: HistoryPagesView
    private lateinit var idleController: IdleSessionController

    private val session = KioskSessionState()
    private val nav = NavigationStack()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var active = false
    private var busy = false
    private var refreshing = false
    private var refreshFailed = false
    private var routeGeneration = 0
    private var systemBack: OnBackInvokedCallback? = null

    private var pendingCommand: PendingCommand? = null
    private val refreshCommand = Runnable { refreshAreas() }
    private val pollAreas = object : Runnable {
        override fun run() {
            if (!active) return
            refreshAreas()
            main.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val serverConfig = KioskServerConfig(this, getPreferences(0))
        ui = KioskUi(this)
        service = KioskService(serverConfig.resolveServerUrl())
        shell = KioskShellView(this, ui, this)
        forms = KioskFormViews(this, ui, shell)
        historyViews = HistoryPagesView(ui)
        idleController = IdleSessionController(
            activity = this,
            main = main,
            io = io,
            service = service,
            isActive = { active },
            isSignedIn = { session.isSignedIn },
            onTouchError = ::handleFailure,
            onTimeoutLogout = ::onLogout
        )

        enterCurrentPage()
        if (!networkAllowed()) requestNetworkPermission()
    }

    override fun onStart() {
        super.onStart()
        active = true
        main.post(pollAreas)
    }

    override fun onStop() {
        active = false
        main.removeCallbacks(pollAreas)
        resetSession()
        super.onStop()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        io.shutdown()
        super.onDestroy()
    }

    // -------------------------------------------------------------------------
    // Permissions & user input tracking
    // -------------------------------------------------------------------------

    private fun networkAllowed(): Boolean =
        Build.VERSION.SDK_INT < 37
            || checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    private fun requestNetworkPermission() {
        if (Build.VERSION.SDK_INT >= 37) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_LOCAL_NETWORK), REQ_LOCAL_NETWORK)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != REQ_LOCAL_NETWORK) return
        if (networkAllowed()) {
            refreshAreas()
            if (isListPage(nav.current) && !session.listLoaded) {
                loadCurrentList()
            }
        } else {
            shell.showMessage("Cho phép AgriCard Kiosk truy cập mạng nội bộ để kết nối máy chủ.", error = true)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            idleController.onUserInteraction()
        }
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            idleController.onUserInteraction()
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Legacy Android back dispatch")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (nav.canGoBack) onNavigateBack() else super.onBackPressed()
    }

    // -------------------------------------------------------------------------
    // KioskDashboardCallbacks implementation
    // -------------------------------------------------------------------------

    override fun onConnectCard() = navigateTo(KioskPage.CARDS)

    override fun onLogout() {
        resetSession()
        refreshAreas()
    }

    override fun onChangePin() {
        if (session.isSignedIn) navigateTo(KioskPage.PIN)
    }

    override fun onNavigateBack() {
        if (!nav.pop()) return
        if (nav.current == KioskPage.AREAS) session.selectedAreaId = null
        if (nav.current != KioskPage.VERIFY) session.selectedCard = null
        if (nav.current == KioskPage.AREA) session.selectedDeviceId = null
        enterCurrentPage(returning = true)
    }

    override fun onOpenArea(areaId: Long) {
        if (session.areas.none { it.id == areaId }) return
        session.selectedAreaId = areaId
        navigateTo(KioskPage.AREA)
    }

    override fun onOpenSensorHistory() {
        session.selectedMetric = KioskSessionState.DEFAULT_METRIC
        navigateTo(KioskPage.HISTORY)
    }

    override fun onOpenActionLogs() {
        if (session.isSignedIn) navigateTo(KioskPage.LOGS)
    }

    override fun onToggleDevice(device: FarmDevice) {
        val action = if (device.stateOn) "OFF" else "ON"
        submitDeviceCommand(device, DeviceCommandRequest(device.id, action))
    }

    override fun onOpenIrrigation(device: FarmDevice, autoMode: Boolean) {
        session.selectedDeviceId = device.id
        navigateTo(if (autoMode) KioskPage.AUTO else KioskPage.TIMER)
    }

    // -------------------------------------------------------------------------
    // Navigation & rendering
    // -------------------------------------------------------------------------

    private fun navigateTo(page: KioskPage) {
        nav.push(page)
        enterCurrentPage()
    }

    private fun goHome() {
        nav.resetToRoot()
        session.clearSelectionForHome()
        shell.clearScrollOffsets()
        enterCurrentPage()
    }

    private fun enterCurrentPage(returning: Boolean = false) {
        routeGeneration++
        clearCommandFeedback()
        busy = false
        session.clearPageList()
        registerBackCallback()
        shell.enterPage(nav.current, session.isSignedIn, returning)
        paint()
        if (isListPage(nav.current)) {
            loadCurrentList()
        }
    }

    private fun registerBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        systemBack?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        systemBack = if (nav.canGoBack) OnBackInvokedCallback { onNavigateBack() } else null
        systemBack?.let {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                it
            )
        }
    }

    private fun paint(preserveScroll: Boolean = false) {
        shell.renderBody(preserveScroll) { container ->
            when (nav.current) {
                KioskPage.AREAS -> shell.renderAreasOverview(
                    container,
                    session.areas,
                    session.employeeName,
                    loading = !session.loadedAreas
                )
                KioskPage.AREA -> session.currentArea?.let {
                    shell.renderAreaDetail(container, it, session.isSignedIn)
                }
                KioskPage.CARDS -> forms.renderCardPicker(
                    container = container,
                    cards = session.cardOptions,
                    loaded = session.listLoaded,
                    onSelectCard = { card ->
                        session.selectedCard = card
                        navigateTo(KioskPage.VERIFY)
                    },
                    onRefresh = ::loadCurrentList
                )
                KioskPage.VERIFY -> session.selectedCard?.let { card ->
                    forms.renderVerifyPin(container, card) { pin -> submitCardLogin(card, pin) }
                }
                KioskPage.PIN -> forms.renderChangePin(container, session.employeeName.orEmpty(), ::submitPinChange)
                KioskPage.AUTO, KioskPage.TIMER -> session.currentDevice?.let { device ->
                    forms.renderIrrigationForm(
                        container = container,
                        areaName = session.currentArea?.name.orEmpty(),
                        device = device,
                        autoMode = nav.current == KioskPage.AUTO
                    ) { command -> submitDeviceCommand(device, command) }
                }
                KioskPage.HISTORY -> {
                    shell.renderTitle(container, "Lịch sử cảm biến", session.currentArea?.name.orEmpty())
                    if (session.listLoaded) {
                        historyViews.renderReadings(
                            container = container,
                            allReadings = session.readings,
                            selectedMetric = session.selectedMetric,
                            limit = session.listLimit,
                            onSelectMetric = { nextMetric ->
                                session.selectedMetric = nextMetric
                                session.listLimit = KioskSessionState.PAGE_SIZE
                                paint()
                            },
                            onLoadMore = ::loadMoreRows
                        )
                    }
                    ui.add(container, ui.button("Làm mới", onClick = ::loadCurrentList))
                }
                KioskPage.LOGS -> {
                    shell.renderTitle(container, "Lịch sử thao tác", session.currentArea?.name.orEmpty())
                    if (session.listLoaded) {
                        historyViews.renderLogs(
                            container = container,
                            entries = session.actionLogs,
                            limit = session.listLimit,
                            onLoadMore = ::loadMoreRows
                        )
                    }
                    ui.add(container, ui.button("Làm mới", onClick = ::loadCurrentList))
                }
            }
        }
    }

    private fun loadMoreRows() {
        session.listLimit += KioskSessionState.PAGE_SIZE
        paint(preserveScroll = true)
    }

    private fun isListPage(page: KioskPage): Boolean =
        page == KioskPage.CARDS || page == KioskPage.HISTORY || page == KioskPage.LOGS

    // -------------------------------------------------------------------------
    // Service operations & background polling
    // -------------------------------------------------------------------------

    private fun resetSession() {
        service.resetClientAndRevokePrevious()
        session.resetSession()
        refreshing = false
        refreshFailed = false
        idleController.reset()
        goHome()
    }

    private fun handleFailure(e: Throwable) {
        if (session.isSignedIn && e is ApiFailure && e.status in listOf(401, 403)) {
            onLogout()
        }
        val text = if (e is ApiFailure) {
            e.message.orEmpty()
        } else {
            "Không kết nối được máy chủ. Kiểm tra mạng và địa chỉ máy chủ."
        }
        shell.showMessage(text, error = true)
    }

    private fun <T> runAction(
        work: (ApiClient) -> T,
        onDiscarded: (T) -> Unit = {},
        onSuccess: (T) -> Unit
    ) {
        if (busy || !active) return
        if (!networkAllowed()) {
            requestNetworkPermission()
            return
        }
        val activeClient = service.client
        val route = routeGeneration
        busy = true
        shell.showMessage("Đang xử lý…")
        io.execute {
            val result = runCatching { work(activeClient) }
            main.post {
                if (activeClient !== service.client || route != routeGeneration || !active) {
                    result.onSuccess(onDiscarded)
                    return@post
                }
                busy = false
                shell.showMessage()
                result.onSuccess(onSuccess).onFailure(::handleFailure)
            }
        }
    }

    private fun loadCurrentList() {
        val areaId = session.selectedAreaId
        when (nav.current) {
            KioskPage.CARDS -> runAction({ service.fetchActiveCards(it) }) { cards ->
                session.cardOptions = cards
                session.listLoaded = true
                paint(preserveScroll = true)
            }
            KioskPage.HISTORY -> if (areaId != null) {
                runAction({ service.fetchSensorReadings(it, areaId, session.isSignedIn) }) { rows ->
                    session.readings = rows
                    session.listLoaded = true
                    paint(preserveScroll = true)
                }
            }
            KioskPage.LOGS -> if (areaId != null) {
                runAction({ service.fetchActionLogs(it, areaId) }) { rows ->
                    session.actionLogs = rows
                    session.listLoaded = true
                    paint(preserveScroll = true)
                }
            }
            else -> Unit
        }
    }

    private fun refreshAreas() {
        if (!active || refreshing || busy || !networkAllowed()) return
        refreshing = true
        val activeClient = service.client
        val pending = pendingCommand
        val signedIn = session.isSignedIn

        io.execute {
            val result = runCatching {
                val receiptStatus = pending?.let { cmd ->
                    service.fetchCommandStatus(activeClient, cmd.areaId, cmd.id)
                }
                receiptStatus to service.fetchAreas(activeClient, signedIn)
            }
            main.post {
                if (activeClient !== service.client || !active) return@post
                refreshing = false
                result.onSuccess { (status, freshAreas) ->
                    session.areas = freshAreas
                    session.loadedAreas = true
                    if (refreshFailed && !busy) shell.showMessage()
                    refreshFailed = false
                    when {
                        session.selectedAreaId != null && session.currentArea == null -> goHome()
                        nav.current in listOf(KioskPage.TIMER, KioskPage.AUTO)
                            && !session.canIrrigate(nav.current == KioskPage.AUTO) -> onNavigateBack()
                        nav.current == KioskPage.AREAS || nav.current == KioskPage.AREA -> {
                            paint(preserveScroll = true)
                            if (pending != null && pending === pendingCommand) {
                                showCommandReceipt(pending, status)
                            }
                        }
                    }
                }.onFailure {
                    refreshFailed = true
                    handleFailure(it)
                }
            }
        }
    }

    private fun submitCardLogin(card: KioskCardOption, pin: String) {
        runAction(
            work = { service.loginWithCard(card.id, pin) },
            onDiscarded = { service.revokeInBackground(it.authenticatedClient) }
        ) { loginResult ->
            service.replaceClient(loginResult.authenticatedClient)
            session.resetSession()
            session.employeeName = loginResult.employeeName
            refreshing = false
            refreshFailed = false
            goHome()
            idleController.onUserInteraction()
            refreshAreas()
        }
    }

    private fun submitPinChange(oldPin: String, newPin: String) {
        runAction({ service.changeCardPin(it, oldPin, newPin) }) {
            onNavigateBack()
            shell.showMessage("Đã đổi PIN thẻ.")
        }
    }

    private fun submitDeviceCommand(device: FarmDevice, request: DeviceCommandRequest) {
        if (busy) return
        val targetAreaId = session.selectedAreaId ?: return
        clearCommandFeedback()
        val label = when (request.action) {
            "ON" -> "bật"
            "OFF" -> "tắt"
            "IRRIGATE" -> "tưới hẹn giờ"
            "AUTO" -> "cấu hình tưới tự động"
            else -> request.action
        }
        runAction({ service.sendDeviceCommand(it, request) }) { receipt ->
            if (nav.current in listOf(KioskPage.TIMER, KioskPage.AUTO)) {
                onNavigateBack()
            }
            val pending = PendingCommand(receipt.id, targetAreaId, device.name, label)
            pendingCommand = pending
            showCommandReceipt(pending, receipt.status)
        }
    }

    private fun clearCommandFeedback() {
        pendingCommand = null
        main.removeCallbacks(refreshCommand)
    }

    private fun showCommandReceipt(command: PendingCommand, status: String?) {
        val device = command.deviceName
        val label = command.label
        if (status == "SENT") {
            shell.showMessage("Đã gửi lệnh $label. Chờ $device xác nhận.")
            main.removeCallbacks(refreshCommand)
            main.postDelayed(refreshCommand, COMMAND_POLL_DELAY_MS)
            return
        }
        clearCommandFeedback()
        when (status) {
            "SUCCESS" -> shell.showMessage("$device đã xác nhận lệnh $label.", transient = true)
            "FAILED", "REJECTED" -> shell.showMessage("Lệnh $label trên $device thất bại.", error = true)
            "SUPERSEDED" -> shell.showMessage("Lệnh $label trên $device đã được thay thế bởi lệnh mới.")
            else -> shell.showMessage("Chưa xác minh được kết quả lệnh $label trên $device.", error = true)
        }
    }

    private companion object {
        const val REQ_LOCAL_NETWORK = 1
        const val POLL_INTERVAL_MS = 8_000L
        const val COMMAND_POLL_DELAY_MS = 1_600L
    }
}
