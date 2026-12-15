package app.pcpulse.mobile.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pcpulse.mobile.*
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@Composable
fun WelcomeScreen(ctrl: Controller, onScan: () -> Unit, onManual: () -> Unit, onOpen: (SavedPc) -> Unit) {
    val p = LocalPalette.current
    val pcs = ctrl.store.pcs
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(36.dp))
        LogoMark(88.dp)
        Spacer(Modifier.height(26.dp))
        AppText(t("welcome.title"), size = 34.sp, weight = FontWeight.Bold, align = TextAlign.Center, lineHeight = 40.sp)
        Spacer(Modifier.height(12.dp))
        Muted(t("welcome.sub"), size = 15.sp, align = TextAlign.Center)
        Spacer(Modifier.height(30.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            StepLine(1, Icons.Outlined.Computer, t("welcome.step1"))
            Spacer(Modifier.height(14.dp))
            StepLine(2, Icons.Outlined.Wifi, t("welcome.step2"))
            Spacer(Modifier.height(14.dp))
            StepLine(3, Icons.Outlined.QrCodeScanner, t("welcome.step3"))
        }
        Spacer(Modifier.height(22.dp))
        GradientButton(t("welcome.connect"), onScan, Modifier.fillMaxWidth(), Icons.Filled.QrCodeScanner)
        Spacer(Modifier.height(10.dp))
        GhostButton(t("welcome.manual"), onManual, Modifier.fillMaxWidth(), Icons.Outlined.Keyboard)
        if (pcs.isNotEmpty()) {
            SectionTitle(t("welcome.hasPcs"))
            pcs.forEach { pc ->
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { onOpen(pc) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.DesktopWindows, p.a1)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) { AppText(pc.name, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 1); Muted(pc.lastHost ?: pc.hosts.first(), maxLines = 1) }
                        Icon(Icons.Filled.ChevronRight, null, tint = p.muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StepLine(n: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.a1, p.a2))), contentAlignment = Alignment.Center) {
            AppText("$n", size = 15.sp, weight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        AppText(text, Modifier.weight(1f), size = 15.sp)
        Icon(icon, null, tint = p.muted, modifier = Modifier.size(22.dp))
    }
}

// ------------------------------------------------------------------ manual entry

@Composable
fun ManualScreen(ctrl: Controller, onBack: () -> Unit, onStart: () -> Unit) {
    val p = LocalPalette.current
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("47821") }
    var code by remember { mutableStateOf("") }
    val valid = host.isNotBlank() && code.replace("-", "").length >= 6 && (port.toIntOrNull() ?: 0) in 1..65535
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar(t("manual.title"), onBack)
        Spacer(Modifier.height(10.dp))
        Muted(t("manual.hint"), size = 14.sp)
        Spacer(Modifier.height(18.dp))
        Field(host, { host = it.trim() }, t("manual.ip"), KeyboardType.Uri)
        Spacer(Modifier.height(12.dp))
        Field(port, { port = it.filter(Char::isDigit).take(5) }, t("manual.port"), KeyboardType.Number)
        Spacer(Modifier.height(12.dp))
        Field(code, { v ->
            val d = v.filter { it.isLetterOrDigit() }.uppercase().take(8)
            code = if (d.length > 4) d.substring(0, 4) + "-" + d.substring(4) else d
        }, t("manual.code"), KeyboardType.Ascii)
        Spacer(Modifier.height(24.dp))
        GradientButton(t("manual.connect"), {
            ctrl.startManual(host, port.toIntOrNull() ?: 47821, code); onStart()
        }, Modifier.fillMaxWidth(), Icons.Filled.Link, enabled = valid)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, kb: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    TextField(
        value, onChange, modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)),
        label = { Muted(label, size = 13.sp) }, singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = kb),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = p.card, unfocusedContainerColor = p.card, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.a1,
        ),
    )
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(p.card).border(1.dp, p.stroke, CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = p.text, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        AppText(title, Modifier.weight(1f), size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
        trailing?.invoke()
    }
}

// ------------------------------------------------------------------ QR scanner

