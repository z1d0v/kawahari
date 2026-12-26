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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@Composable
internal fun BikeInfoCard(bikeInfo: BikeProfileInfo) {
    MachinedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Bike Info (Read-Only)")
            val syncText = if (bikeInfo.lastSyncedAtMs > 0L) {
                NavFormatters.formatSyncTimestamp(bikeInfo.lastSyncedAtMs)
            } else {
                "NOT SYNCED"
            }
            Text(
                text = syncText,
                fontFamily = KawahariFonts.Mono,
                fontSize = 10.sp,
                color = if (bikeInfo.hasAnyData) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
            )
        }

        if (!bikeInfo.hasAnyData) {
            Text(
                text = "Optional — connect a Kawasaki Ninja H2 SX SE to display odometer, service reminders, battery voltage, dash hardware part number, and mySPIN version. Works fully standalone without a bike; VIN is never stored.",
                style = TextStyle(
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    lineBreak = LineBreak.Heading,
                    color = KawahariPalette.TextSecondary,
                ),
            )
        } else {
            val rows = listOf(
                "Total Odometer" to (bikeInfo.odometerKm?.let { String.format(Locale.US, "%,d km", it) } ?: "—"),
                "Maintenance / Service" to (bikeInfo.serviceReminderText ?: "—"),
                "Battery / Coolant" to listOfNotNull(
                    bikeInfo.batteryVoltage?.let { String.format(Locale.US, "%.1f V", it) },
                    bikeInfo.coolantTempC?.let { "$it °C" },
                ).joinToString(" · ").ifBlank { "—" },
                "ECU Fault Codes" to if (bikeInfo.faultCodes.isEmpty()) "None (OK)" else bikeInfo.faultCodes.joinToString(", ") { "0x%04X".format(it) },
                "Dash Unit" to (bikeInfo.dashModel ?: "ICC_6_5"),
                "Part Number" to (bikeInfo.partNumber ?: "—"),
                "mySPIN Protocol" to (bikeInfo.mySpinProtocolVersion ?: "2.0.9"),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.VoidBlack.copy(alpha = 0.45f))
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp)),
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

@Composable
private fun BikeInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 12.sp, color = KawahariPalette.TextSecondary)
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
            AboutMetaRow(label = "Bike link", value = "Read-only mySPIN · Zero VIN")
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
