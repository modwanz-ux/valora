package com.valora.music.feature.temu

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.valora.music.R
import com.valora.music.feature.account.valora.AlertField
import com.valora.music.ui.components.Toasts
import com.valora.music.ui.components.Ts
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.theme.Au
import com.valora.music.ui.theme.AuDialog
import com.valora.music.ui.theme.DialogButton

/** Parses a Titik Temu invite code from a typed/pasted code, link, or QR text. */
internal fun parseTemuCode(raw: String?): String? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    TemuCodes.fromLink(text)?.let { return it }
    TemuCodes.normalize(text)?.let { return it }
    TemuCodes.findIn(text)?.let { return it }
    return null
}

/** "Gabung dengan kode" dialog for Titik Temu (manual input or QR scan). */
@Composable
internal fun TemuCodeAlert(
    busy: Boolean,
    error: String?,
    onSubmit: (String) -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = Au.colors
    var text by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    val code = parseTemuCode(text)
    val invalid = code == null && text.count { it.isLetterOrDigit() } >= TemuCodes.LENGTH
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val askCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scanning = true else Toasts.show(context.getString(R.string.temu_camera_denied))
        }
    val submit: () -> Unit = { if (!busy) code?.let(onSubmit) }
    AuDialog(
        title = stringResource(R.string.temu_join_code),
        buttons =
            listOf(
                DialogButton(stringResource(R.string.look_cancel), cancel = true, enabled = !busy) { onDismiss() },
                DialogButton(stringResource(R.string.temu_join), main = true, enabled = code != null && !busy, keepOpen = true) { submit() },
            ),
        onDismiss = { if (!busy) onDismiss() },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            AlertField(
                text,
                {
                    if (it.length <= 120) {
                        text = it
                        onEdit()
                    }
                },
                modifier = Modifier.focusRequester(focus),
                hint = stringResource(R.string.temu_code_hint),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                isError = invalid || error != null,
                onDone = submit,
            )
            val line =
                when {
                    busy -> "…"
                    error != null -> error
                    invalid -> stringResource(R.string.temu_code_invalid)
                    else -> null
                }
            Text(
                line.orEmpty(),
                style = Ts.secondary,
                color = if (!busy && (error != null || invalid)) c.error else c.muted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().heightIn(min = 22.dp).padding(top = 6.dp),
            )
            Row(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 40.dp)
                    .clickable(remember { MutableInteractionSource() }, null, enabled = !busy, role = Role.Button) {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scanning = true else askCamera.launch(Manifest.permission.CAMERA)
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(AuIcons.Qr, null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.temu_code_scan), style = Ts.rowTitleSmall, color = c.accent)
            }
            Spacer(Modifier.height(2.dp))
        }
    }
    if (scanning) {
        ScanDialog(
            onCode = { raw ->
                val parsed = parseTemuCode(raw)
                if (parsed != null) {
                    scanning = false
                    text = parsed
                    onEdit()
                    onSubmit(parsed)
                    true
                } else {
                    false
                }
            },
            onCameraError = {
                scanning = false
                Toasts.show(context.getString(R.string.temu_camera_failed))
            },
            onCancel = { scanning = false },
            prompt = stringResource(R.string.temu_scan_prompt),
        )
    }
}
