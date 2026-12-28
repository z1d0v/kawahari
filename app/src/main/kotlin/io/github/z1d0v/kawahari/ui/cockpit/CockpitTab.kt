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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.R
import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.dash.link.BikePreflightInspector
import io.github.z1d0v.kawahari.dash.link.BikePreflightState
import io.github.z1d0v.kawahari.service.BikeCompanionHelper
import io.github.z1d0v.kawahari.service.OemPowerHelper
import io.github.z1d0v.kawahari.service.RideForegroundService
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.common.RideSummaryCard
import io.github.z1d0v.kawahari.ui.settings.BikeSetupCard
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariLogoMark
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.SegmentedPillRow
import java.util.Locale

@Composable
fun CockpitTab(
    container: AppContainer,
    autoWakeNonce: Int = 0,
    onOpenSettings: () -> Unit,
    onRequestBikePermissions: () -> Unit = {},
    onEnableAutoWake: () -> Unit = {},
    onManualConnectStarted: () -> Unit = {},
) {
    val controller = container.rideController
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    DisposableEffect(controller.framePipeline, lifecycleOwner) {
        val started = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        controller.framePipeline.setPreviewVisible(started)
        val previewObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> controller.framePipeline.setPreviewVisible(true)
                Lifecycle.Event.ON_STOP -> controller.framePipeline.setPreviewVisible(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(previewObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(previewObserver)
            controller.framePipeline.setPreviewVisible(false)
        }
    }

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
    val bikeInfo by controller.bikeInfo.collectAsState()
    val preview by controller.framePipeline.previewBitmap.collectAsState()
    val metrics by controller.framePipeline.metrics.collectAsState()
    val linkDetail by controller.dashLink.statusDetail.collectAsState()
    val diagLog by controller.dashLink.diagnosticLog.collectAsState()
    val recActive by controller.rideRecorder.active.collectAsState()
    val rideHistory by controller.rideRecorder.history.collectAsState()

    var showLinkLog by remember { mutableStateOf(false) }
    var showWifiDropDialog by remember { mutableStateOf(false) }
    var waitingForWifiDrop by remember { mutableStateOf(false) }
    val preflight: BikePreflightState = remember(state.linkStatus, radioRefreshTick) {
        BikePreflightInspector.inspect(context, hotspotOn = controller.dashLink.isHotspotWarningActive())
    }
    val autoWakeSupported = remember { BikeCompanionHelper.isSupported() }
    val autoWakeEnabled = remember(radioRefreshTick, autoWakeNonce) {
        BikeCompanionHelper.isAutoWakeEnabled(context)
    }
    val oemPowerStatus = remember(radioRefreshTick) {
        OemPowerHelper.inspect(context)
    }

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
        onManualConnectStarted()
        if (!preflight.hasBikePermissions) {
            onRequestBikePermissions()
        } else {
            RideForegroundService.start(context, autoConnectBike = true)
        }
    }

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
    val isConnected = state.linkStatus == LinkStatus.CONNECTED

    Box(modifier = Modifier.fillMaxSize()) {
        val topGlow = if (KawahariPalette.isDark) Color(0xFF14351C) else KawahariPalette.EmeraldGlow.copy(alpha = 0.45f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(topGlow, Color.Transparent),
                        center = Offset(540f, 0f),
                        radius = 740f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Clean Brand Header + Settings Gear (zero duplicated connection status)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    KawahariLogoMark(size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "KAWAHARI",
                                fontFamily = KawahariFonts.Display,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.0.sp,
                                color = KawahariPalette.TextPrimary,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "川針",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = KawahariPalette.KawasakiBright,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = state.nav.activeRoute?.title?.let { "ACTIVE ROUTE · $it" } ?: "NINJA H2 SX · 864×320 COCKPIT",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 10.sp,
                            letterSpacing = 1.0.sp,
                            color = KawahariPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettings()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KawahariPalette.ElevatedSlate)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings and offline maps",
                        tint = KawahariPalette.TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            if (preflight.hotspotOn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(KawahariPalette.AmberAlert.copy(alpha = 0.14f))
                        .border(1.dp, KawahariPalette.AmberAlert, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = KawahariPalette.AmberAlert, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Turn Phone Hotspot OFF so H2 SX Wi-Fi Direct can connect",
                        fontSize = 11.sp,
                        color = KawahariPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 2. When not yet connected, surface H2 SX Dash Link card first (zero scroll)
            if (!isConnected) {
                BikeLinkControlCard(
                    linkStatus = state.linkStatus,
                    linkDetail = linkDetail,
                    preflight = preflight,
                    oemPowerStatus = oemPowerStatus,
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
                    onOpenBatterySettings = { OemPowerHelper.openBatterySettings(context) },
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
                )
            }

            // 3. Integrated H2 SX 864×320 TFT Mirror Bezel + Immediate Dash Theme Switcher
            val activeColors = KawahariPalette.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(activeColors.cardTop, Color(0xFF070A0D))))
                    .border(
                        1.dp,
                        Brush.verticalGradient(listOf(activeColors.cardBorderTop, KawahariPalette.HairlineBorder)),
                        RoundedCornerShape(12.dp),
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
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                        .border(1.dp, Color(0xFF233827), RoundedCornerShape(8.dp)),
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
                        Text(
                            text = "864×320 dash mirror ready",
                            color = KawahariPalette.TextMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }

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

            // 4. Real Bike Telemetry Cluster
            AnimatedVisibility(visible = prefs.telemetryEnabled) {
                MachinedCard {
                    val gpsSpeedKmh = state.nav.currentLocation?.speedMps?.let { (it * 3.6f).toInt() }
                    val rawSpeedKmh = if (hasLiveBike) state.bike.wheelSpeedKmh else gpsSpeedKmh
                    val unitTag = NavFormatters.speedUnitLabel(state.displayUnits).uppercase()
                    H2TachometerCluster(
                        hasLiveBike = hasLiveBike,
                        rpm = if (hasLiveBike) state.bike.rpm else 0,
                        speedText = rawSpeedKmh?.let { NavFormatters.formatSpeedValue(it, state.displayUnits).toString() } ?: "—",
                        speedLabel = if (hasLiveBike) unitTag else "GPS $unitTag",
                        gearLabel = if (hasLiveBike) state.bike.gearLabel else "—",
                        isShiftPoint = hasLiveBike && state.bike.isShiftPoint,
                        frameMs = metrics.renderMs + metrics.encodeMs,
                        jpegKb = metrics.jpegBytes / 1024,
                        fps = metrics.fps,
                    )
                }
            }

            // When connected, keep link controls right below live mirror + tachometer
            if (isConnected) {
                BikeLinkControlCard(
                    linkStatus = state.linkStatus,
                    linkDetail = linkDetail,
                    preflight = preflight,
                    oemPowerStatus = oemPowerStatus,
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
                    onOpenBatterySettings = { OemPowerHelper.openBatterySettings(context) },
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
                )
            }

            // 5. Persisted Mode, Powertrain & KECS Electronic Suspension Status
            BikeSetupCard(
                bikeInfo = bikeInfo,
                isLive = isConnected,
            )

            // 6. Silent Ride Recorder & Post-Ride Summaries
            if (prefs.autoRecordRides || recActive.isRecording || rideHistory.isNotEmpty()) {
                MachinedCard(highlighted = recActive.isRecording) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            SectionLabel(stringResource(R.string.cockpit_recent_rides))
                            val autoSpeedText = NavFormatters.formatSpeedKmh(10, state.displayUnits)
                            val trimDistText = NavFormatters.formatDistanceMeters(500, state.displayUnits)
                            Text(
                                text = if (recActive.isRecording) {
                                    "REC · ${NavFormatters.formatPreciseDistanceMeters(recActive.distanceMeters.toInt(), state.displayUnits)} · L ${recActive.maxLeanLeftDeg}° / R ${recActive.maxLeanRightDeg}°"
                                } else {
                                    stringResource(R.string.cockpit_auto_record_hint, autoSpeedText, trimDistText)
                                },
                                fontSize = 12.sp,
                                color = if (recActive.isRecording) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                                maxLines = 1,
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
        }
    }
}
