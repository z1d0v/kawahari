package io.github.z1d0v.kawahari.ui.cockpit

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.dash.link.BikePreflightState
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckItem
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckStrip

@Composable
internal fun BikeLinkControlCard(
    linkStatus: LinkStatus,
    linkDetail: String,
    serviceRunning: Boolean,
    preflight: BikePreflightState,
    autoWakeSupported: Boolean,
    autoWakeEnabled: Boolean,
    diagLog: List<String>,
    showLog: Boolean,
    onToggleLog: () -> Unit,
    onCopyLog: () -> Unit,
    onEnableAutoWake: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenSpinAppSettings: () -> Unit,
    onConnectOrDisconnect: () -> Unit,
    onToggleLockRun: () -> Unit,
) {
    val bikeArmed = linkStatus != LinkStatus.DISCONNECTED
    val stepIndex = when (linkStatus) {
        LinkStatus.DISCONNECTED -> 0
        LinkStatus.LISTENING_BT -> 1
        LinkStatus.JOINING_WIFI_DIRECT -> 2
        LinkStatus.CONNECTING_TCP -> 3
        LinkStatus.CONNECTED -> 4
    }

    MachinedCard(highlighted = bikeArmed || serviceRunning) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("H2 SX Dash Connection (Read-Only)")
                Text(
                    text = when {
                        bikeArmed -> linkDetail
                        preflight.pairedBikeName != null -> "Paired with ${preflight.pairedBikeName} — tap Connect, then turn ignition ON"
                        else -> "Pair bike in Android Bluetooth once, disable stock SPIN, then tap Connect"
                    },
                    fontSize = 12.sp,
                    color = KawahariPalette.TextPrimary,
                )
            }
        }

        // Quiet 4-check TFT Pre-Flight Telemetry Strip (only turns amber when action is needed)
        TelemetryCheckStrip(
            items = listOf(
                TelemetryCheckItem(
                    label = if (preflight.bluetoothEnabled) "BT" else "BT OFF",
                    ok = preflight.bluetoothEnabled,
                    warnWhenFalse = true,
                    onClick = if (!preflight.bluetoothEnabled) onOpenBluetoothSettings else null,
                ),
                TelemetryCheckItem(
                    label = when {
                        !preflight.hasBikePermissions -> "PERMS"
                        preflight.pairedBikeName != null -> "PAIRED"
                        else -> "PAIR"
                    },
                    ok = preflight.pairedBikeName != null,
                    warnWhenFalse = true,
                    onClick = if (preflight.hasBikePermissions && preflight.pairedBikeName == null) onOpenBluetoothSettings else null,
                ),
                TelemetryCheckItem(
                    label = when {
                        !preflight.wifiEnabled -> "WI-FI OFF"
                        preflight.wifiNetworkConnected -> "WI-FI AP!"
                        else -> "WI-FI"
                    },
                    ok = preflight.wifiEnabled && !preflight.wifiNetworkConnected,
                    warnWhenFalse = true,
                    onClick = if (!preflight.wifiEnabled || preflight.wifiNetworkConnected) onOpenWifiSettings else null,
                ),
                TelemetryCheckItem(
                    label = if (!preflight.hotspotOn) "AP OFF" else "AP ON!",
                    ok = !preflight.hotspotOn,
                    warnWhenFalse = true,
                ),
            ),
        )

        // Warn when phone is connected to a home/garage Wi-Fi AP (blocks H2 SX Wi-Fi Direct group join!)
        if (preflight.wifiNetworkConnected && linkStatus != LinkStatus.CONNECTED) {
            val ssidLabel = preflight.wifiNetworkName?.let { "\"$it\"" } ?: "a Wi-Fi network"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.AmberAlert.copy(alpha = 0.14f))
                    .border(1.dp, KawahariPalette.AmberAlert, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenWifiSettings)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = KawahariPalette.AmberAlert, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Connected to $ssidLabel — disconnect from it (keep Wi-Fi ON) so Wi-Fi Direct can link to H2 SX",
                        fontSize = 11.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                }
                Text(
                    text = "DROP WI-FI ›",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = KawahariPalette.AmberAlert,
                )
            }
        }

        // Warn if official Kawasaki SPIN is installed & enabled (its CompanionService hijacks MySpinBluetooth!)
        if (preflight.stockSpinEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.AmberAlert.copy(alpha = 0.14f))
                    .border(1.dp, KawahariPalette.AmberAlert, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenSpinAppSettings)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = KawahariPalette.AmberAlert, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Stock Kawasaki SPIN is enabled and steals the bike RFCOMM link — disable or uninstall it",
                        fontSize = 11.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                }
                Text(
                    text = "DISABLE ›",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = KawahariPalette.AmberAlert,
                )
            }
        }

        // If BT permission is granted and no Kawasaki/H2 SX Bluetooth device is bonded yet, offer a direct 1-tap pairing button
        if (preflight.hasBikePermissions && preflight.pairedBikeName == null && !bikeArmed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.VoidBlack.copy(alpha = 0.65f))
                    .border(1.dp, KawahariPalette.RouteCyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenBluetoothSettings)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = KawahariPalette.RouteCyan, modifier = Modifier.size(16.dp))
                    Text(
                        text = "No paired Kawasaki bike detected — open Bluetooth Settings to pair",
                        fontSize = 11.sp,
                        color = KawahariPalette.TextSecondary,
                    )
                }
                Text(
                    text = "PAIR ›",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = KawahariPalette.RouteCyan,
                )
            }
        }

        // Official Android CompanionDeviceManager auto-wake (connects even when phone is locked & app closed!)
        if (autoWakeSupported && preflight.hasBikePermissions && preflight.pairedBikeName != null) {
            if (!autoWakeEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(10.dp))
                        .clickable(onClick = onEnableAutoWake)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Auto-connect on ignition while phone is locked & app closed",
                            fontSize = 11.sp,
                            color = KawahariPalette.TextPrimary,
                        )
                    }
                    Text(
                        text = "ENABLE ›",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(KawahariPalette.VoidBlack.copy(alpha = 0.55f))
                        .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(14.dp))
                    Text(
                        text = "AUTO-WAKE ON · connects on ignition even when locked & closed",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
            }
        }

        // Flush 3-segment Handshake Progress Strip whenever armed or connected
        if (bikeArmed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HandshakeStepCell("1. BT Link", active = stepIndex == 1, done = stepIndex > 1, modifier = Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                HandshakeStepCell("2. Wi-Fi P2P", active = stepIndex == 2, done = stepIndex > 2, modifier = Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                HandshakeStepCell("3. TFT Live", active = stepIndex == 3, done = stepIndex >= 4, modifier = Modifier.weight(1f))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onConnectOrDisconnect,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (bikeArmed) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1.45f).height(50.dp),
            ) {
                Icon(
                    imageVector = if (bikeArmed) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (bikeArmed) "DISCONNECT" else "CONNECT H2 SX",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                )
            }

            OutlinedButton(
                onClick = onToggleLockRun,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(0.9f).height(50.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (serviceRunning) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (serviceRunning) "STOP BG" else "LOCK RUN",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (serviceRunning) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                )
            }
        }

        // Expandable live connection log (always accessible without enabling Developer Bench Lab)
        if (diagLog.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleLog)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CONNECTION LOG (${diagLog.size})",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                    color = KawahariPalette.TextSecondary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(KawahariPalette.VoidBlack)
                            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(6.dp))
                            .clickable(onClick = onCopyLog)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy log", tint = KawahariPalette.TextSecondary, modifier = Modifier.size(11.dp))
                        Text(
                            text = "COPY",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = KawahariPalette.TextSecondary,
                        )
                    }
                    Icon(
                        imageVector = if (showLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showLog) "Hide log" else "Show log",
                        tint = KawahariPalette.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            AnimatedVisibility(visible = showLog) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    diagLog.takeLast(8).forEach { line ->
                        Text(
                            text = line,
                            fontFamily = KawahariFonts.Mono,
                            fontSize = 10.sp,
                            color = KawahariPalette.KawasakiBright,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HandshakeStepCell(
    label: String,
    active: Boolean,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeColors = KawahariPalette.current
    val accentColor = when {
        done -> activeColors.kawasakiBright
        active -> activeColors.amberAlert
        else -> Color.Transparent
    }
    val textColor = when {
        done -> KawahariPalette.KawasakiBright
        active -> KawahariPalette.AmberAlert
        else -> KawahariPalette.TextMuted
    }
    Row(
        modifier = modifier
            .background(if (done) KawahariPalette.KawasakiTint.copy(alpha = 0.5f) else Color.Transparent)
            .drawWithContent {
                drawContent()
                if (done || active) {
                    val barH = 2.dp.toPx()
                    drawRect(
                        color = accentColor,
                        topLeft = Offset(0f, size.height - barH),
                        size = Size(size.width, barH),
                    )
                }
            }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 10.sp,
            fontWeight = if (active || done) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
        )
    }
}
