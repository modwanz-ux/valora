package com.velora.music.ui.screens.start

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.velora.music.core.feature.ScreenScope
import com.velora.music.feature.account.local.AuthResult
import com.velora.music.feature.account.local.LocalAuthManager
import com.velora.music.ui.components.Ts
import com.velora.music.ui.components.VeloraWaveformGlyph
import com.velora.music.ui.theme.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class AuthStep { REGISTER, LOGIN, AVATAR }

/**
 * Full-screen AMOLED authentication & onboarding flow matching reference video 1000918469.mp4:
 * - Register ("Buat akunmu": Username, Password, Ulangi password, white pill "Daftar", "Sudah punya akun? Masuk")
 * - Login ("Selamat datang kembali": Username, Password, white pill "Masuk", "Belum punya akun? Daftar")
 * - Optional Profile Photo ("Foto profil": avatar circle, @username, "+ Pilih foto", "Lewati dulu")
 * Zero Google Login anywhere.
 */
@Composable
internal fun Welcome(scope: ScreenScope, onDone: () -> Unit) {
    val shown = remember { Animatable(0f) }
    val co = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(AuthStep.REGISTER) }
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { shown.animateTo(1f, tween(260)) }

    fun finishAuth() {
        if (closing) return
        closing = true
        co.launch {
            shown.animateTo(0f, tween(260))
            onDone()
        }
    }

    BackHandler(enabled = step == AuthStep.LOGIN) {
        step = AuthStep.REGISTER
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF171717),
                    0.35f to Color(0xFF0E0E0E),
                    1f to Color(0xFF0A0A0A),
                ),
            )
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(260)) { it / 4 * dir } + fadeIn(tween(220)))
                    .togetherWith(slideOutHorizontally(tween(220)) { -it / 4 * dir } + fadeOut(tween(160)))
            },
            label = "veloraAuthStep",
            modifier = Modifier.fillMaxSize(),
        ) { currentStep ->
            when (currentStep) {
                AuthStep.REGISTER -> RegisterScreen(
                    onSwitchToLogin = { step = AuthStep.LOGIN },
                    onRegistered = { step = AuthStep.AVATAR },
                )
                AuthStep.LOGIN -> LoginScreen(
                    onSwitchToRegister = { step = AuthStep.REGISTER },
                    onLoggedIn = { finishAuth() },
                )
                AuthStep.AVATAR -> ProfilePhotoStep(
                    onFinish = { finishAuth() },
                )
            }
        }
    }
}

@Composable
private fun AuthBrandHeader() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF141414))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            VeloraWaveformGlyph(color = Color.White, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "VELORA",
            style = Ts.section.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp),
            color = Color.White,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Music",
            style = Ts.caption.copy(fontSize = 13.sp, letterSpacing = 0.8.sp),
            color = Color(0xFF8E8E8E),
        )
    }
}

