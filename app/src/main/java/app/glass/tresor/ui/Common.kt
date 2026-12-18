package app.glass.tresor.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.glass.tresor.App
import app.glass.tresor.vault.Item
import app.glass.tresor.vault.ItemType
import app.glass.tresor.vault.Media
import app.glass.tresor.vault.ThumbCache
import app.glass.tresor.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ───────────────────────── Vorschaubild ─────────────────────────

private val placeholderColors = listOf(
    Color(0xFF34507E), Color(0xFF6B4A7D), Color(0xFF2F6A62), Color(0xFF7D5A3A),
    Color(0xFF4A5D8A), Color(0xFF3D6B4F), Color(0xFF80485A), Color(0xFF55607A)
)

fun placeholderFor(id: String) = placeholderColors[(id.hashCode() and 0x7fffffff) % placeholderColors.size]

@Composable
fun Thumb(vault: Vault, fid: String, item: Item, modifier: Modifier = Modifier, showBadge: Boolean = true) {
    var bmp by remember(fid, item.id) { mutableStateOf<ImageBitmap?>(ThumbCache.get(vault.slot, fid, item.id)) }
    LaunchedEffect(fid, item.id) {
        if (bmp == null && item.hasThumb) {
            bmp = withContext(Dispatchers.IO) {
                vault.readThumb(fid, item.id)?.let { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }?.also { ThumbCache.put(vault.slot, fid, item.id, it) }
            }
        }
    }
    val alpha by animateFloatAsState(if (bmp != null) 1f else 0f, tween(220), label = "thumbAlpha")
    Box(modifier.background(placeholderFor(item.id))) {
        bmp?.let {
            Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha })
        }
        if (!item.hasThumb && item.type != ItemType.IMAGE) {
            Icon(
                when (item.type) { ItemType.VIDEO -> Ic.video; ItemType.AUDIO -> Ic.music; else -> Ic.file }, null, tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.Center).size(26.dp)
            )
        }
        if (showBadge && item.type == ItemType.VIDEO) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Ic.play, null, tint = Color.White, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(formatDuration(item.durationMs), style = G.caption.copy(color = Color.White, fontSize = 11.sp))
            }
        }
    }
}

// ───────────────────────── Sheet & Eingabefelder ─────────────────────────

/** Glas-Sheet, das von unten hochfährt (im selben Fenster → Screenshot-Schutz gilt). */
@Composable
fun BoxScope.Sheet(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
        )
    }
    AnimatedVisibility(
        visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(200))
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(10.dp)
                .clip(sq(38))
                .background(G.sheet)
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.06f))), sq(38))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(22.dp),
            content = content
        )
    }
    if (visible) BackHandler { onDismiss() }
}

