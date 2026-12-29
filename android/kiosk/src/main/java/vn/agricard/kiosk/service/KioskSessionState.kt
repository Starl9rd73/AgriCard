package vn.agricard.kiosk.service

import vn.agricard.mobile.model.ActionLogEntry
import vn.agricard.mobile.model.FarmArea
import vn.agricard.mobile.model.FarmDevice
import vn.agricard.mobile.model.KioskCardOption
import vn.agricard.mobile.model.SensorReading

enum class KioskPage {
    AREAS,
    AREA,
    HISTORY,
    LOGS,
    CARDS,
    VERIFY,
    PIN,
    TIMER,
    AUTO
}

data class PendingCommand(
    val id: Long,
    val areaId: Long,
    val deviceName: String,
    val label: String
)

/** Manages the Kiosk screen back-stack. */
class NavigationStack {
    private val trail = mutableListOf(KioskPage.AREAS)

    val current: KioskPage
        get() = trail.last()

    val canGoBack: Boolean
        get() = trail.size > 1

    fun push(page: KioskPage) {
        trail.add(page)
    }

    fun pop(): Boolean {
        if (trail.size < 2) return false
        trail.removeAt(trail.lastIndex)
        return true
    }

    fun resetToRoot() {
        trail.clear()
        trail.add(KioskPage.AREAS)
    }
}

/** Encapsulates all in-memory Kiosk session data and typed list snapshots. */
class KioskSessionState {
    var employeeName: String? = null
    var areas: List<FarmArea> = emptyList()
    var loadedAreas: Boolean = false
    var selectedAreaId: Long? = null
    var selectedDeviceId: Long? = null
    var selectedCard: KioskCardOption? = null

    var cardOptions: List<KioskCardOption> = emptyList()
    var readings: List<SensorReading> = emptyList()
    var actionLogs: List<ActionLogEntry> = emptyList()
    var listLoaded: Boolean = false
    var selectedMetric: String = DEFAULT_METRIC
    var listLimit: Int = PAGE_SIZE

    val isSignedIn: Boolean
        get() = employeeName != null

    val currentArea: FarmArea?
        get() = areas.firstOrNull { it.id == selectedAreaId }

    val currentDevice: FarmDevice?
        get() = selectedDeviceId?.let { id -> currentArea?.findDevice(id) }

    fun canIrrigate(autoMode: Boolean): Boolean {
        val requiredAction = if (autoMode) "AUTO" else "PUMP"
        return isSignedIn
            && currentDevice?.online == true
            && currentArea?.hasPermission(requiredAction) == true
    }

    fun clearPageList() {
        listLimit = PAGE_SIZE
        cardOptions = emptyList()
        readings = emptyList()
        actionLogs = emptyList()
        listLoaded = false
    }

    fun clearSelectionForHome() {
        selectedAreaId = null
        selectedDeviceId = null
        selectedCard = null
    }

    fun resetSession() {
        employeeName = null
        areas = emptyList()
        loadedAreas = false
        clearSelectionForHome()
        clearPageList()
    }

    companion object {
        const val DEFAULT_METRIC = "SOIL"
        const val PAGE_SIZE = 25
    }
}
