package io.github.z1d0v.kawahari.ui.plan

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.TravelMode
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.common.RouteSparklineStrip
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import java.util.Locale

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
    val activeColors = KawahariPalette.current
    val chosen = routingState.chosen
    val isWalkMode = routingState.travelMode == TravelMode.WALK

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(KawahariPalette.GlassSurface)
            .border(1.dp, Brush.verticalGradient(listOf(activeColors.cardBorderTop, KawahariPalette.HairlineBorder)), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Sheet Header (tap to collapse/expand so rider can inspect zoomed map freely)
        Row(
            modifier = Modifier.fillMaxWidth().clickable {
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
                    chosen != null -> {
                        val km = chosen.route.totalDistanceMeters / 1000.0
                        val mins = chosen.route.estimatedDurationSec / 60
                        val dur = if (mins >= 60) "${mins / 60}h${String.format(Locale.US, "%02d", mins % 60)}" else "${mins}m"
                        val suffix = if (routingState.routingStage != null) " • updating…" else ""
                        "${chosen.route.profile.label} • ${String.format(Locale.US, "%.0f km", km)} • $dur$suffix"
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
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Reverse route", tint = KawahariPalette.RouteCyan, modifier = Modifier.size(19.dp))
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
                IconButton(onClick = onClearRoute, modifier = Modifier.size(32.dp)) {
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
                shape = RoundedCornerShape(10.dp),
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
                // Machined 2-mode Ride | Walk detent selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TravelMode.entries.forEach { mode ->
                        val selected = routingState.travelMode == mode
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (selected) KawahariPalette.ElevatedSlate else Color.Transparent)
                                .drawWithContent {
                                    drawContent()
                                    if (selected) {
                                        val barH = 2.dp.toPx()
                                        drawRect(
                                            color = activeColors.kawasakiBright,
                                            topLeft = Offset(0f, size.height - barH),
                                            size = Size(size.width, barH),
                                        )
                                    }
                                }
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
                                tint = if (selected) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = mode.label.uppercase(),
                                fontFamily = KawahariFonts.Display,
                                fontSize = 11.sp,
                                letterSpacing = 0.9.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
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
                            modifier = Modifier.weight(1f).height(2.dp),
                        )
                        if (routingState.busy && chosen == null) {
                            Text(
                                text = "CANCEL",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = KawahariPalette.TextSecondary,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onCancelRouting).padding(horizontal = 6.dp, vertical = 3.dp),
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
                        Icon(Icons.Rounded.LocalGasStation, contentDescription = "Fuel reserve", tint = fuelColor, modifier = Modifier.size(14.dp))
                        val fuelText = if (fuelEst.needsFuelStop) {
                            if (fuelEst.remainingRangeKm < 0) {
                                "H2 SX 19 L tank: fuel stop needed (~${-fuelEst.remainingRangeKm} km beyond range)"
                            } else {
                                "H2 SX 19 L tank: arrives on reserve (~${String.format(Locale.US, "%.1f", fuelEst.remainingLiters)} L)"
                            }
                        } else {
                            "H2 SX 19 L tank: arrives with ~${String.format(Locale.US, "%.1f", fuelEst.remainingLiters)} L (${fuelEst.remainingRangeKm} km reserve)"
                        }
                        Text(text = fuelText, fontFamily = KawahariFonts.Mono, fontSize = 10.sp, color = fuelColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) KawahariPalette.ElevatedSlate else KawahariPalette.VoidBlack)
                                    .drawWithContent {
                                        drawContent()
                                        if (active) {
                                            drawRect(
                                                color = activeColors.kawasakiBright,
                                                topLeft = Offset.Zero,
                                                size = Size(size.width, 2.dp.toPx()),
                                            )
                                        }
                                    }
                                    .border(
                                        width = 1.dp,
                                        color = if (active) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .clickable(enabled = !isComputing) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (bm != null) onSelectProfile(bmIndex) else onComputeProfileOnDemand(profile)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = profile.label.uppercase(),
                                    fontFamily = KawahariFonts.Display,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                when {
                                    bm != null -> {
                                        val distLabel = NavFormatters.formatDistanceMeters(bm.route.totalDistanceMeters)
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
                                                color = KawahariPalette.TextPrimary,
                                            ),
                                        )
                                        Text(
                                            text = if (isWalkMode) "$distLabel$climbSuffix" else dur,
                                            style = TextStyle(
                                                fontFamily = KawahariFonts.Mono,
                                                fontSize = 10.sp,
                                                fontFeatureSettings = "tnum",
                                                color = if (active) KawahariPalette.TextSecondary else KawahariPalette.TextMuted,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    isComputing -> {
                                        Text("…", fontFamily = KawahariFonts.Numeric, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = KawahariPalette.KawasakiBright)
                                        Text("Calculating", fontFamily = KawahariFonts.Mono, fontSize = 9.sp, color = KawahariPalette.TextSecondary)
                                    }
                                    else -> {
                                        Text("TAP", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = KawahariPalette.TextSecondary, modifier = Modifier.padding(top = 4.dp))
                                        Text("On demand", fontFamily = KawahariFonts.Mono, fontSize = 9.sp, color = KawahariPalette.TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }

                // Flush hairline-divided route option switches (zero floating toggle pills)
                val switchItems = if (isWalkMode) {
                    listOf(
                        Triple("No Stairs", avoidStairs, onToggleAvoidStairs),
                        Triple("Pocket Haptics", walkPocketHaptics, onToggleWalkHaptics),
                    )
                } else {
                    listOf(
                        Triple("No Hwy", avoidMotorways, onToggleAvoidMotorways),
                        Triple("No Dirt", avoidUnpaved, onToggleAvoidUnpaved),
                        Triple("Speed Cams", camerasEnabled, onToggleCameras),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    switchItems.forEachIndexed { idx, (label, active, onClick) ->
                        if (idx > 0) {
                            Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (active) KawahariPalette.KawasakiTint else Color.Transparent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClick()
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted.copy(alpha = 0.45f)),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = label,
                                fontFamily = KawahariFonts.Display,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                                maxLines = 1,
                            )
                        }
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
                        shape = RoundedCornerShape(10.dp),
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
                                chosen?.let { bm -> if (bikeConnected) onSendToDash(bm) else onStartRide(bm) }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KawahariPalette.KawasakiBright,
                                contentColor = Color.Black,
                                disabledContainerColor = KawahariPalette.ElevatedSlate,
                                disabledContentColor = KawahariPalette.TextMuted,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1.65f).height(46.dp),
                        ) {
                            Icon(if (bikeConnected) Icons.Rounded.Speed else Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(KawahariPalette.CarbonSurface)
                                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable(enabled = chosen != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    chosen?.let { bm -> if (bikeConnected) onStartRide(bm) else onSendToDash(bm) }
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