@Composable
fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    numeric: Boolean = false,
    autoFocus: Boolean = false,
    singleLine: Boolean = true,
    onDone: (() -> Unit)? = null,
    keyboardType: KeyboardType? = null,
) {
    var show by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (autoFocus) LaunchedEffect(Unit) { try { fr.requestFocus() } catch (_: Exception) {} }
    Row(
        modifier
            .fillMaxWidth()
            .then(if (singleLine) Modifier.height(54.dp) else Modifier.heightIn(min = 54.dp))
            .clip(if (singleLine) Pill else sq(22))
            .background(Color.White.copy(alpha = if (focused) 0.13f else 0.09f))
            .border(1.dp, if (focused) G.accentText.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f), if (singleLine) Pill else sq(22))
            .padding(start = 20.dp, end = 8.dp, top = if (singleLine) 0.dp else 14.dp, bottom = if (singleLine) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = G.body.copy(color = G.faint), maxLines = 1)
            // Eingabe über die Tresor-Tastatur (wenn eingeschaltet) – keine fremde Tastatur-App liest mit
            TresorTextField(
                value = value,
                onValueChange = onChange,
                singleLine = singleLine,
                textStyle = G.body,
                visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when {
                        keyboardType != null -> keyboardType
                        numeric -> KeyboardType.NumberPassword
                        password -> KeyboardType.Password
                        else -> KeyboardType.Text
                    },
                    imeAction = ImeAction.Done,
                    autoCorrectEnabled = !password && !numeric
                ),
                onAction = onDone,
                onFocusChanged = { focused = it },
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
            )
        }
        if (password) {
            Box(
                Modifier.size(40.dp).pressable(CircleShape, haptic = Haptic.NONE) { show = !show },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (show) Ic.eyeOff else Ic.eye, if (show) tl("Verbergen") else tl("Anzeigen"), tint = G.dim, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Code-Eingabe wie beim iPhone: Punkte in der Mitte, darunter runde Glastasten.
 * [left] = Taste unten links (z. B. Fingerabdruck), sonst leer.
 */
@Composable
fun CodePad(
    code: String,
    onChange: (String) -> Unit,
    maxLen: Int = 12,
    error: Boolean = false,
    left: (@Composable () -> Unit)? = null,
) {
    // Tastengröße passt sich der Bildschirmhöhe an → nichts wird abgeschnitten, auch auf kleinen Handys
    val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val key = when { h >= 800 -> 74.dp; h >= 700 -> 66.dp; else -> 58.dp }
    val gapV = if (h >= 800) 14.dp else 10.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Punkte: mindestens 6, wachsen mit der Eingabe mit – immer mittig
        val shown = maxOf(6, code.length)
        Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until shown) {
                val filled = i < code.length
                Box(
                    Modifier.size(12.dp).clip(CircleShape)
                        .background(if (filled) (if (error) G.red else Color.White) else Color.Transparent)
                        .border(1.5.dp, if (error) G.red else Color.White.copy(alpha = 0.8f), CircleShape)
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        val letters = listOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")
        Column(verticalArrangement = Arrangement.spacedBy(gapV)) {
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    for (c in 1..3) {
                        val d = r * 3 + c
                        PadKey(d.toString(), letters[d - 1], key) { if (code.length < maxLen) onChange(code + ('0' + d)) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(key), contentAlignment = Alignment.Center) { left?.invoke() }
                PadKey("0", "", key) { if (code.length < maxLen) onChange(code + '0') }
                Box(
                    Modifier.size(key).pressable(CircleShape, scaleTo = 0.9f, haptic = Haptic.TICK) { if (code.isNotEmpty()) onChange(code.dropLast(1)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (code.isEmpty()) "" else tl("Löschen"), style = G.callout.copy(color = Color.White, fontWeight = FontWeight.Medium))
                }
            }
        }
    }
}

@Composable
private fun PadKey(digit: String, sub: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size)
            .pressable(CircleShape, scaleTo = 0.9f, highlight = 0.2f, haptic = Haptic.TICK) { onClick() }
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.10f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.08f))), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, style = G.body.copy(fontSize = if (size >= 70.dp) 30.sp else 26.sp, fontWeight = FontWeight.Normal, color = Color.White), maxLines = 1)
            Text(sub, style = G.footnote.copy(fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f)), maxLines = 1)
        }
    }
}

@Composable
fun SheetHeader(icon: ImageVector, title: String, text: String?) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = G.title2.copy(fontSize = 21.sp))
        if (text != null) {
            Spacer(Modifier.height(4.dp))
            Text(text, style = G.callout.copy(color = G.dim), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Spacer(Modifier.height(18.dp))
    }
}

// ───────────────────────── Import / Kamera / Export ─────────────────────────

class ImportActions(
    val busy: () -> Int,
    val pickMedia: () -> Unit,
    val pickFiles: () -> Unit,
    val takePhoto: () -> Unit,
    val takeVideo: () -> Unit,
    val pickAudio: () -> Unit = {},
)

private val stamp get() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.GERMANY).format(Date())

