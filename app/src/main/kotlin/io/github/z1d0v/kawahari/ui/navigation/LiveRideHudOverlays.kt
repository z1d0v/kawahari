package io.github.z1d0v.kawahari.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.CurveDirection
import io.github.z1d0v.kawahari.core.model.CurveSeverity
import io.github.z1d0v.kawahari.core.model.CurveWarning
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.service.AudioOutputMode
import io.github.z1d0v.kawahari.service.AudioRouteStatus
import io.github.z1d0v.kawahari.ui.common.AudioOutputQuickCard
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.SectionLabel

/**
 * Secondary Top Alert Row: Live H2 SX Mirror Pill + Speed Camera Alert + Rally Curve Pace-Note.
 */
@Composable
internal fun LiveRideAlertBadgesRow(
    bikeConnected: Boolean,
    alert: ActiveAlert?,
    curve: CurveWarning?,
    onOpenCockpit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (bikeConnected) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.KawasakiTint)
                    .border(1.2.dp, KawahariPalette.KawasakiBright, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenCockpit)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(KawahariPalette.KawasakiBright),
                )
                Text(
                    text = "H2 SX LIVE",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = KawahariPalette.KawasakiBright,
                )
            }
        }
        if (alert != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(2.dp, KawahariPalette.AmberAlert, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = KawahariPalette.AmberAlert, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = buildString {
                        append("CAM ${NavFormatters.formatPreciseDistanceMeters(alert.distanceMeters)}")
                        alert.enforcedLimitKmh?.let { append(" • $it") }
                    },
                    style = TextStyle(
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                        color = KawahariPalette.TextPrimary,
                    ),
                )
            }
        }
        if (curve != null) {
            val isHairpin = curve.severity == CurveSeverity.HAIRPIN
            val accent = if (isHairpin) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright
            val dir = if (curve.direction == CurveDirection.RIGHT) "R" else "L"
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(2.dp, accent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${if (isHairpin) "HAIRPIN" else "SHARP"} $dir • ${NavFormatters.formatPreciseDistanceMeters(curve.distanceMeters)}",
                    style = TextStyle(
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                        color = accent,
                    ),
                )
            }
        }
    }
}

/**
 * Bottom Telemetry Deck: Handoff status banner, last-mile Park-Bike-and-Walk chip,
 * and glove-safe Speed/ETA/Walk-Left strip with circular quick-action buttons.
 */
