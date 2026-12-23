package io.github.z1d0v.kawahari.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.DisplayMetrics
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
import org.maplibre.geojson.FeatureCollection
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal const val SRC_FAVORITES = "kawahari-favorites"
private const val LAYER_FAV_ICONS = "kawahari-fav-badges"
private const val LAYER_FAV_LABELS_HW = "kawahari-fav-labels-hw"
private const val LAYER_FAV_LABELS_STARS = "kawahari-fav-labels-stars"

private const val IMG_FAV_HOME = "kawahari-ic-home"
private const val IMG_FAV_WORK = "kawahari-ic-work"
private const val IMG_FAV_PARKED = "kawahari-ic-parked"
private const val IMG_FAV_STAR = "kawahari-ic-star"
internal const val IMG_COMPASS_CONE = "kawahari-compass-cone"
private const val EMPTY_FAV_FC = """{"type":"FeatureCollection","features":[]}"""

enum class MapFavoriteSlot { HOME, WORK, PARKED_BIKE, STAR }

data class TappedFavorite(
    val slot: MapFavoriteSlot,
    val place: SavedPlace,
)

/**
 * Registers crisp vector-drawn Home, Work, and Starred Favorite teardrop map pins on a MapLibre
 * [Style] and creates zoom-aware [SymbolLayer]s anchored at the bottom tip so pins rise cleanly
 * above the road and even above the live GPS dot when you are at Home/Work.
 */
internal fun ensureFavoriteMapLayers(
    style: Style,
    isDarkTheme: Boolean,
    showLabels: Boolean,
    iconScale: Float = 0.85f,
) {
    style.addImage(IMG_FAV_HOME, getCachedFavoritePinBitmap(FavoriteBadgeKind.HOME, isDarkTheme))
    style.addImage(IMG_FAV_WORK, getCachedFavoritePinBitmap(FavoriteBadgeKind.WORK, isDarkTheme))
    style.addImage(IMG_FAV_PARKED, getCachedFavoritePinBitmap(FavoriteBadgeKind.PARKED_BIKE, isDarkTheme))
    style.addImage(IMG_FAV_STAR, getCachedFavoritePinBitmap(FavoriteBadgeKind.STAR, isDarkTheme))

    if (style.getSource(SRC_FAVORITES) == null) {
        style.addSource(GeoJsonSource(SRC_FAVORITES, FeatureCollection.fromJson(EMPTY_FAV_FC)))
    }

    if (style.getLayer(LAYER_FAV_ICONS) == null) {
        style.addLayer(
            SymbolLayer(LAYER_FAV_ICONS, SRC_FAVORITES).withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconSize(iconScale),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.symbolSortKey(Expression.get("priority")),
            ),
        )
    }

    if (showLabels) {
        val textColor = if (isDarkTheme) "#F8FAFC" else "#0F172A"
        val haloColor = if (isDarkTheme) "#081018" else "#FFFFFF"
        val fontStack = detectStyleFontStack(style)

        if (style.getLayer(LAYER_FAV_LABELS_HW) == null) {
            val hwLayer = SymbolLayer(LAYER_FAV_LABELS_HW, SRC_FAVORITES)
                .withFilter(Expression.neq(Expression.get("kind"), Expression.literal("star")))
                .withProperties(
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textFont(fontStack),
                    PropertyFactory.textSize(12f),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textOffset(arrayOf(0f, 0.25f)),
                    PropertyFactory.textColor(textColor),
                    PropertyFactory.textHaloColor(haloColor),
                    PropertyFactory.textHaloWidth(1.8f),
                    PropertyFactory.textOptional(true),
                    PropertyFactory.textAllowOverlap(false),
                )
            hwLayer.minZoom = 10.0f
            style.addLayer(hwLayer)
        }

        if (style.getLayer(LAYER_FAV_LABELS_STARS) == null) {
            val starLayer = SymbolLayer(LAYER_FAV_LABELS_STARS, SRC_FAVORITES)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("star")))
                .withProperties(
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textFont(fontStack),
                    PropertyFactory.textSize(11.5f),
                    PropertyFactory.textMaxWidth(9.5f),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textOffset(arrayOf(0f, 0.25f)),
                    PropertyFactory.textColor(textColor),
                    PropertyFactory.textHaloColor(haloColor),
                    PropertyFactory.textHaloWidth(1.8f),
                    PropertyFactory.textOptional(true),
                    PropertyFactory.textAllowOverlap(false),
                )
            starLayer.minZoom = 11.5f
            style.addLayer(starLayer)
        }
    }
}

