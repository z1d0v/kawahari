package io.github.z1d0v.kawahari.ui.plan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.nav.data.BuiltInGazetteer
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.QuickSearchCategory
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.service.AudioOutputMode
import io.github.z1d0v.kawahari.service.AudioRouteStatus
import io.github.z1d0v.kawahari.service.PlacesMemory
import io.github.z1d0v.kawahari.service.SavedPlace
import io.github.z1d0v.kawahari.ui.common.AudioOutputQuickCard
import io.github.z1d0v.kawahari.ui.map.MapFavoriteSlot
import io.github.z1d0v.kawahari.ui.map.TappedFavorite
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette

/**
 * Progressive zero-flicker live search state stream (only active while [searchOpen] is true).
 */
@Composable
internal fun PlanLiveSearchEffect(
    container: AppContainer,
    searchQuery: String,
    activeCategory: QuickSearchCategory?,
    searchOpen: Boolean,
    showBusinesses: Boolean,
    origin: GeoPoint,
    placesMem: PlacesMemory,
    onBusyChange: (Boolean) -> Unit,
    onClearActiveCategory: () -> Unit,
    onResultsChange: (List<PlaceSearchResult>) -> Unit,
) {
    LaunchedEffect(searchQuery, activeCategory, searchOpen, showBusinesses) {
        if (!searchOpen) {
            onBusyChange(false)
            return@LaunchedEffect
        }
        val cat = activeCategory
        val q = searchQuery.trim()
        if (cat != null && q.isEmpty()) {
            onBusyChange(true)
            onResultsChange(container.offlineGeocoder.searchCategory(cat, near = origin, limit = 8))
            onBusyChange(false)
            return@LaunchedEffect
        }
        if (q.isEmpty()) {
            onResultsChange(emptyList())
            onBusyChange(false)
            return@LaunchedEffect
        }
        onClearActiveCategory()

        val normQ = BuiltInGazetteer.normalize(q)
        val personalMatches = buildList {
            placesMem.home?.let { add(it) }
            placesMem.work?.let { add(it) }
            addAll(placesMem.favorites)
            addAll(placesMem.recents)
        }.filter { p ->
            BuiltInGazetteer.normalize(p.name).contains(normQ) ||
                BuiltInGazetteer.normalize(p.subtitle).contains(normQ)
        }.distinctBy { it.name.lowercase() }.take(3).map { p ->
            PlaceSearchResult(
                name = p.name,
                subtitle = "Saved · ${p.subtitle}",
                location = p.location,
                isOffline = true,
            )
        }
        if (personalMatches.isNotEmpty()) onResultsChange(personalMatches)

        onBusyChange(true)
        container.offlineGeocoder.searchFlow(
            query = q,
            limit = 8,
            near = origin,
            includeBusinesses = showBusinesses,
        ).collect { streamed ->
            val merged = (personalMatches + streamed)
                .distinctBy { "${BuiltInGazetteer.normalize(it.name)}|${(it.location.lat * 50).toInt()}" }
                .take(8)
            if (merged.isNotEmpty() || streamed.isEmpty()) {
                onResultsChange(merged)
            }
        }
        onBusyChange(false)
    }
}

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
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            else -> "Search places & streets…"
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
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(16.dp)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings and offline maps",
                    tint = KawahariPalette.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Utility Chips Row — shown only while Search is active (keeps idle homepage clean & unobstructed)
        AnimatedVisibility(
            visible = searchOpen && pickingFavoriteSlot == null && searchQuery.isEmpty() && activeCategory == null,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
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

        // Single exit chip only while actively dropping via points on the map
        AnimatedVisibility(visible = !searchOpen && addViaMode && selectedDestPoint != null) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(KawahariPalette.KawasakiBright)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleAddVia()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (viaCount == 0) "TAP MAP TO ADD VIA  •  DONE" else "VIA POINTS ($viaCount)  •  DONE",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                )
            }
        }

        // Active Search Dropdown
        AnimatedVisibility(visible = searchOpen || pickingFavoriteSlot != null) {
            PlanSearchDropdownCard(
                searchQuery = searchQuery,
                searchBusy = searchBusy,
                searchResults = searchResults,
                activeCategory = activeCategory,
                pickingFavoriteSlot = pickingFavoriteSlot,
                editingFavorites = editingFavorites,
                origin = origin,
                liveGps = liveGps,
                placesMem = placesMem,
                isFavoriteLocation = isFavoriteLocation,
                onCancelFavoriteSlot = onCancelFavoriteSlot,
                onSelectCategory = onSelectCategory,
                onSelectPlace = onSelectPlace,
                onToggleFavorite = onToggleFavorite,
                onToggleEditFavorites = onToggleEditFavorites,
                onPickFavoriteSlot = onPickFavoriteSlot,
                onRouteToSavedPlace = onRouteToSavedPlace,
                onWalkToParkedBike = onWalkToParkedBike,
                onClearParkedBike = onClearParkedBike,
                onLongPressFavorite = onLongPressFavorite,
                onRemoveFavoriteId = onRemoveFavoriteId,
                onSetHomeHere = onSetHomeHere,
                onSetWorkHere = onSetWorkHere,
                onClearHome = onClearHome,
                onClearWork = onClearWork,
                onClearRecents = onClearRecents,
            )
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
            PlanLoopBuilderCard(
                routingBusy = routingBusy,
                onClose = onToggleLoopPicker,
                onGenerateLoop = onGenerateLoop,
            )
        }

        // Saved Rides Drawer
        AnimatedVisibility(visible = showSavedDrawer && !searchOpen) {
            PlanSavedRidesDrawer(
                savedRides = savedRides,
                onClose = onToggleSavedDrawer,
                onSelectSavedRide = onSelectSavedRide,
                onReverseSavedRide = onReverseSavedRide,
                onDeleteSavedRide = onDeleteSavedRide,
            )
        }
    }
}
