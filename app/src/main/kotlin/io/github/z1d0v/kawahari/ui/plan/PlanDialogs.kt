package io.github.z1d0v.kawahari.ui.plan

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.IncomingSharePayload
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.TravelMode
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.GpxCodec
import io.github.z1d0v.kawahari.nav.data.ParsedGpxRoute
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.SharedDestination
import io.github.z1d0v.kawahari.service.SavedPlace
import io.github.z1d0v.kawahari.ui.map.MapFavoriteSlot
import io.github.z1d0v.kawahari.ui.map.MapPickedLocation
import io.github.z1d0v.kawahari.ui.map.TappedFavorite
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

/**
 * Long-press confirmation dialog for Home, Work, Parked Bike, or any Starred Favorite
 * (invoked from map pins or search chips).
 */
@Composable
internal fun ManageFavoriteDialog(
    managed: TappedFavorite,
    onDismiss: () -> Unit,
    onChangeSlot: (slotKey: String) -> Unit,
    onRemove: (TappedFavorite) -> Unit,
) {
    val slotLabel = when (managed.slot) {
        MapFavoriteSlot.HOME -> "Home"
        MapFavoriteSlot.WORK -> "Work"
        MapFavoriteSlot.PARKED_BIKE -> "Parked Bike"
        MapFavoriteSlot.STAR -> managed.place.name.ifBlank { "Favorite" }
    }
    val addrHint = managed.place.subtitle.takeIf { it.isNotBlank() && !it.equals(slotLabel, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KawahariPalette.CarbonSurface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = slotLabel,
                fontFamily = KawahariFonts.Display,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = KawahariPalette.TextPrimary,
            )
        },
        text = {
            Text(
                text = if (addrHint != null) {
                    "$addrHint\n\nWould you like to change or remove this saved place?"
                } else {
                    "Would you like to change or remove this saved place?"
                },
                fontSize = 13.sp,
                color = KawahariPalette.TextSecondary,
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (managed.slot == MapFavoriteSlot.HOME || managed.slot == MapFavoriteSlot.WORK) {
                    TextButton(
                        onClick = {
                            val slotKey = if (managed.slot == MapFavoriteSlot.HOME) "HOME" else "WORK"
                            onChangeSlot(slotKey)
                        },
                    ) {
                        Text(
                            text = "CHANGE",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            color = if (managed.slot == MapFavoriteSlot.HOME) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                        )
                    }
                }
                TextButton(onClick = { onRemove(managed) }) {
                    Text("REMOVE", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, color = KawahariPalette.Redline)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, color = KawahariPalette.TextMuted)
            }
        },
    )
}

/**
 * Host wrapper connecting [PlacePreviewBottomCard] to [AppContainer] places store actions.
 */
@Composable
internal fun PlanPlacePreviewModal(
    container: AppContainer,
    place: PlaceSearchResult,
    origin: GeoPoint,
    previewFavoriteSlot: MapFavoriteSlot?,
    isResolving: Boolean,
    onClearPreview: () -> Unit,
    onStartRoute: (PlaceSearchResult, TravelMode) -> Unit,
    onPickSlotInSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlacePreviewBottomCard(
        place = place,
        origin = origin,
        isStarred = container.placesStore.isFavorite(place.location),
        activeFavoriteSlot = previewFavoriteSlot,
        isResolving = isResolving,
        onClose = onClearPreview,
        onRoute = {
            onClearPreview()
            onStartRoute(place, TravelMode.RIDE)
        },
        onWalk = {
            onClearPreview()
            onStartRoute(place, TravelMode.WALK)
        },
        onToggleStar = { container.placesStore.toggleFavorite(place.name, place.subtitle, place.location) },
        onSetHome = {
            val homeSub = listOf(place.name, place.subtitle)
                .filter { it.isNotBlank() && it != "OpenStreetMap" }
                .distinct()
                .joinToString(" · ")
            container.placesStore.setHome(SavedPlace(name = "Home", subtitle = homeSub, location = place.location))
            onClearPreview()
        },
        onSetWork = {
            val workSub = listOf(place.name, place.subtitle)
                .filter { it.isNotBlank() && it != "OpenStreetMap" }
                .distinct()
                .joinToString(" · ")
            container.placesStore.setWork(SavedPlace(name = "Work", subtitle = workSub, location = place.location))
            onClearPreview()
        },
        onChangeFavoriteSlot = {
            val slotName = when (previewFavoriteSlot) {
                MapFavoriteSlot.HOME -> "HOME"
                MapFavoriteSlot.WORK -> "WORK"
                else -> null
            }
            onClearPreview()
            if (slotName != null) onPickSlotInSearch(slotName)
        },
        onRemoveFavoriteSlot = {
            when (previewFavoriteSlot) {
                MapFavoriteSlot.HOME -> container.placesStore.clearHome()
                MapFavoriteSlot.WORK -> container.placesStore.clearWork()
                MapFavoriteSlot.PARKED_BIKE -> container.placesStore.clearParkedBike()
                else -> Unit
            }
            onClearPreview()
        },
        modifier = modifier,
    )
}

