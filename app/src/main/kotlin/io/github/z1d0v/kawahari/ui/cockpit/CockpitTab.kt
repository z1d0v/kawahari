package io.github.z1d0v.kawahari.ui.cockpit

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.dash.link.BikePreflightInspector
import io.github.z1d0v.kawahari.dash.link.BikePreflightState
import io.github.z1d0v.kawahari.service.BikeCompanionHelper
import io.github.z1d0v.kawahari.service.RideForegroundService
import io.github.z1d0v.kawahari.ui.common.AudioOutputQuickCard
import io.github.z1d0v.kawahari.ui.common.RideSummaryCard
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariLogoMark
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.SegmentedPillRow
import io.github.z1d0v.kawahari.ui.theme.StatusPill
import java.util.Locale

@Composable
fun CockpitTab(
    container: AppContainer,
    autoWakeNonce: Int = 0,
    onOpenSettings: () -> Unit,
    onOpenPhoneRideView: () -> Unit,
    onRequestBikePermissions: () -> Unit = {},
    onEnableAutoWake: () -> Unit = {},
) {
    val controller = container.rideController
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    DisposableEffect(controller.framePipeline) {
        controller.framePipeline.setPreviewVisible(true)
        onDispose {
            controller.framePipeline.setPreviewVisible(false)
        }
    }

    // Re-read Bluetooth / Wi-Fi / paired H2 SX status immediately on resume AND live Wi-Fi network changes
    var radioRefreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) radioRefreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post { radioRefreshTick++ }
            }
            override fun onLost(network: Network) {
                mainHandler.post { radioRefreshTick++ }
            }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                mainHandler.post { radioRefreshTick++ }
            }
        }
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val registered = runCatching {
            cm?.registerNetworkCallback(req, callback)
            cm != null
        }.getOrDefault(false)
        onDispose {
            if (registered) runCatching { cm?.unregisterNetworkCallback(callback) }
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
    var showLinkLog by remember { mutableStateOf(true) }
    var showWifiDropDialog by remember { mutableStateOf(false) }
    var waitingForWifiDrop by remember { mutableStateOf(false) }
    val preflight: BikePreflightState = remember(state.linkStatus, radioRefreshTick) {
        BikePreflightInspector.inspect(context, hotspotOn = controller.dashLink.isHotspotWarningActive())
    }
    val autoWakeSupported = remember { BikeCompanionHelper.isSupported() }
    val autoWakeEnabled = remember(radioRefreshTick, autoWakeNonce) {
        BikeCompanionHelper.isAutoWakeEnabled(context)
    }
    val hotspotOn = preflight.hotspotOn

    fun openWifiDisconnectPanel() {
        val openedPanel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.startActivity(Intent(Settings.Panel.ACTION_WIFI))
                true
            }.getOrDefault(false)
        } else false
        if (!openedPanel) {
            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }
    }

    fun startBikeConnectionNow() {
        showLinkLog = true
        if (!preflight.hasBikePermissions) {
            onRequestBikePermissions()
        } else {
            RideForegroundService.start(context, autoConnectBike = true)
        }
    }

    // Automatically proceed with H2 SX connection the moment the user drops their home/garage Wi-Fi network!
    LaunchedEffect(preflight.wifiNetworkConnected, preflight.wifiEnabled, waitingForWifiDrop) {
        if (waitingForWifiDrop && preflight.wifiEnabled && !preflight.wifiNetworkConnected) {
            waitingForWifiDrop = false
            showWifiDropDialog = false
            Toast.makeText(context, "Wi-Fi network dropped — connecting to H2 SX…", Toast.LENGTH_SHORT).show()
            startBikeConnectionNow()
        }
    }

    if (showWifiDropDialog) {
        val netLabel = preflight.wifiNetworkName?.let { "\"$it\"" } ?: "a Wi-Fi network"
        AlertDialog(
            onDismissRequest = {
                showWifiDropDialog = false
                waitingForWifiDrop = false
            },
            containerColor = KawahariPalette.CarbonSurface,
            titleContentColor = KawahariPalette.TextPrimary,
            textContentColor = KawahariPalette.TextSecondary,
            title = {
                Text(
                    text = "Disconnect from Wi-Fi network",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Your phone is currently connected to $netLabel. The Ninja H2 SX uses Wi-Fi Direct, which won't connect reliably while joined to another Wi-Fi network.\n\nKeep Wi-Fi turned ON, disconnect from $netLabel, and Kawahari will proceed automatically as soon as it drops.",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        waitingForWifiDrop = true
                        openWifiDisconnectPanel()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KawahariPalette.KawasakiBright,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Open Wi-Fi Settings", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showWifiDropDialog = false
                        waitingForWifiDrop = false
                        startBikeConnectionNow()
                    },
                ) {
                    Text("Try Anyway", color = KawahariPalette.TextSecondary)
                }
            },
        )
    }

    fun copyDiagLog() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Kawahari Connection Log", diagLog.joinToString("\n")))
        Toast.makeText(context, "Connection log copied", Toast.LENGTH_SHORT).show()
    }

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
                .statusBarsPadding()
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

            val isConnected = state.linkStatus == LinkStatus.CONNECTED

            // 3. When NOT connected yet, put the H2 SX Bike Connection Card RIGHT AT THE TOP (zero scrolling!)
            if (!isConnected) {
                BikeLinkControlCard(
                    linkStatus = state.linkStatus,
                    linkDetail = linkDetail,
                    serviceRunning = serviceRunning,
                    preflight = preflight,
                    autoWakeSupported = autoWakeSupported,
                    autoWakeEnabled = autoWakeEnabled,
                    diagLog = diagLog,
                    showLog = showLinkLog,
                    onToggleLog = { showLinkLog = !showLinkLog },
                    onCopyLog = ::copyDiagLog,
                    onEnableAutoWake = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEnableAutoWake()
                    },
                    onOpenBluetoothSettings = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    },
                    onOpenWifiSettings = {
                        if (preflight.wifiNetworkConnected) {
                            waitingForWifiDrop = true
                            showWifiDropDialog = true
                        } else {
                            openWifiDisconnectPanel()
                        }
                    },
                    onOpenSpinAppSettings = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", BikePreflightInspector.STOCK_SPIN_PACKAGE, null)
                                },
                            )
                        }
                    },
                    onConnectOrDisconnect = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val bikeArmed = state.linkStatus != LinkStatus.DISCONNECTED
                        if (!bikeArmed) {
                            if (preflight.wifiNetworkConnected) {
                                waitingForWifiDrop = true
                                showWifiDropDialog = true
                            } else {
                                startBikeConnectionNow()
                            }
                        } else {
                            controller.disconnectDash()
                            if (state.nav.activeRoute == null) {
                                runCatching { RideForegroundService.stop(context) }
                            }
                        }
                    },
                    onToggleLockRun = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (serviceRunning) {
                            RideForegroundService.stop(context)
                        } else {
                            RideForegroundService.start(context, autoConnectBike = false)
                        }
                    },
                )
            }

            // 4. Sculpted H2 SX 864x320 TFT Mirror Bezel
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

            // 5. Real Bike Telemetry Cluster (honest standby dashes when disconnected; hidden when Telemetry is OFF)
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

            // When CONNECTED, keep the live link card right below the mirror + live tachometer
            if (isConnected) {
                BikeLinkControlCard(
                    linkStatus = state.linkStatus,
                    linkDetail = linkDetail,
                    serviceRunning = serviceRunning,
                    preflight = preflight,
                    autoWakeSupported = autoWakeSupported,
                    autoWakeEnabled = autoWakeEnabled,
                    diagLog = diagLog,
                    showLog = showLinkLog,
                    onToggleLog = { showLinkLog = !showLinkLog },
                    onCopyLog = ::copyDiagLog,
                    onEnableAutoWake = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEnableAutoWake()
                    },
                    onOpenBluetoothSettings = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    },
                    onOpenWifiSettings = { openWifiDisconnectPanel() },
                    onOpenSpinAppSettings = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", BikePreflightInspector.STOCK_SPIN_PACKAGE, null)
                                },
                            )
                        }
                    },
                    onConnectOrDisconnect = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.disconnectDash()
                        if (state.nav.activeRoute == null) {
                            runCatching { RideForegroundService.stop(context) }
                        }
                    },
                    onToggleLockRun = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (serviceRunning) {
                            RideForegroundService.stop(context)
                        } else {
                            RideForegroundService.start(context, autoConnectBike = false)
                        }
                    },
                )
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
