package io.github.z1d0v.kawahari.ui.settings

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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariLogoMark
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import java.util.Locale

/**
 * Persisted read-only status card for Ninja H2 SX / SE Riding Mode, Powertrain, and
 * KECS Electronic Suspension. Retains the last synced setup even when the bike is off.
 */
@Composable
fun BikeSetupCard(
    bikeInfo: BikeProfileInfo,
    isLive: Boolean = false,
) {
    val setup = bikeInfo.ridingSetup
    MachinedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Mode, Powertrain & KECS")
            val badgeText = when {
                isLive && setup.hasAnyData -> "LIVE"
                setup.hasAnyData && bikeInfo.lastSyncedAtMs > 0L -> "LAST · ${NavFormatters.formatSyncTimestamp(bikeInfo.lastSyncedAtMs)}"
                else -> "NOT SYNCED"
            }
            Text(
                text = badgeText,
                fontFamily = KawahariFonts.Mono,
                fontSize = 10.sp,
                color = when {
                    isLive && setup.hasAnyData -> KawahariPalette.KawasakiBright
                    setup.hasAnyData -> KawahariPalette.TextSecondary
                    else -> KawahariPalette.TextMuted
                },
            )
        }

        if (!setup.hasAnyData) {
            Text(
                text = "Connect your Ninja H2 SX to capture Riding Mode, Power, KTRC, KQS, KEBC, and KECS suspension settings. The last synced setup stays saved here even when parked.",
                style = TextStyle(
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    lineBreak = LineBreak.Heading,
                    color = KawahariPalette.TextSecondary,
                ),
            )
        } else {
            // 3-column flush TFT readout: Riding Mode | Power | KTRC
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack.copy(alpha = 0.65f))
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SetupHeroCell(
                    label = "MODE",
                    value = setup.ridingMode ?: "—",
                    accent = KawahariPalette.KawasakiBright,
                    modifier = Modifier.weight(1f),
                )
                Box(Modifier.width(1.dp).height(26.dp).background(KawahariPalette.HairlineBorder))
                SetupHeroCell(
                    label = "POWER",
                    value = setup.powerMode ?: "—",
                    accent = KawahariPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Box(Modifier.width(1.dp).height(26.dp).background(KawahariPalette.HairlineBorder))
                SetupHeroCell(
                    label = "KTRC",
                    value = setup.ktrcLevel ?: "—",
                    accent = KawahariPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
            }

            val ledgerRows = buildList {
                setup.kqsEnabled?.let { add("Quick Shifter (KQS)" to it) }
                setup.kebcMode?.let { add("Engine Brake (KEBC)" to it) }
                if (setup.hasKecsData) {
                    setup.kecsMode?.let { add("KECS Suspension" to it) }
                    val preloadStr = listOfNotNull(
                        setup.kecsPreload,
                        setup.kecsLoadAdjust?.takeIf { it != "0" }?.let { "($it)" },
                    ).joinToString(" ").ifBlank { setup.kecsLoadAdjust }
                    preloadStr?.let { add("Rear Preload" to it) }
                    if (setup.frontCompression != null || setup.frontRebound != null) {
                        add("Front Damping (C / R)" to "${setup.frontCompression ?: "—"} / ${setup.frontRebound ?: "—"}")
                    }
                    if (setup.rearCompression != null || setup.rearRebound != null) {
                        add("Rear Damping (C / R)" to "${setup.rearCompression ?: "—"} / ${setup.rearRebound ?: "—"}")
                    }
                    setup.riderLoadMode?.let { add("Load Mode" to it) }
                }
            }

            if (ledgerRows.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack.copy(alpha = 0.45f))
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                ) {
                    ledgerRows.forEachIndexed { idx, (label, value) ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                        }
                        BikeInfoRow(label = label, value = value)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupHeroCell(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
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
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.0.sp,
            color = KawahariPalette.TextMuted,
        )
        Text(
            text = value,
            style = TextStyle(
                fontFamily = KawahariFonts.Display,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                fontFeatureSettings = "tnum",
                color = accent,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BikeInfoCard(bikeInfo: BikeProfileInfo) {
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    MachinedCard {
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
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("Bike Diagnostics & Info (Zero VIN)")
                val summary = if (bikeInfo.hasAnyData) {
                    listOfNotNull(
                        bikeInfo.odometerKm?.let { String.format(Locale.US, "%,d km", it) },
                        bikeInfo.clockSyncStatus ?: bikeInfo.dashClockText,
                        bikeInfo.batteryVoltage?.let { String.format(Locale.US, "%.1f V", it) },
                    ).joinToString(" · ").ifBlank { "Synced from H2 SX" }
                } else {
                    "Odometer, clock, shift lamp, TPMS & service"
                }
                Text(
                    text = summary,
                    fontSize = 12.sp,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val syncText = if (bikeInfo.lastSyncedAtMs > 0L) {
                    NavFormatters.formatSyncTimestamp(bikeInfo.lastSyncedAtMs)
                } else {
                    "OPTIONAL"
                }
                Text(
                    text = syncText,
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = if (bikeInfo.hasAnyData) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                    maxLines = 1,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse bike info" else "Expand bike info",
                    tint = KawahariPalette.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            if (!bikeInfo.hasAnyData) {
                Text(
                    text = "Optional — connect a Kawasaki Ninja H2 SX to inspect odometer, dash clock, shift lamp, TPMS, service reminders, battery voltage, and dash part number. VIN is never stored.",
                    style = TextStyle(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        lineBreak = LineBreak.Heading,
                        color = KawahariPalette.TextSecondary,
                    ),
                )
            } else {
                val clockDisplay = listOfNotNull(
                    bikeInfo.dashClockText,
                    bikeInfo.clockSyncStatus,
                ).joinToString(" · ").ifBlank { null }
                val tyreDisplay = if (bikeInfo.tyreFrontRaw != null || bikeInfo.tyreRearRaw != null) {
                    val unit = when (bikeInfo.tyreUnitCode) {
                        0 -> "kPa"
                        1 -> "bar"
                        2 -> "psi"
                        else -> ""
                    }
                    val suffix = if (unit.isNotEmpty()) " $unit" else ""
                    "${bikeInfo.tyreFrontRaw ?: "—"} / ${bikeInfo.tyreRearRaw ?: "—"}$suffix"
                } else null
                val leanDisplay = if (bikeInfo.maxLeanLeftDeg != null || bikeInfo.maxLeanRightDeg != null) {
                    "${bikeInfo.maxLeanLeftDeg ?: "—"}° / ${bikeInfo.maxLeanRightDeg ?: "—"}°"
                } else null

                val rows = buildList {
                    add("Total Odometer" to (bikeInfo.odometerKm?.let { String.format(Locale.US, "%,d km", it) } ?: "—"))
                    clockDisplay?.let { add("Dash Clock" to it) }
                    bikeInfo.shiftLampRpmText?.let { add("Shift-Up Lamp" to it) }
                    add("Maintenance" to (bikeInfo.serviceReminderText ?: "—"))
                    add(
                        "Battery / Temp" to listOfNotNull(
                            bikeInfo.batteryVoltage?.let { String.format(Locale.US, "%.1f V", it) },
                            bikeInfo.coolantTempC?.let { "$it °C" },
                            bikeInfo.boostTempC?.let { "Boost $it °C" },
                        ).joinToString(" · ").ifBlank { "—" },
                    )
                    tyreDisplay?.let { add("Tyre Pressure (F/R)" to it) }
                    leanDisplay?.let { add("Max Lean (L/R)" to it) }
                    add("ECU Fault Codes" to if (bikeInfo.faultCodes.isEmpty()) "None (OK)" else bikeInfo.faultCodes.joinToString(", ") { "0x%04X".format(it) })
                    add("Dash Unit" to (bikeInfo.dashModel ?: "ICC_6_5"))
                    add("Part Number" to (bikeInfo.partNumber ?: "—"))
                    add("mySPIN Protocol" to (bikeInfo.mySpinProtocolVersion ?: "2.0.9"))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack.copy(alpha = 0.45f))
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                ) {
                    rows.forEachIndexed { idx, (label, value) ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                        }
                        BikeInfoRow(label = label, value = value)
                    }
                }
            }
        }
    }
}

@Composable
private fun BikeInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = KawahariPalette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = TextStyle(
                fontFamily = KawahariFonts.Mono,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = KawahariPalette.TextPrimary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun AboutStudioSection(appVersion: String) {
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current
    val accentHairline = KawahariPalette.KawasakiGreen.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("About")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(KawahariPalette.CarbonSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.VoidBlack)
                            .border(1.dp, accentHairline, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        KawahariLogoMark(size = 38.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Kawahari 川針",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(KawahariPalette.KawasakiTint)
                                    .border(1.dp, accentHairline, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "v$appVersion",
                                    style = TextStyle(
                                        fontFamily = KawahariFonts.Mono,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        fontFeatureSettings = "tnum",
                                        color = KawahariPalette.KawasakiBright,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Offline maps & H2 SX navigation",
                            fontSize = 12.sp,
                            color = KawahariPalette.TextSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "川 (kawa, river) + 針 (hari, needle) — Kawasaki's River Mark meeting the crisp directional blade of a touring compass.",
                    style = TextStyle(
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        lineBreak = LineBreak.Heading,
                        color = KawahariPalette.TextSecondary,
                    ),
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(
                label = "Developed by",
                value = "z1d0v",
                accentValue = true,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    runCatching { uriHandler.openUri("https://github.com/z1d0v") }
                },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(
                label = "Source",
                value = "z1d0v/kawahari",
                accentValue = true,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    runCatching { uriHandler.openUri("https://github.com/z1d0v/kawahari") }
                },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Modes", value = "Standalone phone · H2 SX TFT")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Bike link", value = "Read-only ECU · Optional clock sync · Zero VIN")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Privacy", value = "No accounts, ads, or tracking")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Map & routing", value = "MapLibre · OpenFreeMap · BRouter")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(
                label = "Map data",
                value = "© OpenStreetMap contributors",
                accentValue = true,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    runCatching { uriHandler.openUri("https://www.openstreetmap.org/copyright") }
                },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "License", value = "MIT")
        }
    }
}

@Composable
private fun AboutMetaRow(
    label: String,
    value: String,
    accentValue: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = KawahariPalette.TextSecondary,
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value,
                style = if (accentValue) {
                    TextStyle(
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = KawahariPalette.KawasakiBright,
                    )
                } else {
                    TextStyle(
                        fontFamily = KawahariFonts.Mono,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum",
                        color = KawahariPalette.TextPrimary.copy(alpha = 0.85f),
                    )
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (accentValue) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
