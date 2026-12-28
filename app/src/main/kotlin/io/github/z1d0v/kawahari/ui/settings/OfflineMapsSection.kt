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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.R
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.MacroRegion
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.SegmentedPillRow
import io.github.z1d0v.kawahari.ui.theme.StatusPill
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckItem
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckStrip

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
    statusForRegion: (RegionSpec) -> RegionCoverageStatus,
    onRequestPermissions: () -> Unit,
    onDownloadRegion: (RegionSpec, String) -> Unit,
    onDeleteRegion: (RegionCoverageStatus) -> Unit,
    onSyncFullPackFromManifest: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val detectedRegion = remember(liveLocation?.lat, liveLocation?.lon) {
        liveLocation?.let { RegionCatalog.detectWorldRegion(it) }
    }
    val detectedStatus = remember(detectedRegion, statuses) {
        detectedRegion?.let { det ->
            statuses.firstOrNull { it.region.id == det.id } ?: statusForRegion(det)
        }
    }

    var expanded by remember(initialSelectedRegionId) {
        mutableStateOf(initialSelectedRegionId != null)
    }
    var selectedMacro by remember(detectedRegion?.macroRegion) {
        mutableStateOf(detectedRegion?.macroRegion ?: MacroRegion.EUROPE)
    }
    var selectedRegionId by remember(initialSelectedRegionId) {
        mutableStateOf(initialSelectedRegionId)
    }
    var showPackServerDrawer by remember { mutableStateOf(false) }
    var customServerUrl by remember { mutableStateOf("") }

    val installedCount = statuses.count { it.isInstalled }
    val totalRelevant = (usedBytes + freeBytes).coerceAtLeast(1L)
    val usedFraction = (usedBytes.toFloat() / totalRelevant.toFloat()).coerceIn(0f, 1f)

    // Collapsed-by-default Offline Maps & Worldwide Routing Card
    MachinedCard(highlighted = detectedStatus != null && !detectedStatus.hasRouting) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    expanded = !expanded
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = KawahariPalette.KawasakiBright,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel(stringResource(R.string.offline_maps_section))
                    val worldwideHint = stringResource(R.string.offline_maps_worldwide_hint)
                    val summaryLine = when {
                        detectedStatus != null && detectedStatus.hasRouting ->
                            "${detectedStatus.region.displayName} ready · $installedCount installed"
                        detectedStatus != null ->
                            "${detectedStatus.region.displayName} not downloaded (~${detectedStatus.region.approxRoutingMb} MB)"
                        installedCount > 0 ->
                            "$installedCount offline region${if (installedCount > 1) "s" else ""} ready · worldwide grid"
                        else ->
                            worldwideHint
                    }
                    Text(
                        text = summaryLine,
                        fontSize = 12.sp,
                        color = KawahariPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (usedBytes > 0L) NavFormatters.formatStorageBytes(usedBytes) else "0 MB",
                    style = TextStyle(
                        fontFamily = KawahariFonts.Mono,
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum",
                        color = KawahariPalette.TextSecondary,
                    ),
                    maxLines = 1,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse offline maps" else "Expand offline maps",
                    tint = KawahariPalette.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Slim storage usage bar always visible at a glance
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(KawahariPalette.VoidBlack),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = usedFraction.coerceAtLeast(if (usedBytes > 0L) 0.03f else 0f))
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(KawahariPalette.KawasakiBright),
            )
        }

        // Active download banner (always visible even when collapsed!)
        AnimatedVisibility(visible = progress.active || progress.error != null) {
            DownloadBannerInline(progress = progress)
        }

        // Direct 1-tap local download right in the collapsed card if current GPS area isn't installed yet!
        if (!hasFineLoc) {
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp),
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "ENABLE GPS TO DETECT LOCAL MAP",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (detectedStatus != null && !detectedStatus.hasRouting && !progress.active) {
            Button(
                onClick = { onDownloadRegion(detectedStatus.region, customServerUrl) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "DOWNLOAD ${detectedStatus.region.displayName.uppercase()} (~${detectedStatus.region.approxRoutingMb} MB)",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // On-demand expanded World Regions browser + LAN Pack Server
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)

                // Current GPS Area Readiness Strip
                if (detectedStatus != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            label = "HERE · ${detectedStatus.region.displayName.uppercase()}",
                            dotColor = if (detectedStatus.hasRouting) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                        )
                        Text(
                            text = "${NavFormatters.formatStorageBytes(freeBytes)} free",
                            style = TextStyle(
                                fontFamily = KawahariFonts.Mono,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum",
                                color = KawahariPalette.TextMuted,
                            ),
                            maxLines = 1,
                        )
                    }
                    TelemetryCheckStrip(
                        items = listOf(
                            TelemetryCheckItem("Routing", detectedStatus.hasRouting),
                            TelemetryCheckItem("Map", detectedStatus.hasOfflineMap),
                            TelemetryCheckItem("Search", detectedStatus.hasSearchDb),
                            TelemetryCheckItem("Cameras", detectedStatus.hasHazardsDb),
                        ),
                    )
                    if (detectedStatus.region.id.startsWith("grid_") && detectedStatus.hasRouting) {
                        RegionListRow(
                            status = detectedStatus,
                            isHere = true,
                            isSelected = selectedRegionId == detectedStatus.region.id,
                            downloading = progress.active,
                            isThisDownloading = progress.active && progress.activeRegionId == detectedStatus.region.id,
                            progress = progress,
                            onSelect = { selectedRegionId = detectedStatus.region.id },
                            onDownload = { onDownloadRegion(detectedStatus.region, customServerUrl) },
                            onDelete = { onDeleteRegion(detectedStatus) },
                        )
                    }
                } else if (hasFineLoc) {
                    Text(
                        text = "Acquiring GPS (${gpsProvider.uppercase()})… any location on Earth resolves its 5°×5° offline routing tile automatically.",
                        fontSize = 11.sp,
                        color = KawahariPalette.TextMuted,
                    )
                }

                // Continent Segmented Selector (scales cleanly beyond Europe without scrolling walls!)
                SegmentedPillRow(
                    items = MacroRegion.entries,
                    selected = selectedMacro,
                    labelOf = {
                        when (it) {
                            MacroRegion.EUROPE -> "Europe"
                            MacroRegion.AMERICAS -> "Americas"
                            MacroRegion.ASIA_PACIFIC -> "Asia-Pac"
                            MacroRegion.AFRICA_ME -> "Africa"
                        }
                    },
                    onSelect = { selectedMacro = it },
                )

                val visibleRegions = remember(statuses, selectedMacro) {
                    statuses.filter { it.region.macroRegion == selectedMacro }
                }

                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    visibleRegions.forEach { status ->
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

                Text(
                    text = "Outside listed regions? Planning or riding anywhere on Earth automatically downloads that location's 5°×5° BRouter tile.",
                    fontSize = 11.sp,
                    color = KawahariPalette.TextMuted,
                )

                // Collapsible Custom LAN Pack Server for full PMTiles + FTS Search + Speed Cameras
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showPackServerDrawer = !showPackServerDrawer
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = KawahariPalette.TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Custom Pack Server (PMTiles + Search + Cameras)",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KawahariPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = if (showPackServerDrawer) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = KawahariPalette.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }

                AnimatedVisibility(visible = showPackServerDrawer) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Run build_pack.py --serve with any Geofabrik extract on your PC to sync offline vector tiles, FTS5 search, and speed cameras over Wi-Fi.",
                            fontSize = 11.sp,
                            color = KawahariPalette.TextMuted,
                        )
                        OutlinedTextField(
                            value = customServerUrl,
                            onValueChange = { customServerUrl = it },
                            placeholder = {
                                Text(
                                    "http://192.168.1.50:8088/manifest.json",
                                    color = KawahariPalette.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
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
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Sync Full Pack From Server",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Bottom expand/collapse bar so users immediately discover "Show regions" when collapsed
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(KawahariPalette.VoidBlack.copy(alpha = 0.55f))
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (expanded) "HIDE WORLD REGIONS" else "BROWSE WORLD REGIONS (${statuses.size})",
                fontFamily = KawahariFonts.Display,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = KawahariPalette.KawasakiBright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = KawahariPalette.KawasakiBright,
                modifier = Modifier.size(16.dp),
            )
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
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) KawahariPalette.ElevatedSlate else KawahariPalette.VoidBlack.copy(alpha = 0.65f))
            .border(
                1.dp,
                when {
                    isSelected -> KawahariPalette.KawasakiBright
                    status.isInstalled -> KawahariPalette.KawasakiGreen.copy(alpha = 0.55f)
                    else -> KawahariPalette.HairlineBorder
                },
                RoundedCornerShape(8.dp),
            )
            .clickable { onSelect() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = region.displayName,
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = KawahariPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isHere) {
                        Text(
                            text = "HERE",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.RouteCyan,
                            maxLines = 1,
                        )
                    }
                    val coveringPack = status.coveredByPackId
                    if (coveringPack != null && coveringPack != status.region.id && coveringPack != "_routing") {
                        Text(
                            text = "${coveringPack.uppercase()} PACK",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.KawasakiBright,
                            maxLines = 1,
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
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(6.dp))
            if (status.hasRouting) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(15.dp),
                    )
                    IconButton(
                        onClick = onDelete,
                        enabled = !downloading,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete ${region.displayName}",
                            tint = KawahariPalette.TextMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = onDownload,
                    enabled = !downloading,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(8.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download ${region.displayName}",
                        tint = KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        if (isThisDownloading) {
            LinearProgressIndicator(
                progress = { if (progress.totalBytes > 0) progress.fraction else 0.35f },
                color = KawahariPalette.KawasakiBright,
                trackColor = KawahariPalette.ElevatedSlate,
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
        }
    }
}

@Composable
private fun DownloadBannerInline(progress: DownloadProgress) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(KawahariPalette.VoidBlack)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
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
                    fontSize = 11.sp,
                    color = KawahariPalette.KawasakiBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = progress.sizeSummary,
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                )
            }
            if (progress.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { progress.overallFraction },
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.ElevatedSlate,
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            } else {
                LinearProgressIndicator(
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.ElevatedSlate,
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }
        } else if (progress.error != null) {
            Text(
                text = progress.error!!,
                color = KawahariPalette.Redline,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
