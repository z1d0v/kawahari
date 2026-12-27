package io.github.z1d0v.kawahari.ui.plan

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import java.util.Locale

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
    val remKmText = NavFormatters.formatPreciseDistanceMeters(remMeters)
    val nowMs = System.currentTimeMillis()
    val etaMs = nav.etaEpochMs ?: (nowMs + route.estimatedDurationSec * 1000L)
    val etaText = NavFormatters.formatEtaClock(etaMs)
    val remMin = ((etaMs - nowMs) / 60_000L).coerceAtLeast(1L)
    val timeLeftText = if (remMin >= 60L) {
        "${remMin / 60L}h ${String.format(Locale.US, "%02d", remMin % 60L)}m"
    } else {
        "$remMin min"
    }
    val maneuver = nav.currentManeuver
    val nextHint = when {
        nav.isRerouting -> "Recalculating route…"
        maneuver != null -> {
            val d = NavFormatters.formatPreciseDistanceMeters(maneuver.distanceMeters)
            "In $d • ${maneuver.streetName}"
        }
        else -> "${route.profile.label} • Active route"
    }

    val activeColors = KawahariPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(KawahariPalette.GlassSurface)
            .drawWithContent {
                drawContent()
                drawRect(
                    color = activeColors.kawasakiBright,
                    topLeft = Offset.Zero,
                    size = Size(size.width, 2.dp.toPx()),
                )
            }
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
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
                    .clip(RoundedCornerShape(6.dp))
                    .background(KawahariPalette.Redline.copy(alpha = 0.14f))
                    .border(1.dp, KawahariPalette.Redline.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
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

        // Unified 3-column H2 SX TFT telemetry bar: ETA | TIME LEFT | DISTANCE
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(KawahariPalette.VoidBlack.copy(alpha = 0.72f))
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RideKpiCell(label = "ETA", value = etaText, accent = KawahariPalette.KawasakiBright, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(26.dp).background(KawahariPalette.HairlineBorder))
            RideKpiCell(label = "TIME LEFT", value = timeLeftText, accent = KawahariPalette.TextPrimary, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(26.dp).background(KawahariPalette.HairlineBorder))
            RideKpiCell(label = "DISTANCE", value = remKmText, accent = KawahariPalette.RouteCyan, modifier = Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenLiveRide()
                },
                colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiBright, contentColor = Color.Black),
                shape = RoundedCornerShape(10.dp),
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
                            .clip(RoundedCornerShape(10.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(10.dp))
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
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (bikeConnected) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                            .border(
                                1.dp,
                                if (bikeConnected) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                                RoundedCornerShape(10.dp),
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
private fun RideKpiCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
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