private class QrAnalyzer(val onResult: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
    }
    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes[0]
            val buf = plane.buffer
            val w = image.width; val h = image.height; val stride = plane.rowStride
            val data = ByteArray(w * h)
            if (stride == w) buf.get(data, 0, minOf(buf.remaining(), data.size)) else {
                for (row in 0 until h) { buf.position(row * stride); buf.get(data, row * w, w) }
            }
            val src = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
            val res = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src)))
            onResult(res.text)
        } catch (_: NotFoundException) {
        } catch (_: Exception) {
        } finally { reader.reset(); image.close() }
    }
}

@Composable
fun ScanScreen(ctrl: Controller, onBack: () -> Unit, onManual: () -> Unit, onScanned: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    val net by ctrl.net.state.collectAsState()
    var torch by remember { mutableStateOf(false) }
    var notQr by remember { mutableStateOf(false) }
    var handled by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    LaunchedEffect(notQr) { if (notQr) { delay(2500); notQr = false } }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            val owner = LocalLifecycleOwner.current
            val executor = remember { Executors.newSingleThreadExecutor() }
            DisposableEffect(Unit) { onDispose { executor.shutdown() } }
            AndroidView(factory = { c ->
                val pv = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
                val fut = ProcessCameraProvider.getInstance(c)
                fut.addListener({
                    val provider = fut.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                    val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().also {
                        it.setAnalyzer(executor, QrAnalyzer { text ->
                            if (handled) return@QrAnalyzer
                            val qr = QrParser.parse(text)
                            pv.post {
                                if (qr == null) notQr = true
                                else if (!handled) {
                                    handled = true
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    ctrl.startPair(qr); onScanned()
                                }
                            }
                        })
                    }
                    try {
                        provider.unbindAll()
                        camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    } catch (_: Exception) {}
                }, ContextCompat.getMainExecutor(c))
                pv
            }, modifier = Modifier.fillMaxSize())
            ScanOverlay()
        } else {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.NoPhotography, null, tint = p.muted, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(16.dp))
                AppText(t("scan.noPerm"), align = TextAlign.Center, size = 16.sp, color = Color.White)
                Spacer(Modifier.height(20.dp))
                GradientButton(t("scan.grant"), { launcher.launch(Manifest.permission.CAMERA) })
            }
        }
        // top bar
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x66000000)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                NetChip(net)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (torch) p.a1 else Color(0x66000000)).clickable { torch = !torch }, contentAlignment = Alignment.Center) {
                    Icon(if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff, t("scan.flash"), tint = Color.White)
                }
            }
        }
        // bottom hint
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(notQr) {
                Box(Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(p.bad.copy(alpha = .92f)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    AppText(t("err.notqr"), size = 14.sp, weight = FontWeight.SemiBold, color = Color.White)
                }
            }
            Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0x99000000)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppText(t("scan.title"), size = 18.sp, weight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(4.dp))
                AppText(t("scan.hint"), size = 13.sp, color = Color(0xFFD0D6F0), align = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                AppText(t("scan.sameNet"), size = 12.sp, color = Color(0xFFFBBF24), align = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                GhostButton(t("scan.manual"), onManual, icon = Icons.Outlined.Keyboard, color = Color.White)
            }
        }
    }
}

