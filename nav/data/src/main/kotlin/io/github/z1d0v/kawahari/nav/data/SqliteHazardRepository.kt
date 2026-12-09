package io.github.z1d0v.kawahari.nav.data

import android.database.sqlite.SQLiteDatabase
import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.HazardType
import java.io.File
import kotlin.math.abs
import kotlin.math.cos

/**
 * Multi-pack offline directional speed-camera & road-hazard lookup backed by all installed hazards.db files
 * (built from OSM Relation:enforcement + highway=speed_camera + railway=level_crossing).
 */
class SqliteHazardRepository(
    private val dbFilesProvider: () -> List<File>,
) {
    /**
     * Returns the nearest matching hazard ahead across all installed packs within [lookaheadMeters],
     * filtering out directional cameras facing the opposite lane (tolerance +/- 50 deg).
     */
    fun findNearestAhead(
        rider: GeoPoint,
        lookaheadMeters: Double = 600.0,
    ): ActiveAlert? {
        val dbFiles = dbFilesProvider().filter { it.isFile && it.length() > 0L }
        if (dbFiles.isEmpty()) return null

        val dLat = lookaheadMeters / 111_320.0
        val dLon = lookaheadMeters / (111_320.0 * cos(Math.toRadians(rider.lat)).coerceAtLeast(0.1))

        val sql = """
            SELECT id, type, lat, lon, maxspeed, bearing_deg
            FROM hazards
            WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?
        """.trimIndent()
        val args = arrayOf(
            (rider.lat - dLat).toString(),
            (rider.lat + dLat).toString(),
            (rider.lon - dLon).toString(),
            (rider.lon + dLon).toString(),
        )

        var best: ActiveAlert? = null
        for (dbFile in dbFiles) {
            runCatching {
                SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    db.rawQuery(sql, args).use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getString(0)
                            val typeName = cursor.getString(1)
                            val lat = cursor.getDouble(2)
                            val lon = cursor.getDouble(3)
                            val maxSpeed = if (cursor.isNull(4)) null else cursor.getInt(4)
                            val cameraBearing = if (cursor.isNull(5)) null else cursor.getFloat(5)

                            val target = GeoPoint(lat = lat, lon = lon)
                            val dist = rider.distanceMetersTo(target)
                            if (dist > lookaheadMeters) continue

                            val bearingToHazard = rider.bearingDegreesTo(target)
                            if (!isAhead(rider.bearingDeg, bearingToHazard)) continue
                            if (cameraBearing != null && !matchesDirection(rider.bearingDeg, cameraBearing)) continue

                            val hazardType = runCatching { HazardType.valueOf(typeName) }
                                .getOrDefault(HazardType.FIXED_SPEED_CAMERA)

                            if (best == null || dist < best!!.distanceMeters) {
                                best = ActiveAlert(
                                    id = id,
                                    type = hazardType,
                                    distanceMeters = dist.toInt(),
                                    enforcedLimitKmh = maxSpeed,
                                )
                            }
                        }
                    }
                }
            }
        }
        return best
    }

    companion object {
        fun angleDeltaDegrees(a: Float, b: Float): Float {
            val diff = ((a - b + 540f) % 360f) - 180f
            return abs(diff)
        }

        fun isAhead(riderBearingDeg: Float, bearingToTargetDeg: Float, coneDeg: Float = 55f): Boolean {
            return angleDeltaDegrees(riderBearingDeg, bearingToTargetDeg) <= coneDeg
        }

        fun matchesDirection(riderBearingDeg: Float, enforcedBearingDeg: Float, toleranceDeg: Float = 50f): Boolean {
            return angleDeltaDegrees(riderBearingDeg, enforcedBearingDeg) <= toleranceDeg
        }
    }
}
