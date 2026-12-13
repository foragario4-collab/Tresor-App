package app.glass.tresor.ui.screens

import app.glass.tresor.ui.tl
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.glass.tresor.App
import app.glass.tresor.ui.G
import app.glass.tresor.ui.Haptic
import app.glass.tresor.ui.Ic
import app.glass.tresor.ui.Pill
import app.glass.tresor.ui.PillButton
import app.glass.tresor.ui.fileUri
import app.glass.tresor.ui.formatDuration
import app.glass.tresor.ui.glass
import app.glass.tresor.ui.pressable
import app.glass.tresor.vault.FolderKind
import app.glass.tresor.vault.Item
import app.glass.tresor.vault.ItemType
import app.glass.tresor.vault.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile

/**
 * Eigene Kamera: Fotos gehen direkt aus dem Speicher verschlüsselt in den Tresor – keine fremde Kamera-App,
 * keine Galerie, keine Datei. Ortsdaten (EXIF) werden dabei automatisch entfernt.
 * Videos liegen während der Aufnahme kurz im privaten App-Speicher und werden danach verschlüsselt und überschrieben.
 */
/** Kennung für „gesperrte Kategorie – nur einwerfen“, z. B. "drop:MEDIA". */
const val DROP_PREFIX = "drop:"

/** Eine Aufnahme dieser Kamera-Sitzung – nur im Arbeitsspeicher, weg beim Schließen. */
private class Shot(val key: Long, val thumb: ImageBitmap, var preview: ByteArray?, val video: Boolean, val durationMs: Long)

/** Wohin die Kamera speichert: offener Ordner oder Einwurf in die gesperrte Kategorie. */
private class CamTarget(val vault: app.glass.tresor.vault.Vault, val fid: String?, val dropKind: FolderKind?) {
    fun store(input: java.io.InputStream, item: Item, thumb: ByteArray?) {
        if (fid != null) vault.importStream(fid, input, item, thumb)
        else vault.drop(dropKind!!, input, item, thumb)
    }
}

