package io.github.z1d0v.kawahari.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import io.github.z1d0v.kawahari.service.PlacesMemory
import io.github.z1d0v.kawahari.service.SavedPlace
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val SRC_FAVORITES = "kawahari-favorites"
private const val LAYER_FAV_ICONS = "kawahari-fav-badges"
private const val LAYER_FAV_LABELS_HW = "kawahari-fav-labels-hw"
private const val LAYER_FAV_LABELS_STARS = "kawahari-fav-labels-stars"

private const val IMG_FAV_HOME = "kawahari-ic-home"
private const val IMG_FAV_WORK = "kawahari-ic-work"
private const val IMG_FAV_STAR = "kawahari-ic-star"
private const val EMPTY_FAV_FC = """{"type":"FeatureCollection","features":[]}"""

/**
 * Registers vector-drawn Home, Work, and Starred Favorite badges on a MapLibre [Style] and
 * creates zoom-aware [SymbolLayer]s above OSM buildings/POIs and below route/GPS overlays.
 */
internal fun ensureFavoriteMapLayers(
    style: Style,
    isDarkTheme: Boolean,
    showLabels: Boolean,
    iconScale: Float = 0.48f,
) {
    style.addImage(IMG_FAV_HOME, drawFavoriteBadgeBitmap(FavoriteBadgeKind.HOME, isDarkTheme))
    style.addImage(IMG_FAV_WORK, drawFavoriteBadgeBitmap(FavoriteBadgeKind.WORK, isDarkTheme))
    style.addImage(IMG_FAV_STAR, drawFavoriteBadgeBitmap(FavoriteBadgeKind.STAR, isDarkTheme))

    if (style.getSource(SRC_FAVORITES) == null) {
        style.addSource(GeoJsonSource(SRC_FAVORITES, EMPTY_FAV_FC))
    }

    if (style.getLayer(LAYER_FAV_ICONS) == null) {
        style.addLayer(
            SymbolLayer(LAYER_FAV_ICONS, SRC_FAVORITES).withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconSize(iconScale),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(false),
                PropertyFactory.symbolSortKey(Expression.get("priority")),
            ),
        )
    }

    if (showLabels) {
        val textColor = if (isDarkTheme) "#F1F5F9" else "#0F172A"
        val haloColor = if (isDarkTheme) "#081018" else "#FFFFFF"

        if (style.getLayer(LAYER_FAV_LABELS_HW) == null) {
            val hwLayer = SymbolLayer(LAYER_FAV_LABELS_HW, SRC_FAVORITES)
                .withFilter(Expression.neq(Expression.get("kind"), Expression.literal("star")))
                .withProperties(
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textSize(11.5f),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textOffset(arrayOf(0f, 1.55f)),
                    PropertyFactory.textColor(textColor),
                    PropertyFactory.textHaloColor(haloColor),
                    PropertyFactory.textHaloWidth(1.6f),
                    PropertyFactory.textOptional(true),
                    PropertyFactory.textAllowOverlap(false),
                )
            hwLayer.minZoom = 10.5f
            style.addLayer(hwLayer)
        }

        if (style.getLayer(LAYER_FAV_LABELS_STARS) == null) {
            val starLayer = SymbolLayer(LAYER_FAV_LABELS_STARS, SRC_FAVORITES)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("star")))
                .withProperties(
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textSize(11f),
                    PropertyFactory.textMaxWidth(9.5f),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textOffset(arrayOf(0f, 1.55f)),
                    PropertyFactory.textColor(textColor),
                    PropertyFactory.textHaloColor(haloColor),
                    PropertyFactory.textHaloWidth(1.6f),
                    PropertyFactory.textOptional(true),
                    PropertyFactory.textAllowOverlap(false),
                )
            starLayer.minZoom = 12.2f
            style.addLayer(starLayer)
        }
    }
}

internal fun updateFavoritesMapSource(style: Style, memory: PlacesMemory) {
    style.getSourceAs<GeoJsonSource>(SRC_FAVORITES)?.setGeoJson(buildFavoritesGeoJson(memory))
}

internal fun buildFavoritesGeoJson(memory: PlacesMemory): String {
    val features = mutableListOf<String>()

    fun appendPlace(place: SavedPlace, kind: String, icon: String, label: String, priority: Int) {
        val safeLabel = JSONObject.quote(label.trim().take(24))
        val safeId = JSONObject.quote(place.id)
        features += String.format(
            Locale.US,
            """{"type":"Feature","properties":{"id":%s,"kind":"%s","icon":"%s","label":%s,"priority":%d},"geometry":{"type":"Point","coordinates":[%.6f,%.6f]}}""",
            safeId,
            kind,
            icon,
            safeLabel,
            priority,
            place.location.lon,
            place.location.lat,
        )
    }

    memory.home?.let { appendPlace(it, "home", IMG_FAV_HOME, "Home", priority = 1) }
    memory.work?.let { appendPlace(it, "work", IMG_FAV_WORK, "Work", priority = 2) }
    memory.favorites.forEach { fav ->
        appendPlace(fav, "star", IMG_FAV_STAR, fav.name.ifBlank { "Favorite" }, priority = 3)
    }

    if (features.isEmpty()) return EMPTY_FAV_FC
    return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
}

