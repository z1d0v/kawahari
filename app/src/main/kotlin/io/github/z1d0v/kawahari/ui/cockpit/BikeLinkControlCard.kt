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
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.R
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.dash.link.BikePreflightState
import io.github.z1d0v.kawahari.service.OemPowerStatus
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.StatusPill
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckItem
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckStrip

@Composable
internal fun BikeLinkControlCard(
    linkStatus: LinkStatus,
    linkDetail: String,
    preflight: BikePreflightState,
    oemPowerStatus: OemPowerStatus? = null,
    autoWakeSupported: Boolean,
    autoWakeEnabled: Boolean,
    diagLog: List<String>,
    showLog: Boolean,
    onToggleLog: () -> Unit,
    onCopyLog: () -> Unit,
    onEnableAutoWake: () -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    onOpenBluetoothSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenSpinAppSettings: () -> Unit,
    onConnectOrDisconnect: () -> Unit,
) {
    val bikeArmed = linkStatus != LinkStatus.DISCONNECTED
    val isConnected = linkStatus == LinkStatus.CONNECTED
    val isHandshaking = linkStatus in setOf(
        LinkStatus.NEGOTIATING_BT,
        LinkStatus.JOINING_WIFI_DIRECT,
        LinkStatus.CONNECTING_TCP,
    )
    val stepIndex = when (linkStatus) {
        LinkStatus.DISCONNECTED -> 0
        LinkStatus.LISTENING_BT, LinkStatus.NEGOTIATING_BT -> 1
        LinkStatus.JOINING_WIFI_DIRECT -> 2
        LinkStatus.CONNECTING_TCP -> 3
        LinkStatus.CONNECTED -> 4
    }
    val statusBadgeText = when (linkStatus) {
        LinkStatus.CONNECTED -> stringResource(R.string.cockpit_status_live)
        LinkStatus.NEGOTIATING_BT -> stringResource(R.string.cockpit_status_bt)
        LinkStatus.JOINING_WIFI_DIRECT -> stringResource(R.string.cockpit_status_p2p)
        LinkStatus.CONNECTING_TCP -> stringResource(R.string.cockpit_status_tcp)
        LinkStatus.LISTENING_BT -> stringResource(R.string.cockpit_status_listening)
        LinkStatus.DISCONNECTED -> stringResource(R.string.cockpit_status_off)
    }
    val statusDotColor = when {
        isConnected -> KawahariPalette.KawasakiBright
        bikeArmed -> KawahariPalette.AmberAlert
        else -> KawahariPalette.TextMuted
    }

    MachinedCard(highlighted = isConnected || isHandshaking) {
        // Single authoritative status row inside Cockpit (not duplicated in top header)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel(stringResource(R.string.cockpit_dash_link))
            StatusPill(
                label = statusBadgeText,
                dotColor = statusDotColor,
                pulsing = isHandshaking || isConnected,
            )
        }

        Text(
            text = when {
                isConnected -> "Streaming 864×320 TFT · select SPIN on bike dash"
                isHandshaking -> linkDetail
                linkStatus == LinkStatus.LISTENING_BT && preflight.pairedBikeName != null ->
                    "Ready for ${preflight.pairedBikeName} — turn bike ignition ON"
                linkStatus == LinkStatus.LISTENING_BT ->
                    "Listening on Bluetooth RFCOMM — turn bike ignition ON"
                preflight.pairedBikeName != null ->
                    "Paired with ${preflight.pairedBikeName} — tap Connect"
                else ->
                    "Pair H2 SX in Android Bluetooth once, then tap Connect"
            },
            fontSize = 12.sp,
            color = KawahariPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Quiet 4-check Pre-Flight Strip (only highlights amber when an item needs rider attention)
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
                        preflight.wifiNetworkConnected -> "DROP AP"
                        else -> "WI-FI"
                    },
                    ok = preflight.wifiEnabled && !preflight.wifiNetworkConnected,
                    warnWhenFalse = true,
                    onClick = if (!preflight.wifiEnabled || preflight.wifiNetworkConnected) onOpenWifiSettings else null,
                ),
                TelemetryCheckItem(
                    label = if (!preflight.hotspotOn) "HOTSPOT" else "AP ON!",
                    ok = !preflight.hotspotOn,
                    warnWhenFalse = true,
                ),
            ),
        )

        if (preflight.wifiNetworkConnected && !isConnected) {
            val ssidLabel = preflight.wifiNetworkName?.let { "\"$it\"" } ?: "Wi-Fi"
            ActionAlertBanner(
                message = stringResource(R.string.cockpit_wifi_drop_msg, ssidLabel),
                actionLabel = stringResource(R.string.cockpit_wifi_drop_action),
                tint = KawahariPalette.AmberAlert,
                onClick = onOpenWifiSettings,
            )
        }

        if (oemPowerStatus?.shouldPromptUnrestricted == true) {
            ActionAlertBanner(
                message = stringResource(R.string.cockpit_oem_battery_msg, oemPowerStatus.oem.displayName),
                actionLabel = stringResource(R.string.cockpit_oem_battery_action),
                tint = KawahariPalette.AmberAlert,
                onClick = onOpenBatterySettings,
            )
        }

        if (preflight.stockSpinEnabled) {
            ActionAlertBanner(
                message = stringResource(R.string.cockpit_spin_conflict_msg),
                actionLabel = stringResource(R.string.cockpit_spin_conflict_action),
                tint = KawahariPalette.AmberAlert,
                onClick = onOpenSpinAppSettings,
            )
        }

        if (preflight.hasBikePermissions && preflight.pairedBikeName == null && !bikeArmed) {
            ActionAlertBanner(
                message = stringResource(R.string.cockpit_no_paired_msg),
                actionLabel = stringResource(R.string.cockpit_pair_action),
                tint = KawahariPalette.RouteCyan,
                onClick = onOpenBluetoothSettings,
            )
        }

        if (autoWakeSupported && preflight.hasBikePermissions && preflight.pairedBikeName != null) {
            if (!autoWakeEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.dp, KawahariPalette.KawasakiGreen, RoundedCornerShape(8.dp))
                        .clickable(onClick = onEnableAutoWake)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.cockpit_autowake_prompt),
                            fontSize = 11.sp,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cockpit_autowake_enable),
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = KawahariPalette.KawasakiBright,
                        maxLines = 1,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.VoidBlack.copy(alpha = 0.55f))
                        .border(1.dp, KawahariPalette.KawasakiGreen.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(14.dp))
                    Text(
                        text = stringResource(R.string.cockpit_autowake_on),
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = KawahariPalette.KawasakiBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 3-step handshake strip inside card when armed/connected
        if (bikeArmed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HandshakeStepCell("1 · BT Link", active = stepIndex == 1, done = stepIndex > 1, modifier = Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                HandshakeStepCell("2 · Wi-Fi P2P", active = stepIndex == 2, done = stepIndex > 2, modifier = Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                HandshakeStepCell("3 · TFT Live", active = stepIndex == 3, done = stepIndex >= 4, modifier = Modifier.weight(1f))
            }
        }

        // Single unmistakable primary action button
        Button(
            onClick = onConnectOrDisconnect,
            colors = ButtonDefaults.buttonColors(
                containerColor = when {
                    isConnected || isHandshaking -> KawahariPalette.ElevatedSlate
                    bikeArmed -> KawahariPalette.ElevatedSlate
                    else -> KawahariPalette.KawasakiBright
                },
                contentColor = if (bikeArmed) KawahariPalette.TextPrimary else Color.Black,
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .then(
                    if (bikeArmed) Modifier.border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp))
                    else Modifier,
                ),
        ) {
            Icon(
                imageVector = if (bikeArmed) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.BluetoothSearching,
                contentDescription = null,
                tint = if (bikeArmed) KawahariPalette.AmberAlert else Color.Black,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = when {
                    isConnected -> stringResource(R.string.cockpit_disconnect).uppercase()
                    bikeArmed -> stringResource(R.string.action_cancel).uppercase()
                    else -> stringResource(R.string.cockpit_connect).uppercase()
                },
                fontFamily = KawahariFonts.Display,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp,
                maxLines = 1,
            )
        }

        // Collapsed-by-default diagnostic log (1-tap expand or copy when troubleshooting)
        if (diagLog.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleLog)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "DIAGNOSTIC LOG (${diagLog.size})",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                    color = KawahariPalette.TextMuted,
                    maxLines = 1,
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
                            maxLines = 1,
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionAlertBanner(
    message: String,
    actionLabel: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.13f))
            .border(1.dp, tint.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = if (tint == KawahariPalette.RouteCyan) Icons.Rounded.Bluetooth else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = message,
                fontSize = 11.sp,
                color = KawahariPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = actionLabel,
            fontFamily = KawahariFonts.Display,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun HandshakeStepCell(
    label: String,
    active: Boolean,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        done -> KawahariPalette.KawasakiTint.copy(alpha = 0.45f)
        active -> KawahariPalette.AmberAlert.copy(alpha = 0.11f)
        else -> Color.Transparent
    }
    val textColor = when {
        done -> KawahariPalette.KawasakiBright
        active -> KawahariPalette.AmberAlert
        else -> KawahariPalette.TextMuted
    }
    Row(
        modifier = modifier
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 7.dp),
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
            overflow = TextOverflow.Ellipsis,
        )
    }
}
