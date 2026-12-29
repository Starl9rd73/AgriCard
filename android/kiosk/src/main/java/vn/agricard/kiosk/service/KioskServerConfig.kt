package vn.agricard.kiosk.service

import android.content.Context
import android.content.SharedPreferences

/** Resolves the configured backend URL from deployed fixture config or local preferences. */
class KioskServerConfig(
    private val context: Context,
    private val preferences: SharedPreferences
) {

    fun resolveServerUrl(): String {
        val deployedFile = context.dataDir.resolve(DEPLOYED_FILE_NAME)
        val configured = if (deployedFile.isFile) {
            deployedFile.readText().trim()
        } else {
            preferences.getString(KEY_SERVER, null)
        }
        return configured?.takeIf { it.isNotBlank() } ?: DEFAULT_SERVER
    }

    private companion object {
        const val DEPLOYED_FILE_NAME = "kiosk-server"
        const val KEY_SERVER = "server"
        const val DEFAULT_SERVER = "http://10.0.2.2:8180"
    }
}