/**
 * Configurable Round-Trip Loop Builder card (Target Distance + Compass Direction).
 */
@Composable
internal fun PlanLoopBuilderCard(
    routingBusy: Boolean,
    onClose: () -> Unit,
    onGenerateLoop: (distanceKm: Int, headingDeg: Float, directionLabel: String?) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var loopDistKm by remember { mutableIntStateOf(80) }
    var loopDir by remember { mutableStateOf("Any") }
    val distances = listOf(50, 80, 120, 180)
    val directions = listOf("Any", "N", "E", "S", "W")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KawahariPalette.GlassSurface)
            .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Curvy Round-Trip Loop")
            Text("CLOSE", fontFamily = KawahariFonts.Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextSecondary, modifier = Modifier.clickable(onClick = onClose))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            distances.forEach { km ->
                val active = loopDistKm == km
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                        .border(1.dp, if (active) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            loopDistKm = km
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$km km", fontFamily = KawahariFonts.Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            directions.forEach { dir ->
                val active = loopDir == dir
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                        .border(1.dp, if (active) KawahariPalette.RouteCyan else KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            loopDir = dir
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(dir, fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) KawahariPalette.RouteCyan else KawahariPalette.TextPrimary)
                }
            }
        }
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val (heading, label) = when (loopDir) {
                    "N" -> 0f to "North"
                    "E" -> 90f to "East"
                    "S" -> 180f to "South"
                    "W" -> 270f to "West"
                    else -> (Random.nextInt(0, 12) * 30f) to null
                }
                onGenerateLoop(loopDistKm, heading, label)
            },
            enabled = !routingBusy,
            colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiBright, contentColor = Color.Black),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Loop, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (loopDir == "Any") "BUILD $loopDistKm KM CURVY LOOP" else "BUILD $loopDistKm KM $loopDir LOOP",
                fontFamily = KawahariFonts.Display,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp,
            )
        }
    }
}

@Composable
internal fun PlanTopReadabilityVignette(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp)
            .background(Brush.verticalGradient(listOf(KawahariPalette.VoidBlack.copy(alpha = 0.88f), Color.Transparent))),
    )
}

@Composable
internal fun PlanIdleHintPill(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(bottom = 14.dp)
            .clip(CircleShape)
            .background(KawahariPalette.GlassSurface)
            .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = "LONG-PRESS MAP TO PIN  •  PINCH TO ZOOM",
            fontFamily = KawahariFonts.Display,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
            color = KawahariPalette.TextSecondary,
        )
    }
}

@Composable
internal fun rememberGpxImportLauncher(
    onImported: (ParsedGpxRoute) -> Unit,
    onError: (String) -> Unit,
): ManagedActivityResultLauncher<Array<String>, Uri?> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val fallback = uri.lastPathSegment?.substringBeforeLast('.') ?: "Imported GPX"
                val parsed = GpxCodec.parse(stream, fallbackName = fallback)
                onImported(parsed)
            }
        }.onFailure { err ->
            onError("Could not import GPX: ${err.message}")
        }
    }
}

