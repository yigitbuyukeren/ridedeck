package com.ridedeck.app.data

/** A single, explicitly saved point. Independent of trip recording and recent destinations. */
internal data class ParkingSpot(val point: GeoPoint, val savedAt: Long) {
    fun encode(): String = "$savedAt,${point.lat},${point.lon}"

    companion object {
        fun decode(value: String?): ParkingSpot? {
            val parts = value?.split(',') ?: return null
            if (parts.size != 3) return null
            val time = parts[0].toLongOrNull() ?: return null
            val lat = parts[1].toDoubleOrNull() ?: return null
            val lon = parts[2].toDoubleOrNull() ?: return null
            if (time <= 0 || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
            return ParkingSpot(GeoPoint(lat, lon), time)
        }

        fun capture(fix: LocationState, now: Long, elapsed: Long, locked: Boolean): ParkingSpot? {
            if (locked || fix.locationPermissionGranted != true || fix.gpsProviderEnabled != true) return null
            if (!fix.hasFreshFix(now, elapsed) || fix.lat !in -90.0..90.0 || fix.lon !in -180.0..180.0) return null
            return ParkingSpot(GeoPoint(fix.lat, fix.lon), now)
        }
    }
}