@Composable
fun NetChip(net: NetSnapshot) {
    val p = LocalPalette.current
    val (text, color, icon) = when {
        net.kind == NetKind.NONE -> Triple(t("scan.net.none"), p.bad, Icons.Filled.WifiOff)
        net.kind == NetKind.CELLULAR -> Triple(t("scan.net.cell"), p.warn, Icons.Filled.SignalCellularAlt)
        net.vpn -> Triple(t("scan.net.vpn") + " · " + (net.ip ?: ""), p.warn, Icons.Filled.VpnKey)
        net.kind == NetKind.ETHERNET -> Triple("Ethernet · ${net.ip}", p.ok, Icons.Filled.Cable)
        else -> Triple(t("scan.net.wifi", net.ip ?: ""), p.ok, Icons.Filled.Wifi)
    }
    Row(Modifier.clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
        AppText(text, size = 12.sp, weight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun ScanOverlay() {
    val p = LocalPalette.current
    val inf = rememberInfiniteTransition(label = "scan")
    val line by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "line")
    Canvas(Modifier.fillMaxSize()) {
        val side = minOf(size.width, size.height) * 0.68f
        val left = (size.width - side) / 2; val top = (size.height - side) / 2 - size.height * 0.05f
        val rr = CornerRadius(36f, 36f)
        // dim everything but the window
        val dim = Path().apply {
            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
            addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + side, top + side, rr))
            fillType = PathFillType.EvenOdd
        }
        drawPath(dim, Color(0x99000000))
        val c = 64f; val sw = 9f
        val col = Brush.linearGradient(listOf(p.a1, p.a2))
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(col, Offset(x, y + dy * 36f), Offset(x, y + dy * c), sw, StrokeCap.Round)
            drawLine(col, Offset(x + dx * 36f, y), Offset(x + dx * c, y), sw, StrokeCap.Round)
        }
        drawRoundRect(col, Offset(left, top), Size(side, side), rr, style = Stroke(5f))
        corner(left, top, 1f, 1f); corner(left + side, top, -1f, 1f); corner(left, top + side, 1f, -1f); corner(left + side, top + side, -1f, -1f)
        val y = top + 24f + (side - 48f) * line
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, p.a2, Color.Transparent), left, left + side), Offset(left + 16f, y), Offset(left + side - 16f, y), 6f, StrokeCap.Round)
    }
}

// ------------------------------------------------------------------ pairing progress / result

@Composable
fun PairingScreen(ctrl: Controller, onDone: () -> Unit, onRescan: () -> Unit, onBack: () -> Unit, onDiag: () -> Unit) {
    val state by ctrl.pair.collectAsState()
    PairingContent(state, onDone, onRescan, onBack, { ctrl.retryPair() }, onDiag)
}

@Composable
fun PairingContent(state: PairUi, onDone: () -> Unit, onRescan: () -> Unit, onBack: () -> Unit, onRetry: () -> Unit, onDiag: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar(t("pair.title"), if (state is PairUi.Running) null else onBack)
        Spacer(Modifier.height(10.dp))
        when (val s = state) {
            is PairUi.Idle -> {}
            is PairUi.Running -> RunningView(s)
            is PairUi.Success -> SuccessView(s.pc, onDone)
            is PairUi.Failed -> FailedView(s, onRescan, onRetry, onDiag)
        }
    }
}

@Composable
private fun RunningView(s: PairUi.Running) {
    val p = LocalPalette.current
    val inf = rememberInfiniteTransition(label = "radar")
    val r by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "r")
    Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0..2) {
                val f = (r + i / 3f) % 1f
                drawCircle(p.a1.copy(alpha = (1f - f) * .5f), 40f + f * 190f, center, style = Stroke(4f))
            }
        }
        Box(Modifier.size(84.dp)) { LogoMark(84.dp) }
    }
    Spacer(Modifier.height(10.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        PairStep(0, s.step, t("pair.step.net"), null)
        PairStep(1, s.step, t("pair.step.find"), s.host)
        PairStep(2, s.step, t("pair.step.approve"), null)
    }
    AnimatedVisibility(s.step == 2) {
        GlassCard(Modifier.fillMaxWidth().padding(top = 14.dp), accent = p.a2) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.TouchApp, null, tint = p.a2, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp))
                AppText(t("pair.approveHint"), size = 14.sp)
            }
        }
    }
}

@Composable
private fun PairStep(index: Int, current: Int, label: String, detail: String?) {
    val p = LocalPalette.current
    val done = index < current; val active = index == current
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(if (done) p.ok else if (active) p.a1 else p.track), contentAlignment = Alignment.Center) {
            when {
                done -> Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                active -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else -> AppText("${index + 1}", size = 13.sp, color = p.faint)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            AppText(label, size = 15.sp, weight = if (active) FontWeight.SemiBold else FontWeight.Normal, color = if (done || active) p.text else p.faint)
            if (detail != null && active) Muted(detail, size = 12.sp)
        }
    }
}