@Composable
internal fun PlanPinReverseGeocodeEffect(
    container: AppContainer,
    previewRequestId: Int,
    previewPicked: MapPickedLocation?,
    hasActivePreview: () -> Boolean,
    onMerged: (PlaceSearchResult) -> Unit,
    onDoneResolving: () -> Unit,
) {
    LaunchedEffect(previewRequestId) {
        val picked = previewPicked ?: return@LaunchedEffect
        val reqId = previewRequestId
        val resolved = container.offlineGeocoder.reverseGeocode(picked.point)
        if (previewRequestId == reqId && hasActivePreview()) {
            onMerged(mergeReverseGeocodedPin(picked, resolved))
        }
        if (previewRequestId == reqId) onDoneResolving()
    }
}

@Composable
internal fun PlanDownloadAutoRouteEffect(
    dlProgress: DownloadProgress,
    routingState: PlanRoutingState,
    origin: GeoPoint,
    planner: PlanStateHolder,
) {
    var wasDownloading by remember { mutableStateOf(false) }
    LaunchedEffect(dlProgress.active) {
        if (wasDownloading && !dlProgress.active && dlProgress.error == null) {
            val pendingDest = routingState.selectedDestPoint
            if (pendingDest != null && routingState.missingRegionNudge != null) {
                planner.clearMissingRegionNudge()
                planner.computeRoutesProgressively(
                    origin = origin,
                    destName = routingState.selectedDestName,
                    dest = pendingDest,
                    subtitle = routingState.selectedDestSubtitle,
                    vias = routingState.viaPoints,
                )
            }
        }
        wasDownloading = dlProgress.active
    }
}

@Composable
internal fun PlanIncomingShareEffect(
    container: AppContainer,
    pendingShare: IncomingSharePayload?,
    onImportGpx: (ParsedGpxRoute) -> Unit,
    onRouteToCoordinates: (label: String, point: GeoPoint, subtitle: String) -> Unit,
    onBeginSearchQuery: (query: String) -> Unit,
    onSearchHitsLoaded: (hits: List<PlaceSearchResult>) -> Unit,
) {
    LaunchedEffect(pendingShare) {
        val payload = pendingShare ?: return@LaunchedEffect
        container.pendingShare.value = null
        when (payload) {
            is IncomingSharePayload.Gpx -> onImportGpx(payload.parsed)
            is IncomingSharePayload.Destination -> when (val dest = payload.dest) {
                is SharedDestination.Coordinates -> onRouteToCoordinates(dest.label, dest.point, "Shared pin")
                is SharedDestination.SearchQuery -> {
                    onBeginSearchQuery(dest.query)
                    val hits = container.offlineGeocoder.search(dest.query, limit = 6)
                    onSearchHitsLoaded(hits)
                    if (hits.size == 1) {
                        val hit = hits.first()
                        onRouteToCoordinates(hit.name, hit.location, hit.subtitle)
                    }
                }
            }
        }
    }
}

internal fun persistPickedFavoriteSlot(
    container: AppContainer,
    scope: CoroutineScope,
    slot: String,
    picked: MapPickedLocation,
) {
    val pt = picked.point
    val fallbackLabel = picked.immediateTitle() ?: String.format(Locale.US, "%.4f, %.4f", pt.lat, pt.lon)
    val placeTitle = if (slot == "HOME") "Home" else "Work"
    val initialSaved = SavedPlace(name = placeTitle, subtitle = fallbackLabel, location = pt)
    if (slot == "HOME") container.placesStore.setHome(initialSaved) else container.placesStore.setWork(initialSaved)
    scope.launch {
        val rev = container.offlineGeocoder.reverseGeocode(pt)
        if (rev != null) {
            val prettyAddr = listOf(rev.name, rev.subtitle)
                .filter { it.isNotBlank() && it != "OpenStreetMap" }
                .distinct()
                .joinToString(" · ")
                .ifBlank { fallbackLabel }
            val updated = SavedPlace(name = placeTitle, subtitle = prettyAddr, location = rev.location)
            if (slot == "HOME") container.placesStore.setHome(updated) else container.placesStore.setWork(updated)
        }
    }
}

