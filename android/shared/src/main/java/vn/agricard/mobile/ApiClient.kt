package vn.agricard.mobile

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiFailure(val status: Int, message: String) : Exception(message)

/** Direct JSON REST client. No browser, JavaScript bridge or WebView. Token stays in memory. */
class ApiClient(var server: String) {

    @Volatile
    var token: String = ""

    fun call(path: String, body: JSONObject? = null): JSONObject =
        JSONObject(exchange(path, body))

    fun callArray(path: String): JSONArray =
        JSONArray(exchange(path, null))

    private fun exchange(path: String, body: JSONObject?): String {
        val url = URL(server.trimEnd('/') + "/api" + path)
        val connection = url.openConnection() as HttpURLConnection
        try {
            configureConnection(connection, body)
            if (body != null) {
                writeJsonBody(connection, body)
            }
            return readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun configureConnection(connection: HttpURLConnection, body: JSONObject?) {
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.requestMethod = if (body == null) "GET" else "POST"
        connection.setRequestProperty("Accept", "application/json")
        if (token.isNotEmpty()) {
            connection.setRequestProperty("Authorization", "Bearer $token")
        }
    }

    private fun writeJsonBody(connection: HttpURLConnection, body: JSONObject) {
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.outputStream.use { out ->
            out.write(body.toString().toByteArray(Charsets.UTF_8))
        }
    }

    private fun readResponse(connection: HttpURLConnection): String {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (status !in 200..299) {
            val error = runCatching { JSONObject(text).optString("error") }.getOrNull()
            val message = error?.takeIf { it.isNotBlank() }
                ?: "Máy chủ trả dữ liệu không hợp lệ. Kiểm tra địa chỉ backend."
            throw ApiFailure(status, message)
        }
        return text
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 60_000
    }
}
