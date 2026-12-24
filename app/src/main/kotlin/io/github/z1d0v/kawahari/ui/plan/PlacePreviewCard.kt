package io.github.z1d0v.kawahari.ui.plan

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.map.MapFavoriteSlot
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette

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
    val distText = "${NavFormatters.formatPreciseDistanceMeters(distM.toInt())} away"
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