/**
 * Borrows a verified font stack from the loaded MapLibre style's own symbol layers so label glyphs
 * always match the active style's glyph server (e.g., Noto Sans on OpenFreeMap).
 */
private fun detectStyleFontStack(style: Style): Array<String> {
    for (layer in style.layers) {
        val sym = layer as? SymbolLayer ?: continue
        if (sym.id.startsWith("kawahari-")) continue
        val fonts = runCatching { sym.textFont.value }.getOrNull()
        if (fonts != null && fonts.isNotEmpty()) {
            return fonts
        }
    }
    return arrayOf("Noto Sans Bold", "Noto Sans Regular")
}

internal fun updateFavoritesMapSource(style: Style, memory: PlacesMemory) {
    val fc = FeatureCollection.fromJson(buildFavoritesGeoJson(memory))
    style.getSourceAs<GeoJsonSource>(SRC_FAVORITES)?.setGeoJson(fc)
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
    memory.parkedBike?.let { appendPlace(it, "parked", IMG_FAV_PARKED, "Parked Bike", priority = 2) }
    memory.favorites.forEach { fav ->
        appendPlace(fav, "star", IMG_FAV_STAR, fav.name.ifBlank { "Favorite" }, priority = 3)
    }

    if (features.isEmpty()) return EMPTY_FAV_FC
    return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
}

/**
 * Instant 0-ms screen-space hit-test against Home, Work, and Starred Favorites.
 * Accounts for the teardrop pin rising above its anchor coordinate.
 */
internal fun findTappedFavorite(
    map: MapLibreMap,
    tapLatLng: LatLng,
    density: Float,
    memory: PlacesMemory,
): TappedFavorite? {
    val tapPx = runCatching { map.projection.toScreenLocation(tapLatLng) }.getOrNull() ?: return null
    val d = density.coerceAtLeast(1f)
    val maxDistPx = 28f * d
    val pinHeadOffsetY = 20f * d

    val allCandidates = buildList {
        memory.home?.let { add(TappedFavorite(MapFavoriteSlot.HOME, it.copy(name = "Home"))) }
        memory.work?.let { add(TappedFavorite(MapFavoriteSlot.WORK, it.copy(name = "Work"))) }
        memory.parkedBike?.let { add(TappedFavorite(MapFavoriteSlot.PARKED_BIKE, it.copy(name = "Parked Bike"))) }
        memory.favorites.forEach { fav -> add(TappedFavorite(MapFavoriteSlot.STAR, fav)) }
    }

    var best: TappedFavorite? = null
    var bestDist = maxDistPx
    for (candidate in allCandidates) {
        val loc = candidate.place.location
        val px = runCatching {
            map.projection.toScreenLocation(LatLng(loc.lat, loc.lon))
        }.getOrNull() ?: continue
        // Check distance to both the teardrop badge head and the anchor tip
        val distHead = hypot((px.x - tapPx.x).toDouble(), ((px.y - pinHeadOffsetY) - tapPx.y).toDouble()).toFloat()
        val distTip = hypot((px.x - tapPx.x).toDouble(), (px.y - tapPx.y).toDouble()).toFloat()
        val dist = minOf(distHead, distTip)
        if (dist <= bestDist) {
            bestDist = dist
            best = candidate
        }
    }
    return best
}

private enum class FavoriteBadgeKind { HOME, WORK, PARKED_BIKE, STAR }

