package io.github.z1d0v.kawahari.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.service.AudioOutputMode
import io.github.z1d0v.kawahari.service.AudioRouteStatus
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.SegmentedPillRow
import io.github.z1d0v.kawahari.ui.theme.StatusPill

/**
 * Reusable Audio Output Status & Selector card surfaced both in Settings
 * and directly from the Cockpit / Plan quick pills.
 */
@Composable
fun AudioOutputQuickCard(
    status: AudioRouteStatus,
    onSelectMode: (AudioOutputMode) -> Unit,
    onTestVoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MachinedCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = when {
                        status.isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                        status.isBluetoothActive -> Icons.Rounded.BluetoothAudio
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = null,
                    tint = if (status.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel("Voice Audio Output")
                    Text(
                        text = status.connectedBtName?.let { "Bluetooth · $it" } ?: status.activeLabel,
                        fontSize = 12.sp,
                        color = KawahariPalette.TextPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = if (status.isMuted) "MUTED" else "ACTIVE",
                dotColor = if (status.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
            )
        }

        SegmentedPillRow(
            items = AudioOutputMode.entries,
            selected = status.mode,
            labelOf = { it.label },
            onSelect = onSelectMode,
        )

        OutlinedButton(
            onClick = onTestVoice,
            enabled = !status.isMuted,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (status.isMuted) "Voice Muted" else "Test Voice Prompt",
                fontFamily = KawahariFonts.Display,
                fontWeight = FontWeight.SemiBold,
                color = if (status.isMuted) KawahariPalette.TextMuted else KawahariPalette.KawasakiBright,
            )
        }
    }
}
