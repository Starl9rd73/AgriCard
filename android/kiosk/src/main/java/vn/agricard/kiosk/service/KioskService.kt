package vn.agricard.kiosk.service

import org.json.JSONObject
import vn.agricard.mobile.ApiClient
import vn.agricard.mobile.model.ActionLogEntry
import vn.agricard.mobile.model.CommandReceipt
import vn.agricard.mobile.model.FarmArea
import vn.agricard.mobile.model.KioskCardOption
import vn.agricard.mobile.model.SensorReading
import vn.agricard.mobile.model.toObjectList

data class KioskLoginResult(
    val authenticatedClient: ApiClient,
    val employeeName: String
)

data class DeviceCommandRequest(
    val deviceId: Long,
    val action: String,
    val durationSeconds: Int? = null,
    val autoEnabled: Boolean? = null,
    val threshold: Int? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("action", action)
        durationSeconds?.let { put("duration", it) }
        autoEnabled?.let { put("enabled", it) }
        threshold?.let { put("threshold", it) }
    }
}

/**
 * Service layer encapsulating all Kiosk REST operations and mapping raw JSON responses into
 * strongly-typed domain models.
 */
class KioskService(initialServerUrl: String) {

    @Volatile
    var client: ApiClient = ApiClient(initialServerUrl)
        private set

    fun replaceClient(newClient: ApiClient) {
        client = newClient
    }

    fun resetClientAndRevokePrevious(): ApiClient {
        val previous = client
        client = ApiClient(previous.server)
        if (previous.token.isNotEmpty()) {
            revokeInBackground(previous)
        }
        return client
    }

    fun revokeInBackground(targetClient: ApiClient) {
        // A login can finish after the Activity and its executor have closed.
        Thread { runCatching { targetClient.call("/auth/logout", JSONObject()) } }.start()
    }

    fun fetchAreas(activeClient: ApiClient, signedIn: Boolean): List<FarmArea> {
        val path = if (signedIn) "/kiosk/areas" else "/public/areas"
        return FarmArea.listFromJson(activeClient.callArray(path))
    }

    fun fetchActiveCards(activeClient: ApiClient): List<KioskCardOption> =
        KioskCardOption.listFromJson(activeClient.callArray("/kiosk/cards"))

    fun loginWithCard(cardId: Long, pin: String): KioskLoginResult {
        val freshClient = ApiClient(client.server)
        val payload = JSONObject()
            .put("cardId", cardId)
            .put("pin", pin)
        val response = freshClient.call("/kiosk/login", payload)
        freshClient.token = response.getString("token")
        return KioskLoginResult(freshClient, response.getString("name"))
    }

    fun touchSession(activeClient: ApiClient) {
        if (activeClient.token.isNotEmpty()) {
            activeClient.call("/kiosk/touch", JSONObject())
        }
    }

    fun changeCardPin(activeClient: ApiClient, oldPin: String, newPin: String) {
        val payload = JSONObject()
            .put("oldPin", oldPin)
            .put("newPin", newPin)
        activeClient.call("/kiosk/pin", payload)
    }

    fun fetchSensorReadings(
        activeClient: ApiClient,
        areaId: Long,
        signedIn: Boolean
    ): List<SensorReading> {
        val prefix = if (signedIn) "/kiosk/readings/" else "/public/readings/"
        return activeClient.callArray("$prefix$areaId").toObjectList().map(SensorReading::fromJson)
    }

    fun fetchActionLogs(activeClient: ApiClient, areaId: Long): List<ActionLogEntry> =
        ActionLogEntry.listFromJson(activeClient.callArray("/kiosk/logs/$areaId"))

    fun sendDeviceCommand(
        activeClient: ApiClient,
        request: DeviceCommandRequest
    ): CommandReceipt {
        val path = "/kiosk/devices/${request.deviceId}/command"
        return CommandReceipt.fromJson(activeClient.call(path, request.toJson()))
    }

    fun fetchCommandStatus(activeClient: ApiClient, areaId: Long, commandId: Long): String? =
        fetchActionLogs(activeClient, areaId)
            .firstOrNull { it.id == commandId }
            ?.status
}
