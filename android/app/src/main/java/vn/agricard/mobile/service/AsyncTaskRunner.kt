package vn.agricard.mobile.service

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** Serializes background I/O tasks and dispatches results safely on the Android main thread. */
class AsyncTaskRunner(private val isDestroyed: () -> Boolean) {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    var isBusy: Boolean = false
        private set

    fun <T> execute(
        work: () -> T,
        onStart: () -> Unit,
        onSuccess: (T) -> Unit,
        onError: (Exception) -> Unit
    ) {
        if (isBusy) return
        isBusy = true
        onStart()
        executor.execute {
            try {
                val result = work()
                mainHandler.post {
                    if (!isDestroyed()) {
                        isBusy = false
                        onSuccess(result)
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    if (!isDestroyed()) {
                        isBusy = false
                        onError(e)
                    }
                }
            }
        }
    }

    fun postDelayed(runnable: Runnable, delayMs: Long) {
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun removeCallbacks(runnable: Runnable) {
        mainHandler.removeCallbacks(runnable)
    }

    fun shutdown() {
        mainHandler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
    }
}
