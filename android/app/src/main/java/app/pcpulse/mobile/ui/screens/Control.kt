package app.pcpulse.mobile.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class PowerAct(val id: String, val key: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val danger: Boolean, val confirm: Boolean)

@Composable
fun ControlScreen(session: PcSession, contentPadding: PaddingValues) {
    val p = LocalPalette.current
    val perms by session.perms.collectAsState()
    val hw by session.hw.collectAsState()
    val pcName by session.pcName.collectAsState()
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val sentTxt = t("ctl.sent")

    var pending by remember { mutableStateOf<PowerAct?>(null) }
    var delayMin by remember { mutableStateOf(0) }
    var shot by remember { mutableStateOf<ByteArray?>(null) }
    var shotBusy by remember { mutableStateOf(false) }
    var monitor by remember { mutableStateOf(-1) }
    var clip by remember { mutableStateOf("") }
    var cmd by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var showShot by remember { mutableStateOf(false) }

    fun send(block: suspend () -> Unit, okMsg: String = sentTxt) = scope.launch {
        try { block(); toast.show(okMsg, false) } catch (e: Exception) { toast.show(apiMessage(e), true) }
    }

    val acts = listOf(
        PowerAct("lock", "ctl.lock", Icons.Outlined.Lock, false, false), PowerAct("sleep", "ctl.sleep", Icons.Outlined.Bedtime, false, true),
        PowerAct("screen_off", "ctl.screenoff", Icons.Outlined.DesktopAccessDisabled, false, false), PowerAct("hibernate", "ctl.hibernate", Icons.Outlined.AcUnit, false, true),
        PowerAct("restart", "ctl.restart", Icons.Outlined.RestartAlt, true, true), PowerAct("shutdown", "ctl.shutdown", Icons.Outlined.PowerSettingsNew, true, true),
        PowerAct("logoff", "ctl.logoff", Icons.AutoMirrored.Outlined.Logout, false, true), PowerAct("cancel", "ctl.cancel", Icons.Outlined.Cancel, false, false),
    )

    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, contentPadding.calculateTopPadding() + 4.dp, 16.dp, contentPadding.calculateBottomPadding() + 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { AppText(t("tab.control"), size = 24.sp, weight = FontWeight.Bold) }

        // ---- media
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(Icons.Outlined.MusicNote, t("ctl.media"), p.a1)
                if (!perms.media) Disabled() else {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        RoundBtn(Icons.Filled.SkipPrevious, 52) { send({ session.client.media("prev") }) }
                        RoundBtn(Icons.Filled.PlayArrow, 68, filled = true) { send({ session.client.media("playpause") }) }
                        RoundBtn(Icons.Filled.SkipNext, 52) { send({ session.client.media("next") }) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        GhostButton("", { send({ session.client.media("voldown", 2) }) }, Modifier.weight(1f), Icons.AutoMirrored.Filled.VolumeDown)
                        GhostButton("", { send({ session.client.media("mute") }) }, Modifier.weight(1f), Icons.AutoMirrored.Filled.VolumeOff)
                        GhostButton("", { send({ session.client.media("volup", 2) }) }, Modifier.weight(1f), Icons.AutoMirrored.Filled.VolumeUp)
                    }
                }
            }
        }

        // ---- screenshot
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(Icons.Outlined.DesktopWindows, t("ctl.screen"), p.a2)
                if (!perms.screenshot) Disabled() else {
                    val mons = hw?.monitors?.size ?: 0
                    if (mons > 1) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf(-1) + (0 until mons)).forEach { i ->
                                val on = monitor == i
                                Box(Modifier.clip(CircleShape).background(if (on) p.a1.copy(alpha = .25f) else p.card).border(1.dp, if (on) p.a1 else p.stroke, CircleShape).clickable { monitor = i }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    AppText(if (i < 0) t("ctl.shot.all") else t("ctl.shot.monitor", i + 1), size = 13.sp, color = if (on) p.text else p.muted)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    shot?.let { bytes ->
                        val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, p.stroke, RoundedCornerShape(16.dp)).clickable { showShot = true }, contentScale = ContentScale.FillWidth)
                        Spacer(Modifier.height(10.dp))
                    }
                    GradientButton(if (shotBusy) t("loading") else t("ctl.shot"), {
                        if (!shotBusy) { shotBusy = true; scope.launch { try { shot = session.client.screenshot(1600, 70, monitor) } catch (e: Exception) { toast.show(apiMessage(e).ifBlank { tr(LocalLangHolder.lang, "ctl.shot.fail") }, true) }; shotBusy = false } }
                    }, Modifier.fillMaxWidth(), Icons.Filled.CameraAlt, enabled = !shotBusy)
                    if (shot != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton(t("ctl.shot.share"), { shareImage(ctx, shot!!) }, Modifier.weight(1f), Icons.Filled.Share)
                            GhostButton(t("ctl.shot.save"), { scope.launch { val ok = saveToGallery(ctx, shot!!); toast.show(if (ok) tr(LocalLangHolder.lang, "ctl.shot.saved") else tr(LocalLangHolder.lang, "ctl.shot.fail"), !ok) } }, Modifier.weight(1f), Icons.Filled.Download)
                        }
                    }
                }
            }
        }

        // ---- power
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(Icons.Outlined.PowerSettingsNew, t("ctl.power"), p.bad)
                if (!perms.power) Disabled() else {
                    Spacer(Modifier.height(12.dp))
                    acts.chunked(2).forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            r.forEach { a ->
                                val col = if (a.danger) p.bad else p.text
                                GhostButton(t(a.key), { if (a.confirm) { pending = a; delayMin = 0 } else send({ session.client.power(a.id) }) }, Modifier.weight(1f), a.icon, color = col, compact = true)
                            }
                        }
                    }
                }
            }
        }

        // ---- clipboard
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(Icons.Outlined.ContentPaste, t("ctl.clip"), p.warn)
                if (!perms.clipboard) Disabled() else {
                    Spacer(Modifier.height(10.dp))
                    Field(clip, { clip = it }, t("ctl.clip.hint"), singleLine = false)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(t("ctl.clip.send"), { send({ session.client.clipboardSet(clip) }) }, Modifier.weight(1f), Icons.Filled.Upload)
                        GhostButton(t("ctl.clip.get"), {
                            scope.launch {
                                try {
                                    val txt = session.client.clipboardGet(); clip = txt
                                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("PC", txt))
                                    toast.show(tr(LocalLangHolder.lang, "ctl.clip.copied"), false)
                                } catch (e: Exception) { toast.show(apiMessage(e), true) }
                            }
                        }, Modifier.weight(1f), Icons.Filled.Download)
                    }
                }
            }
        }

        // ---- message
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(Icons.Outlined.Chat, t("ctl.message"), p.a1)
                Spacer(Modifier.height(10.dp))
                Field(msg, { msg = it }, t("ctl.msg.hint"), singleLine = false)
                Spacer(Modifier.height(10.dp))
                GhostButton(t("ctl.msg.send"), { send({ session.client.message(msg, "PcPulse"); msg = "" }) }, Modifier.fillMaxWidth(), Icons.AutoMirrored.Filled.Send)
            }
        }

        // ---- run (only if enabled on the PC)
        if (perms.run) item {
            GlassCard(Modifier.fillMaxWidth(), accent = p.warn) {
                CardTitle(Icons.Outlined.RocketLaunch, t("ctl.run"), p.warn)
                Spacer(Modifier.height(10.dp))
                Field(cmd, { cmd = it }, t("ctl.run.hint"))
                Spacer(Modifier.height(10.dp))
                GradientButton(t("ctl.run.go"), { send({ session.client.run(cmd) }) }, Modifier.fillMaxWidth(), Icons.Filled.PlayArrow, enabled = cmd.isNotBlank())
            }
        }
    }

    pending?.let { a ->
        AlertDialog(
            onDismissRequest = { pending = null }, containerColor = p.bg2,
            icon = { Icon(a.icon, null, tint = if (a.danger) p.bad else p.a1, modifier = Modifier.size(32.dp)) },
            title = { AppText(t("ctl.confirm", t(a.key)), size = 18.sp, weight = FontWeight.Bold) },
            text = {
                Column {
                    Muted(t("ctl.confirm.d", pcName), size = 14.sp)
                    if (a.id in listOf("shutdown", "restart")) {
                        Spacer(Modifier.height(14.dp)); Muted(t("ctl.delay"), size = 12.sp); Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 1, 5, 15, 30).forEach { m ->
                                val on = delayMin == m
                                Box(Modifier.clip(CircleShape).background(if (on) p.a1.copy(alpha = .3f) else p.card).border(1.dp, if (on) p.a1 else p.stroke, CircleShape).clickable { delayMin = m }.padding(horizontal = 11.dp, vertical = 7.dp)) {
                                    AppText(if (m == 0) t("ctl.now") else "$m", size = 12.sp, color = if (on) p.text else p.muted)
                                }
                            }
                        }
                        if (delayMin > 0) Muted(t("ctl.min"), size = 11.sp)
                    }
                }
            },
            confirmButton = { TextButton({ val d = delayMin * 60; pending = null; send({ session.client.power(a.id, d) }) }) { AppText(t(a.key), color = if (a.danger) p.bad else p.a1, weight = FontWeight.Bold) } },
            dismissButton = { TextButton({ pending = null }) { AppText(t("cancel"), color = p.muted) } },
        )
    }

    if (showShot && shot != null) ShotViewer(shot!!) { showShot = false }
}