@Composable
fun CameraScreen(fid: String, startVideo: Boolean) {
    val vault = App.vault ?: return
    // Gesperrte Kategorie: neue Aufnahmen werden nur eingeworfen. Ist sie inzwischen offen, normal speichern.
    val target = remember(fid) {
        if (fid.startsWith(DROP_PREFIX)) {
            val kind = try { FolderKind.valueOf(fid.removePrefix(DROP_PREFIX)) } catch (e: Exception) { FolderKind.MEDIA }
            val open = if (vault.isCategoryOpen(kind))
                vault.folders.firstOrNull { it.kind == kind && !it.isProtected && !it.hidden && it.id in vault.unlockedFolders }?.id
            else null
            if (open != null) CamTarget(vault, open, null) else CamTarget(vault, null, kind)
        } else CamTarget(vault, fid, null)
    }
    val dropMode = target.fid == null
    val shots = remember { androidx.compose.runtime.mutableStateListOf<Shot>() }
    var viewer by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            shots.forEach { s -> s.preview?.let { java.util.Arrays.fill(it, 0) }; s.preview = null }
            shots.clear()
        }
    }
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var videoMode by remember { mutableStateOf(startVideo) }
    var front by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recStart by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(0L) }
    var saved by remember { mutableStateOf(0) }
    fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    var camOk by remember { mutableStateOf(has(Manifest.permission.CAMERA)) }

    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        App.suppressLock = false
        camOk = r[Manifest.permission.CAMERA] == true || has(Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit) {
        if (!camOk || !has(Manifest.permission.RECORD_AUDIO)) {
            App.suppressLock = true
            perms.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    val controller = remember {
        LifecycleCameraController(ctx).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    DisposableEffect(camOk) {
        if (camOk) try { controller.bindToLifecycle(owner) } catch (_: Exception) {}
        onDispose {
            try { recording?.stop() } catch (_: Exception) {}
            try { controller.unbind() } catch (_: Exception) {}
        }
    }
    LaunchedEffect(front) {
        controller.cameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }
    LaunchedEffect(flash) {
        controller.imageCaptureFlashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    LaunchedEffect(recording) {
        while (recording != null) { now = System.currentTimeMillis(); delay(500) }
    }

    fun takePhoto() {
        if (busy) return
        busy = true
        controller.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val rot = image.imageInfo.rotationDegrees
                val buf = image.planes[0].buffer
                val raw = ByteArray(buf.remaining()).also { buf.get(it) }
                image.close()
                scope.launch {
                    val shot = withContext(Dispatchers.IO) { savePhoto(target, raw, rot, front) }
                    busy = false
                    if (shot != null) { saved++; shots.add(0, shot) } else App.toast(tl("Foto konnte nicht gespeichert werden"))
                }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                App.toast(tl("Foto fehlgeschlagen"))
            }
        })
    }

    fun toggleVideo() {
        val r = recording
        if (r != null) { r.stop(); recording = null; return }
        val dir = File(ctx.cacheDir, "cam").apply { mkdirs() }
        val file = File(dir, "rec_${System.currentTimeMillis()}.mp4")
        val audio = if (has(Manifest.permission.RECORD_AUDIO)) AudioConfig.create(true) else AudioConfig.AUDIO_DISABLED
        try {
            recStart = System.currentTimeMillis()
            recording = controller.startRecording(FileOutputOptions.Builder(file).build(), audio, ContextCompat.getMainExecutor(ctx)) { ev ->
                if (ev is VideoRecordEvent.Finalize) {
                    recording = null
                    busy = true
                    scope.launch {
                        val shot = withContext(Dispatchers.IO) {
                            try {
                                if (ev.hasError() && file.length() == 0L) null
                                else saveVideo(ctx, target, file)
                            } catch (e: Exception) {
                                null
                            } finally {
                                shred(file)
                            }
                        }
                        busy = false
                        if (shot != null) { saved++; shots.add(0, shot) } else App.toast(tl("Video konnte nicht gespeichert werden"))
                    }
                }
            }
        } catch (e: Exception) {
            recording = null
            shred(file)
            App.toast(tl("Videoaufnahme nicht möglich"))
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (camOk) {
            AndroidView(
                factory = { c -> PreviewView(c).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(Modifier.align(Alignment.Center).padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Ic.camera, null, tint = G.dim, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(12.dp))
                Text(tl("Kamera-Zugriff fehlt"), style = G.headline)
                Spacer(Modifier.height(12.dp))
                PillButton(tl("Erlauben"), primary = true) { App.suppressLock = true; perms.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }
            }
        }

        // Oben: Schließen, Blitz, Zähler
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CamRound(Ic.close, tl("Schließen")) { App.nav.pop() }
            Spacer(Modifier.weight(1f))
            if (recording != null) {
                Row(Modifier.glass(Pill).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(G.red))
                    Spacer(Modifier.width(8.dp))
                    Text(formatDuration(now - recStart), style = G.callout.copy(color = Color.White))
                }
            } else if (saved > 0 || dropMode) {
                Row(Modifier.glass(Pill).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dropMode) {
                        Icon(Ic.lock, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        if (saved > 0) tl("%1\$s verschlüsselt", saved) else tl("Fotos gesperrt"),
                        style = G.footnote.copy(color = Color.White)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (!videoMode) CamRound(Ic.flash, if (flash) tl("Blitz an") else tl("Blitz aus"), active = flash) { flash = !flash }
            else Spacer(Modifier.size(48.dp))
        }

        // Unten: Modus, Auslöser, Kamera wechseln
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 26.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.glass(Pill).padding(4.dp)) {
                ModeTab(tl("Foto"), !videoMode, enabled = recording == null) { videoMode = false }
                ModeTab(tl("Video"), videoMode, enabled = recording == null) { videoMode = true }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                LastShotButton(shots.firstOrNull()) { if (shots.isNotEmpty()) viewer = 0 }
                Box(
                    Modifier.size(78.dp).border(4.dp, Color.White, CircleShape).padding(7.dp)
                        .pressable(CircleShape, scaleTo = 0.9f, highlight = 0f, haptic = Haptic.CONFIRM, enabled = camOk && !busy) {
                            if (videoMode) toggleVideo() else takePhoto()
                        }
                        .clip(if (recording != null) app.glass.tresor.ui.sq(10) else CircleShape)
                        .background(if (videoMode) G.red else Color.White)
                )
                CamRound(Ic.refresh, tl("Kamera wechseln"), enabled = recording == null) { front = !front }
            }
        }

        viewer?.let { start ->
            SessionViewer(shots, start, dropMode) { viewer = null }
        }
    }
}

/** Unten links: die letzte Aufnahme als kleines Vorschaubild (wie beim iPhone). */
@Composable
private fun LastShotButton(last: Shot?, onClick: () -> Unit) {
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(last?.key) {
        if (last != null) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 500f))
        }
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        if (last != null) {
            Box(
                Modifier.size(48.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .pressable(shape, scaleTo = 0.9f) { onClick() }
                    .clip(shape)
                    .border(1.5.dp, Color.White, shape)
            ) {
                Image(last.thumb, tl("Letzte Aufnahme"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * Nur die Aufnahmen dieser Sitzung ansehen – auch wenn die Foto-Kategorie gesperrt ist.
 * Ältere Fotos bleiben verborgen, bis man die Kategorie mit dem Code öffnet.
 */
@Composable
private fun SessionViewer(shots: List<Shot>, start: Int, dropMode: Boolean, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler { onClose() }
    LaunchedEffect(shots.isEmpty()) { if (shots.isEmpty()) onClose() }
    if (shots.isEmpty()) return
    val pager = rememberPagerState(initialPage = start.coerceIn(0, shots.size - 1)) { shots.size }
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { shots[it].key }) { page ->
            val s = shots[page]
            val full by produceState<ImageBitmap?>(null, s.key) {
                value = withContext(Dispatchers.IO) {
                    s.preview?.let { p -> try { BitmapFactory.decodeByteArray(p, 0, p.size)?.asImageBitmap() } catch (e: Exception) { null } }
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(full ?: s.thumb, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                if (s.video) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            Icon(Ic.video, null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            formatDuration(s.durationMs),
                            style = G.callout.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.glass(Pill).padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Oben: Schließen und Zähler
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CamRound(Ic.close, tl("Schließen")) { onClose() }
            Spacer(Modifier.weight(1f))
            Text(
                tl("%1\$s von %2\$s", pager.currentPage + 1, shots.size),
                style = G.callout.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.glass(Pill).padding(horizontal = 14.dp, vertical = 8.dp)
            )
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(48.dp))
        }

        // Unten: Hinweis, dass nur die neuen Aufnahmen sichtbar sind
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp, start = 24.dp, end = 24.dp)
                .glass(Pill).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Ic.lock, null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (dropMode) tl("Nur Aufnahmen von jetzt – der Rest bleibt gesperrt") else tl("Aufnahmen von jetzt – verschlüsselt gespeichert"),
                style = G.footnote.copy(color = Color.White)
            )
        }
    }
}

@Composable
private fun CamRound(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).pressable(CircleShape, scaleTo = 0.88f, enabled = enabled) { onClick() }
            .clip(CircleShape).background(if (active) Color.White else Color.Black.copy(alpha = 0.4f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = if (active) Color.Black else Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun ModeTab(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.pressable(Pill, enabled = enabled, haptic = Haptic.NONE) { onClick() }
            .clip(Pill).background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(label, style = G.callout.copy(color = if (selected) Color(0xFFFFD60A) else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
    }
}

/** Foto drehen, Metadaten (Ort, Gerät) entfernen, verschlüsselt speichern. Nichts landet als Datei. */
private fun savePhoto(target: CamTarget, jpeg: ByteArray, rotation: Int, mirror: Boolean): Shot? = try {
    val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: throw IllegalStateException()
    val m = Matrix().apply {
        postRotate(rotation.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    val bmp = if (rotation != 0 || mirror) Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true) else src
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 94, out)
    val data = out.toByteArray()
    val longest = maxOf(bmp.width, bmp.height)
    val small = Bitmap.createScaledBitmap(bmp, bmp.width * 480 / longest, bmp.height * 480 / longest, true)
    val thumb = Media.jpeg(small)
    // Ansicht für diese Sitzung (nur im Arbeitsspeicher, kleiner als das Original)
    val pv = if (longest > 1600) Bitmap.createScaledBitmap(bmp, bmp.width * 1600 / longest, bmp.height * 1600 / longest, true) else bmp
    val preview = Media.jpeg(pv, 85)
    if (pv !== bmp) pv.recycle()
    val now = System.currentTimeMillis()
    val name = "Foto_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.GERMANY).format(java.util.Date(now)) + ".jpg"
    val item = Item(target.vault.newItemId(), name, "image/jpeg", ItemType.IMAGE, data.size.toLong(), now, now, bmp.width, bmp.height, hasThumb = true)
    target.store(ByteArrayInputStream(data), item, thumb)
    val shot = Shot(System.nanoTime(), small.asImageBitmap(), preview, false, 0)
    if (bmp !== src && bmp !== small) bmp.recycle()
    if (src !== small) src.recycle()
    java.util.Arrays.fill(data, 0)
    shot
} catch (e: Exception) {
    null
}

/** Video mit Vorschaubild und Länge verschlüsselt speichern. */
private fun saveVideo(ctx: android.content.Context, target: CamTarget, file: File): Shot? {
    val vi = Media.videoInfo(ctx, fileUri(ctx, file))
    var thumb: ByteArray? = null
    var thumbBmp: Bitmap? = null
    vi.thumb?.let { b ->
        val longest = maxOf(b.width, b.height)
        val s = if (longest > 480) Bitmap.createScaledBitmap(b, b.width * 480 / longest, b.height * 480 / longest, true) else b
        thumb = Media.jpeg(s)
        if (s !== b) b.recycle()
        thumbBmp = s
    }
    val now = System.currentTimeMillis()
    val name = "Video_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.GERMANY).format(java.util.Date(now)) + ".mp4"
    val item = Item(
        target.vault.newItemId(), name, "video/mp4", ItemType.VIDEO, file.length(), now, now,
        vi.w, vi.h, durationMs = vi.durationMs, hasThumb = thumb != null
    )
    java.io.FileInputStream(file).use { target.store(it, item, thumb) }
    val img = thumbBmp?.asImageBitmap() ?: Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.DKGRAY) }.asImageBitmap()
    return Shot(System.nanoTime(), img, null, true, vi.durationMs)
}

/** Temporäre Videodatei überschreiben und löschen. */
private fun shred(f: File) {
    try {
        if (f.exists()) {
            RandomAccessFile(f, "rw").use { raf ->
                val zero = ByteArray(64 * 1024)
                var left = raf.length()
                while (left > 0) { val n = minOf(left, zero.size.toLong()).toInt(); raf.write(zero, 0, n); left -= n }
            }
        }
    } catch (_: Exception) {
    }
    f.delete()
}
