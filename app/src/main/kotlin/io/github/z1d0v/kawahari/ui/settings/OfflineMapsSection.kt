package io.github.z1d0v.kawahari.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.StatusPill
import java.util.Locale

@Composable
internal fun ColumnScope.OfflineMapsSection(
    statuses: List<RegionCoverageStatus>,
    initialSelectedRegionId: String?,
    hasFineLoc: Boolean,
    gpsProvider: String,
    liveLocation: GeoPoint?,
    progress: DownloadProgress,
    usedBytes: Long,
    freeBytes: Long,
    onRequestPermissions: () -> Unit,
    onDownloadRegion: (RegionSpec, String) -> Unit,
    onDeleteRegion: (RegionCoverageStatus) -> Unit,
    onSyncFullPackFromManifest: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val detectedRegion = remember(liveLocation) {
        liveLocation?.let { RegionCatalog.detectRegion(it) }
    }
    var selectedRegionId by remember(initialSelectedRegionId) {
        mutableStateOf(initialSelectedRegionId)
    }
    var showPackServerDrawer by remember { mutableStateOf(false) }
    var customServerUrl by remember { mutableStateOf("") }

    val installedCount = statuses.count { it.isInstalled }
    val detectedStatus = detectedRegion?.let { det -> statuses.firstOrNull { it.region.id == det.id } }

    // 5. Offline Maps Section (grouped cleanly at bottom, above Offline Storage)
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "Offline Maps",
                fontFamily = KawahariFonts.Display,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = KawahariPalette.TextPrimary,
            )
            Text(
                text = "$installedCount of ${statuses.size} European riding regions ready",
                fontSize = 11.sp,
                color = KawahariPalette.TextSecondary,
            )
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (showPackServerDrawer) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                .border(
                    1.dp,
                    if (showPackServerDrawer) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                    CircleShape,
                )
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showPackServerDrawer = !showPackServerDrawer
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "LAN pack server",
                tint = if (showPackServerDrawer) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "PACK SERVER",
                fontFamily = KawahariFonts.Display,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (showPackServerDrawer) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
            )
        }
    }

    AnimatedVisibility(visible = showPackServerDrawer) {
        MachinedCard {
            SectionLabel("Custom LAN Pack Server (Full PMTiles + Search + Cameras)")
            Text(
                "Run build_pack.py --serve on your PC to sync full offline map tiles, offline FTS search, and speed cameras over Wi-Fi.",
                fontSize = 11.sp,
                color = KawahariPalette.TextSecondary,
            )
            OutlinedTextField(
                value = customServerUrl,
                onValueChange = { customServerUrl = it },
                placeholder = {
                    Text("http://192.168.1.50:8088/manifest.json", color = KawahariPalette.TextMuted, fontSize = 12.sp)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KawahariPalette.KawasakiGreen,
                    unfocusedBorderColor = KawahariPalette.HairlineBorder,
                    focusedTextColor = KawahariPalette.TextPrimary,
                    unfocusedTextColor = KawahariPalette.TextPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = !progress.active && customServerUrl.trim().startsWith("http"),
                onClick = {
                    val url = customServerUrl.trim()
                    val manifest = if (url.endsWith(".json")) url else "${url.trimEnd('/')}/manifest.json"
                    onSyncFullPackFromManifest(manifest)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Sync Full Pack From Server", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
            }
        }
    }

    AnimatedVisibility(visible = progress.active || progress.error != null) {
        DownloadBanner(progress = progress)
    }

    // "You Are Here" GPS Auto-Detected Region Card
    YouAreHereHeroCard(
        hasLocationPermission = hasFineLoc,
        gpsProvider = gpsProvider,
        liveLocationLat = liveLocation?.lat,
        liveLocationLon = liveLocation?.lon,
        detectedStatus = detectedStatus,
        downloading = progress.active,
        isThisDownloading = progress.active && progress.activeRegionId == detectedStatus?.region?.id,
        progress = progress,
        onRequestPermissions = onRequestPermissions,
        onDownload = { detectedStatus?.let { onDownloadRegion(it.region, customServerUrl) } },
        onDelete = { detectedStatus?.let { onDeleteRegion(it) } },
    )

    // All European Riding Regions
    MachinedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("European Riding Regions")
            Text(
                text = "SEAMLESS CROSS-BORDER",
                fontFamily = KawahariFonts.Display,
                fontSize = 9.sp,
                letterSpacing = 1.0.sp,
                color = KawahariPalette.TextMuted,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            statuses.forEach { status ->
                RegionListRow(
                    status = status,
                    isHere = status.region.id == detectedRegion?.id,
                    isSelected = status.region.id == selectedRegionId,
                    downloading = progress.active,
                    isThisDownloading = progress.active && progress.activeRegionId == status.region.id,
                    progress = progress,
                    onSelect = { selectedRegionId = status.region.id },
                    onDownload = { onDownloadRegion(status.region, customServerUrl) },
                    onDelete = { onDeleteRegion(status) },
                )
            }
        }
    }

    // 6. Offline Storage (below Offline Maps)
    StorageMeterCard(usedBytes = usedBytes, freeBytes = freeBytes)
}

