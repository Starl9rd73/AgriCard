package vn.agricard.mobile.service

import android.content.SharedPreferences
import android.net.Uri

/** Persists and validates the backend server base URL for the Employee mobile app. */
class ServerConfigRepository(private val preferences: SharedPreferences) {

    fun loadServerUrl(): String =
        preferences.getString(KEY_SERVER, DEFAULT_SERVER) ?: DEFAULT_SERVER

    fun saveServerUrl(serverUrl: String) {
        preferences.edit().putString(KEY_SERVER, serverUrl).apply()
    }

    fun normalizeAndValidate(rawInput: String): String? {
        val normalized = rawInput.trim().trimEnd('/')
        val uri = Uri.parse(normalized)
        val valid = uri.scheme in listOf("http", "https")
            && !uri.host.isNullOrEmpty()
            && uri.userInfo == null
            && (uri.path.isNullOrEmpty() || uri.path == "/")
        return if (valid) normalized else null
    }

    companion object {
        private const val KEY_SERVER = "server"
        const val DEFAULT_SERVER = "http://10.0.2.2:8180"
    }
}