@Composable
fun rememberImport(vault: Vault, targetFid: () -> String?, onDone: (Int) -> Unit = {}): ImportActions {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableIntStateOf(0) }

    // Android fragt selbst nach, ob die Originale gelöscht werden dürfen (wie bei Photok)
    val deleter = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        App.suppressLock = false
        if (r.resultCode == android.app.Activity.RESULT_OK) App.toast(tl("Originale gelöscht"))
    }

    fun offerDeleteOriginals(imported: List<Uri>) {
        if (!App.prefs.getBoolean("deleteOriginals", true) || imported.isEmpty()) return
        val media = imported.mapNotNull { toMediaStoreUri(ctx, it) }
        if (media.isEmpty()) return
        try {
            val pi = android.provider.MediaStore.createDeleteRequest(ctx.contentResolver, media)
            App.suppressLock = true
            deleter.launch(androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build())
        } catch (e: Exception) {
            App.suppressLock = false
            App.toast(tl("Originale bitte in der Galerie löschen"))
        }
    }

    fun run(uris: List<Uri>, names: List<String?>? = null, offerDelete: Boolean = false, cleanup: (() -> Unit)? = null) {
        val fid = targetFid() ?: return
        busy = uris.size
        scope.launch {
            var n = 0
            val done = mutableListOf<Uri>()
            for ((i, u) in uris.withIndex()) {
                val ok = withContext(Dispatchers.IO) { Media.importUri(ctx, vault, fid, u, names?.getOrNull(i)) != null }
                if (ok) { n++; done += u }
                busy--
            }
            cleanup?.invoke()
            busy = 0
            onDone(n)
            if (n > 0) App.toast(if (n == 1) tl("1 Element verschlüsselt") else tl("%1\$s Elemente verschlüsselt", n))
            else App.toast(tl("Import fehlgeschlagen"))
            if (offerDelete) offerDeleteOriginals(done)
        }
    }

    val media = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        App.suppressLock = false
        if (uris.isNotEmpty()) run(uris, offerDelete = true)
    }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        App.suppressLock = false
        if (uris.isNotEmpty()) run(uris, offerDelete = true)
    }
    return remember(vault) {
        ImportActions(
            busy = { busy },
            pickMedia = {
                App.suppressLock = true
                try {
                    media.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                } catch (e: Exception) {
                    App.suppressLock = false
                    App.toast(tl("Keine Galerie-Auswahl verfügbar"))
                }
            },
            pickFiles = {
                App.suppressLock = true
                try {
                    docs.launch(arrayOf("*/*"))
                } catch (e: Exception) {
                    App.suppressLock = false
                }
            },
            // Eigene Kamera: Aufnahmen gehen direkt verschlüsselt in den Ordner
            takePhoto = { targetFid()?.let { App.nav.push(app.glass.tresor.Screen.Camera(it, false)) } },
            takeVideo = { targetFid()?.let { App.nav.push(app.glass.tresor.Screen.Camera(it, true)) } },
            pickAudio = {
                App.suppressLock = true
                try {
                    docs.launch(arrayOf("audio/*", "application/ogg"))
                } catch (e: Exception) {
                    App.suppressLock = false
                }
            },
        )
    }
}

/** Wandelt eine Auswahl-Adresse in die Galerie-Adresse um, damit Android das Original löschen kann. */
fun toMediaStoreUri(ctx: android.content.Context, u: Uri): Uri? {
    try {
        android.provider.MediaStore.getMediaUri(ctx, u)?.let { return it }
    } catch (_: Exception) {
    }
    if (u.authority == android.provider.MediaStore.AUTHORITY) {
        val id = u.lastPathSegment?.toLongOrNull() ?: return null
        return if (u.path?.contains("picker") == true)
            android.content.ContentUris.withAppendedId(
                android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL), id
            )
        else u
    }
    return null
}

