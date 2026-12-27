package io.github.z1d0v.kawahari.ui.plan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.nav.data.MonodrivePlaceIndex
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.QuickSearchCategory
import io.github.z1d0v.kawahari.service.AudioRouteStatus
import io.github.z1d0v.kawahari.service.PlacesMemory
import io.github.z1d0v.kawahari.service.SavedPlace
import io.github.z1d0v.kawahari.ui.map.MapFavoriteSlot
import io.github.z1d0v.kawahari.ui.map.TappedFavorite
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import java.util.Locale

@Composable
internal fun PlanSearchDropdownCard(
    searchQuery: String,
    searchBusy: Boolean,
    searchResults: List<PlaceSearchResult>,
    activeCategory: QuickSearchCategory?,
    pickingFavoriteSlot: String?,
    editingFavorites: Boolean,
    origin: GeoPoint,
    liveGps: GeoPoint?,
    placesMem: PlacesMemory,
    savedRidesCount: Int = 0,
    showBusinesses: Boolean = true,
    audioStatus: AudioRouteStatus = AudioRouteStatus(),
    routingBusy: Boolean = false,
    hasSelectedDest: Boolean = false,
    viaCount: Int = 0,
    addViaMode: Boolean = false,
    isFavoriteLocation: (GeoPoint) -> Boolean,
    onCancelFavoriteSlot: () -> Unit,
    onSelectCategory: (QuickSearchCategory?) -> Unit,
    onSelectPlace: (PlaceSearchResult) -> Unit,
    onToggleFavorite: (name: String, subtitle: String, loc: GeoPoint) -> Unit,
    onToggleEditFavorites: () -> Unit,
    onPickFavoriteSlot: (String) -> Unit,
    onRouteToSavedPlace: (SavedPlace) -> Unit,
    onWalkToParkedBike: (SavedPlace) -> Unit,
    onParkBikeHere: () -> Unit = {},
    onClearParkedBike: () -> Unit,
    onLongPressFavorite: (TappedFavorite) -> Unit,
    onRemoveFavoriteId: (String) -> Unit,
    onSetHomeHere: () -> Unit,
    onSetWorkHere: () -> Unit,
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onClearRecents: () -> Unit,
    onToggleLoopPicker: () -> Unit = {},
    onToggleSavedDrawer: () -> Unit = {},
    onImportGpx: () -> Unit = {},
    onToggleBusinesses: () -> Unit = {},
    onToggleAudioPicker: () -> Unit = {},
    onToggleAddVia: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(KawahariPalette.GlassSurface)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (pickingFavoriteSlot != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.KawasakiTint)
                    .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Setting $pickingFavoriteSlot: type address or tap map",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = KawahariPalette.KawasakiBright,
                )
                Text(
                    text = "CANCEL",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = KawahariPalette.TextSecondary,
                    modifier = Modifier.clickable(onClick = onCancelFavoriteSlot),
                )
            }
        }

        if (searchBusy) {
            LinearProgressIndicator(
                color = KawahariPalette.KawasakiBright,
                trackColor = KawahariPalette.ElevatedSlate,
                modifier = Modifier.fillMaxWidth().height(2.dp),
            )
        }

        if (searchQuery.trim().isNotEmpty() || activeCategory != null) {
            if (activeCategory != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel("Nearby ${activeCategory.label}")
                    Text(
                        text = "BACK",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.KawasakiBright,
                        modifier = Modifier.clickable { onSelectCategory(null) },
                    )
                }
            }

            if (searchResults.isEmpty() && !searchBusy) {
                Text(
                    "No matches yet — keep typing or tap any spot on the map.",
                    fontSize = 12.sp,
                    color = KawahariPalette.TextSecondary,
                    modifier = Modifier.padding(6.dp),
                )
            } else {
                searchResults.forEach { place ->
                    PlanSearchResultRow(
                        place = place,
                        searchQuery = searchQuery,
                        origin = origin,
                        starred = isFavoriteLocation(place.location),
                        showActions = pickingFavoriteSlot == null,
                        onSelect = { onSelectPlace(place) },
                        onToggleFavorite = { onToggleFavorite(place.name, place.subtitle, place.location) },
                    )
                }
            }
        } else {
            // 1. Hairline-divided 2-row planning command grid (replaces floating pill carousel)
            if (pickingFavoriteSlot == null) {
                val parkedPin = placesMem.parkedBike
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SearchCommandCell(
                            icon = Icons.Rounded.Loop,
                            label = "Loop",
                            tint = KawahariPalette.KawasakiBright,
                            enabled = !routingBusy,
                            onClick = onToggleLoopPicker,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(24.dp).background(KawahariPalette.HairlineBorder))
                        SearchCommandCell(
                            icon = Icons.Rounded.Bookmarks,
                            label = if (savedRidesCount > 0) "Saved ($savedRidesCount)" else "Saved",
                            tint = KawahariPalette.TextPrimary,
                            onClick = onToggleSavedDrawer,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(24.dp).background(KawahariPalette.HairlineBorder))
                        SearchCommandCell(
                            icon = Icons.Rounded.FileOpen,
                            label = "GPX",
                            tint = KawahariPalette.TextSecondary,
                            onClick = onImportGpx,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SearchCommandCell(
                            icon = Icons.Rounded.LocalParking,
                            label = if (parkedPin != null) "To Bike" else "Park Bike",
                            tint = if (parkedPin != null) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                            highlighted = parkedPin != null,
                            onClick = {
                                if (parkedPin != null) onWalkToParkedBike(parkedPin) else onParkBikeHere()
                            },
                            onLongClick = parkedPin?.let {
                                { onLongPressFavorite(TappedFavorite(MapFavoriteSlot.PARKED_BIKE, it.copy(name = "Parked Bike"))) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(24.dp).background(KawahariPalette.HairlineBorder))
                        SearchCommandCell(
                            icon = Icons.Rounded.Storefront,
                            label = if (showBusinesses) "POIs On" else "POIs Off",
                            tint = if (showBusinesses) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                            onClick = onToggleBusinesses,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(24.dp).background(KawahariPalette.HairlineBorder))
                        SearchCommandCell(
                            icon = when {
                                audioStatus.isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                                audioStatus.isBluetoothActive -> Icons.Rounded.BluetoothAudio
                                else -> Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            label = audioStatus.activeLabel,
                            tint = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.TextPrimary,
                            onClick = onToggleAudioPicker,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (hasSelectedDest) {
                        HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                        SearchCommandCell(
                            icon = Icons.Rounded.AddLocationAlt,
                            label = if (viaCount == 0) "Add Via Point on Map" else "Add Via Point ($viaCount active)",
                            tint = KawahariPalette.KawasakiBright,
                            highlighted = addViaMode,
                            onClick = onToggleAddVia,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // 2. Flush 5-column Quick Categories strip (zero bubbles, all 5 visible at once)
            SectionLabel("Nearby")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickSearchCategory.entries.forEachIndexed { idx, cat ->
                    if (idx > 0) {
                        Box(Modifier.width(1.dp).height(28.dp).background(KawahariPalette.HairlineBorder))
                    }
                    val catIcon = when (cat) {
                        QuickSearchCategory.FUEL -> Icons.Rounded.LocalGasStation
                        QuickSearchCategory.VIEWPOINTS -> Icons.Rounded.Landscape
                        QuickSearchCategory.CAFES -> Icons.Rounded.LocalCafe
                        QuickSearchCategory.PARKING -> Icons.Rounded.LocalParking
                        QuickSearchCategory.RESTAURANTS -> Icons.Rounded.Restaurant
                    }
                    val shortLabel = when (cat) {
                        QuickSearchCategory.FUEL -> "Fuel"
                        QuickSearchCategory.VIEWPOINTS -> "Views"
                        QuickSearchCategory.CAFES -> "Café"
                        QuickSearchCategory.PARKING -> "Park"
                        QuickSearchCategory.RESTAURANTS -> "Food"
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCategory(cat)
                            }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = catIcon,
                            contentDescription = cat.label,
                            tint = if (cat == QuickSearchCategory.FUEL) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = shortLabel,
                            fontFamily = KawahariFonts.Display,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            // 3. Favorites + Edit toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("Favorites")
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleEditFavorites()
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (editingFavorites) "DONE" else "EDIT",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val homePlace = placesMem.home
                FavoriteQuickChip(
                    icon = Icons.Rounded.Home,
                    label = when {
                        editingFavorites -> "Change Home"
                        homePlace != null -> "Home"
                        else -> "Set Home"
                    },
                    accent = if (homePlace != null) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                    onClick = {
                        if (editingFavorites || homePlace == null) onPickFavoriteSlot("HOME")
                        else onRouteToSavedPlace(homePlace)
                    },
                    onLongClick = homePlace?.let { home ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressFavorite(TappedFavorite(MapFavoriteSlot.HOME, home.copy(name = "Home")))
                        }
                    },
                )
                val workPlace = placesMem.work
                FavoriteQuickChip(
                    icon = Icons.Rounded.Work,
                    label = when {
                        editingFavorites -> "Change Work"
                        workPlace != null -> "Work"
                        else -> "Set Work"
                    },
                    accent = if (workPlace != null) KawahariPalette.RouteCyan else KawahariPalette.TextSecondary,
                    onClick = {
                        if (editingFavorites || workPlace == null) onPickFavoriteSlot("WORK")
                        else onRouteToSavedPlace(workPlace)
                    },
                    onLongClick = workPlace?.let { work ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressFavorite(TappedFavorite(MapFavoriteSlot.WORK, work.copy(name = "Work")))
                        }
                    },
                )
                placesMem.parkedBike?.let { parked ->
                    FavoriteQuickChip(
                        icon = if (editingFavorites) Icons.Rounded.Close else Icons.Rounded.LocalParking,
                        label = "Parked Bike",
                        accent = if (editingFavorites) KawahariPalette.Redline else KawahariPalette.KawasakiBright,
                        onClick = { if (editingFavorites) onClearParkedBike() else onWalkToParkedBike(parked) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressFavorite(TappedFavorite(MapFavoriteSlot.PARKED_BIKE, parked.copy(name = "Parked Bike")))
                        },
                    )
                }
                placesMem.favorites.forEach { fav ->
                    FavoriteQuickChip(
                        icon = if (editingFavorites) Icons.Rounded.Close else Icons.Rounded.Star,
                        label = fav.name,
                        accent = if (editingFavorites) KawahariPalette.Redline else KawahariPalette.AmberAlert,
                        onClick = { if (editingFavorites) onRemoveFavoriteId(fav.id) else onRouteToSavedPlace(fav) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressFavorite(TappedFavorite(MapFavoriteSlot.STAR, fav))
                        },
                    )
                }
            }

            AnimatedVisibility(visible = editingFavorites) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (liveGps != null) {
                        FavoriteQuickChip(Icons.Rounded.Home, "Home = Here", KawahariPalette.KawasakiBright, onSetHomeHere)
                        FavoriteQuickChip(Icons.Rounded.Work, "Work = Here", KawahariPalette.RouteCyan, onSetWorkHere)
                    }
                    if (placesMem.home != null) {
                        FavoriteQuickChip(Icons.Rounded.DeleteOutline, "Clear Home", KawahariPalette.Redline, onClearHome)
                    }
                    if (placesMem.work != null) {
                        FavoriteQuickChip(Icons.Rounded.DeleteOutline, "Clear Work", KawahariPalette.Redline, onClearWork)
                    }
                }
            }

            // Latest Picks
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("Latest Picks")
                if (placesMem.recents.isNotEmpty()) {
                    Text(
                        text = "CLEAR",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.TextMuted,
                        modifier = Modifier.clickable(onClick = onClearRecents),
                    )
                }
            }
            if (placesMem.recents.isEmpty()) {
                Text(
                    "Your recent rides & searches appear here. Type any town, street, café, or fuel stop above.",
                    fontSize = 11.sp,
                    color = KawahariPalette.TextMuted,
                )
            } else {
                placesMem.recents.take(6).forEach { rec ->
                    val distKm = origin.distanceMetersTo(rec.location) / 1000.0
                    val starred = isFavoriteLocation(rec.location)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(KawahariPalette.CarbonSurface)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRouteToSavedPlace(rec)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = KawahariPalette.TextSecondary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.name, fontWeight = FontWeight.SemiBold, color = KawahariPalette.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${rec.subtitle} • ${String.format(Locale.US, "%.1f km", distKm)}", fontSize = 10.sp, color = KawahariPalette.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite(rec.name, rec.subtitle, rec.location)
                            },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Favorite",
                                tint = if (starred) KawahariPalette.AmberAlert else KawahariPalette.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSearchResultRow(
    place: PlaceSearchResult,
    searchQuery: String,
    origin: GeoPoint,
    starred: Boolean,
    showActions: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val distKm = origin.distanceMetersTo(place.location) / 1000.0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(KawahariPalette.CarbonSurface)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (place.isBusiness) Icons.Rounded.Storefront else Icons.Rounded.Place,
            contentDescription = null,
            tint = KawahariPalette.KawasakiBright,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val highlightIdx = MonodrivePlaceIndex.computeHighlightIndices(place.name, searchQuery)
                val annotatedTitle = buildAnnotatedString {
                    place.name.forEachIndexed { charIdx, ch ->
                        if (charIdx in highlightIdx) {
                            withStyle(SpanStyle(color = KawahariPalette.KawasakiBright, fontWeight = FontWeight.ExtraBold)) { append(ch) }
                        } else {
                            append(ch)
                        }
                    }
                }
                Text(
                    text = annotatedTitle,
                    fontWeight = FontWeight.Bold,
                    color = KawahariPalette.TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = if (place.isOffline) "OFFLINE" else "OSM",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (place.isOffline) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                )
            }
            Text(
                "${place.subtitle.ifBlank { "OpenStreetMap" }} • ${String.format(Locale.US, "%.1f km", distKm)}",
                fontSize = 11.sp,
                color = KawahariPalette.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showActions) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleFavorite()
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = "Favorite",
                    tint = if (starred) KawahariPalette.AmberAlert else KawahariPalette.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.KawasakiBright)
                    .clickable(onClick = onSelect)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("GO", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = Color.Black)
            }
        }
    }
}