private val pinBitmapCache = HashMap<Pair<FavoriteBadgeKind, Boolean>, Bitmap>(8)
private var compassConeCache: Pair<Boolean, Bitmap>? = null

/**
 * Generates a crisp 128x128 px (DENSITY_XHIGH) translucent viewing-cone beam pointing North (0 deg),
 * centered at (64, 64) so MapLibre rotates it cleanly around the live GPS dot as you turn on foot.
 */
internal fun getCachedCompassConeBitmap(isDarkTheme: Boolean): Bitmap {
    compassConeCache?.takeIf { it.first == isDarkTheme && !it.second.isRecycled }?.let { return it.second }
    val size = 128
    val c = size / 2f
    val r = 58f
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        density = DisplayMetrics.DENSITY_XHIGH
    }
    val canvas = Canvas(bmp)
    val coneColor = if (isDarkTheme) 0xCC39C5F4.toInt() else 0xB80284C7.toInt()
    val midColor = if (isDarkTheme) 0x5539C5F4.toInt() else 0x4A0284C7.toInt()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            c,
            c,
            r,
            intArrayOf(coneColor, midColor, 0x0039C5F4),
            floatArrayOf(0.08f, 0.55f, 1.0f),
            Shader.TileMode.CLAMP,
        )
    }
    // 64-degree sector centered straight up (-90 deg = North)
    val wedge = Path().apply {
        moveTo(c, c)
        arcTo(RectF(c - r, c - r, c + r, c + r), -122f, 64f, false)
        close()
    }
    canvas.drawPath(wedge, paint)
    compassConeCache = isDarkTheme to bmp
    return bmp
}

private fun getCachedFavoritePinBitmap(kind: FavoriteBadgeKind, isDarkTheme: Boolean): Bitmap {
    val key = kind to isDarkTheme
    val existing = pinBitmapCache[key]
    if (existing != null && !existing.isRecycled) return existing
    val created = drawFavoritePinBitmap(kind, isDarkTheme)
    pinBitmapCache[key] = created
    return created
}

/**
 * Draws a crisp 84x104 px teardrop pin tagged at DENSITY_XHIGH (320 dpi = 2x),
 * so MapLibre renders it at a consistent ~36x44 dp on every screen density.
 */
