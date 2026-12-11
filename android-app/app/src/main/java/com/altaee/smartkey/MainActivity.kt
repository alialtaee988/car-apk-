package com.altaee.smartkey

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val Bg = Color(0xFF0E1116)
private val Card = Color(0xFF181C24)
private val CardHi = Color(0xFF222834)
private val Ink = Color(0xFFF2F3F5)
private val Mute = Color(0xFF8A93A3)
private val Red = Color(0xFFE63946)
private val Green = Color(0xFF2ECC71)
private val Amber = Color(0xFFF4A62A)
private val Blue = Color(0xFF3D8BFD)

class MainActivity : ComponentActivity() {

    private lateinit var ble: BleManager
    private var permsOk by mutableStateOf(false)

    private fun neededPerms(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun hasPerms(): Boolean = neededPerms().all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ble = BleManager(applicationContext)
        permsOk = hasPerms()

        setContent {
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                permsOk = hasPerms()
                if (permsOk) ble.start()
            }
            LaunchedEffect(Unit) {
                if (!permsOk) launcher.launch(neededPerms())
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Card, primary = Red)) {
                    Surface(Modifier.fillMaxSize(), color = Bg) {
                        if (!permsOk) {
                            PermissionScreen { launcher.launch(neededPerms()) }
                        } else {
                            val ui by ble.ui.collectAsState()
                            HomeScreen(
                                ui = ui,
                                onSend = { ble.send(it) },
                                onEnableBt = {
                                    try { startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) {}
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasPerms()) { permsOk = true; ble.start() }
    }

    override fun onStop() {
        super.onStop()
        ble.stop()
    }
}

@Composable
fun PermissionScreen(onAsk: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("🔑", fontSize = 64.sp)
        Spacer(Modifier.height(16.dp))
        Text("سمارت كي", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "التطبيق يحتاج إذن البلوتوث حتى يتصل بعقل السيارة.",
            color = Mute, fontSize = 16.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAsk, colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Text("السماح بالبلوتوث", fontSize = 17.sp)
        }
    }
}

@Composable
fun HomeScreen(ui: UiState, onSend: (Int) -> Boolean, onEnableBt: () -> Unit) {
    val view = LocalView.current
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(2800); toast = null } }

    val st = ui.status
    val connected = ui.conn == Conn.CONNECTED

    fun fire(cmd: Int) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (!onSend(cmd)) toast = "ماكو اتصال بالسيارة"
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ----- العنوان + حالة الاتصال -----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("سمارت كي", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("التحكم بالسيارة", color = Mute, fontSize = 14.sp)
            }
            ConnChip(ui.conn)
        }

        Spacer(Modifier.height(18.dp))

        if (ui.conn == Conn.BT_OFF) {
            InfoCard("البلوتوث مطفي", "شغّل البلوتوث حتى يتصل التطبيق بالسيارة.", "تشغيل البلوتوث", onEnableBt)
        } else if (ui.conn == Conn.PAIRING) {
            InfoCard("ربط لأول مرة", "دخّل رمز الربط (6 أرقام) اللي بكود العقل بالنافذة اللي طلعت.", null, null)
        }

        // ----- بطاقة الحالة -----
        StatusCard(st, connected)

        Spacer(Modifier.weight(1f))

        // ----- زر التشغيل -----
        val engineOn = st != null && st.state != 0
        HoldButton(
            enabled = connected,
            label = if (engineOn) "إطفاء" else "تشغيل",
            sub = "اضغط مطوّل",
            color = if (engineOn) Red else Green
        ) {
            if (st != null && st.state == 0 && st.authorized) {
                toast = "السيارة مفتوحة: شغّلها من زر Start بالداخل، أو اقفلها أول للتشغيل عن بعد"
            } else fire(BleManager.CMD_START)
        }

        Spacer(Modifier.height(22.dp))

        // ----- فتح / قفل -----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BigButton("🔓", "فتح", Green, connected, Modifier.weight(1f)) { fire(BleManager.CMD_UNLOCK) }
            BigButton("🔒", "قفل", Red, connected, Modifier.weight(1f)) { fire(BleManager.CMD_LOCK) }
        }

        Spacer(Modifier.height(12.dp))
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            toast?.let {
                Text(
                    it, color = Ink, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(CardHi)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun ConnChip(c: Conn) {
    val (txt, col) = when (c) {
        Conn.CONNECTED -> "متصل" to Green
        Conn.CONNECTING -> "يتصل…" to Amber
        Conn.PAIRING -> "بانتظار الربط" to Amber
        Conn.SCANNING -> "يدوّر على السيارة" to Mute
        Conn.BT_OFF -> "البلوتوث مطفي" to Red
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Card).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(7.dp))
        Text(txt, color = Ink, fontSize = 13.sp)
    }
}

@Composable
fun InfoCard(title: String, body: String, action: String?, onAction: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2112)).padding(16.dp)
    ) {
        Text(title, color = Amber, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(body, color = Ink, fontSize = 14.sp)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(10.dp))
            Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = Amber)) {
                Text(action, color = Color.Black)
            }
        }
    }
}

