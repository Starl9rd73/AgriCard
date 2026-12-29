package vn.agricard.mobile.model

import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun JSONArray.toObjectList(): List<JSONObject> =
    (0 until length()).map { getJSONObject(it) }

/** Shared timestamp formatter for ISO-8601 server timestamps displayed in device local time. */
object DateTimeFormatterUtil {
    private val minuteFormat = DateTimeFormatter.ofPattern("HH:mm · dd/MM")
    private val secondFormat = DateTimeFormatter.ofPattern("HH:mm:ss · dd/MM")

    fun formatLocal(isoTimestamp: String, includeSeconds: Boolean = false): String = runCatching {
        OffsetDateTime.parse(isoTimestamp)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(if (includeSeconds) secondFormat else minuteFormat)
    }.getOrDefault("—")

    fun parseEpochMillis(isoTimestamp: String): Long? = runCatching {
        OffsetDateTime.parse(isoTimestamp).toInstant().toEpochMilli()
    }.getOrNull()
}
