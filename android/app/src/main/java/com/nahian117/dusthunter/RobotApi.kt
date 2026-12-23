package com.nahian117.dusthunter

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class DustReading(
    val dust: Int,
    val time: Long,
    val level: String
)

data class RobotStatus(
    val online: Boolean,
    val busy: Boolean,
    val state: String,
    val nextCheck: Int,
    val highCount: Int,
    val alert: String,
    val autoMode: Boolean,
    val threshold: Int,
    val lastReading: DustReading?,
    val readings: List<DustReading>
)

class RobotApi(
    private val serverUrl: String,
    private val username: String,
    private val password: String
) {
    suspend fun status(): RobotStatus = withContext(Dispatchers.IO) {
        val json = JSONObject(request("/api/status", "GET"))
        RobotStatus(
            online = json.optBoolean("online"),
            busy = json.optBoolean("busy"),
            state = json.optString("state", "IDLE"),
            nextCheck = json.optInt("next_check"),
            highCount = json.optInt("high_count"),
            alert = json.optString("alert"),
            autoMode = json.optBoolean("auto_mode"),
            threshold = json.optInt("threshold", 50),
            lastReading = json.optJSONObject("last_reading")?.toReading(),
            readings = json.optJSONArray("readings").toReadings()
        )
    }

    suspend fun command(name: String) = post("/api/command?name=$name")

    suspend fun setAutoMode(enabled: Boolean) = post("/api/auto?on=$enabled")

    suspend fun setThreshold(value: Int) = post("/api/threshold?value=$value")

    suspend fun dismissAlert() = post("/api/alert/dismiss")

    private suspend fun post(path: String) = withContext(Dispatchers.IO) {
        request(path, "POST")
        Unit
    }

    private fun request(path: String, method: String): String {
        val connection = URL(serverUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.setRequestProperty(
                "Authorization",
                "Basic " + Base64.encodeToString("$username:$password".toByteArray(), Base64.NO_WRAP)
            )
            if (method == "POST") {
                connection.doOutput = true
                connection.outputStream.use { }
            }

            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("detail") }.getOrNull()
                throw IOException(detail?.takeIf { it.isNotBlank() } ?: "Server request failed ($code).")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}

private fun JSONObject.toReading(): DustReading {
    val dustValue = optInt("dust")
    return DustReading(
        dust = dustValue,
        time = optLong("time"),
        level = optString("level").ifBlank { dustLevel(dustValue) }
    )
}

private fun JSONArray?.toReadings(): List<DustReading> = buildList {
    if (this@toReadings == null) return@buildList
    for (index in 0 until length()) {
        optJSONObject(index)?.let { add(it.toReading()) }
    }
}

private fun dustLevel(dust: Int): String = when {
    dust <= 25 -> "GOOD"
    dust <= 50 -> "MODERATE"
    dust <= 75 -> "POOR"
    else -> "VERY POOR"
}