private fun drawFavoritePinBitmap(kind: FavoriteBadgeKind, isDarkTheme: Boolean): Bitmap {
    val width = 84
    val height = 104
    val cx = width / 2f
    val headCy = 40f
    val headR = 31f
    val tipY = 98f

    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        density = DisplayMetrics.DENSITY_XHIGH
    }
    val canvas = Canvas(bmp)

    // Ground contact shadow ellipse right at the anchor tip
    val tipShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkTheme) 0x88000000.toInt() else 0x44000000
    }
    canvas.drawOval(RectF(cx - 14f, tipY - 4f, cx + 14f, tipY + 5f), tipShadow)

    // Single continuous G1-tangent clockwise teardrop contour (zero self-overlap or winding cutouts)
    fun teardropPath(radius: Float, bottomY: Float): Path = Path().apply {
        val dy = (bottomY - headCy).coerceAtLeast(radius + 4f)
        val sinA = (radius / dy).coerceIn(0.15f, 0.92f)
        val cosA = sqrt((1f - sinA * sinA).coerceAtLeast(0f))
        val alphaDeg = (asin(sinA.toDouble()) * 180.0 / PI).toFloat()

        val leftX = cx - radius * cosA
        val rightX = cx + radius * cosA
        val joinY = headCy + radius * sinA
        val tangentLen = (bottomY - joinY) * 0.52f
        val ctrlOffsetX = radius * cosA - sinA * tangentLen
        val ctrlY = joinY + cosA * tangentLen

        arcTo(
            RectF(cx - radius, headCy - radius, cx + radius, headCy + radius),
            180f - alphaDeg,
            180f + 2f * alphaDeg,
            false,
        )
        quadTo(cx + ctrlOffsetX, ctrlY, cx, bottomY)
        quadTo(cx - ctrlOffsetX, ctrlY, leftX, joinY)
        close()
    }

    // High-contrast outer halo border
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkTheme) 0xFF0A1118.toInt() else 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawPath(teardropPath(headR + 4.5f, tipY + 2f), borderPaint)

    // Crisp rim stroke tracing the full teardrop contour so dark-mode pins pop over dark buildings
    val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkTheme) 0xCCFFFFFF.toInt() else 0x33000000
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(teardropPath(headR + 3.5f, tipY + 0.5f), outerRimPaint)

    // Main color-coded teardrop fill
    val fillColor = when (kind) {
        FavoriteBadgeKind.HOME -> 0xFF22C55E.toInt() // Kawasaki green
        FavoriteBadgeKind.WORK -> 0xFF0EA5E9.toInt() // Sky cyan
        FavoriteBadgeKind.PARKED_BIKE -> 0xFF0F766E.toInt() // Deep touring teal-emerald
        FavoriteBadgeKind.STAR -> 0xFFF59E0B.toInt() // Warm amber-gold
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawPath(teardropPath(headR, tipY - 3f), fillPaint)

    // White center glyph inside the teardrop head
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    val glyphStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    when (kind) {
        FavoriteBadgeKind.HOME -> {
            val house = Path().apply {
                moveTo(cx, headCy - 16f)
                lineTo(cx + 16f, headCy - 1f)
                lineTo(cx + 12f, headCy - 1f)
                lineTo(cx + 12f, headCy + 14f)
                lineTo(cx + 3.8f, headCy + 14f)
                lineTo(cx + 3.8f, headCy + 5f)
                lineTo(cx - 3.8f, headCy + 5f)
                lineTo(cx - 3.8f, headCy + 14f)
                lineTo(cx - 12f, headCy + 14f)
                lineTo(cx - 12f, headCy - 1f)
                lineTo(cx - 16f, headCy - 1f)
                close()
            }
            canvas.drawPath(house, glyphPaint)
        }
        FavoriteBadgeKind.WORK -> {
            val body = RectF(cx - 15f, headCy - 6.5f, cx + 15f, headCy + 13.5f)
            canvas.drawRoundRect(body, 4f, 4f, glyphPaint)
            val handle = RectF(cx - 6.8f, headCy - 13.5f, cx + 6.8f, headCy - 5.5f)
            canvas.drawRoundRect(handle, 3f, 3f, glyphStroke)
            val latchCutout = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
            canvas.drawRect(cx - 15f, headCy + 1.5f, cx + 15f, headCy + 3.8f, latchCutout)
            canvas.drawRoundRect(RectF(cx - 3.2f, headCy - 0.5f, cx + 3.2f, headCy + 5.5f), 1.5f, 1.5f, glyphPaint)
        }
        FavoriteBadgeKind.PARKED_BIKE -> {
            // Bold crisp 'P' parking badge with sleek underline bar
            val pStem = RectF(cx - 10f, headCy - 14f, cx - 4.2f, headCy + 12f)
            canvas.drawRoundRect(pStem, 2.2f, 2.2f, glyphPaint)
            val pBowl = RectF(cx - 7f, headCy - 12.2f, cx + 10.5f, headCy + 0.5f)
            canvas.drawRoundRect(pBowl, 6.2f, 6.2f, glyphStroke)
            val baseBar = RectF(cx - 11f, headCy + 13.5f, cx + 11f, headCy + 16.8f)
            canvas.drawRoundRect(baseBar, 1.6f, 1.6f, glyphPaint)
        }
        FavoriteBadgeKind.STAR -> {
            val star = Path()
            val outerR = 16.5f
            val innerR = 7.0f
            for (i in 0 until 10) {
                val angle = -PI / 2.0 + i * PI / 5.0
                val r = if (i % 2 == 0) outerR else innerR
                val x = cx + (r * cos(angle)).toFloat()
                val y = headCy + (r * sin(angle)).toFloat()
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            canvas.drawPath(star, glyphPaint)
        }
    }
    return bmp
}