@Composable
private fun CardTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, size = 38.dp); Spacer(Modifier.width(12.dp))
        AppText(title, size = 16.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun Disabled() {
    Spacer(Modifier.height(10.dp)); Muted(t("ctl.noPerm"), size = 13.sp)
}

@Composable
private fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Int, filled: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(size.dp).clip(CircleShape).then(if (filled) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.a1, p.a2))) else Modifier.background(p.card).border(1.dp, p.stroke, CircleShape)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (filled) Color.White else p.text, modifier = Modifier.size((size * .5f).dp)) }
}

@Composable
private fun ShotViewer(bytes: ByteArray, onClose: () -> Unit) {
    val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } ?: return
    var scale by remember { mutableStateOf(1f) }
    var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 6f); off = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else off + pan }
        }) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y }, contentScale = ContentScale.Fit)
            Box(Modifier.statusBarsPadding().padding(16.dp).size(44.dp).clip(CircleShape).background(Color(0x88000000)).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, null, tint = Color.White) }
        }
    }
}

private fun shareImage(ctx: Context, bytes: ByteArray) {
    try {
        val dir = File(ctx.cacheDir, "shots").apply { mkdirs() }
        val f = File(dir, "pc-screen.jpg"); f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).apply { type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

private suspend fun saveToGallery(ctx: Context, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
    try {
        val name = "PcPulse_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PcPulse") }
            val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return@withContext false
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "PcPulse").apply { mkdirs() }
            val f = File(dir, name); f.writeBytes(bytes)
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), arrayOf("image/jpeg"), null)
        }
        true
    } catch (_: Exception) { false }
}