@Composable
internal fun YouAreHereHeroCard(
    hasLocationPermission: Boolean,
    gpsProvider: String,
    liveLocationLat: Double?,
    liveLocationLon: Double?,
    detectedStatus: RegionCoverageStatus?,
    downloading: Boolean,
    isThisDownloading: Boolean,
    progress: DownloadProgress,
    onRequestPermissions: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    MachinedCard(highlighted = true) {
        if (!hasLocationPermission) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    tint = KawahariPalette.RouteCyan,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Detect Your Riding Region",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                    Text(
                        "Allow GPS so Kawahari suggests the exact offline map where you are.",
                        fontSize = 12.sp,
                        color = KawahariPalette.TextSecondary,
                    )
                }
            }
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Enable GPS Detection", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
            }
            return@MachinedCard
        }

        if (detectedStatus == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    label = if (liveLocationLat == null) "LOCKING GPS…" else "GPS ACTIVE",
                    dotColor = KawahariPalette.RouteCyan,
                    pulsing = liveLocationLat == null,
                )
                Text(
                    text = gpsProvider.uppercase(),
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextMuted,
                )
            }
            Text(
                text = if (liveLocationLat == null) {
                    "Acquiring location via Android Fused + GNSS… pick any European region below to download now."
                } else {
                    String.format(Locale.US, "Located at %.3f, %.3f — pick a European region below to download.", liveLocationLat, liveLocationLon)
                },
                fontSize = 12.sp,
                color = KawahariPalette.TextSecondary,
            )
            return@MachinedCard
        }

        val region = detectedStatus.region
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = "YOU ARE HERE · ${gpsProvider.uppercase()}",
                dotColor = KawahariPalette.RouteCyan,
                pulsing = true,
            )
            if (liveLocationLat != null && liveLocationLon != null) {
                Text(
                    text = String.format(Locale.US, "%.3f, %.3f", liveLocationLat, liveLocationLon),
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = region.displayName,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = KawahariPalette.TextPrimary,
                )
                Text(
                    text = region.subtitle,
                    fontSize = 12.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
            if (detectedStatus.isInstalled) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Installed",
                    tint = KawahariPalette.KawasakiBright,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReadinessBadge("Curvy Route", detectedStatus.hasRouting, Modifier.weight(1f))
            ReadinessBadge("Offline Map", detectedStatus.hasOfflineMap, Modifier.weight(1f))
            ReadinessBadge("Search", detectedStatus.hasSearchDb, Modifier.weight(1f))
            ReadinessBadge("Cameras", detectedStatus.hasHazardsDb, Modifier.weight(1f))
        }

        if (isThisDownloading) {
            LinearProgressIndicator(
                progress = { if (progress.totalBytes > 0) progress.fraction else 0.35f },
                color = KawahariPalette.KawasakiBright,
                trackColor = KawahariPalette.VoidBlack,
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
            )
        }

        if (!detectedStatus.hasRouting) {
            Button(
                enabled = !downloading,
                onClick = onDownload,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "DOWNLOAD ${region.displayName.uppercase()} (~${region.approxRoutingMb} MB)",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (detectedStatus.isFullOffline) {
                        "Full offline pack ready (${NavFormatters.formatStorageBytes(detectedStatus.installedBytes)})"
                    } else {
                        "Offline curvy routing ready · tap Pack Server to sync PMTiles"
                    },
                    fontSize = 11.sp,
                    color = KawahariPalette.KawasakiBright,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete, enabled = !downloading) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${region.displayName}",
                        tint = KawahariPalette.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun RegionListRow(
    status: RegionCoverageStatus,
    isHere: Boolean,
    isSelected: Boolean,
    downloading: Boolean,
    isThisDownloading: Boolean,
    progress: DownloadProgress,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val region = status.region
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) KawahariPalette.ElevatedSlate else KawahariPalette.VoidBlack.copy(alpha = 0.65f))
            .border(
                1.dp,
                when {
                    isSelected -> KawahariPalette.KawasakiBright
                    status.isInstalled -> KawahariPalette.KawasakiGreen.copy(alpha = 0.65f)
                    else -> KawahariPalette.HairlineBorder
                },
                RoundedCornerShape(12.dp),
            )
            .clickable { onSelect() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            status.isFullOffline -> KawahariPalette.KawasakiBright
                            status.hasRouting -> KawahariPalette.KawasakiGreen
                            else -> KawahariPalette.TextMuted.copy(alpha = 0.45f)
                        },
                    ),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = region.displayName,
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                    if (isHere) {
                        Text(
                            text = "HERE",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.RouteCyan,
                        )
                    }
                    val coveringPack = status.coveredByPackId
                    if (coveringPack != null && coveringPack != status.region.id) {
                        Text(
                            text = "${coveringPack.uppercase()} PACK",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.KawasakiBright,
                        )
                    }
                }
                Text(
                    text = if (status.hasRouting) {
                        buildList {
                            add("Routing")
                            if (status.hasOfflineMap) add("Map")
                            if (status.hasSearchDb) add("Search")
                            if (status.hasHazardsDb) add("Cameras")
                        }.joinToString(" · ")
                    } else {
                        "${region.subtitle} · ~${region.approxRoutingMb} MB"
                    },
                    fontSize = 11.sp,
                    color = KawahariPalette.TextMuted,
                    maxLines = 1,
                )
            }

            if (status.hasRouting) {
                IconButton(
                    onClick = onDelete,
                    enabled = !downloading,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${region.displayName}",
                        tint = KawahariPalette.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onDownload,
                    enabled = !downloading,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.dp, KawahariPalette.KawasakiGreen, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download ${region.displayName}",
                        tint = KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (isThisDownloading) {
            LinearProgressIndicator(
                progress = { if (progress.totalBytes > 0) progress.fraction else 0.35f },
                color = KawahariPalette.KawasakiBright,
                trackColor = KawahariPalette.ElevatedSlate,
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
            )
        }
    }
}