fun fileUri(ctx: android.content.Context, f: File): Uri =
    FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

/** Export in einen Ordner nach Wahl (entschlüsselt!). */
@Composable
fun rememberExport(vault: Vault): (List<Pair<String, Item>>) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<Pair<String, Item>>>(emptyList()) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        App.suppressLock = false
        val list = pending
        pending = emptyList()
        if (treeUri == null || list.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val n = withContext(Dispatchers.IO) {
                var count = 0
                val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
                for ((fid, item) in list) {
                    try {
                        val name = if (item.type == ItemType.NOTE) tl("%1\$s.txt", item.name.ifBlank { tl("Notiz") }) else item.name
                        val mime = if (item.type == ItemType.NOTE) "text/plain" else item.mime
                        val doc = DocumentsContract.createDocument(ctx.contentResolver, parent, mime, name) ?: continue
                        ctx.contentResolver.openOutputStream(doc)?.use { vault.exportTo(fid, item.id, it) }
                        count++
                    } catch (_: Exception) {
                    }
                }
                count
            }
            App.toast(if (n == 1) tl("1 Element exportiert") else tl("%1\$s Elemente exportiert", n))
        }
    }
    return { list ->
        pending = list
        App.suppressLock = true
        try {
            tree.launch(null)
        } catch (e: Exception) {
            App.suppressLock = false
        }
    }
}

/** Datei entschlüsselt an eine andere App übergeben (z. B. PDF-Viewer). */
suspend fun openWith(ctx: android.content.Context, vault: Vault, fid: String, item: Item) {
    val name = app.glass.tresor.vault.Media.safeName(item.name)
    val f = withContext(Dispatchers.IO) {
        // Eigener Unterordner pro Freigabe: nie fremde Dateien überschreiben
        val dir = File(File(ctx.cacheDir, "share"), System.nanoTime().toString(36)).apply { mkdirs() }
        val out = File(dir, name)
        out.outputStream().use { vault.exportTo(fid, item.id, it) }
        out
    }
    App.lastShare = System.currentTimeMillis()
    // Klartext-Kopie nach 2 Minuten löschen (Zeit genug, im „Öffnen mit“-Dialog zu wählen). Eine App, die die Datei schon geöffnet hat,
    // liest trotzdem weiter (offene Dateien bleiben gültig) – aber danach liegt nichts mehr herum.
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        try { f.parentFile?.deleteRecursively() } catch (_: Exception) {}
    }, 120_000)
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(fileUri(ctx, f), app.glass.tresor.vault.Media.mimeFor(name, item.mime))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(Intent.createChooser(i, tl("Öffnen mit")))
    } catch (e: Exception) {
        App.toast(tl("Keine passende App gefunden"))
    }
}

// ───────────────────────── Bestätigung ─────────────────────────

@Composable
fun BoxScope.ConfirmSheet(
    visible: Boolean,
    title: String,
    text: String,
    confirm: String,
    destructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Sheet(visible, onDismiss) {
        SheetHeader(if (destructive) Ic.trash else Ic.check, title, text)
        PillButton(
            confirm, primary = !destructive, modifier = Modifier.fillMaxWidth(),
            textColor = if (destructive) G.red else null
        ) { onConfirm() }
        Spacer(Modifier.height(10.dp))
        PillButton(tl("Abbrechen"), modifier = Modifier.fillMaxWidth()) { onDismiss() }
    }
}

val dateFmt get() = SimpleDateFormat(tl("d. MMM yyyy"), app.glass.tresor.ui.I18n.locale)

@Composable
fun BusyBanner(count: Int, modifier: Modifier = Modifier) {
    AnimatedVisibility(count > 0, modifier = modifier, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
        Row(
            Modifier.glass(Pill, G.fillStrong).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
            Text(tl("Verschlüssele … noch %1\$s", count), style = G.callout.copy(fontWeight = FontWeight.Medium))
        }
    }
}

