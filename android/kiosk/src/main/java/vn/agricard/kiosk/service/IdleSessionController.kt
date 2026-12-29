package vn.agricard.kiosk.service

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.SystemClock
import vn.agricard.mobile.ApiClient
import vn.agricard.mobile.ApiFailure
import java.io.IOException
import java.util.concurrent.ExecutorService

/**
 * Enforces the Kiosk inactivity policy (120s warning dialog -> 135s auto-logout) and throttled
 * server-side session renewal via `/kiosk/touch`. Data polls never renew the session.
 */
class IdleSessionController(
    private val activity: Activity,
    private val main: Handler,
    private val io: ExecutorService,
    private val service: KioskService,
    private val isActive: () -> Boolean,
    private val isSignedIn: () -> Boolean,
    private val onTouchError: (ApiFailure) -> Unit,
    private val onTimeoutLogout: () -> Unit
) {

    private var warningDialog: AlertDialog? = null
    private var warningVisible = false
    private var lastTouchAt = 0L

    private val sendTouch = Runnable {
        lastTouchAt = SystemClock.elapsedRealtime()
        val activeClient: ApiClient = service.client
        if (activeClient.token.isNotEmpty()) {
            io.execute {
                try {
                    service.touchSession(activeClient)
                } catch (e: ApiFailure) {
                    main.post {
                        if (activeClient === service.client && isActive()) {
                            onTouchError(e)
                        }
                    }
                } catch (_: IOException) {
                    // Local idle expiry still applies while disconnected.
                }
            }
        }
    }

    private val showWarning = Runnable {
        warningVisible = true
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Bạn vẫn đang sử dụng kiosk?")
            .setMessage("Phiên sẽ kết thúc sau 15 giây.")
            .setPositiveButton("Tiếp tục") { _, _ ->
                warningVisible = false
                onUserInteraction()
            }
            .setNegativeButton("Hoàn tất") { _, _ -> onTimeoutLogout() }
            .setCancelable(false)
            .create()
        warningDialog = dialog
        dialog.setOnDismissListener {
            if (warningDialog === dialog) {
                warningDialog = null
            }
        }
        dialog.show()
    }

    private val expireSession = Runnable { onTimeoutLogout() }

    fun onUserInteraction() {
        if (!isSignedIn() || warningVisible || !isActive()) return
        val now = SystemClock.elapsedRealtime()
        main.removeCallbacks(showWarning)
        main.removeCallbacks(expireSession)
        main.postDelayed(showWarning, IDLE_WARNING_MS)
        main.postDelayed(expireSession, IDLE_LOGOUT_MS)

        main.removeCallbacks(sendTouch)
        val delay = (lastTouchAt + TOUCH_THROTTLE_MS - now).coerceAtLeast(0L)
        main.postDelayed(sendTouch, delay)
    }

    fun reset() {
        warningVisible = false
        main.removeCallbacks(sendTouch)
        main.removeCallbacks(showWarning)
        main.removeCallbacks(expireSession)
        warningDialog?.dismiss()
        warningDialog = null
    }

    private companion object {
        const val IDLE_WARNING_MS = 120_000L
        const val IDLE_LOGOUT_MS = 135_000L
        const val TOUCH_THROTTLE_MS = 5_000L
    }
}
