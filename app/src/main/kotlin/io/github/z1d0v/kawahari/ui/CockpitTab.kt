package io.github.z1d0v.kawahari.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.service.RideForegroundService
import java.util.Locale

@Composable
fun CockpitTab(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    onOpenPhoneRideView: () -> Unit,
    onRequestBikePermissions: () -> Unit = {},
) {
    val controller = container.rideController
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    DisposableEffect(controller.framePipeline) {
        controller.framePipeline.setPreviewVisible(true)
        onDispose {
            controller.framePipeline.setPreviewVisible(false)
        }
    }

    val state by controller.state.collectAsState()
    val prefs by controller.prefs.collectAsState()
    val preview by controller.framePipeline.previewBitmap.collectAsState()
    val metrics by controller.framePipeline.metrics.collectAsState()
    val spikeSample by controller.spikeLogger.sample.collectAsState()
    val linkDetail by controller.dashLink.statusDetail.collectAsState()
    val diagLog by controller.dashLink.diagnosticLog.collectAsState()
    val serviceRunning by controller.serviceRunning.collectAsState()
    val audioStatus by controller.voiceGuidance.routeStatus.collectAsState()
    val recActive by controller.rideRecorder.active.collectAsState()
    val rideHistory by controller.rideRecorder.history.collectAsState()

    var fakeDashHost by remember { mutableStateOf("127.0.0.1") }
    var showAudioCard by remember { mutableStateOf(false) }
    val hotspotOn = remember(state.linkStatus) { controller.dashLink.isHotspotWarningActive() }

    val hasLiveBike = state.bike.timestampMs > 0L
    val isSearching = state.linkStatus in setOf(
        LinkStatus.LISTENING_BT,
        LinkStatus.JOINING_WIFI_DIRECT,
        LinkStatus.CONNECTING_TCP,
    )
    val statusDot = when (state.linkStatus) {
        LinkStatus.CONNECTED -> KawahariPalette.KawasakiBright
        LinkStatus.LISTENING_BT, LinkStatus.JOINING_WIFI_DIRECT, LinkStatus.CONNECTING_TCP -> KawahariPalette.AmberAlert
        LinkStatus.DISCONNECTED -> KawahariPalette.TextMuted
    }
    val statusText = when (state.linkStatus) {
        LinkStatus.CONNECTED -> "H2 SX LIVE"
        LinkStatus.LISTENING_BT -> "AWAITING BIKE"
        LinkStatus.JOINING_WIFI_DIRECT -> "WIFI DIRECT"
        LinkStatus.CONNECTING_TCP -> "HANDSHAKE"
        LinkStatus.DISCONNECTED -> "STANDBY"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle atmospheric Kawasaki Green glow at top
        val topGlow = if (KawahariPalette.isDark) Color(0xFF14351C) else KawahariPalette.EmeraldGlow.copy(alpha = 0.45f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(topGlow, Color.Transparent),
                        center = Offset(540f, 0f),
                        radius = 760f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            // 1. Flagship Brand Header + Bike Status + Settings Gear
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    KawahariLogoMark(size = 42.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "KAWAHARI",
                                fontFamily = KawahariFonts.Display,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.0.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "川針",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = KawahariPalette.KawasakiBright,
                            )
                        }
                        Text(
                            text = state.nav.activeRoute?.title?.let { "ROUTE • $it" } ?: "NINJA H2 SX SE • 864×320",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 10.sp,
                            letterSpacing = 1.0.sp,
                            color = KawahariPalette.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        label = statusText,
                        dotColor = statusDot,
                        pulsing = isSearching || state.linkStatus == LinkStatus.CONNECTED,
                    )
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(KawahariPalette.ElevatedSlate)
                            .border(1.dp, KawahariPalette.HairlineBorder, CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings and offline maps",
                            tint = KawahariPalette.TextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // 2. High-Frequency Quick Pills with subtle edge-fade scroll cues
            val pillScroll = rememberScrollState()
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(pillScroll),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Audio Output quick status & switcher chip
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (showAudioCard) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                            .border(
                                1.dp,
                                when {
                                    audioStatus.isMuted -> KawahariPalette.AmberAlert
                                    showAudioCard -> KawahariPalette.KawasakiBright
                                    else -> KawahariPalette.HairlineBorder
                                },
                                CircleShape,
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showAudioCard = !showAudioCard
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = when {
                                audioStatus.isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                                audioStatus.isBluetoothActive -> Icons.Rounded.BluetoothAudio
                                else -> Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = null,
                            tint = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Audio: ${audioStatus.activeLabel}",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.TextPrimary,
                        )
                    }

                    // Telemetry ON/OFF quick pill
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (prefs.telemetryEnabled) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                            .border(
                                1.dp,
                                if (prefs.telemetryEnabled) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                                CircleShape,
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.updatePreferences { it.copy(telemetryEnabled = !it.telemetryEnabled) }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = if (prefs.telemetryEnabled) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (prefs.telemetryEnabled) "Telemetry ON" else "Telemetry OFF",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (prefs.telemetryEnabled) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                        )
                    }

                    // Full-screen Phone Live Ride View pill (standalone / bar-mount mode)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.dp, KawahariPalette.KawasakiGreen, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenPhoneRideView()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = null,
                            tint = KawahariPalette.KawasakiBright,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Phone Nav",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.KawasakiBright,
                        )
                    }

                    // Clear active route pill (only when a route is active)
                    if (state.nav.activeRoute != null) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(KawahariPalette.CarbonSurface)
                                .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    controller.clearActiveRoute()
                                    if (state.linkStatus == LinkStatus.DISCONNECTED) {
                                        runCatching { RideForegroundService.stop(context) }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = KawahariPalette.TextSecondary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("End Route", fontFamily = KawahariFonts.Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KawahariPalette.TextSecondary)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = pillScroll.canScrollBackward,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(34.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(KawahariPalette.VoidBlack.copy(alpha = 0.92f), Color.Transparent),
                                ),
                            ),
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = pillScroll.canScrollForward,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(34.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, KawahariPalette.VoidBlack.copy(alpha = 0.95f)),
                                ),
                            ),
                    )
                }
            }

            AnimatedVisibility(visible = showAudioCard) {
                AudioOutputQuickCard(
                    status = audioStatus,
                    onSelectMode = { mode -> controller.setAudioOutputMode(mode) },
                    onTestVoice = { controller.voiceGuidance.speak("In 300 meters, turn right.") },
                )
            }

            if (hotspotOn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KawahariPalette.AmberAlert.copy(alpha = 0.14f))
                        .border(1.dp, KawahariPalette.AmberAlert, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = KawahariPalette.AmberAlert)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Turn Phone Hotspot OFF — Wi-Fi Direct cannot join the H2 SX while Hotspot is active.",
                        fontSize = 12.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                }
            }

            // 3. Sculpted H2 SX 864x320 TFT Mirror Bezel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1A242D), Color(0xFF070A0D))))
                    .border(
                        1.5.dp,
                        Brush.verticalGradient(listOf(KawahariPalette.KawasakiBright.copy(alpha = 0.75f), Color(0xFF1A2820))),
                        RoundedCornerShape(20.dp),
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (prefs.telemetryEnabled) {
                    BloomingShiftLedStrip(rpm = if (hasLiveBike) state.bike.rpm else 0)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(864f / 320f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color.Black)
                        .border(1.dp, Color(0xFF233827), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = preview
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Live 864x320 TFT Mirror",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                    } else {
                        Text("864×320 dash mirror ready", color = KawahariPalette.TextMuted, fontSize = 12.sp)
                    }
                }
            }

            // 4. Real Bike Telemetry Cluster (honest standby dashes when disconnected; hidden when Telemetry is OFF)
            AnimatedVisibility(visible = prefs.telemetryEnabled) {
                MachinedCard {
                    val gpsSpeedKmh = state.nav.currentLocation?.speedMps?.let { (it * 3.6f).toInt() }
                    H2TachometerCluster(
                        hasLiveBike = hasLiveBike,
                        rpm = if (hasLiveBike) state.bike.rpm else 0,
                        speedText = when {
                            hasLiveBike -> state.bike.wheelSpeedKmh.toString()
                            gpsSpeedKmh != null -> gpsSpeedKmh.toString()
                            else -> "—"
                        },
                        speedLabel = if (hasLiveBike) "KM/H" else "GPS KM/H",
                        gearLabel = if (hasLiveBike) state.bike.gearLabel else "—",
                        isShiftPoint = hasLiveBike && state.bike.isShiftPoint,
                        frameMs = metrics.renderMs + metrics.encodeMs,
                        jpegKb = metrics.jpegBytes / 1024,
                        fps = metrics.fps,
                    )
                }
            }

            // 5. Primary Action Deck (Connect H2 SX + Lock-Safe Background Run)
            MachinedCard(highlighted = state.linkStatus != LinkStatus.DISCONNECTED || serviceRunning) {
                Column {
                    SectionLabel("Direct Bike Link (Read-Only)")
                    Text(linkDetail, fontSize = 13.sp, color = KawahariPalette.TextPrimary)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val bikeArmed = state.linkStatus != LinkStatus.DISCONNECTED
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (!bikeArmed) {
                                val hasBt = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                                val hasNearby = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
                                if (!hasBt || !hasNearby) {
                                    onRequestBikePermissions()
                                } else {
                                    RideForegroundService.start(context, autoConnectBike = true)
                                }
                            } else {
                                controller.disconnectDash()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (bikeArmed) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.4f).height(52.dp),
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
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (serviceRunning) {
                                RideForegroundService.stop(context)
                            } else {
                                RideForegroundService.start(context, autoConnectBike = false)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.95f).height(52.dp),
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
            }

            // 6. Quick Dash Theme Selector
            MachinedCard {
                SectionLabel("Dash Theme (Pocket-Safe Auto Solar)")
                SegmentedPillRow(
                    items = DashThemeMode.entries,
                    selected = state.themeMode,
                    labelOf = {
                        when (it) {
                            DashThemeMode.AUTO_SOLAR -> "Solar"
                            DashThemeMode.DAY -> "Day"
                            DashThemeMode.NIGHT -> "Night"
                            DashThemeMode.SUN_HIGH_CONTRAST -> "Sun"
                        }
                    },
                    onSelect = { controller.setThemeMode(it) },
                )
            }

            // 7. Silent Ride Recorder & Post-Ride Summaries (only shown if recording enabled or summaries exist)
            if (prefs.autoRecordRides || recActive.isRecording || rideHistory.isNotEmpty()) {
                MachinedCard(highlighted = recActive.isRecording) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionLabel("Ride Recorder")
                            Text(
                                text = if (recActive.isRecording) {
                                    String.format(
                                        Locale.US,
                                        "REC • %.1f km • L %d° / R %d°",
                                        recActive.distanceMeters / 1000.0,
                                        recActive.maxLeanLeftDeg,
                                        recActive.maxLeanRightDeg,
                                    )
                                } else {
                                    "Auto-records above 10 km/h · 500 m privacy trim"
                                },
                                fontSize = 12.sp,
                                color = if (recActive.isRecording) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (recActive.isRecording) {
                                    controller.rideRecorder.finishAndSave(state.nav.activeRoute?.title)
                                } else {
                                    controller.rideRecorder.startManual()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = if (recActive.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                tint = if (recActive.isRecording) KawahariPalette.AmberAlert else KawahariPalette.Redline,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (recActive.isRecording) "SAVE" else "REC",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                        }
                    }

                    rideHistory.take(2).forEach { summary ->
                        RideSummaryCard(
                            summary = summary,
                            onShareGpx = {
                                val gpx = controller.rideRecorder.exportGpx(summary, privacyTrimMeters = 500.0)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/gpx+xml"
                                    putExtra(Intent.EXTRA_SUBJECT, "${summary.title}.gpx")
                                    putExtra(Intent.EXTRA_TEXT, gpx)
                                }
                                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Export Ride GPX")) }
                            },
                            onDelete = { controller.rideRecorder.deleteSummary(summary.id) },
                        )
                    }
                }
            }

            // 8. Optional Developer Bench Lab (strictly OFF by default, enabled only from Settings)
            if (prefs.showDeveloperBench) {
                MachinedCard {
                    SectionLabel("Developer Bench (Fake-Dash TCP & Switchgear)")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { controller.dispatchAction(DashAction.UP) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                        ) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "UP") }
                        OutlinedButton(
                            onClick = { controller.dispatchAction(DashAction.DOWN) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                        ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "DOWN") }
                        Button(
                            onClick = { controller.dispatchAction(DashAction.OK) },
                            colors = ButtonDefaults.buttonColors(containerColor = KawahariPalette.KawasakiDeep),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1.1f),
                        ) { Text("OK", fontFamily = KawahariFonts.Display, color = Color.White, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { controller.dispatchAction(DashAction.BACK) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                        ) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "BACK", modifier = Modifier.size(18.dp)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = fakeDashHost,
                            onValueChange = { fakeDashHost = it },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = KawahariPalette.KawasakiBright,
                                unfocusedBorderColor = KawahariPalette.HairlineBorder,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                if (state.linkStatus == LinkStatus.DISCONNECTED) controller.connectFakeDash(fakeDashHost.trim(), 7195)
                                else controller.disconnectDash()
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) { Text(if (state.linkStatus == LinkStatus.DISCONNECTED) "Link" else "Drop") }
                    }
                    OutlinedButton(
                        onClick = {
                            if (spikeSample.running) controller.spikeLogger.stop()
                            else controller.spikeLogger.start()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (spikeSample.running) {
                                "Stop CSV (${spikeSample.elapsedSec}s • ${spikeSample.batteryPct}% • ${String.format(Locale.US, "%.1f°C", spikeSample.batteryTempC)})"
                            } else {
                                "Start Locked Battery & Thermal CSV"
                            },
                        )
                    }
                    if (diagLog.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(KawahariPalette.VoidBlack)
                                .padding(8.dp),
                        ) {
                            diagLog.takeLast(6).forEach { line ->
                                Text(line, fontFamily = KawahariFonts.Mono, fontSize = 10.sp, color = KawahariPalette.KawasakiGreen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BloomingShiftLedStrip(rpm: Int) {
    val thresholds = listOf(8_000, 9_500, 10_500, 11_500, 12_200, 13_000)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        thresholds.forEachIndexed { idx, threshold ->
            val lit = rpm >= threshold
            val activeColor = when {
                idx >= 4 -> KawahariPalette.Redline
                idx >= 2 -> KawahariPalette.AmberAlert
                else -> KawahariPalette.KawasakiBright
            }
            Box(
                modifier = Modifier.weight(1f).height(9.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (lit) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                            .clip(CircleShape)
                            .background(activeColor.copy(alpha = 0.35f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (lit) activeColor else Color(0xFF1D2730)),
                )
            }
        }
    }
}

@Composable
private fun H2TachometerCluster(
    hasLiveBike: Boolean,
    rpm: Int,
    speedText: String,
    speedLabel: String,
    gearLabel: String,
    isShiftPoint: Boolean,
    frameMs: Float,
    jpegKb: Int,
    fps: Float,
) {
    val animRpm by animateFloatAsState(
        targetValue = rpm.coerceIn(0, 14_000).toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rpm-arc",
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Dedicated upper semi-circular RPM arc with ONLY hero SPEED cleanly nested inside its open center (zero overlap!)
        Box(
            modifier = Modifier.fillMaxWidth().height(118.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 10.dp.toPx()
                val diameter = minOf(size.width * 0.72f, (size.height - strokeW) * 1.92f)
                val arcSize = Size(diameter, diameter)
                val topLeft = Offset((size.width - diameter) / 2f, strokeW * 0.8f)
                val startAngle = 195f
                val totalSweep = 150f
                val redFraction = 12_000f / 14_000f

                drawArc(
                    color = if (KawahariPalette.isDark) Color(0xFF1A242E) else Color(0xFFD6E0EA),
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
                drawArc(
                    color = KawahariPalette.Redline.copy(alpha = 0.25f),
                    startAngle = startAngle + totalSweep * redFraction,
                    sweepAngle = totalSweep * (1f - redFraction),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )

                val frac = (animRpm / 14_000f).coerceIn(0f, 1f)
                val greenSweep = totalSweep * frac.coerceAtMost(redFraction)
                if (greenSweep > 0.5f) {
                    drawArc(
                        brush = Brush.horizontalGradient(
                            listOf(KawahariPalette.KawasakiDeep, KawahariPalette.KawasakiGreen, KawahariPalette.KawasakiBright),
                        ),
                        startAngle = startAngle,
                        sweepAngle = greenSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
                if (frac > redFraction) {
                    drawArc(
                        color = KawahariPalette.Redline,
                        startAngle = startAngle + totalSweep * redFraction,
                        sweepAngle = totalSweep * (frac - redFraction),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 2.dp),
            ) {
                Text(
                    text = speedText,
                    style = TextStyle(
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 56.sp,
                        fontFeatureSettings = "tnum",
                        color = KawahariPalette.TextPrimary,
                    ),
                )
                Text(
                    text = speedLabel,
                    fontFamily = KawahariFonts.Display,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }

        // Clean separated Gear & RPM telemetry tray below the arc — impossible to overlap on any screen size!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(KawahariPalette.VoidBlack)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = gearLabel,
                    style = TextStyle(
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 36.sp,
                        fontFeatureSettings = "tnum",
                        color = when {
                            !hasLiveBike -> KawahariPalette.TextMuted
                            isShiftPoint -> KawahariPalette.AmberAlert
                            else -> KawahariPalette.KawasakiBright
                        },
                    ),
                )
                Text("GEAR", fontFamily = KawahariFonts.Display, fontSize = 9.sp, letterSpacing = 1.2.sp, color = KawahariPalette.TextMuted)
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(KawahariPalette.HairlineBorder),
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasLiveBike) String.format(Locale.US, "%.1fk", rpm / 1000f) else "—",
                    style = TextStyle(
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        fontFeatureSettings = "tnum",
                        color = when {
                            !hasLiveBike -> KawahariPalette.TextMuted
                            rpm >= 12_000 -> KawahariPalette.Redline
                            else -> KawahariPalette.TextPrimary
                        },
                    ),
                )
                Text("RPM", fontFamily = KawahariFonts.Display, fontSize = 9.sp, letterSpacing = 1.2.sp, color = KawahariPalette.TextMuted)
            }
        }

        if (hasLiveBike) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.VoidBlack)
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TelemetryStat(String.format(Locale.US, "%.1f", frameMs), "render+jpg ms", KawahariPalette.RouteCyan)
                TelemetryStat("${jpegKb} KB", "frame size", KawahariPalette.TextPrimary)
                TelemetryStat(String.format(Locale.US, "%.0f", fps), "dash fps", KawahariPalette.KawasakiBright)
            }
        } else {
            Text(
                text = "Live RPM, gear & fuel telemetry activate automatically once linked to the H2 SX.",
                fontSize = 11.sp,
                color = KawahariPalette.TextMuted,
            )
        }
    }
}