@Composable
internal fun PlanSavedRidesDrawer(
    savedRides: List<PlannedRoute>,
    onClose: () -> Unit,
    onSelectSavedRide: (PlannedRoute) -> Unit,
    onReverseSavedRide: (PlannedRoute) -> Unit,
    onDeleteSavedRide: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(KawahariPalette.GlassSurface)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Saved Rides (${savedRides.size})")
            Text("CLOSE", fontFamily = KawahariFonts.Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextSecondary, modifier = Modifier.clickable(onClick = onClose))
        }
        if (savedRides.isEmpty()) {
            Text("Tap the bookmark icon on any planned route or import a GPX file to save loops here.", fontSize = 11.sp, color = KawahariPalette.TextMuted)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack.copy(alpha = 0.65f))
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
            ) {
                savedRides.take(5).forEachIndexed { idx, saved ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSavedRide(saved)
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(saved.title, fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = KawahariPalette.TextPrimary)
                            Text("${saved.profile.label} • ${saved.totalDistanceMeters / 1000} km", fontFamily = KawahariFonts.Mono, fontSize = 10.sp, color = KawahariPalette.KawasakiBright)
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onReverseSavedRide(saved)
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Ride in reverse", tint = KawahariPalette.RouteCyan, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDeleteSavedRide(saved.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete saved ride", tint = KawahariPalette.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchCommandCell(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .background(if (highlighted) KawahariPalette.KawasakiTint else Color.Transparent)
            .combinedClickable(
                enabled = enabled,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongClick = onLongClick?.let { cb ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        cb()
                    }
                },
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FavoriteQuickChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(KawahariPalette.VoidBlack)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KawahariPalette.TextPrimary)
    }
}