@Composable
private fun RegisterScreen(
    onSwitchToLogin: () -> Unit,
    onRegistered: () -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val co = rememberCoroutineScope()

    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var showPass by rememberSaveable { mutableStateOf(false) }
    var showConfirm by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        focus.clearFocus()
        error = null
        busy = true
        co.launch {
            val result = withContext(Dispatchers.Default) {
                LocalAuthManager.register(context, username, password, confirm)
            }
            delay(250)
            busy = false
            when (result) {
                is AuthResult.Success -> onRegistered()
                is AuthResult.Error -> error = result.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        AuthBrandHeader()
        Spacer(Modifier.height(32.dp))

        Text(
            text = "Buat akunmu",
            style = Ts.section.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Riwayat, favorit, dan playlist tersimpan di akunmu — tetap ada walau ganti HP.",
            style = Ts.secondary.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = Color(0xFF9E9E9E),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        Spacer(Modifier.height(28.dp))

        AuthTextField(
            value = username,
            onValueChange = { username = it; error = null },
            label = "Username",
            imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(14.dp))
        AuthTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = "Password",
            isPassword = true,
            passwordVisible = showPass,
            onTogglePassword = { showPass = !showPass },
            imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(14.dp))
        AuthTextField(
            value = confirm,
            onValueChange = { confirm = it; error = null },
            label = "Ulangi password",
            isPassword = true,
            passwordVisible = showConfirm,
            onTogglePassword = { showConfirm = !showConfirm },
            imeAction = ImeAction.Done,
            onDone = { submit() },
        )

        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = error!!,
                style = Ts.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = Color(0xFFFF6B6B),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(24.dp))

        WhitePillButton(
            text = if (busy) "Memproses..." else "Daftar",
            busy = busy,
            onClick = { submit() },
        )

        Spacer(Modifier.height(20.dp))

        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(enabled = !busy, onClick = onSwitchToLogin).padding(8.dp),
        ) {
            Text("Sudah punya akun? ", style = Ts.secondary, color = Color(0xFF9E9E9E))
            Text("Masuk", style = Ts.secondary.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
    }
}

@Composable
private fun LoginScreen(
    onSwitchToRegister: () -> Unit,
    onLoggedIn: () -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val co = rememberCoroutineScope()

    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPass by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        focus.clearFocus()
        error = null
        busy = true
        co.launch {
            val result = withContext(Dispatchers.Default) {
                LocalAuthManager.login(context, username, password)
            }
            delay(250)
            busy = false
            when (result) {
                is AuthResult.Success -> onLoggedIn()
                is AuthResult.Error -> error = result.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(36.dp))
        AuthBrandHeader()
        Spacer(Modifier.height(36.dp))

        Text(
            text = "Selamat datang kembali",
            style = Ts.section.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Masuk ke akun Velora milikmu untuk melanjutkan musik dan koleksimu.",
            style = Ts.secondary.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = Color(0xFF9E9E9E),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        Spacer(Modifier.height(28.dp))

        AuthTextField(
            value = username,
            onValueChange = { username = it; error = null },
            label = "Username",
            imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(14.dp))
        AuthTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = "Password",
            isPassword = true,
            passwordVisible = showPass,
            onTogglePassword = { showPass = !showPass },
            imeAction = ImeAction.Done,
            onDone = { submit() },
        )

        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = error!!,
                style = Ts.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = Color(0xFFFF6B6B),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(24.dp))

        WhitePillButton(
            text = if (busy) "Memproses..." else "Masuk",
            busy = busy,
            onClick = { submit() },
        )

        Spacer(Modifier.height(20.dp))

        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(enabled = !busy, onClick = onSwitchToRegister).padding(8.dp),
        ) {
            Text("Belum punya akun? ", style = Ts.secondary, color = Color(0xFF9E9E9E))
            Text("Daftar", style = Ts.secondary.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
    }
}

@Composable
private fun ProfilePhotoStep(onFinish: () -> Unit) {
    val context = LocalContext.current
    val co = rememberCoroutineScope()
    val user = LocalAuthManager.currentUser
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) pendingUri = uri
    }

    fun saveAndContinue() {
        val uri = pendingUri ?: run { onFinish(); return }
        if (saving) return
        saving = true
        co.launch {
            withContext(Dispatchers.IO) { LocalAuthManager.saveAvatarFromUri(context, uri) }
            delay(200)
            saving = false
            onFinish()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            text = "Foto profil",
            style = Ts.section.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Opsional — bisa ditambahkan atau diganti kapan saja.",
            style = Ts.secondary.copy(fontSize = 14.sp),
            color = Color(0xFF9E9E9E),
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(48.dp))

        Box(
            modifier = Modifier
                .size(136.dp)
                .clip(CircleShape)
                .background(Color(0xFF2E2E2E))
                .border(1.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .clickable(enabled = !saving) { picker.launch("image/*") },
            contentAlignment = Alignment.Center,
        ) {
            val avatarPath = user?.avatarPath
            when {
                pendingUri != null -> {
                    AsyncImage(
                        model = pendingUri,
                        contentDescription = "Foto profil",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                avatarPath != null && File(avatarPath).exists() -> {
                    AsyncImage(
                        model = File(avatarPath),
                        contentDescription = "Foto profil",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    Text(
                        text = user?.initial ?: "V",
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "@${user?.username ?: "velora"}",
            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Medium),
            color = Color(0xFFB8B8B8),
        )

        Spacer(Modifier.height(36.dp))

        if (pendingUri != null) {
            WhitePillButton(
                text = if (saving) "Menyimpan..." else "Simpan & lanjut",
                busy = saving,
                onClick = { saveAndContinue() },
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A1A1A))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable(enabled = !saving) { picker.launch("image/*") },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Ganti foto",
                    style = Ts.rowTitleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Lewati",
                style = Ts.secondary.copy(fontWeight = FontWeight.Medium),
                color = Color(0xFF9E9E9E),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !saving, onClick = onFinish)
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            )
        } else {
            WhitePillButton(
                text = "+  Pilih foto",
                busy = false,
                onClick = { picker.launch("image/*") },
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Lewati dulu",
                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color(0xFFA0A0A0),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onFinish)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePassword: (() -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val borderCol = if (focused) Color.White else Color.White.copy(alpha = 0.14f)
    val borderWidth = if (focused) 1.5.dp else 1.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        if (focused || value.isNotEmpty()) {
            Text(
                text = label,
                style = Ts.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                color = if (focused) Color.White else Color(0xFF9E9E9E),
                modifier = Modifier.padding(start = 6.dp, bottom = 5.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFF171717))
                .border(borderWidth, borderCol, RoundedCornerShape(15.dp))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(label, style = Ts.rowTitleSmall, color = Color(0xFF7A7A7A))
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = Ts.rowTitleSmall.copy(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Color.White),
                    visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
                        imeAction = imeAction,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (isPassword && onTogglePassword != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePassword),
                    contentAlignment = Alignment.Center,
                ) {
                    EyeGlyph(visible = passwordVisible, color = Color(0xFF9E9E9E))
                }
            }
        }
    }
}

@Composable
private fun EyeGlyph(visible: Boolean, color: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
        drawOval(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.24f),
            size = Size(w * 0.84f, h * 0.52f),
            style = stroke,
        )
        drawCircle(color = color, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
        if (!visible) {
            drawLine(color = color, start = Offset(w * 0.18f, h * 0.82f), end = Offset(w * 0.82f, h * 0.18f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun WhitePillButton(text: String, busy: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .pressScale(press, normal = 0.97f)
            .clip(CircleShape)
            .background(if (busy) Color(0xFFDADADA) else Color.White)
            .clickable(press, indication = null, enabled = !busy, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = Color(0xFF101010),
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            color = Color(0xFF101010),
        )
    }
}
