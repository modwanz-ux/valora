package com.valora.music.feature.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.music.R
import com.valora.music.feature.sound.stem.StemChannelState
import com.valora.music.feature.sound.stem.StemManager
import com.valora.music.feature.sound.stem.StemMixState
import com.valora.music.feature.sound.stem.StemTrack
import com.valora.music.ui.components.AuSlider
import com.valora.music.ui.theme.Au
import kotlin.math.roundToInt

/**
 * Pure On-Device Real-Time 6-Stem Spectral Mixer (No AI, No Server):
 * - VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER powered by 2048-point STFT + HPSS + Complex Stereo Coherence.
 * - Auto Solo: tap any stem icon/name to isolate it immediately; tap again to restore previous mix.
 * - Independent 0-100% sliders, Mute (M), multi-stem Solo (S), Master Volume, and Presets.
 */
@Composable
fun StemMixerDialog(onDismiss: () -> Unit) {
    val mixState by StemManager.mixState.collectAsState()
    val dspEnabled by StemManager.dspEnabled.collectAsState()
    val songTitle by StemManager.songTitle.collectAsState()
    val c = Au.colors

    com.valora.music.ui.theme.IosAlert(
        stringResource(R.string.stem_mixer_title),
        null,
        listOf(com.valora.music.ui.theme.PopAction(stringResource(R.string.sound_ok), preferred = true) {}),
        onDismiss,
        bodyPadded = false,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(com.valora.music.ui.theme.hairlineDp())
                .background(com.valora.music.ui.theme.IosPop.hairline(c.dark)),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Song title & live ON/OFF toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = songTitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.stem_no_song),
                        style = Au.type.item.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (dspEnabled) stringResource(R.string.stem_badge_instant) else stringResource(R.string.stem_badge_bypassed),
                        style = Au.type.small.copy(fontSize = 11.5.sp),
                        color = if (dspEnabled) Color(0xFF4EE0B5) else c.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = dspEnabled,
                    onCheckedChange = { StemManager.setDspEnabled(it) },
                )
            }

            // Quick Presets: Original, Karaoke, Vocals, No Drums
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val mv = mixState.masterVolume
                PresetChip(stringResource(R.string.stem_preset_original)) { StemManager.applyPreset(StemMixState.original(mv)) }
                PresetChip(stringResource(R.string.stem_preset_karaoke)) { StemManager.applyPreset(StemMixState.karaoke(mv)) }
                PresetChip(stringResource(R.string.stem_preset_vocals)) { StemManager.applyPreset(StemMixState.vocalsOnly(mv)) }
                PresetChip(stringResource(R.string.stem_preset_no_drums)) { StemManager.applyPreset(StemMixState.noDrums(mv)) }
            }

            // Master Volume slider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.055f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.stem_master_volume),
                        tint = c.text,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.stem_master_volume),
                        style = Au.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = c.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(mixState.masterVolume * 100f).roundToInt()}%",
                        style = Au.type.small.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                        color = c.text,
                    )
                }
                Spacer(Modifier.height(4.dp))
                AuSlider(
                    value = mixState.masterVolume,
                    onValueChange = { StemManager.setMasterVolume(it) },
                    valueRange = 0f..1f,
                    activeColor = c.text,
                    inactiveColor = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Auto Solo hint
            Text(
                text = stringResource(R.string.stem_auto_solo_hint),
                style = Au.type.small.copy(fontSize = 11.sp),
                color = c.muted,
            )

            // 6 Stem Channel Faders: VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StemTrack.entries.forEach { track ->
                    StemChannelRow(
                        track = track,
                        state = mixState.channel(track),
                        effectiveGain = mixState.effectiveGain(track),
                        isAutoSolo = mixState.autoSoloTrack == track,
                        isSoloActive = mixState.isEffectivelySoloed(track),
                        onTapAutoSolo = { StemManager.toggleAutoSolo(track) },
                        onVolumeChange = { StemManager.setVolume(track, it) },
                        onToggleMute = { StemManager.toggleMute(track) },
                        onToggleSolo = { StemManager.toggleSolo(track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    val c = Au.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = Au.type.small.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
            color = c.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun StemChannelRow(
    track: StemTrack,
    state: StemChannelState,
    effectiveGain: Float,
    isAutoSolo: Boolean,
    isSoloActive: Boolean,
    onTapAutoSolo: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
) {
    val c = Au.colors
    val tint = stemAccentColor(track)
    val pct = (effectiveGain * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isAutoSolo) tint.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.055f))
            .border(
                width = if (isAutoSolo || isSoloActive) 1.2.dp else 1.dp,
                color = if (isAutoSolo || isSoloActive) tint.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Tap icon + stem name for instant Auto Solo
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTapAutoSolo)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tint.copy(alpha = if (isAutoSolo) 0.30f else 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = stemIcon(track),
                        contentDescription = stringResource(track.labelRes),
                        tint = tint,
                        modifier = Modifier.size(16.dp),
                    )
                }

                Spacer(Modifier.width(9.dp))

                Text(
                    text = stringResource(track.labelRes),
                    style = Au.type.item.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                    color = c.text,
                )

                if (isAutoSolo) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(tint)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "SOLO",
                            style = Au.type.small.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold),
                            color = Color.Black,
                        )
                    }
                }
            }

            Text(
                text = "$pct%",
                style = Au.type.small.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                color = if (pct == 0) c.muted else tint,
            )

            Spacer(Modifier.width(8.dp))

            MiniTogglePill(
                text = "M",
                active = state.muted,
                activeColor = Color(0xFFFF6B6B),
                onClick = onToggleMute,
            )
            Spacer(Modifier.width(5.dp))
            MiniTogglePill(
                text = "S",
                active = isSoloActive,
                activeColor = tint,
                onClick = onToggleSolo,
            )
        }

        Spacer(Modifier.height(4.dp))

        AuSlider(
            value = state.volume,
            onValueChange = onVolumeChange,
            valueRange = 0f..1f,
            activeColor = if (pct == 0) c.muted.copy(alpha = 0.45f) else tint,
            inactiveColor = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MiniTogglePill(
    text: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
) {
    val c = Au.colors
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) activeColor else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Au.type.small.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = if (active) Color.Black else c.muted,
        )
    }
}

private fun stemIcon(track: StemTrack): ImageVector = when (track) {
    StemTrack.VOCALS -> Icons.Rounded.Mic
    StemTrack.DRUMS -> Icons.Rounded.GraphicEq
    StemTrack.GUITAR -> Icons.Rounded.MusicNote
    StemTrack.BASS -> Icons.Rounded.Speaker
    StemTrack.PIANO -> Icons.Rounded.Piano
    StemTrack.OTHER -> Icons.Rounded.Tune
}

private fun stemAccentColor(track: StemTrack): Color = when (track) {
    StemTrack.VOCALS -> Color(0xFF4EE0B5)
    StemTrack.DRUMS -> Color(0xFFFFB75E)
    StemTrack.GUITAR -> Color(0xFFFF6B9D)
    StemTrack.BASS -> Color(0xFFA78BFA)
    StemTrack.PIANO -> Color(0xFF60A5FA)
    StemTrack.OTHER -> Color(0xFF94A3B8)
}
