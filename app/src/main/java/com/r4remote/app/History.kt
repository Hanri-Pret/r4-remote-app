package com.r4remote.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime

/** One time bucket of logged readings (the database averages them, about 240 per range). */
data class HistoryPoint(
    val time: Instant,
    val sensorAvg: Float,
    val sensorMin: Int,
    val sensorMax: Int,
    val onRatio: Float,   // 0 = off the whole bucket, 1 = on the whole bucket
    val rssiAvg: Float,
)

object History {
    /**
     * Calls the readings_history() database function. The phone only has the
     * publishable key, which can run that function but cannot read or change the table.
     */
    suspend fun load(cfg: Config, hours: Int): List<HistoryPoint> = withContext(Dispatchers.IO) {
        val conn = URL("${cfg.sbUrl}/rest/v1/rpc/readings_history").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("apikey", cfg.sbKey)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            val body = JSONObject().put("p_dev", cfg.dev).put("p_hours", hours).toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                throw IllegalStateException(
                    when (code) {
                        401, 403 -> "The database rejected the key. Check the publishable key in your setup code."
                        404 -> "The readings_history function wasn't found. Run the SQL from the setup guide in Supabase."
                        else -> "Database error $code: ${text.take(160)}"
                    }
                )
            }
            val arr = JSONArray(text)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryPoint(
                    time = OffsetDateTime.parse(o.getString("t")).toInstant(),
                    sensorAvg = o.optDouble("sensor_avg", 0.0).toFloat(),
                    sensorMin = o.optInt("sensor_min", 0),
                    sensorMax = o.optInt("sensor_max", 0),
                    onRatio = o.optDouble("on_ratio", 0.0).toFloat(),
                    rssiAvg = o.optDouble("rssi_avg", 0.0).toFloat(),
                )
            }
        } finally {
            conn.disconnect()
        }
    }
}