@Composable
internal fun DownloadBanner(progress: DownloadProgress) {
    MachinedCard(highlighted = progress.active) {
        if (progress.active) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = progress.label,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = KawahariPalette.KawasakiBright,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${progress.bytesDownloaded / (1024 * 1024)} MB",
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 11.sp,
                    color = KawahariPalette.TextPrimary,
                )
            }
            if (progress.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.VoidBlack,
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.VoidBlack,
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                )
            }
        } else if (progress.error != null) {
            Text(progress.error!!, color = KawahariPalette.Redline, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun StorageMeterCard(usedBytes: Long, freeBytes: Long) {
    val totalRelevant = (usedBytes + freeBytes).coerceAtLeast(1L)
    val usedFraction = (usedBytes.toFloat() / totalRelevant.toFloat()).coerceIn(0f, 1f)

    MachinedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = KawahariPalette.TextSecondary, modifier = Modifier.size(16.dp))
                SectionLabel("Offline Storage")
            }
            Text(
                text = "${NavFormatters.formatStorageBytes(usedBytes)} used · ${NavFormatters.formatStorageBytes(freeBytes)} free",
                style = TextStyle(
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum",
                    color = KawahariPalette.TextSecondary,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(KawahariPalette.VoidBlack),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = usedFraction.coerceAtLeast(if (usedBytes > 0L) 0.03f else 0f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(KawahariPalette.KawasakiBright),
            )
        }
    }
}

@Composable
internal fun ReadinessBadge(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (ok) KawahariPalette.KawasakiTint else KawahariPalette.VoidBlack)
            .border(
                1.dp,
                if (ok) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                RoundedCornerShape(8.dp),
            )
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
        )
    }
}