/**
 * Instant 0-ms screen-space hit-test against Home, Work, and Starred Favorites.
 * Returns the closest favorite badge within a thumb-friendly 24dp radius, or null.
 */
internal fun findTappedFavorite(
    map: MapLibreMap,
    tapLatLng: LatLng,
    density: Float,
    memory: PlacesMemory,
): SavedPlace? {
    val tapPx = runCatching { map.projection.toScreenLocation(tapLatLng) }.getOrNull() ?: return null
    val maxDistPx = 24f * density.coerceAtLeast(1f)

    val allCandidates = buildList {
        memory.home?.let { add(it.copy(name = "Home")) }
        memory.work?.let { add(it.copy(name = "Work")) }
        addAll(memory.favorites)
    }

    var best: SavedPlace? = null
    var bestDist = maxDistPx
    for (place in allCandidates) {
        val px = runCatching {
            map.projection.toScreenLocation(LatLng(place.location.lat, place.location.lon))
        }.getOrNull() ?: continue
        val dist = hypot((px.x - tapPx.x).toDouble(), (px.y - tapPx.y).toDouble()).toFloat()
        if (dist <= bestDist) {
            bestDist = dist
            best = place
        }
    }
    return best
}

private enum class FavoriteBadgeKind { HOME, WORK, STAR }

private fun drawFavoriteBadgeBitmap(kind: FavoriteBadgeKind, isDarkTheme: Boolean): Bitmap {
    val size = 76
    val cx = size / 2f
    val cy = size / 2f
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // Soft drop shadow
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkTheme) 0x77000000 else 0x44000000
    }
    canvas.drawCircle(cx, cy + 3f, 29f, shadowPaint)

    // High-contrast outer halo ring
    val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkTheme) 0xFF0A1118.toInt() else 0xFFFFFFFF.toInt()
    }
    canvas.drawCircle(cx, cy, 29f, outerRingPaint)

    // Main color-coded badge disc
    val fillColor = when (kind) {
        FavoriteBadgeKind.HOME -> 0xFF22C55E.toInt() // Kawasaki green
        FavoriteBadgeKind.WORK -> 0xFF0EA5E9.toInt() // Sky cyan
        FavoriteBadgeKind.STAR -> 0xFFF59E0B.toInt() // Warm amber-gold
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
    }
    canvas.drawCircle(cx, cy, 24.5f, fillPaint)

    // Subtle crisp inner highlight rim
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = 0x55FFFFFF
    }
    canvas.drawCircle(cx, cy, 23.5f, rimPaint)

    // White center glyph
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    val glyphStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    when (kind) {
        FavoriteBadgeKind.HOME -> {
            val house = Path().apply {
                moveTo(cx, cy - 13f)
                lineTo(cx + 13f, cy - 1f)
                lineTo(cx + 9.5f, cy - 1f)
                lineTo(cx + 9.5f, cy + 11.5f)
                lineTo(cx + 3f, cy + 11.5f)
                lineTo(cx + 3f, cy + 4f)
                lineTo(cx - 3f, cy + 4f)
                lineTo(cx - 3f, cy + 11.5f)
                lineTo(cx - 9.5f, cy + 11.5f)
                lineTo(cx - 9.5f, cy - 1f)
                lineTo(cx - 13f, cy - 1f)
                close()
            }
            canvas.drawPath(house, glyphPaint)
        }
        FavoriteBadgeKind.WORK -> {
            // Briefcase body + top handle
            val body = RectF(cx - 12.5f, cy - 5.5f, cx + 12.5f, cy + 11f)
            canvas.drawRoundRect(body, 3.5f, 3.5f, glyphPaint)
            val handle = RectF(cx - 5.5f, cy - 11f, cx + 5.5f, cy - 4.5f)
            canvas.drawRoundRect(handle, 2.5f, 2.5f, glyphStroke)
            // Subtle latch cutout
            val latchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
            canvas.drawRect(cx - 12.5f, cy + 1.2f, cx + 12.5f, cy + 3.0f, latchPaint)
            canvas.drawRoundRect(RectF(cx - 2.6f, cy - 0.5f, cx + 2.6f, cy + 4.5f), 1.2f, 1.2f, glyphPaint)
        }
        FavoriteBadgeKind.STAR -> {
            val star = Path()
            val outerR = 13.5f
            val innerR = 5.8f
            for (i in 0 until 10) {
                val angle = -PI / 2.0 + i * PI / 5.0
                val r = if (i % 2 == 0) outerR else innerR
                val x = cx + (r * cos(angle)).toFloat()
                val y = cy + (r * sin(angle)).toFloat()
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            canvas.drawPath(star, glyphPaint)
        }
    }
    return bmp
}
