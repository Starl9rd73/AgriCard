package vn.agricard.mobile.model

import org.json.JSONArray
import org.json.JSONObject

/** Authenticated user login response. */
data class AuthResult(
    val token: String,
    val role: String,
    val fullName: String
) {
    companion object {
        fun fromJson(json: JSONObject): AuthResult = AuthResult(
            token = json.getString("token"),
            role = json.optString("role", ""),
            fullName = json.getString("name")
        )
    }
}

/** Employee card issuance request submitted for admin approval. */
data class CardRequestRecord(
    val id: Long,
    val fullName: String,
    val dob: String,
    val cccd: String,
    val photo: String,
    val status: String,
    val note: String,
    val createdAt: String
) {
    val parsedStatus: CardStatus?
        get() = CardStatus.fromCode(status)

    fun statusDisplayLabel(): String = CardStatus.displayLabelOf(status)

    companion object {
        fun fromJson(json: JSONObject): CardRequestRecord = CardRequestRecord(
            id = json.optLong("id", 0L),
            fullName = json.optString("full_name", ""),
            dob = json.optString("dob", ""),
            cccd = json.optString("cccd", ""),
            photo = json.optString("photo", ""),
            status = json.optString("status", ""),
            note = json.optString("note", ""),
            createdAt = json.optString("created_at", "")
        )
    }
}

/** Provisioned Java Card belonging to an employee. */
data class EmployeeCard(
    val id: Long,
    val serial: String,
    val status: String,
    val photo: String,
    val issuedAt: String,
    val profileAscii: String
) {
    val isLive: Boolean
        get() = CardStatus.fromCode(status)?.isLiveCard == true

    fun statusDisplayLabel(): String = CardStatus.displayLabelOf(status)

    companion object {
        fun fromJson(json: JSONObject): EmployeeCard = EmployeeCard(
            id = json.optLong("id", 0L),
            serial = json.optString("serial", ""),
            status = json.optString("status", ""),
            photo = json.optString("photo", ""),
            issuedAt = json.optString("issued_at", ""),
            profileAscii = json.optString("profile_ascii", "")
        )
    }
}

/** Aggregate overview returned by GET /api/employee/overview. */
data class EmployeeOverview(
    val latestRequest: CardRequestRecord?,
    val cards: List<EmployeeCard>,
    val areas: List<FarmArea>
) {
    val liveCard: EmployeeCard?
        get() = cards.firstOrNull { it.isLive }

    val canSubmitRequest: Boolean
        get() = liveCard == null && latestRequest?.parsedStatus?.blocksNewRequest != true

    companion object {
        fun fromJson(json: JSONObject): EmployeeOverview {
            val latestReqJson = json.optJSONArray("requests")?.optJSONObject(0)
            val cardRows = json.optJSONArray("cards")?.toObjectList().orEmpty()
            val areaRows = json.optJSONArray("areas")?.toObjectList().orEmpty()
            return EmployeeOverview(
                latestRequest = latestReqJson?.let(CardRequestRecord::fromJson),
                cards = cardRows.map(EmployeeCard::fromJson),
                areas = areaRows.map(FarmArea::fromJson)
            )
        }
    }
}

/** Validated form payload for POST /api/employee/requests. */
data class CardRequestSubmission(
    val fullName: String,
    val dob: String,
    val cccd: String,
    val photo: String,
    val pin: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("fullName", fullName)
        .put("dob", dob)
        .put("cccd", cccd)
        .put("photo", photo)
        .put("pin", pin)
}

/** Active employee virtual card selectable at the farm gate kiosk. */
data class KioskCardOption(
    val id: Long,
    val serial: String,
    val fullName: String
) {
    companion object {
        fun fromJson(json: JSONObject): KioskCardOption = KioskCardOption(
            id = json.getLong("id"),
            serial = json.getString("serial"),
            fullName = json.getString("full_name")
        )

        fun listFromJson(array: JSONArray): List<KioskCardOption> =
            array.toObjectList().map(::fromJson)
    }
}

/** Asynchronous command acknowledgement returned by POST /api/kiosk/devices/{id}/command. */
data class CommandReceipt(
    val id: Long,
    val status: String
) {
    companion object {
        fun fromJson(json: JSONObject): CommandReceipt = CommandReceipt(
            id = json.getLong("id"),
            status = json.getString("status")
        )
    }
}
