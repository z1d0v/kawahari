package io.github.z1d0v.kawahari.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.TravelMode
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PlacePreviewBottomCard(
    place: PlaceSearchResult,
    origin: GeoPoint,
    isStarred: Boolean,
    activeFavoriteSlot: MapFavoriteSlot? = null,
    isResolving: Boolean = false,
    onClose: () -> Unit,
    onRoute: () -> Unit,
    onWalk: () -> Unit = onRoute,
    onToggleStar: () -> Unit,
    onSetHome: () -> Unit,
    onSetWork: () -> Unit = {},
    onChangeFavoriteSlot: (() -> Unit)? = null,
    onRemoveFavoriteSlot: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val distM = origin.distanceMetersTo(place.location)
    val distText = if (distM < 1000.0) {
        "${distM.toInt()} m away"
    } else {
        String.format(Locale.US, "%.1f km away", distM / 1000.0)
    }
    val walkHint = if (distM <= 3_500.0) {
        val walkMins = ((distM / 1.32) / 60.0).toInt().coerceAtLeast(1)
        " · ~$walkMins min walk"
    } else ""
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(KawahariPalette.GlassSurface)
            .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${place.subtitle} • $distText$walkHint",
                    fontSize = 11.sp,
                    color = KawahariPalette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isResolving) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(end = 6.dp).size(16.dp),
                    color = KawahariPalette.KawasakiBright,
                    strokeWidth = 2.dp,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = KawahariPalette.TextMuted, modifier = Modifier.size(18.dp))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activeFavoriteSlot == MapFavoriteSlot.PARKED_BIKE) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onWalk()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiBright, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.45f).height(44.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("WALK TO BIKE", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(KawahariPalette.CarbonSurface)
                        .border(1.dp, KawahariPalette.Redline.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRemoveFavoriteSlot?.invoke()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear pin", tint = KawahariPalette.Redline, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Pin", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.Redline)
                    }
                }
            } else {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRoute()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiBright, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(if (distM <= 3_500.0) 1.05f else 1.25f).height(44.dp),
                ) {
                    Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("ROUTE", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, letterSpacing = 1.0.sp)
                }

                if (distM <= 3_500.0 && activeFavoriteSlot == null) {
                    Box(
                        modifier = Modifier
                            .weight(0.85f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onWalk()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = "Walk here", tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WALK", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.KawasakiBright)
                        }
                    }
                }

                if (activeFavoriteSlot == MapFavoriteSlot.HOME || activeFavoriteSlot == MapFavoriteSlot.WORK) {
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.CarbonSurface)
                            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onChangeFavoriteSlot?.invoke()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Change location",
                                tint = if (activeFavoriteSlot == MapFavoriteSlot.HOME) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Change", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.CarbonSurface)
                            .border(1.dp, KawahariPalette.Redline.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemoveFavoriteSlot?.invoke()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = KawahariPalette.Redline, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.Redline)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(0.68f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.CarbonSurface)
                            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleStar()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Save favorite",
                                tint = if (isStarred) KawahariPalette.AmberAlert else KawahariPalette.TextPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(if (isStarred) "Saved" else "Star", fontFamily = KawahariFonts.Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.66f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.CarbonSurface)
                            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetHome()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Home, contentDescription = "Set Home", tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Home", fontFamily = KawahariFonts.Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.66f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.CarbonSurface)
                            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetWork()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Work, contentDescription = "Set Work", tint = KawahariPalette.RouteCyan, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Work", fontFamily = KawahariFonts.Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RouteCommandBottomSheet(
    routingState: PlanRoutingState,
    origin: GeoPoint? = null,
    bikeTelemetry: BikeTelemetry,
    bikeConnected: Boolean = false,
    addViaMode: Boolean,
    sheetCollapsed: Boolean,
    isCurrentStarred: Boolean,
    isCurrentSaved: Boolean,
    dlProgress: DownloadProgress,
    avoidMotorways: Boolean,
    avoidUnpaved: Boolean,
    avoidStairs: Boolean = false,
    walkPocketHaptics: Boolean = true,
    camerasEnabled: Boolean,
    onSwitchTravelMode: (TravelMode) -> Unit = {},
    onToggleCollapse: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleSaveRide: () -> Unit,
    onReverseRoute: () -> Unit = {},
    onClearRoute: () -> Unit,
    onCancelRouting: () -> Unit,
    onDownloadMissingRegion: (RegionSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onSelectProfile: (Int) -> Unit,
    onComputeProfileOnDemand: (RouteProfile) -> Unit,
    onToggleAvoidMotorways: () -> Unit,
    onToggleAvoidUnpaved: () -> Unit,
    onToggleAvoidStairs: () -> Unit = {},
    onToggleWalkHaptics: () -> Unit = {},
    onToggleCameras: () -> Unit,
    onStartRide: (RouteBenchmark) -> Unit,
    onSendToDash: (RouteBenchmark) -> Unit = onStartRide,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val chosen = routingState.chosen
    val isWalkMode = routingState.travelMode == TravelMode.WALK

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(KawahariPalette.GlassSurface)
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color(0xFF33475A), KawahariPalette.HairlineBorder)),
                RoundedCornerShape(22.dp),
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Sheet Header (tap to collapse/expand so rider can inspect zoomed map freely)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleCollapse()
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = routingState.selectedDestName.ifBlank { "Route" },
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = when {
                    chosen != null && routingState.routingStage != null -> {
                        val km = chosen.route.totalDistanceMeters / 1000.0
                        val mins = chosen.route.estimatedDurationSec / 60
                        val dur = if (mins >= 60) "${mins / 60}h${String.format(Locale.US, "%02d", mins % 60)}" else "${mins}m"
                        "${chosen.route.profile.label} • ${String.format(Locale.US, "%.0f km", km)} • $dur • updating…"
                    }
                    chosen != null -> {
                        val km = chosen.route.totalDistanceMeters / 1000.0
                        val mins = chosen.route.estimatedDurationSec / 60
                        val dur = if (mins >= 60) "${mins / 60}h${String.format(Locale.US, "%02d", mins % 60)}" else "${mins}m"
                        "${chosen.route.profile.label} • ${String.format(Locale.US, "%.0f km", km)} • $dur"
                    }
                    addViaMode -> "TAP MAP TO ADD VIA POINT"
                    routingState.routingStage != null -> routingState.routingStage
                    else -> "CALCULATING…"
                }
                Text(
                    text = meta,
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.KawasakiBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (routingState.selectedDestPoint != null && !sheetCollapsed) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleStar()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (isCurrentStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Favorite destination",
                            tint = if (isCurrentStarred) KawahariPalette.AmberAlert else KawahariPalette.TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                if (chosen != null && !sheetCollapsed) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onReverseRoute()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Reverse route",
                            tint = KawahariPalette.RouteCyan,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSaveRide()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (isCurrentSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Save ride",
                            tint = if (isCurrentSaved) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleCollapse()
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (sheetCollapsed) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (sheetCollapsed) "Expand sheet" else "Collapse sheet",
                        tint = KawahariPalette.TextSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                IconButton(
                    onClick = onClearRoute,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear route", tint = KawahariPalette.TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Collapsed compact Start CTA
        if (sheetCollapsed && chosen != null) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!isWalkMode && bikeConnected) onSendToDash(chosen) else onStartRide(chosen)
                },
                colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiBright, contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp),
            ) {
                Icon(
                    imageVector = if (isWalkMode) Icons.AutoMirrored.Rounded.DirectionsWalk else Icons.Rounded.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        isWalkMode -> "START WALKING"
                        bikeConnected -> "START ON DASH"
                        else -> "START NAVIGATION"
                    },
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                )
            }
        }

        // Expanded route sheet
        AnimatedVisibility(visible = !sheetCollapsed) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Sleek 2-mode Ride | Walk switcher (uses the exact same offline .rd5 region files!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KawahariPalette.VoidBlack)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TravelMode.entries.forEach { mode ->
                        val selected = routingState.travelMode == mode
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) Brush.verticalGradient(listOf(Color(0xFF138F46), KawahariPalette.KawasakiDeep))
                                    else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                                )
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) KawahariPalette.KawasakiBright.copy(alpha = 0.7f) else Color.Transparent,
                                    shape = RoundedCornerShape(9.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSwitchTravelMode(mode)
                                }
                                .padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (mode == TravelMode.RIDE) Icons.Rounded.TwoWheeler else Icons.AutoMirrored.Rounded.DirectionsWalk,
                                contentDescription = mode.label,
                                tint = if (selected) Color.White else KawahariPalette.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = mode.label.uppercase(),
                                fontFamily = KawahariFonts.Display,
                                fontSize = 11.sp,
                                letterSpacing = 0.9.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else KawahariPalette.TextSecondary,
                            )
                        }
                    }
                }

                // Smart short-distance Walk nudge when planning a < 900 m trip in Ride mode without a bike
                val destPt = routingState.selectedDestPoint
                val straightM = if (origin != null && destPt != null) origin.distanceMetersTo(destPt) else Double.MAX_VALUE
                if (!isWalkMode && !bikeConnected && straightM <= 900.0) {
                    val estWalkMin = ((straightM * 1.25 / 1.35) / 60.0).toInt().coerceAtLeast(1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwitchTravelMode(TravelMode.WALK)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Nearby (~$estWalkMin min on foot) — Switch to Walk",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = KawahariPalette.KawasakiBright,
                            )
                        }
                    }
                }

                if (routingState.busy || routingState.loadingProfiles.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LinearProgressIndicator(
                            color = KawahariPalette.KawasakiBright,
                            trackColor = KawahariPalette.ElevatedSlate,
                            modifier = Modifier.weight(1f).clip(CircleShape),
                        )
                        if (routingState.busy && chosen == null) {
                            Text(
                                text = "CANCEL",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = KawahariPalette.TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onCancelRouting)
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                routingState.errorMsg?.let { Text(it, color = KawahariPalette.Redline, fontSize = 12.sp) }

                routingState.missingRegionNudge?.let { missing ->
                    InlineRegionDownloadCard(
                        title = "Need ${missing.displayName} map to route",
                        idleSubtitle = "Download ~${missing.approxRoutingMb} MB — route computes automatically",
                        region = missing,
                        dlProgress = dlProgress,
                        showWarningIcon = true,
                        onDownload = { onDownloadMissingRegion(missing) },
                        onCancelDownload = onCancelDownload,
                        onDismiss = null,
                    )
                }

                if (chosen != null && chosen.route.geometry.size >= 4) {
                    RouteSparklineStrip(geometry = chosen.route.geometry)
                }

                // H2 SX SE 19.0 L Tank Reserve Preview Strip (Ride mode only, when bike linked or touring >= 25 km)
                if (!isWalkMode && chosen != null && (bikeConnected || chosen.route.totalDistanceMeters >= 25_000)) {
                    val fuelEst = bikeTelemetry.estimateArrivalFuel(chosen.route.totalDistanceMeters)
                    val fuelColor = if (fuelEst.needsFuelStop) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(KawahariPalette.VoidBlack.copy(alpha = 0.55f))
                            .border(1.dp, fuelColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalGasStation,
                            contentDescription = "Fuel reserve",
                            tint = fuelColor,
                            modifier = Modifier.size(14.dp),
                        )
                        val fuelText = if (fuelEst.needsFuelStop) {
                            if (fuelEst.remainingRangeKm < 0) {
                                "H2 SX 19 L tank: fuel stop needed (~${-fuelEst.remainingRangeKm} km beyond range)"
                            } else {
                                "H2 SX 19 L tank: arrives on reserve (~${String.format(Locale.US, "%.1f", fuelEst.remainingLiters)} L)"
                            }
                        } else {
                            "H2 SX 19 L tank: arrives with ~${String.format(Locale.US, "%.1f", fuelEst.remainingLiters)} L (${fuelEst.remainingRangeKm} km reserve)"
                        }
                        Text(
                            text = fuelText,
                            fontFamily = KawahariFonts.Mono,
                            fontSize = 10.sp,
                            color = fuelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Progressive profile comparison cards (Ride: Fastest/Curvy/Extra Curvy | Walk: Direct/Scenic)
                val visibleProfiles = if (isWalkMode) RouteProfile.WALK_PROFILES else RouteProfile.RIDE_PROFILES
                if (routingState.benchmarks.isNotEmpty() || routingState.loadingProfiles.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleProfiles.forEach { profile ->
                            val bmIndex = routingState.benchmarks.indexOfFirst { it.route.profile == profile }
                            val bm = routingState.benchmarks.getOrNull(bmIndex)
                            val active = bm != null && bmIndex == routingState.selectedIndex
                            val isComputing = routingState.loadingProfiles.contains(profile)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (active) Brush.verticalGradient(listOf(Color(0xFF148E45), KawahariPalette.KawasakiDeep))
                                        else Brush.verticalGradient(listOf(KawahariPalette.ElevatedSlate, KawahariPalette.CarbonSurface)),
                                    )
                                    .border(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable(enabled = !isComputing) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (bm != null) {
                                            onSelectProfile(bmIndex)
                                        } else {
                                            onComputeProfileOnDemand(profile)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = profile.label.uppercase(),
                                    fontFamily = KawahariFonts.Display,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = if (active) Color(0xFFD8FFCA) else KawahariPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                when {
                                    bm != null -> {
                                        val distMeters = bm.route.totalDistanceMeters
                                        val distLabel = when {
                                            distMeters < 1000 -> "$distMeters m"
                                            distMeters < 10_000 -> String.format(Locale.US, "%.1f km", distMeters / 1000.0)
                                            else -> String.format(Locale.US, "%.0f km", distMeters / 1000.0)
                                        }
                                        val mins = (bm.route.estimatedDurationSec / 60).coerceAtLeast(1)
                                        val dur = if (mins >= 60) "${mins / 60}h${String.format(Locale.US, "%02d", mins % 60)}" else "$mins min"
                                        val climbSuffix = if (isWalkMode) {
                                            val climb = estimateClimbMeters(bm.route.geometry)
                                            if (climb >= 8) " · +${climb}m" else ""
                                        } else ""
                                        Text(
                                            text = if (isWalkMode) dur else distLabel,
                                            style = TextStyle(
                                                fontFamily = KawahariFonts.Numeric,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 21.sp,
                                                fontFeatureSettings = "tnum",
                                                color = if (active) Color.White else KawahariPalette.TextPrimary,
                                            ),
                                        )
                                        Text(
                                            text = if (isWalkMode) "$distLabel$climbSuffix" else dur,
                                            style = TextStyle(
                                                fontFamily = KawahariFonts.Mono,
                                                fontSize = 10.sp,
                                                fontFeatureSettings = "tnum",
                                                color = if (active) Color(0xFFE7FFE0) else KawahariPalette.TextMuted,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    isComputing -> {
                                        Text(
                                            text = "…",
                                            fontFamily = KawahariFonts.Numeric,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 21.sp,
                                            color = KawahariPalette.KawasakiBright,
                                        )
                                        Text(
                                            text = "Calculating",
                                            fontFamily = KawahariFonts.Mono,
                                            fontSize = 9.sp,
                                            color = KawahariPalette.TextSecondary,
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "TAP",
                                            fontFamily = KawahariFonts.Display,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = KawahariPalette.TextSecondary,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                        Text(
                                            text = "On demand",
                                            fontFamily = KawahariFonts.Mono,
                                            fontSize = 9.sp,
                                            color = KawahariPalette.TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isWalkMode) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactTogglePill("No Stairs", avoidStairs, Modifier.weight(1f), onToggleAvoidStairs)
                        CompactTogglePill("Pocket Haptics", walkPocketHaptics, Modifier.weight(1f), onToggleWalkHaptics)
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactTogglePill("No Hwy", avoidMotorways, Modifier.weight(1f), onToggleAvoidMotorways)
                        CompactTogglePill("No Dirt", avoidUnpaved, Modifier.weight(1f), onToggleAvoidUnpaved)
                        CompactTogglePill("Speed Cams", camerasEnabled, Modifier.weight(1f), onToggleCameras)
                    }
                }

                if (isWalkMode) {
                    Button(
                        enabled = chosen != null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            chosen?.let(onStartRide)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KawahariPalette.KawasakiBright,
                            contentColor = Color.Black,
                            disabledContainerColor = KawahariPalette.ElevatedSlate,
                            disabledContentColor = KawahariPalette.TextMuted,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (chosen == null && routingState.busy) "FINDING FOOTPATHS…" else "START WALKING",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 1.2.sp,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            enabled = chosen != null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                chosen?.let { bm ->
                                    if (bikeConnected) onSendToDash(bm) else onStartRide(bm)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KawahariPalette.KawasakiBright,
                                contentColor = Color.Black,
                                disabledContainerColor = KawahariPalette.ElevatedSlate,
                                disabledContentColor = KawahariPalette.TextMuted,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.65f).height(46.dp),
                        ) {
                            Icon(
                                imageVector = if (bikeConnected) Icons.Rounded.Speed else Icons.Rounded.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = when {
                                    chosen == null && routingState.busy -> "CALCULATING…"
                                    bikeConnected -> "START ON DASH"
                                    else -> "START NAVIGATION"
                                },
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 1.1.sp,
                                maxLines = 1,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(0.72f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(KawahariPalette.CarbonSurface)
                                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp))
                                .clickable(enabled = chosen != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    chosen?.let { bm ->
                                        if (bikeConnected) onStartRide(bm) else onSendToDash(bm)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (bikeConnected) Icons.Rounded.Smartphone else Icons.Rounded.Speed,
                                    contentDescription = if (bikeConnected) "Phone navigation" else "Send to H2 SX dash",
                                    tint = if (chosen != null) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (bikeConnected) "PHONE" else "DASH",
                                    fontFamily = KawahariFonts.Display,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.8.sp,
                                    color = if (chosen != null) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun estimateClimbMeters(geometry: List<GeoPoint>): Int {
    var climb = 0.0
    for (i in 1 until geometry.size) {
        val a = geometry[i - 1].elevationM
        val b = geometry[i].elevationM
        if (a != null && b != null && b > a) {
            val d = (b - a).toDouble()
            if (d in 0.5..40.0) climb += d
        }
    }
    return climb.toInt()
}

@Composable
internal fun ActiveRideBottomHudCard(
    nav: NavState,
    bikeConnected: Boolean = false,
    onOpenLiveRide: () -> Unit,
    onOpenCockpit: () -> Unit,
    onParkAndWalkFinal: (() -> Unit)? = null,
    onEndRide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val route = nav.activeRoute ?: return
    val isWalking = route.profile.isWalking
    val remMeters = if (nav.remainingDistanceMeters > 0) nav.remainingDistanceMeters else route.totalDistanceMeters
    val remKmText = if (remMeters >= 1000) {
        String.format(Locale.US, "%.1f km", remMeters / 1000.0)
    } else {
        "$remMeters m"
    }
    val nowMs = System.currentTimeMillis()
    val etaMs = nav.etaEpochMs ?: (nowMs + route.estimatedDurationSec * 1000L)
    val etaText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(etaMs))
    val remMin = ((etaMs - nowMs) / 60_000L).coerceAtLeast(1L)
    val timeLeftText = if (remMin >= 60L) {
        "${remMin / 60L}h ${String.format(Locale.US, "%02d", remMin % 60L)}m"
    } else {
        "${remMin} min"
    }
    val maneuver = nav.currentManeuver
    val nextHint = when {
        nav.isRerouting -> "Recalculating route…"
        maneuver != null -> {
            val d = if (maneuver.distanceMeters >= 1000) {
                String.format(Locale.US, "%.1f km", maneuver.distanceMeters / 1000.0)
            } else {
                "${maneuver.distanceMeters} m"
            }
            "In $d • ${maneuver.streetName}"
        }
        else -> "${route.profile.label} • Active route"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(KawahariPalette.GlassSurface)
            .border(1.2.dp, KawahariPalette.RouteCyan.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route.title.ifBlank { "Active Ride" },
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = nextHint,
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 11.sp,
                    color = KawahariPalette.RouteCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(KawahariPalette.Redline.copy(alpha = 0.16f))
                    .border(1.dp, KawahariPalette.Redline.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEndRide()
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "END",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    color = KawahariPalette.Redline,
                )
            }
        }

        // Core ride telemetry pills: ETA | TIME LEFT | DISTANCE
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RideKpiPill(label = "ETA", value = etaText, accent = KawahariPalette.KawasakiBright, modifier = Modifier.weight(1f))
            RideKpiPill(label = "TIME LEFT", value = timeLeftText, accent = KawahariPalette.TextPrimary, modifier = Modifier.weight(1f))
            RideKpiPill(label = "DISTANCE", value = remKmText, accent = KawahariPalette.RouteCyan, modifier = Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenLiveRide()
                },
                colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiBright, contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.4f).height(42.dp),
            ) {
                Icon(
                    imageVector = if (isWalking) Icons.AutoMirrored.Rounded.DirectionsWalk else Icons.Rounded.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isWalking) "CONTINUE WALKING" else "NAVIGATE",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                )
            }
            if (!isWalking) {
                if (onParkAndWalkFinal != null) {
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onParkAndWalkFinal()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LocalParking, contentDescription = "Park & Walk", tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "PARK & WALK",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp,
                                color = KawahariPalette.KawasakiBright,
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(0.85f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (bikeConnected) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                            .border(
                                1.dp,
                                if (bikeConnected) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenCockpit()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (bikeConnected) "H2 SX DASH" else "COCKPIT",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                            color = if (bikeConnected) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RideKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(KawahariPalette.VoidBlack.copy(alpha = 0.65f))
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = KawahariPalette.TextMuted,
        )
        Text(
            text = value,
            style = TextStyle(
                fontFamily = KawahariFonts.Numeric,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                fontFeatureSettings = "tnum",
                color = accent,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun InlineRegionDownloadCard(
    title: String,
    idleSubtitle: String,
    region: RegionSpec,
    dlProgress: DownloadProgress,
    showWarningIcon: Boolean,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val isDownloadingThis = dlProgress.active && (dlProgress.activeRegionId == null || dlProgress.activeRegionId == region.id)
    val animatedFraction by animateFloatAsState(
        targetValue = if (isDownloadingThis) dlProgress.overallFraction else 0f,
        label = "dl-progress",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (showWarningIcon) KawahariPalette.KawasakiTint else KawahariPalette.GlassSurface)
            .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showWarningIcon) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = KawahariPalette.AmberAlert,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isDownloadingThis) "Downloading ${region.displayName}…" else title,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = when {
                    isDownloadingThis -> "${dlProgress.label} • ${dlProgress.sizeSummary}"
                    dlProgress.error != null && dlProgress.activeRegionId == null -> "Failed: ${dlProgress.error}"
                    else -> idleSubtitle
                }
                Text(
                    text = sub,
                    fontFamily = if (isDownloadingThis) KawahariFonts.Mono else KawahariFonts.Display,
                    fontSize = 10.sp,
                    color = if (!isDownloadingThis && dlProgress.error != null) KawahariPalette.Redline else KawahariPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isDownloadingThis) {
                Text(
                    text = if (dlProgress.totalBytes > 0L) "${dlProgress.percentInt}%" else "…",
                    fontFamily = KawahariFonts.Mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = KawahariPalette.KawasakiBright,
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCancelDownload()
                    },
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel download", tint = KawahariPalette.TextSecondary, modifier = Modifier.size(16.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.KawasakiBright)
                        .clickable(enabled = !dlProgress.active) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDownload()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (dlProgress.error != null) "RETRY" else "GET",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color.Black,
                        )
                    }
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = KawahariPalette.TextMuted, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        if (isDownloadingThis) {
            if (dlProgress.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { animatedFraction },
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.ElevatedSlate,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.ElevatedSlate,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                )
            }
        }
    }
}

@Composable
internal fun CompactTogglePill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) KawahariPalette.KawasakiTint else KawahariPalette.VoidBlack)
            .border(
                1.dp,
                if (active) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                RoundedCornerShape(10.dp),
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
        )
    }
}
