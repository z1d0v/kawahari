package io.github.z1d0v.kawahari.ui.settings

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.BuildConfig
import io.github.z1d0v.kawahari.R
import io.github.z1d0v.kawahari.RouteLineColor
import io.github.z1d0v.kawahari.core.model.AppLanguage
import io.github.z1d0v.kawahari.core.model.GuidanceVoiceStrings
import io.github.z1d0v.kawahari.core.model.UnitSystemPreference
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.service.AudioOutputMode
import io.github.z1d0v.kawahari.service.CrashReportStore
import io.github.z1d0v.kawahari.service.LocaleHelper
import io.github.z1d0v.kawahari.service.OemPowerHelper
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.KawahariToggleRow
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.SegmentedPillRow
import io.github.z1d0v.kawahari.ui.theme.StatusPill
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckItem
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckStrip
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndMapsScreen(
    container: AppContainer,
    initialSelectedRegionId: String? = null,
    onClose: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestBikePermissions: () -> Unit = onRequestPermissions,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val controller = container.rideController
    val prefs by controller.prefs.collectAsState()
    val rideState by controller.state.collectAsState()
    val progress by container.mapPackDownloader.progress.collectAsState()
    val gnssActive by controller.gnssLocation.active.collectAsState()
    val liveLocation by controller.gnssLocation.location.collectAsState()
    val gpsProvider by controller.gnssLocation.providerName.collectAsState()
    val audioStatus by controller.voiceGuidance.routeStatus.collectAsState()
    val bikeInfo by controller.bikeInfo.collectAsState()
    val diagLog by container.dashLink.diagnosticLog.collectAsState()
    val scope = rememberCoroutineScope()

    var refreshNonce by remember { mutableIntStateOf(0) }
    var showSafetyDialog by remember { mutableStateOf(false) }
    val powerStatus = remember(refreshNonce) { OemPowerHelper.inspect(context) }
    val copiedLabel = stringResource(R.string.action_copied)
    val logsBytes = remember(refreshNonce) { controller.rideRecorder.storedLogsBytes() }
    val logsCount = remember(refreshNonce) { controller.rideRecorder.storedLogsCount() }
    val statuses = remember(refreshNonce, progress.active) {
        container.mapPackManager.allRegionStatuses()
    }
    val usedBytes = remember(refreshNonce, progress.active) {
        container.mapPackManager.totalUsedBytes()
    }
    val freeBytes = remember(refreshNonce, progress.active) {
        runCatching { StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
    }

    LaunchedEffect(Unit) {
        if (controller.gnssLocation.hasLocationPermission() && prefs.useLiveGnss && !gnssActive) {
            controller.gnssLocation.start()
        }
    }

    fun hasPerm(p: String): Boolean =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    val hasFineLoc = hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)
    val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) hasPerm(Manifest.permission.BLUETOOTH_CONNECT) else true
    val hasWifiNearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) hasPerm(Manifest.permission.NEARBY_WIFI_DEVICES) else true
    val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) hasPerm(Manifest.permission.POST_NOTIFICATIONS) else true
    val navPermsOk = hasFineLoc && hasNotif
    val bikePermsOk = hasBt && hasWifiNearby

    fun triggerDownload(region: RegionSpec, customServerUrl: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            container.mapPackDownloader.downloadRegion(
                region = region,
                customServerUrl = customServerUrl.takeIf { it.startsWith("http") },
            )
            refreshNonce++
        }
    }

    fun triggerDelete(status: RegionCoverageStatus) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val coveringPack = status.coveredByPackId
            if (coveringPack != null && coveringPack != status.region.id && coveringPack != "_routing") {
                container.mapPackManager.deletePack(coveringPack)
            } else {
                container.mapPackManager.deleteRegion(status.region)
            }
            refreshNonce++
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header with Back button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClose()
                },
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.CarbonSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp)),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = KawahariPalette.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    fontFamily = KawahariFonts.Display,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    fontSize = 12.sp,
                    color = KawahariPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showSafetyDialog) {
            AlertDialog(
                onDismissRequest = { showSafetyDialog = false },
                containerColor = KawahariPalette.CarbonSurface,
                titleContentColor = KawahariPalette.TextPrimary,
                textContentColor = KawahariPalette.TextSecondary,
                title = {
                    Text(
                        text = stringResource(R.string.safety_dialog_title),
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.safety_dialog_body),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { showSafetyDialog = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KawahariPalette.KawasakiBright,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_close),
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
            )
        }

        // Only surface permission prompt card when a permission is actually missing!
        if (!navPermsOk || !bikePermsOk) {
            MachinedCard(highlighted = !hasFineLoc) {
                SectionLabel(stringResource(R.string.settings_permissions))
                TelemetryCheckStrip(
                    items = listOf(
                        TelemetryCheckItem("GPS", hasFineLoc, warnWhenFalse = true),
                        TelemetryCheckItem("Notify", hasNotif, warnWhenFalse = false),
                        TelemetryCheckItem("BT Dash", hasBt, warnWhenFalse = true),
                        TelemetryCheckItem("Wi-Fi P2P", hasWifiNearby, warnWhenFalse = true),
                    ),
                )
                if (!navPermsOk) {
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KawahariPalette.KawasakiBright,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.settings_grant_loc_notif),
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onRequestBikePermissions,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.settings_grant_bike_perms),
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 1. Offline Maps & Global Routing (Collapsed by default, expands on demand!)
        OfflineMapsSection(
            statuses = statuses,
            initialSelectedRegionId = initialSelectedRegionId,
            hasFineLoc = hasFineLoc,
            gpsProvider = gpsProvider,
            liveLocation = liveLocation,
            progress = progress,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            statusForRegion = { spec -> container.mapPackManager.statusFor(spec) },
            onRequestPermissions = onRequestPermissions,
            onDownloadRegion = { region, serverUrl -> triggerDownload(region, serverUrl) },
            onDeleteRegion = { status -> triggerDelete(status) },
            onSyncFullPackFromManifest = { manifestUrl ->
                scope.launch {
                    container.mapPackDownloader.downloadFullPackFromManifest(manifestUrl)
                    refreshNonce++
                }
            },
        )

        // 2. Language & Measurement Units
        val unitAutoLabel = stringResource(R.string.unit_auto_bike)
        val unitMetricLabel = stringResource(R.string.unit_metric)
        val unitUsLabel = stringResource(R.string.unit_imperial_us)
        val unitUkLabel = stringResource(R.string.unit_imperial_uk)
        val langSystemLabel = stringResource(R.string.settings_language_system)
        MachinedCard {
            SectionLabel(stringResource(R.string.settings_region_units_section))

            Text(
                text = stringResource(R.string.settings_units_label),
                fontSize = 12.sp,
                color = KawahariPalette.TextSecondary,
            )
            SegmentedPillRow(
                items = UnitSystemPreference.entries,
                selected = prefs.unitSystem,
                labelOf = {
                    when (it) {
                        UnitSystemPreference.AUTO_FROM_BIKE -> unitAutoLabel
                        UnitSystemPreference.METRIC -> unitMetricLabel
                        UnitSystemPreference.IMPERIAL_US -> unitUsLabel
                        UnitSystemPreference.IMPERIAL_UK -> unitUkLabel
                    }
                },
                onSelect = { u -> controller.updatePreferences { it.copy(unitSystem = u) } },
            )
            if (prefs.unitSystem == UnitSystemPreference.AUTO_FROM_BIKE) {
                Text(
                    text = stringResource(R.string.settings_units_auto_hint),
                    fontSize = 11.sp,
                    color = KawahariPalette.TextMuted,
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)

            Text(
                text = stringResource(R.string.settings_language_label),
                fontSize = 12.sp,
                color = KawahariPalette.TextSecondary,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppLanguage.entries.forEach { lang ->
                    val selected = prefs.appLanguage == lang
                    val chipLabel = if (lang == AppLanguage.SYSTEM) langSystemLabel else lang.nativeLabel
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) KawahariPalette.KawasakiTint else KawahariPalette.VoidBlack)
                            .border(
                                width = 1.dp,
                                color = if (selected) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.updatePreferences { it.copy(appLanguage = lang) }
                                (context as? Activity)?.let { act ->
                                    LocaleHelper.applyLanguage(act, lang)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = chipLabel,
                            fontFamily = KawahariFonts.Display,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 3. Map & Appearance
        val themeSystemLabel = stringResource(R.string.theme_system)
        val themeLightLabel = stringResource(R.string.theme_light)
        val themeDarkLabel = stringResource(R.string.theme_dark)
        val colorBlueLabel = stringResource(R.string.route_color_blue)
        val colorGreenLabel = stringResource(R.string.route_color_green)
        MachinedCard {
            SectionLabel(stringResource(R.string.settings_appearance_section))
            SegmentedPillRow(
                items = AppThemeMode.entries,
                selected = prefs.appThemeMode,
                labelOf = {
                    when (it) {
                        AppThemeMode.SYSTEM -> themeSystemLabel
                        AppThemeMode.LIGHT -> themeLightLabel
                        AppThemeMode.DARK -> themeDarkLabel
                    }
                },
                onSelect = { mode -> controller.updatePreferences { it.copy(appThemeMode = mode) } },
            )

            SectionLabel(stringResource(R.string.settings_route_color))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RouteLineColor.entries.forEachIndexed { idx, colorOpt ->
                    if (idx > 0) {
                        Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                    }
                    val selected = prefs.routeLineColor == colorOpt
                    val swatch = if (colorOpt == RouteLineColor.BLUE) KawahariPalette.RouteCyan else KawahariPalette.KawasakiBright
                    val label = if (colorOpt == RouteLineColor.BLUE) colorBlueLabel else colorGreenLabel
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) KawahariPalette.ElevatedSlate else Color.Transparent)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.updatePreferences { it.copy(routeLineColor = colorOpt) }
                            }
                            .padding(vertical = 9.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(swatch),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            fontFamily = KawahariFonts.Display,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_show_businesses),
                subtitle = stringResource(R.string.settings_show_businesses_sub),
                checked = prefs.showBusinesses,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(showBusinesses = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_live_gnss),
                subtitle = if (gnssActive) "${stringResource(R.string.status_active)} · ${gpsProvider.uppercase()}" else stringResource(R.string.settings_live_gnss_sub),
                checked = prefs.useLiveGnss,
                onCheckedChange = { enabled ->
                    controller.updatePreferences { it.copy(useLiveGnss = enabled) }
                    if (enabled) controller.gnssLocation.start() else controller.gnssLocation.stop()
                },
            )
        }

        // 4. Unified Voice & Guidance Card (Audio Output + Intercom Lead-In + Chatty + Walk Haptics)
        val audioAutoLabel = stringResource(R.string.audio_auto)
        val audioBtLabel = stringResource(R.string.audio_bt)
        val audioSpeakerLabel = stringResource(R.string.audio_speaker)
        val audioMutedLabel = stringResource(R.string.audio_muted)
        MachinedCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = when {
                            audioStatus.isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                            audioStatus.isBluetoothActive -> Icons.Rounded.BluetoothAudio
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = null,
                        tint = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(stringResource(R.string.settings_voice_section))
                        Text(
                            text = audioStatus.connectedBtName?.let { "Bluetooth · $it" } ?: audioStatus.activeLabel,
                            fontSize = 12.sp,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = if (audioStatus.isMuted) stringResource(R.string.status_muted) else stringResource(R.string.status_active),
                    dotColor = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                )
            }

            SegmentedPillRow(
                items = AudioOutputMode.entries,
                selected = audioStatus.mode,
                labelOf = {
                    when (it) {
                        AudioOutputMode.AUTO -> audioAutoLabel
                        AudioOutputMode.BLUETOOTH_INTERCOM -> audioBtLabel
                        AudioOutputMode.PHONE_SPEAKER -> audioSpeakerLabel
                        AudioOutputMode.MUTED -> audioMutedLabel
                    }
                },
                onSelect = { mode -> controller.setAudioOutputMode(mode) },
            )

            OutlinedButton(
                onClick = {
                    controller.voiceGuidance.speak(
                        GuidanceVoiceStrings.testPrompt(prefs.appLanguage, rideState.displayUnits),
                    )
                },
                enabled = !audioStatus.isMuted,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (audioStatus.isMuted) stringResource(R.string.settings_voice_muted_btn) else stringResource(R.string.settings_test_voice),
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    color = if (audioStatus.isMuted) KawahariPalette.TextMuted else KawahariPalette.KawasakiBright,
                    maxLines = 1,
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_bt_leadin),
                subtitle = stringResource(R.string.settings_bt_leadin_sub),
                checked = prefs.intercomLeadInMs > 0L,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(intercomLeadInMs = if (on) 300L else 0L) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_less_chatty),
                subtitle = stringResource(R.string.settings_less_chatty_sub),
                checked = prefs.lessChattyVoice,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(lessChattyVoice = on) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_walk_haptics),
                subtitle = stringResource(R.string.settings_walk_haptics_sub),
                checked = prefs.walkPocketHaptics,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(walkPocketHaptics = on) } },
            )
        }

        // 5. Compatible Bike Sync, Background Resilience & Ride Recording
        val autoSpeedLabel = NavFormatters.formatSpeedKmh(10, rideState.displayUnits)
        val privacyTrimLabel = NavFormatters.formatDistanceMeters(500, rideState.displayUnits)
        MachinedCard {
            SectionLabel(stringResource(R.string.settings_bike_section))

            KawahariToggleRow(
                title = stringResource(R.string.settings_auto_clock),
                subtitle = stringResource(R.string.settings_auto_clock_sub),
                checked = prefs.autoSyncBikeClock,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(autoSyncBikeClock = on) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_telemetry),
                subtitle = stringResource(R.string.settings_telemetry_sub),
                checked = prefs.telemetryEnabled,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(telemetryEnabled = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        OemPowerHelper.openBatterySettings(context)
                        refreshNonce++
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_battery_row),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = KawahariPalette.TextPrimary,
                    )
                    Text(
                        text = if (powerStatus.ignoringBatteryOptimizations) {
                            stringResource(R.string.settings_battery_ok)
                        } else {
                            stringResource(R.string.settings_battery_warn, powerStatus.oem.displayName)
                        },
                        fontSize = 11.sp,
                        color = if (powerStatus.shouldPromptUnrestricted) KawahariPalette.AmberAlert else KawahariPalette.TextSecondary,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (powerStatus.shouldPromptUnrestricted) KawahariPalette.AmberAlert else KawahariPalette.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_auto_record, autoSpeedLabel),
                subtitle = stringResource(R.string.settings_auto_record_sub, privacyTrimLabel),
                checked = prefs.autoRecordRides,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(autoRecordRides = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = stringResource(R.string.settings_log_file),
                subtitle = if (prefs.logTelemetryToFile) {
                    "CSV + GPX ($logsCount files · ${NavFormatters.formatStorageBytes(logsBytes)})"
                } else {
                    stringResource(R.string.settings_log_file_off)
                },
                checked = prefs.logTelemetryToFile,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(logTelemetryToFile = enabled) } },
            )

            if (logsCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_logs),
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.Redline,
                        maxLines = 1,
                        modifier = Modifier
                            .clickable {
                                controller.rideRecorder.clearStoredLogs()
                                refreshNonce++
                            }
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }

        // 6. Collapsible Bike Diagnostics & Info (Zero VIN) + Studio About Ledger
        BikeInfoCard(bikeInfo = bikeInfo, units = rideState.displayUnits)
        AboutStudioSection(
            appVersion = BuildConfig.VERSION_NAME,
            onCopyDiagnostics = {
                val bundle = CrashReportStore.buildSupportBundle(
                    context = context,
                    bikeInfo = bikeInfo,
                    recentDiagLines = diagLog,
                )
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Kawahari Diagnostics", bundle))
                Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
            },
            onOpenSafetyNotice = { showSafetyDialog = true },
        )
    }
}
