package io.github.z1d0v.kawahari.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.MonodrivePlaceIndex
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.QuickSearchCategory
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.service.AudioOutputMode
import io.github.z1d0v.kawahari.service.AudioRouteStatus
import io.github.z1d0v.kawahari.service.PlacesMemory
import io.github.z1d0v.kawahari.service.SavedPlace
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlanSearchOverlay(
    searchQuery: String,
    searchOpen: Boolean,
    searchBusy: Boolean,
    searchResults: List<PlaceSearchResult>,
    activeCategory: QuickSearchCategory?,
    pickingFavoriteSlot: String?,
    editingFavorites: Boolean,
    selectedDestName: String,
    selectedDestPoint: GeoPoint?,
    viaCount: Int,
    addViaMode: Boolean,
    routingBusy: Boolean,
    origin: GeoPoint,
    liveGps: GeoPoint?,
    placesMem: PlacesMemory,
    isFavoriteLocation: (GeoPoint) -> Boolean,
    savedRides: List<PlannedRoute>,
    showSavedDrawer: Boolean,
    showAudioPicker: Boolean,
    showLoopPicker: Boolean = false,
    showBusinesses: Boolean,
    audioStatus: AudioRouteStatus,
    missingCurrentRegion: RegionSpec?,
    dlProgress: DownloadProgress,
    onSearchQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onCancelFavoriteSlot: () -> Unit,
    onSelectCategory: (QuickSearchCategory?) -> Unit,
    onSelectPlace: (PlaceSearchResult) -> Unit,
    onToggleFavorite: (name: String, subtitle: String, loc: GeoPoint) -> Unit,
    onToggleEditFavorites: () -> Unit,
    onPickFavoriteSlot: (String) -> Unit,
    onRouteToSavedPlace: (SavedPlace) -> Unit,
    onWalkToParkedBike: (SavedPlace) -> Unit = onRouteToSavedPlace,
    onParkBikeHere: () -> Unit = {},
    onClearParkedBike: () -> Unit = {},
    onLongPressFavorite: (TappedFavorite) -> Unit = {},
    onRemoveFavoriteId: (String) -> Unit,
    onSetHomeHere: () -> Unit,
    onSetWorkHere: () -> Unit,
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onClearRecents: () -> Unit,
    onToggleAudioPicker: () -> Unit,
    onSelectAudioMode: (AudioOutputMode) -> Unit,
    onTestVoice: () -> Unit,
    onToggleBusinesses: () -> Unit,
    onToggleSavedDrawer: () -> Unit,
    onToggleLoopPicker: () -> Unit = {},
    onGenerateLoop: (distanceKm: Int, headingDeg: Float, directionLabel: String?) -> Unit = { _, _, _ -> },
    onImportGpx: () -> Unit,
    onToggleAddVia: () -> Unit,
    onDownloadBorderRegion: (RegionSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onDismissBorderRegion: (String) -> Unit,
    onSelectSavedRide: (PlannedRoute) -> Unit,
    onReverseSavedRide: (PlannedRoute) -> Unit = {},
    onDeleteSavedRide: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Search Input Row + Settings Gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = when {
                            pickingFavoriteSlot == "HOME" -> "Search or tap map for Home…"
                            pickingFavoriteSlot == "WORK" -> "Search or tap map for Work…"
                            selectedDestName.isNotBlank() -> selectedDestName
                            else -> "Search towns, streets & places…"
                        },
                        fontFamily = KawahariFonts.Display,
                        color = when {
                            pickingFavoriteSlot != null -> KawahariPalette.KawasakiBright
                            selectedDestName.isNotBlank() -> KawahariPalette.TextPrimary
                            else -> KawahariPalette.TextSecondary
                        },
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = KawahariPalette.KawasakiBright) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty() || searchOpen || pickingFavoriteSlot != null || activeCategory != null) {
                        IconButton(onClick = onCloseSearch) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = KawahariPalette.TextSecondary)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        val top = searchResults.firstOrNull()
                        if (top != null) onSelectPlace(top) else focusManager.clearFocus()
                    },
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = KawahariPalette.GlassSurface,
                    unfocusedContainerColor = KawahariPalette.GlassSurface,
                    focusedBorderColor = KawahariPalette.KawasakiBright,
                    unfocusedBorderColor = KawahariPalette.HairlineBorder,
                    focusedTextColor = KawahariPalette.TextPrimary,
                    unfocusedTextColor = KawahariPalette.TextPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { state ->
                        if (state.isFocused) onOpenSearch()
                    },
            )

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenSettings()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(15.dp)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings and offline maps",
                    tint = KawahariPalette.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Active Search Dropdown
        AnimatedVisibility(visible = searchOpen || pickingFavoriteSlot != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .padding(10.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pickingFavoriteSlot != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(10.dp))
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
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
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
                            val distKm = origin.distanceMetersTo(place.location) / 1000.0
                            val starred = isFavoriteLocation(place.location)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(KawahariPalette.CarbonSurface)
                                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                                    .clickable { onSelectPlace(place) }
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
                                                    withStyle(SpanStyle(color = KawahariPalette.KawasakiBright, fontWeight = FontWeight.ExtraBold)) {
                                                        append(ch)
                                                    }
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
                                if (pickingFavoriteSlot == null) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleFavorite(place.name, place.subtitle, place.location)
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
                                            .clickable { onSelectPlace(place) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "GO",
                                            fontFamily = KawahariFonts.Display,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            letterSpacing = 0.8.sp,
                                            color = Color.Black,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Quick Categories
                    SectionLabel("Quick Categories")
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickSearchCategory.entries.forEach { cat ->
                            val catIcon = when (cat) {
                                QuickSearchCategory.FUEL -> Icons.Rounded.LocalGasStation
                                QuickSearchCategory.VIEWPOINTS -> Icons.Rounded.Landscape
                                QuickSearchCategory.CAFES -> Icons.Rounded.LocalCafe
                                QuickSearchCategory.PARKING -> Icons.Rounded.LocalParking
                                QuickSearchCategory.RESTAURANTS -> Icons.Rounded.Restaurant
                            }
                            FavoriteQuickChip(
                                icon = catIcon,
                                label = cat.label,
                                accent = if (cat == QuickSearchCategory.FUEL) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectCategory(cat)
                                },
                            )
                        }
                    }

                    // Favorites + Edit toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel("Favorites")
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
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
                        FavoriteQuickChip(
                            icon = Icons.Rounded.Home,
                            label = when {
                                editingFavorites -> "Change Home"
                                placesMem.home != null -> "Home"
                                else -> "Set Home"
                            },
                            accent = if (placesMem.home != null) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                            onClick = {
                                if (editingFavorites || placesMem.home == null) onPickFavoriteSlot("HOME")
                                else onRouteToSavedPlace(placesMem.home!!)
                            },
                            onLongClick = placesMem.home?.let { home ->
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPressFavorite(TappedFavorite(MapFavoriteSlot.HOME, home.copy(name = "Home")))
                                }
                            },
                        )
                        FavoriteQuickChip(
                            icon = Icons.Rounded.Work,
                            label = when {
                                editingFavorites -> "Change Work"
                                placesMem.work != null -> "Work"
                                else -> "Set Work"
                            },
                            accent = if (placesMem.work != null) KawahariPalette.RouteCyan else KawahariPalette.TextSecondary,
                            onClick = {
                                if (editingFavorites || placesMem.work == null) onPickFavoriteSlot("WORK")
                                else onRouteToSavedPlace(placesMem.work!!)
                            },
                            onLongClick = placesMem.work?.let { work ->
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
                                onClick = {
                                    if (editingFavorites) onClearParkedBike()
                                    else onWalkToParkedBike(parked)
                                },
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
                                onClick = {
                                    if (editingFavorites) onRemoveFavoriteId(fav.id)
                                    else onRouteToSavedPlace(fav)
                                },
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
                                    Text(
                                        "${rec.subtitle} • ${String.format(Locale.US, "%.1f km", distKm)}",
                                        fontSize = 10.sp,
                                        color = KawahariPalette.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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

        // Utility Chips Row (when search is closed)
        if (!searchOpen) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(KawahariPalette.GlassSurface)
                        .border(1.dp, if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.HairlineBorder, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAudioPicker()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = when {
                            audioStatus.isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                            audioStatus.isBluetoothActive -> Icons.Rounded.BluetoothAudio
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = "Audio output",
                        tint = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(audioStatus.activeLabel, fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (showBusinesses) KawahariPalette.KawasakiTint else KawahariPalette.GlassSurface)
                        .border(1.dp, if (showBusinesses) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleBusinesses()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Storefront,
                        contentDescription = "Toggle businesses",
                        tint = if (showBusinesses) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (showBusinesses) "POIs ON" else "POIs OFF",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showBusinesses) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                    )
                }

                // Park Bike / Walk Back to Parked Bike quick pill (1-tap Park & Walk bridge)
                val parkedPin = placesMem.parkedBike
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (parkedPin != null) KawahariPalette.KawasakiTint else KawahariPalette.GlassSurface)
                        .border(
                            1.dp,
                            if (parkedPin != null) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder,
                            CircleShape,
                        )
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (parkedPin != null) onWalkToParkedBike(parkedPin) else onParkBikeHere()
                            },
                            onLongClick = parkedPin?.let {
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPressFavorite(TappedFavorite(MapFavoriteSlot.PARKED_BIKE, it.copy(name = "Parked Bike")))
                                }
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalParking,
                        contentDescription = if (parkedPin != null) "Walk to Parked Bike" else "Park bike here",
                        tint = if (parkedPin != null) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (parkedPin != null) "To Bike" else "Park Bike",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (parkedPin != null) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (showSavedDrawer) KawahariPalette.KawasakiTint else KawahariPalette.GlassSurface)
                        .border(1.dp, if (showSavedDrawer) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSavedDrawer()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bookmarks, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Saved (${savedRides.size})", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (showLoopPicker) KawahariPalette.KawasakiTint else KawahariPalette.GlassSurface)
                        .border(1.dp, if (showLoopPicker) KawahariPalette.KawasakiBright else KawahariPalette.KawasakiGreen, CircleShape)
                        .clickable(enabled = !routingBusy) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleLoopPicker()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Loop, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Loop", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.KawasakiBright)
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(KawahariPalette.GlassSurface)
                        .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onImportGpx()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = KawahariPalette.TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("GPX", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                }

                if (selectedDestPoint != null) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (addViaMode) KawahariPalette.KawasakiBright else KawahariPalette.GlassSurface)
                            .border(1.dp, if (addViaMode) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleAddVia()
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.AddLocationAlt,
                            contentDescription = null,
                            tint = if (addViaMode) Color.Black else KawahariPalette.KawasakiBright,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (viaCount == 0) "+ Via" else "+ Via ($viaCount)",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (addViaMode) Color.Black else KawahariPalette.TextPrimary,
                        )
                    }
                }
            }
        }

        // Automatic Border-Arrival Offline Pack Nudge (with live progress bar!)
        AnimatedVisibility(visible = missingCurrentRegion != null && !searchOpen) {
            missingCurrentRegion?.let { reg ->
                InlineRegionDownloadCard(
                    title = "In ${reg.displayName} — Offline map not downloaded",
                    idleSubtitle = "Download ~${reg.approxRoutingMb} MB for offline curvy routing",
                    region = reg,
                    dlProgress = dlProgress,
                    showWarningIcon = false,
                    onDownload = { onDownloadBorderRegion(reg) },
                    onCancelDownload = onCancelDownload,
                    onDismiss = { onDismissBorderRegion(reg.id) },
                )
            }
        }

        // Audio Output Quick Switcher
        AnimatedVisibility(visible = showAudioPicker && !searchOpen) {
            AudioOutputQuickCard(
                status = audioStatus,
                onSelectMode = onSelectAudioMode,
                onTestVoice = onTestVoice,
            )
        }

        // Configurable Round-Trip Loop Picker (Distance + Compass Direction)
        AnimatedVisibility(visible = showLoopPicker && !searchOpen) {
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
                    Text(
                        text = "CLOSE",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.TextSecondary,
                        modifier = Modifier.clickable(onClick = onToggleLoopPicker),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                            Text(
                                text = "$km km",
                                fontFamily = KawahariFonts.Mono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                            Text(
                                text = dir,
                                fontFamily = KawahariFonts.Display,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) KawahariPalette.RouteCyan else KawahariPalette.TextPrimary,
                            )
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
                            else -> (kotlin.random.Random.nextInt(0, 12) * 30f) to null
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

        // Saved Rides Drawer
        AnimatedVisibility(visible = showSavedDrawer && !searchOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel("Saved Rides (${savedRides.size})")
                    Text(
                        text = "CLOSE",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.TextSecondary,
                        modifier = Modifier.clickable(onClick = onToggleSavedDrawer),
                    )
                }
                if (savedRides.isEmpty()) {
                    Text(
                        "Tap the bookmark icon on any planned route or import a GPX file to save loops here.",
                        fontSize = 11.sp,
                        color = KawahariPalette.TextMuted,
                    )
                } else {
                    savedRides.take(5).forEach { saved ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(KawahariPalette.VoidBlack.copy(alpha = 0.65f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSavedRide(saved)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(saved.title, fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = KawahariPalette.TextPrimary)
                                Text(
                                    "${saved.profile.label} • ${saved.totalDistanceMeters / 1000} km",
                                    fontFamily = KawahariFonts.Mono,
                                    fontSize = 10.sp,
                                    color = KawahariPalette.KawasakiBright,
                                )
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
                            IconButton(
                                onClick = { onDeleteSavedRide(saved.id) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete saved ride", tint = KawahariPalette.TextMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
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
            .clip(CircleShape)
            .background(KawahariPalette.CarbonSurface)
            .border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = KawahariPalette.TextPrimary,
        )
    }
}
