package com.github.avbox.osc.agg

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * JNI bridge to libjuying_agg.so (cmd/juyingcore in the MyDouyin Go module).
 *
 * The core runs the Apache-2.0 MyDouyin engine plus its browser-client gateway
 * on 127.0.0.1 with an OS-assigned port; nothing is exposed to other devices.
 */
object AggBridge {
    private const val TAG = "AggBridge"
    private const val LIB = "juying_agg"

    @Volatile private var loadFailure: Throwable? = null
    @Volatile private var loadTried = false
    @Volatile private var baseUrl: String? = null
    private val lock = Any()

    private external fun startWeb(dataDir: String, cacheDir: String, configJson: String): String
    private external fun stopWeb()

    /** Starts the loopback core once per process and returns its base URL. */
    fun ensureStarted(context: Context): Result<String> {
        baseUrl?.let { return Result.success(it) }
        synchronized(lock) {
            baseUrl?.let { return Result.success(it) }
            val app = context.applicationContext
            load()?.let { return Result.failure(it) }
            val dataDir = File(app.filesDir, "juying-agg").apply { mkdirs() }
            val cacheDir = File(app.cacheDir, "juying-agg").apply { mkdirs() }
            val config = JSONObject()
                .put("deviceName", "聚映盒")
                .put("appVersion", appVersion(app))
                .toString()
            val raw = try {
                startWeb(dataDir.absolutePath, cacheDir.absolutePath, config)
            } catch (t: Throwable) {
                Log.e(TAG, "startWeb failed", t)
                return Result.failure(t)
            }
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
                ?: return Result.failure(IllegalStateException("聚合内核返回了无法解析的结果"))
            val error = parsed.optString("error")
            val url = parsed.optString("baseUrl")
            if (error.isNotEmpty() || url.isEmpty()) {
                return Result.failure(IllegalStateException(error.ifBlank { "聚合内核未返回有效地址" }))
            }
            baseUrl = url
            return Result.success(url)
        }
    }

    /** Frees the core; mainly for tests or an explicit shutdown. */
    fun stop() {
        synchronized(lock) {
            if (baseUrl == null) return
            runCatching { stopWeb() }
            baseUrl = null
        }
    }

    private fun load(): Throwable? {
        if (!loadTried) {
            loadTried = true
            loadFailure = try {
                System.loadLibrary(LIB)
                null
            } catch (t: Throwable) {
                Log.e(TAG, "load $LIB failed", t)
                t
            }
        }
        return loadFailure
    }

    private fun appVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.0.0"
}