internal fun buildInitialPinPreview(picked: MapPickedLocation): PlaceSearchResult {
    val coordStr = String.format(Locale.US, "%.5f, %.5f", picked.point.lat, picked.point.lon)
    val instantTitle = picked.immediateTitle()
    val instantSubtitle = if (instantTitle != null) {
        listOfNotNull(
            picked.kind?.takeIf { !it.equals(instantTitle, ignoreCase = true) },
            picked.immediateStreetAddress()?.takeIf { !it.equals(instantTitle, ignoreCase = true) },
            picked.placeHint?.takeIf { !it.equals(instantTitle, ignoreCase = true) },
        ).distinct().joinToString(" · ").ifBlank { "Finding full address…" }
    } else {
        "Finding address · $coordStr"
    }
    return PlaceSearchResult(
        name = instantTitle ?: if (picked.hitBuilding) "Selected Building" else "Locating address…",
        subtitle = instantSubtitle,
        location = picked.point,
        isOffline = false,
    )
}

internal fun mergeReverseGeocodedPin(
    picked: MapPickedLocation,
    resolved: PlaceSearchResult?,
): PlaceSearchResult {
    val pin = picked.point
    val coordStr = String.format(Locale.US, "%.5f, %.5f", pin.lat, pin.lon)
    val tileTitle = picked.immediateTitle()
    val tileHouse = picked.houseNumber?.takeIf { it.isNotBlank() }

    return when {
        resolved != null && !resolved.isOffline -> {
            val primaryName = picked.primaryName
            val hasSpecificTilePoi = !primaryName.isNullOrBlank() &&
                picked.kind != null &&
                picked.kind != "Street" &&
                picked.kind != "Area" &&
                picked.kind != "Building" &&
                !resolved.name.equals(primaryName, ignoreCase = true) &&
                !resolved.subtitle.contains(primaryName, ignoreCase = true)
            val needsTileHouse = tileHouse != null &&
                !resolved.name.contains(tileHouse, ignoreCase = true) &&
                !resolved.subtitle.contains(tileHouse, ignoreCase = true)
            val resolvedWithHouse = if (needsTileHouse) {
                if (!resolved.isBusiness) resolved.copy(name = "${resolved.name} $tileHouse")
                else resolved.copy(subtitle = "$tileHouse · ${resolved.subtitle}")
            } else {
                resolved
            }
            if (hasSpecificTilePoi) {
                resolvedWithHouse.copy(
                    name = primaryName,
                    subtitle = listOf(resolvedWithHouse.name, resolvedWithHouse.subtitle)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" · "),
                )
            } else {
                resolvedWithHouse
            }
        }
        resolved != null && resolved.isOffline -> {
            if (tileTitle != null && !tileTitle.equals(resolved.name, ignoreCase = true)) {
                PlaceSearchResult(
                    name = tileTitle,
                    subtitle = listOfNotNull(picked.kind, resolved.name, resolved.subtitle).distinct().joinToString(" · "),
                    location = pin,
                    isOffline = true,
                )
            } else {
                resolved
            }
        }
        tileTitle != null -> {
            PlaceSearchResult(
                name = tileTitle,
                subtitle = listOfNotNull(
                    picked.kind,
                    picked.immediateStreetAddress()?.takeIf { !it.equals(tileTitle, ignoreCase = true) },
                    picked.placeHint?.takeIf { !it.equals(tileTitle, ignoreCase = true) },
                    coordStr,
                ).distinct().joinToString(" · "),
                location = pin,
                isOffline = true,
            )
        }
        else -> PlaceSearchResult(
            name = if (picked.hitBuilding) "Building" else "Dropped Pin",
            subtitle = coordStr,
            location = pin,
            isOffline = true,
        )
    }
}