@Composable
internal fun LiveRideBottomTelemetryDeck(
    isWalking: Boolean,
    hasActiveRoute: Boolean,
    followingRider: Boolean,
    overviewMode: Boolean,
    compassFollow: Boolean,
    voiceMuted: Boolean,
    showNavMenu: Boolean,
    speedKmh: Int,
    remMeters: Int,
    etaText: String,
    remDistText: String,
    timeLeftText: String?,
    walkClimbM: Int,
    handoffBannerMsg: String?,
    lastMileWalkMeters: Int?,
    onParkAndWalkFinal: () -> Unit,
    onRecenter: () -> Unit,
    onRouteOverview: () -> Unit,
    onToggleCompassFollow: () -> Unit,
    onDetour2Km: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onToggleNavMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedVisibility(visible = handoffBannerMsg != null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(KawahariPalette.KawasakiTint)
                    .border(1.dp, KawahariPalette.KawasakiBright, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = handoffBannerMsg.orEmpty(),
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = KawahariPalette.KawasakiBright,
                )
            }
        }

        // Seamless "Park Bike & Walk Final Stretch" chip when stopped 40..950 m from a Ride destination
        if (lastMileWalkMeters != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(KawahariPalette.KawasakiTint)
                    .border(1.2.dp, KawahariPalette.KawasakiBright, RoundedCornerShape(16.dp))
                    .clickable(onClick = onParkAndWalkFinal)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Park bike & walk final $lastMileWalkMeters m ›",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
                Icon(Icons.Rounded.LocalParking, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(16.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(KawahariPalette.GlassSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isWalking) {
                // Calm Pedestrian HUD: Hero Walk Time Left + Arrival ETA + Distance & Climb (no useless KM/H)
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column {
                        Text(
                            text = timeLeftText ?: "—",
                            style = TextStyle(
                                fontFamily = KawahariFonts.Numeric,
                                fontWeight = FontWeight.Bold,
                                fontSize = 34.sp,
                                fontFeatureSettings = "tnum",
                                color = KawahariPalette.KawasakiBright,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = "WALK LEFT",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp,
                            color = KawahariPalette.TextSecondary,
                        )
                    }
                    if (remMeters > 0) {
                        Column(modifier = Modifier.padding(bottom = 2.dp)) {
                            Text(
                                text = etaText,
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Numeric,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    fontFeatureSettings = "tnum",
                                    color = KawahariPalette.TextPrimary,
                                ),
                                maxLines = 1,
                            )
                            val climbTxt = if (walkClimbM >= 8) " · +${walkClimbM}m" else ""
                            Text(
                                text = "$remDistText$climbTxt",
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Mono,
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum",
                                    color = KawahariPalette.TextSecondary,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = speedKmh.toString(),
                            style = TextStyle(
                                fontFamily = KawahariFonts.Numeric,
                                fontWeight = FontWeight.Bold,
                                fontSize = 40.sp,
                                fontFeatureSettings = "tnum",
                                color = KawahariPalette.TextPrimary,
                            ),
                        )
                        Text(
                            text = "KM/H",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            color = KawahariPalette.TextSecondary,
                        )
                    }
                    if (remMeters > 0) {
                        Column(modifier = Modifier.padding(bottom = 2.dp)) {
                            Text(
                                text = etaText,
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Numeric,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    fontFeatureSettings = "tnum",
                                    color = KawahariPalette.KawasakiBright,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = listOfNotNull(timeLeftText, remDistText).joinToString(" · "),
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Mono,
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum",
                                    color = KawahariPalette.TextSecondary,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!followingRider || overviewMode) {
                    LiveRideActionCircle(
                        icon = Icons.Rounded.MyLocation,
                        tint = KawahariPalette.RouteCyan,
                        highlighted = true,
                        desc = "Recenter",
                        onClick = onRecenter,
                    )
                } else if (hasActiveRoute) {
                    LiveRideActionCircle(
                        icon = Icons.Rounded.Map,
                        tint = KawahariPalette.TextPrimary,
                        desc = "Route overview",
                        onClick = onRouteOverview,
                    )
                }
                if (isWalking) {
                    LiveRideActionCircle(
                        icon = Icons.Rounded.Explore,
                        tint = if (compassFollow) KawahariPalette.RouteCyan else KawahariPalette.TextSecondary,
                        highlighted = compassFollow,
                        desc = if (compassFollow) "Compass-up active (tap for North-up)" else "North-up (tap for Compass-up)",
                        onClick = onToggleCompassFollow,
                    )
                } else if (hasActiveRoute) {
                    LiveRideActionCircle(
                        icon = Icons.AutoMirrored.Rounded.AltRoute,
                        tint = KawahariPalette.TextPrimary,
                        desc = "Detour 2 km",
                        onClick = onDetour2Km,
                    )
                }
                LiveRideActionCircle(
                    icon = if (voiceMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    tint = if (voiceMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                    desc = "Mute voice",
                    onClick = onToggleVoiceMute,
                )
                LiveRideActionCircle(
                    icon = Icons.Rounded.MoreVert,
                    tint = if (showNavMenu) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                    highlighted = showNavMenu,
                    desc = "Navigation menu, settings & bike link",
                    onClick = onToggleNavMenu,
                )
            }
        }
    }
}

/**
 * Slide-up Navigation Quick Sheet (Settings, Audio, H2 SX Cockpit, Browse Map, Park Bike, End Navigation).
 */
@Composable
internal fun BoxScope.LiveNavQuickSheet(
    visible: Boolean,
    isWalking: Boolean,
    hasActiveRoute: Boolean,
    activeRouteTitle: String?,
    linkStatus: LinkStatus,
    audioStatus: AudioRouteStatus,
    onDismiss: () -> Unit,
    onSelectAudioMode: (AudioOutputMode) -> Unit,
    onTestVoice: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCockpit: () -> Unit,
    onBrowseMap: () -> Unit,
    onParkBikeHere: () -> Unit,
    onEndNavigation: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss,
                ),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        val bikeBadgeLabel = when (linkStatus) {
            LinkStatus.CONNECTED -> "H2 SX LIVE"
            LinkStatus.LISTENING_BT, LinkStatus.JOINING_WIFI_DIRECT, LinkStatus.CONNECTING_TCP -> "HANDSHAKING"
            LinkStatus.DISCONNECTED -> "STANDBY"
        }
        val bikeBadgeColor = when (linkStatus) {
            LinkStatus.CONNECTED -> KawahariPalette.KawasakiBright
            LinkStatus.LISTENING_BT, LinkStatus.JOINING_WIFI_DIRECT, LinkStatus.CONNECTING_TCP -> KawahariPalette.AmberAlert
            LinkStatus.DISCONNECTED -> KawahariPalette.TextMuted
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(KawahariPalette.CarbonSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel(if (isWalking) "Walking Navigation" else "Live Navigation")
                    Text(
                        text = activeRouteTitle ?: "Free Drive",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = KawahariPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close menu", tint = KawahariPalette.TextSecondary)
                }
            }

            // Inline Audio Output switcher (Auto / Helmet BT / Speaker / Muted)
            AudioOutputQuickCard(
                status = audioStatus,
                onSelectMode = onSelectAudioMode,
                onTestVoice = onTestVoice,
            )

            // Structured navigation actions (all keep guidance running live except End Navigation)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.VoidBlack.copy(alpha = 0.55f))
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp)),
            ) {
                LiveNavMenuRow(
                    icon = Icons.Rounded.Settings,
                    tint = KawahariPalette.TextPrimary,
                    title = "Settings & Offline Maps",
                    subtitle = "Theme, audio, regions — returns here on Back",
                    onClick = onOpenSettings,
                )
                HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                LiveNavMenuRow(
                    icon = Icons.Rounded.Speed,
                    tint = bikeBadgeColor,
                    title = "H2 SX Cockpit & Bike Link",
                    subtitle = if (linkStatus == LinkStatus.CONNECTED) {
                        "Streaming this route to 864×320 TFT"
                    } else {
                        "Connect bike or view 864×320 dash mirror"
                    },
                    badgeText = bikeBadgeLabel,
                    badgeColor = bikeBadgeColor,
                    onClick = onOpenCockpit,
                )
                HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                LiveNavMenuRow(
                    icon = Icons.Rounded.Search,
                    tint = KawahariPalette.RouteCyan,
                    title = "Browse Map & Search",
                    subtitle = "Minimize live view — voice & route stay active",
                    onClick = onBrowseMap,
                )
                if (!isWalking) {
                    HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                    LiveNavMenuRow(
                        icon = Icons.Rounded.LocalParking,
                        tint = KawahariPalette.KawasakiBright,
                        title = "Drop Parked Bike Pin Here",
                        subtitle = "Save spot for 1-tap walking return later",
                        onClick = onParkBikeHere,
                    )
                }
            }

            // Clearly separated End / Exit action so minimizing vs stopping is never ambiguous
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.Redline.copy(alpha = 0.16f))
                    .border(1.dp, KawahariPalette.Redline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onEndNavigation),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, tint = KawahariPalette.Redline, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (hasActiveRoute) "END NAVIGATION" else "EXIT LIVE VIEW",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 1.0.sp,
                    color = KawahariPalette.Redline,
                )
            }
        }
    }
}

@Composable
internal fun LiveNavMenuRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color = KawahariPalette.KawasakiBright,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = KawahariPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = KawahariPalette.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.14f))
                    .border(1.dp, badgeColor.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = badgeText,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    letterSpacing = 0.7.sp,
                    color = badgeColor,
                )
            }
        }
    }
}

@Composable
internal fun LiveRideActionCircle(
    icon: ImageVector,
    tint: Color,
    desc: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (highlighted) KawahariPalette.KawasakiTint else KawahariPalette.ElevatedSlate)
            .border(
                1.dp,
                if (highlighted) tint.copy(alpha = 0.7f) else KawahariPalette.HairlineBorder,
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(22.dp))
    }
}
