package com.ridedeck.app.data

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A city-wide observation, deliberately separate from route times and road speeds. */
internal data class IstanbulIndex(val value: Int, val measuredMs: Long) {
    fun fresh(nowMs: Long) = nowMs - measuredMs in 0 until 600_000L
}

internal object IstanbulTraffic {
    private const val URL = "https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/1/5M"
    val zone: ZoneId = ZoneId.of("Europe/Istanbul")
    private val mutex = Mutex()
    private var cached: IstanbulIndex? = null

    // Approximate relevance filter only. Nothing from the route goes into the HTTP request.
    fun relevant(route: Route) = route.shape.any { it.lat in 40.80..41.55 && it.lon in 28.0..29.90 }

    suspend fun latest(): IstanbulIndex? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val hit = cached
            if (hit != null && System.currentTimeMillis() - hit.measuredMs in 0 until 300_000L) return@withLock hit
            val json = ProviderHttp.get(URL, connectMs = 4000, readMs = 5000, headers = mapOf("Accept" to "application/json"))
            parse(json, System.currentTimeMillis()).also { cached = it }
        }
    }

    internal fun parse(json: String, nowMs: Long): IstanbulIndex? {
        val rows = JSONArray(json)
        var latest: IstanbulIndex? = null
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val index = row.opt("TrafficIndex") as? Number ?: continue
            if (index.toInt() !in 1..99 || index.toDouble() != index.toInt().toDouble()) continue
            val time = try {
                LocalDateTime.parse(row.optString("TrafficIndexDate")).atZone(zone).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) { continue }
            val candidate = IstanbulIndex(index.toInt(), time)
            if (candidate.fresh(nowMs) && time > (latest?.measuredMs ?: 0)) latest = candidate
        }
        return latest
    }
}