@Composable
private fun SuccessView(pc: SavedPc, onDone: () -> Unit) {
    val p = LocalPalette.current
    val sc by animateFloatAsState(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "ok")
    LaunchedEffect(Unit) { delay(1600); onDone() }
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size((110 * sc).dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.ok, p.a2))), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(64.dp))
        }
        Spacer(Modifier.height(24.dp))
        AppText(t("pair.success"), size = 26.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        AppText(pc.name, size = 17.sp, color = p.a2, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Muted(t("pair.success.sub"), size = 14.sp, align = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        GradientButton(t("pair.open"), onDone, Modifier.fillMaxWidth(), Icons.Filled.Dashboard)
    }
}

@Composable
private fun FailedView(f: PairUi.Failed, onRescan: () -> Unit, onRetry: () -> Unit, onDiag: () -> Unit) {
    val p = LocalPalette.current
    val k = f.error.kind
    val (titleKey, descKey) = when (k) {
        PairFailure.NO_NET -> "err.nonet" to "err.nonet.d"
        PairFailure.CELLULAR -> "err.cell" to "err.cell.d"
        PairFailure.DIFFERENT_SUBNET -> "err.subnet" to "err.subnet.d"
        PairFailure.UNREACHABLE -> "err.unreach" to "err.unreach.d"
        PairFailure.CERT -> "err.cert" to "err.cert.d"
        PairFailure.EXPIRED -> "err.expired" to "err.expired.d"
        PairFailure.INVALID -> "err.invalid" to "err.invalid.d"
        PairFailure.DENIED -> "err.denied" to "err.denied.d"
        PairFailure.TIMEOUT -> "err.timeout" to "err.timeout.d"
        PairFailure.BUSY -> "err.busy" to "err.busy.d"
        PairFailure.OTHER -> "err.other" to "err.other.d"
    }
    val desc = when (k) {
        PairFailure.DIFFERENT_SUBNET -> t(descKey, f.net.ip ?: "—", f.pcHosts.joinToString(", "))
        PairFailure.OTHER -> t(descKey, f.error.detail ?: "")
        else -> t(descKey)
    }
    val netProblem = k in listOf(PairFailure.NO_NET, PairFailure.CELLULAR, PairFailure.DIFFERENT_SUBNET, PairFailure.UNREACHABLE)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(10.dp))
        Box(Modifier.size(84.dp).clip(CircleShape).background(p.bad.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(if (netProblem) Icons.Filled.WifiOff else Icons.Filled.ErrorOutline, null, tint = p.bad, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(18.dp))
        AppText(t(titleKey), size = 22.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Muted(desc, size = 14.sp, align = TextAlign.Center)
    }
    Spacer(Modifier.height(18.dp))
    GlassCard(Modifier.fillMaxWidth(), accent = p.warn) {
        AppText(t("pair.checklist"), size = 13.sp, weight = FontWeight.SemiBold, color = p.warn)
        Spacer(Modifier.height(8.dp))
        listOf("check.sameWifi", "check.noVpn", "check.newQr", "check.fw", "check.guest").forEach {
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.CheckCircle, null, tint = p.muted, modifier = Modifier.size(18.dp).padding(top = 2.dp)); Spacer(Modifier.width(10.dp))
                AppText(t(it), size = 14.sp)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        StatRow(t("pair.netInfo"), when (f.net.kind) { NetKind.WIFI -> "Wi-Fi"; NetKind.ETHERNET -> "Ethernet"; NetKind.CELLULAR -> t("diag.cell"); NetKind.NONE -> t("diag.noneNet") } + (f.net.ip?.let { " · $it" } ?: ""))
        if (f.net.vpn) StatRow(t("diag.vpn"), t("on"), valueColor = p.warn)
        StatRow(t("pair.pcInfo"), f.pcHosts.joinToString(", "))
    }
    Spacer(Modifier.height(20.dp))
    GradientButton(t("pair.scanNew"), onRescan, Modifier.fillMaxWidth(), Icons.Filled.QrCodeScanner)
    if (netProblem || k == PairFailure.TIMEOUT) {
        Spacer(Modifier.height(10.dp))
        GhostButton(t("pair.tryAgain"), onRetry, Modifier.fillMaxWidth(), Icons.Filled.Refresh)
    }
    Spacer(Modifier.height(10.dp))
    GhostButton(t("set.diag"), onDiag, Modifier.fillMaxWidth(), Icons.Outlined.NetworkCheck)
    Spacer(Modifier.height(20.dp))
}
