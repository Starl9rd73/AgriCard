package vn.agricard.mobile.model

import org.json.JSONArray
import org.json.JSONObject

/** Environmental sensor reading reported by a virtual or MQTT farm sensor. */
data class SensorReading(
    val id: Long,
    val type: String,
    val unit: String,
    val rawValue: String?,
    val numericValue: Double?,
    val measuredAt: String
) {
    fun formattedValue(): String =
        if (rawValue == null) "—" else "$rawValue $unit".trim()

    companion object {
        fun fromJson(json: JSONObject): SensorReading {
            val hasValue = !json.isNull("value")
            val valueStr = if (hasValue) json.getString("value") else null
            val num = if (hasValue) json.optDouble("value").takeIf { it.isFinite() } else null
            return SensorReading(
                id = json.optLong("id", 0L),
                type = json.optString("type", ""),
                unit = json.optString("unit", ""),
                rawValue = valueStr,
                numericValue = num,
                measuredAt = json.optString("measured_at", "")
            )
        }
    }
}

/** Controllable actuator (pump or grow light) installed inside a farm area. */
data class FarmDevice(
    val id: Long,
    val areaId: Long,
    val name: String,
    val type: String,
    val online: Boolean,
    val stateOn: Boolean,
    val autoEnabled: Boolean,
    val threshold: Double,
    val durationSeconds: Int
) {
    val isPump: Boolean
        get() = type == "PUMP"

    fun statusDescription(): String =
        if (!online) {
            "Mất kết nối"
        } else {
            (if (stateOn) "Đang bật" else "Đang tắt") +
                if (autoEnabled) " · Tự động" else ""
        }

    companion object {
        fun fromJson(json: JSONObject): FarmDevice = FarmDevice(
            id = json.getLong("id"),
            areaId = json.optLong("area_id", 0L),
            name = json.getString("name"),
            type = json.getString("type"),
            online = json.optBoolean("online", false),
            stateOn = json.optBoolean("state", false),
            autoEnabled = json.optBoolean("auto_enabled", false),
            threshold = json.optDouble("threshold", 30.0),
            durationSeconds = json.optInt("duration", 10)
        )
    }
}

/** Farm zone containing sensors, actuators, and the current user's granted permission actions. */
data class FarmArea(
    val id: Long,
    val name: String,
    val description: String,
    val devices: List<FarmDevice>,
    val readings: List<SensorReading>,
    val permissions: List<String>
) {
    fun hasPermission(actionCode: String): Boolean = actionCode in permissions

    fun readingFor(sensorTypeCode: String): SensorReading? =
        readings.firstOrNull { it.type == sensorTypeCode }

    fun findDevice(deviceId: Long): FarmDevice? =
        devices.firstOrNull { it.id == deviceId }

    fun permissionSummary(): String =
        permissions.joinToString(" · ") { PermissionAction.displayLabelOf(it) }

    companion object {
        fun fromJson(json: JSONObject): FarmArea {
            val deviceRows = json.optJSONArray("devices")?.toObjectList().orEmpty()
            val readingRows = json.optJSONArray("readings")?.toObjectList().orEmpty()
            val permRows = json.optJSONArray("permissions")?.toObjectList().orEmpty()
            return FarmArea(
                id = json.getLong("id"),
                name = json.getString("name"),
                description = json.optString("description", ""),
                devices = deviceRows.map(FarmDevice::fromJson),
                readings = readingRows.map(SensorReading::fromJson),
                permissions = permRows.map { it.optString("action", "") }.filter { it.isNotBlank() }
            )
        }

        fun listFromJson(array: JSONArray): List<FarmArea> =
            array.toObjectList().map(::fromJson)
    }
}

/** Recorded audit event for an area device operation or access decision. */
data class ActionLogEntry(
    val id: Long,
    val action: String,
    val status: String,
    val actorName: String,
    val deviceName: String?,
    val detail: String,
    val createdAt: String
) {
    val isFailure: Boolean
        get() = CommandStatus.fromCode(status)?.isFailure == true

    fun actionDisplayLabel(): String = AuditAction.displayLabelOf(action)

    fun statusDisplayLabel(): String = CommandStatus.displayLabelOf(status)

    companion object {
        fun fromJson(json: JSONObject): ActionLogEntry = ActionLogEntry(
            id = json.optLong("id", 0L),
            action = json.getString("action"),
            status = json.getString("status"),
            actorName = if (json.isNull("full_name")) "Hệ thống" else json.getString("full_name"),
            deviceName = if (json.isNull("device_name")) null else json.getString("device_name"),
            detail = json.optString("detail", ""),
            createdAt = json.optString("created_at", "")
        )

        fun listFromJson(array: JSONArray): List<ActionLogEntry> =
            array.toObjectList().map(::fromJson)
    }
}