@Composable
fun StatusCard(st: CarStatus?, connected: Boolean) {
    val locked = st?.doorsLocked ?: true
    val engine = st?.engine ?: false
    val accent by animateColorAsState(
        targetValue = when {
            st == null || !connected -> Mute
            engine -> Green
            locked -> Red
            else -> Blue
        }, label = "accent"
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card)
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CarDrawing(accent, engine && connected)
        Spacer(Modifier.height(10.dp))
        val headline = when {
            st == null || !connected -> "بانتظار السيارة"
            engine -> "المحرك شغّال"
            st?.state == 3 -> "يسلّف…"
            locked -> "مقفولة"
            else -> "مفتوحة"
        }
        Text(headline, color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("الأبواب", if (st == null) "—" else if (locked) "مقفولة 🔒" else "مفتوحة 🔓", Modifier.weight(1f))
            Pill("الوضع", stateName(st?.state), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("التشغيل من الداخل", if (st == null) "—" else if (st.authorized) "مسموح ✅" else "ممنوع ⛔", Modifier.weight(1f))
            Pill("البريك", if (st == null) "—" else if (st.brake) "مدعوس" else "مرفوع", Modifier.weight(1f))
        }
    }
}

fun stateName(s: Int?): String = when (s) {
    0 -> "مطفية"
    1 -> "ACC"
    2 -> "ON"
    3 -> "سلف"
    else -> "—"
}

@Composable
fun Pill(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(CardHi).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, color = Mute, fontSize = 12.sp)
        Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CarDrawing(accent: Color, glow: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val w = size.width
        val h = size.height
        val cw = w * 0.72f
        val left = (w - cw) / 2f
        val bodyTop = h * 0.42f
        val bodyH = h * 0.32f
        // الهيكل
        drawRoundRect(accent.copy(alpha = 0.22f), Offset(left, bodyTop), Size(cw, bodyH),
            androidx.compose.ui.geometry.CornerRadius(26f, 26f))
        // السقف
        drawRoundRect(accent.copy(alpha = 0.35f), Offset(left + cw * 0.2f, h * 0.14f), Size(cw * 0.55f, h * 0.32f),
            androidx.compose.ui.geometry.CornerRadius(30f, 30f))
        // الجامات
        drawRoundRect(Color(0xFF0E1116), Offset(left + cw * 0.25f, h * 0.2f), Size(cw * 0.2f, h * 0.2f),
            androidx.compose.ui.geometry.CornerRadius(10f, 10f))
        drawRoundRect(Color(0xFF0E1116), Offset(left + cw * 0.5f, h * 0.2f), Size(cw * 0.2f, h * 0.2f),
            androidx.compose.ui.geometry.CornerRadius(10f, 10f))
        // التايرات
        val r = h * 0.13f
        drawCircle(Color(0xFF05070A), r, Offset(left + cw * 0.22f, bodyTop + bodyH))
        drawCircle(Color(0xFF05070A), r, Offset(left + cw * 0.78f, bodyTop + bodyH))
        drawCircle(accent, r * 0.45f, Offset(left + cw * 0.22f, bodyTop + bodyH))
        drawCircle(accent, r * 0.45f, Offset(left + cw * 0.78f, bodyTop + bodyH))
        // الضوء الأمامي
        drawCircle(if (glow) Amber else accent.copy(alpha = 0.6f), h * 0.05f, Offset(left + cw * 0.06f, bodyTop + bodyH * 0.35f))
    }
}

@Composable
fun BigButton(icon: String, label: String, color: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(84.dp),
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color.copy(alpha = 0.16f),
            contentColor = Ink,
            disabledContainerColor = Card,
            disabledContentColor = Mute
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) color.copy(alpha = 0.6f) else Card)
    ) {
        Text(icon, fontSize = 24.sp)
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

/** زر دائري: لازم تبقى ضاغط ثانية كاملة حتى يرسل الأمر */
@Composable
fun HoldButton(enabled: Boolean, label: String, sub: String, color: Color, onFire: () -> Unit) {
    var pressing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val fireNow by rememberUpdatedState(onFire)

    LaunchedEffect(pressing) {
        if (pressing && enabled) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1000, easing = LinearEasing))
            fireNow()
        } else {
            progress.animateTo(0f, tween(180))
        }
    }

    val ring = if (enabled) color else Mute
    Box(
        Modifier.size(170.dp)
            .pointerInput(enabled) {
                detectTapGestures(onPress = {
                    pressing = true
                    tryAwaitRelease()
                    pressing = false
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            drawCircle(CardHi, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
            drawArc(
                ring, startAngle = -90f, sweepAngle = 360f * progress.value, useCenter = false,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Column(
            Modifier.size(128.dp).clip(CircleShape).background(ring.copy(alpha = if (pressing) 0.35f else 0.18f)),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("⏻", color = Ink, fontSize = 30.sp)
            Text(label, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = Mute, fontSize = 12.sp)
        }
    }
}
