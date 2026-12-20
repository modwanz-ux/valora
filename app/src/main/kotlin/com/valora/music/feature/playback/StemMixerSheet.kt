package com.valora.music.feature.playback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.music.R
import com.valora.music.feature.sound.SoundPrefs
import com.valora.music.feature.sound.stem.StemChannelState
import com.valora.music.feature.sound.stem.StemJobState
import com.valora.music.feature.sound.stem.StemManager
import com.valora.music.feature.sound.stem.StemMixState
import com.valora.music.feature.sound.stem.StemTrack
import com.valora.music.graph
import com.valora.music.ui.theme.Au
import kotlin.math.roundToInt

/**
 * Moises-style 6-Stem Mixer dialog:
 * VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER with per-stem volume sliders, Mute (M), Solo (S),
 * quick presets, AI separation progress, and configurable HTDemucs 6-stem worker URL.
 */
@Composable
fun StemMixerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.graph.prefs
    val savedServerUrl by prefs.state(SoundPrefs.StemServerUrl)
    val jobState by StemManager.jobState.collectAsState()
    val mixState by StemManager.mixState.collectAsState()
    val isActive by StemManager.active.collectAsState()
    val songTitle by StemManager.songTitle.collectAsState()
    val c = Au.colors

    var showServerConfig by remember(jobState) {
        mutableStateOf(jobState is StemJobState.Error && (jobState as StemJobState.Error).needsServerSetup)
    }
    var serverDraft by remember(savedServerUrl) { mutableStateOf(savedServerUrl) }

    val ready = jobState is StemJobState.Ready
    val busy = jobState is StemJobState.Preparing || jobState is StemJobState.Separating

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
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Song title & AI server config button
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    val subtitle = when (val s = jobState) {
                        is StemJobState.Ready -> if (isActive) stringResource(R.string.stem_badge_active) else stringResource(R.string.stem_badge_cached)
                        is StemJobState.Preparing -> s.message
                        is StemJobState.Separating -> s.message
                        is StemJobState.Error -> s.message
                        StemJobState.Idle -> stringResource(R.string.stem_badge_idle)
                    }
                    Text(
                        text = subtitle,
                        style = Au.type.small.copy(fontSize = 11.5.sp),
                        color = when (jobState) {
                            is StemJobState.Error -> Color(0xFFFF7A7A)
                            is StemJobState.Ready -> if (isActive) Color(0xFF4EE0B5) else c.muted
                            else -> c.muted
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (showServerConfig) 0.18f else 0.08f))
                        .clickable { showServerConfig = !showServerConfig },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.stem_server_settings),
                        tint = c.text,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Collapsible AI Worker URL configuration
            AnimatedVisibility(
                visible = showServerConfig,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stem_server_label),
                        style = Au.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = c.text,
                    )
                    OutlinedTextField(
                        value = serverDraft,
                        onValueChange = { serverDraft = it },
                        placeholder = {
                            Text(
                                "https://nama-space.hf.space",
                                style = Au.type.small,
                                color = c.muted,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.text,
                            unfocusedTextColor = c.text,
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accent)
                                .clickable {
                                    prefs.put(SoundPrefs.StemServerUrl, serverDraft.trim())
                                    showServerConfig = false
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.stem_server_save),
                                style = Au.type.small.copy(fontWeight = FontWeight.Bold),
                                color = c.onAccent,
                            )
                        }
                    }
                }
            }

            // Progress bar or Separate / Enable CTA
            if (busy) {
                val progress = (jobState as? StemJobState.Separating)?.progress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = c.accent,
                        trackColor = Color.White.copy(alpha = 0.12f),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = c.accent,
                        trackColor = Color.White.copy(alpha = 0.12f),
                    )
                }
            } else if (!ready) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.accent)
                        .clickable(enabled = songTitle != null) {
                            StemManager.requestSeparation(savedServerUrl)
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.stem_separate_action),
                        style = Au.type.button.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                        color = c.onAccent,
                    )
                }
            } else {
                // Active toggle & Quick Moises-style presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.stem_enable_mixer),
                        style = Au.type.small.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                        color = c.text,
                    )
                    Switch(
                        checked = isActive,
                        onCheckedChange = { StemManager.setStemPlaybackEnabled(it) },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PresetChip(stringResource(R.string.stem_preset_original)) { StemManager.applyPreset(StemMixState.original()) }
                    PresetChip(stringResource(R.string.stem_preset_karaoke)) { StemManager.applyPreset(StemMixState.karaoke()) }
                    PresetChip(stringResource(R.string.stem_preset_vocals)) { StemManager.applyPreset(StemMixState.vocalsOnly()) }
                    PresetChip(stringResource(R.string.stem_preset_no_drums)) { StemManager.applyPreset(StemMixState.noDrums()) }
                }
            }

            // 6 Stem Channel Faders: VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (ready && isActive) 1f else 0.55f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StemTrack.entries.forEach { track ->
                    StemChannelRow(
                        track = track,
                        state = mixState.channel(track),
                        effectiveGain = mixState.effectiveGain(track),
                        enabled = ready && isActive,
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
    enabled: Boolean,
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
            .background(Color.White.copy(alpha = 0.055f))
            .border(
                width = 1.dp,
                color = if (state.solo) tint.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tint.copy(alpha = 0.18f)),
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
                modifier = Modifier.weight(1f),
            )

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
                enabled = enabled,
                onClick = onToggleMute,
            )
            Spacer(Modifier.width(5.dp))
            MiniTogglePill(
                text = "S",
                active = state.solo,
                activeColor = tint,
                enabled = enabled,
                onClick = onToggleSolo,
            )
        }

        Slider(
            value = state.volume,
            onValueChange = onVolumeChange,
            enabled = enabled,
            valueRange = 0f..1f,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            colors = SliderDefaults.colors(
                thumbColor = if (state.muted) c.muted else tint,
                activeTrackColor = if (state.muted) c.muted.copy(alpha = 0.4f) else tint,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
            ),
        )
    }
}

@Composable
private fun MiniTogglePill(
    text: String,
    active: Boolean,
    activeColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = Au.colors
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) activeColor else Color.White.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick),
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
