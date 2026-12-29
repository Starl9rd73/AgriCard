package vn.agricard.mobile

import org.json.JSONObject

enum class IoTDataMode {
    BACKEND_API,
    DIRECT_MQTT
}

interface IoTDataSource {
    val mode: IoTDataMode
    fun isHardwareOnline(): Boolean
    fun sendPumpCommand(deviceId: Long, turnOn: Boolean, callback: (Boolean, String?) -> Unit)
    fun sendIrrigateCommand(deviceId: Long, durationSeconds: Int, callback: (Boolean, String?) -> Unit)
    fun sendLightCommand(deviceId: Long, turnOn: Boolean, callback: (Boolean, String?) -> Unit)
    fun updateAutoModeConfig(
        deviceId: Long,
        enabled: Boolean,
        threshold: Double,
        duration: Int,
        cooldown: Int = 3600,
        callback: (Boolean, String?) -> Unit
    )
}

class HardwareRepository(
    private val api: ApiClient,
    private val mqtt: MqttClientManager? = null,
    @Volatile override var mode: IoTDataMode = IoTDataMode.BACKEND_API
) : IoTDataSource {

    override fun isHardwareOnline(): Boolean = when (mode) {
        IoTDataMode.DIRECT_MQTT -> mqtt?.isConnected == true && mqtt.latestStatus.online
        IoTDataMode.BACKEND_API -> mqtt?.latestStatus?.online ?: true
    }

    override fun sendPumpCommand(
        deviceId: Long,
        turnOn: Boolean,
        callback: (Boolean, String?) -> Unit
    ) {
        executeCommand(
            deviceId = deviceId,
            mqttPayload = JSONObject()
                .put("action", if (turnOn) "turn_on" else "turn_off")
                .put("component", "pump"),
            backendPayload = JSONObject().put("action", if (turnOn) "ON" else "OFF"),
            callback = callback
        )
    }

    override fun sendIrrigateCommand(
        deviceId: Long,
        durationSeconds: Int,
        callback: (Boolean, String?) -> Unit
    ) {
        executeCommand(
            deviceId = deviceId,
            mqttPayload = JSONObject()
                .put("action", "irrigate")
                .put("duration", durationSeconds),
            backendPayload = JSONObject()
                .put("action", "IRRIGATE")
                .put("duration", durationSeconds),
            callback = callback
        )
    }

    override fun sendLightCommand(
        deviceId: Long,
        turnOn: Boolean,
        callback: (Boolean, String?) -> Unit
    ) {
        executeCommand(
            deviceId = deviceId,
            mqttPayload = JSONObject()
                .put("action", if (turnOn) "turn_on_light" else "turn_off_light"),
            backendPayload = JSONObject().put("action", if (turnOn) "ON" else "OFF"),
            callback = callback
        )
    }

    override fun updateAutoModeConfig(
        deviceId: Long,
        enabled: Boolean,
        threshold: Double,
        duration: Int,
        cooldown: Int,
        callback: (Boolean, String?) -> Unit
    ) {
        executeCommand(
            deviceId = deviceId,
            mqttPayload = JSONObject()
                .put("action", "set_auto_mode")
                .put("enabled", enabled)
                .put("threshold", threshold)
                .put("duration", duration)
                .put("cooldown", cooldown),
            backendPayload = JSONObject()
                .put("action", "AUTO")
                .put("enabled", enabled)
                .put("threshold", threshold)
                .put("duration", duration),
            callback = callback
        )
    }

    private fun executeCommand(
        deviceId: Long,
        mqttPayload: JSONObject,
        backendPayload: JSONObject,
        callback: (Boolean, String?) -> Unit
    ) {
        try {
            if (mode == IoTDataMode.DIRECT_MQTT && mqtt?.isConnected == true) {
                mqtt.publishCommand(payload = mqttPayload)
            } else {
                api.call("/kiosk/devices/$deviceId/command", backendPayload)
            }
            callback(true, null)
        } catch (e: Exception) {
            callback(false, e.message)
        }
    }
}
