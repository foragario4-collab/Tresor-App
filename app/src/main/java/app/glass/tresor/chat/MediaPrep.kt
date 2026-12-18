package app.glass.tresor.chat

import app.glass.tresor.ui.tl
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import app.glass.tresor.vault.Item
import app.glass.tresor.vault.ItemType
import app.glass.tresor.vault.Media
import app.glass.tresor.vault.Vault
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Bereitet Fotos und Videos für den Chat vor.
 * Fotos werden neu gespeichert (max. 1600 px, JPEG) – dabei fallen Ort, Kamera-Daten usw. weg.
 * Videos werden ohne Neukodierung neu verpackt – dabei fallen Aufnahmeort (GPS) und andere Metadaten weg.
 * Höchstens 20 MB, mit kleinem Vorschaubild.
 */
object MediaPrep {
    class Prepared(val kind: String, val data: ByteArray, val w: Int, val h: Int, val dur: Long, val thumb: ByteArray?)

    /** Ergebnis oder Fehlermeldung zum Anzeigen. */
    class Result(val ok: Prepared?, val error: String?)

    private const val MAX_SIDE = 1600
    private const val THUMB_SIDE = 360

    private fun tooBig(size: Long) = tl("Video ist zu groß (%1\$s MB). Im Chat gehen Videos bis %2\$s MB.", size / (1024 * 1024), ChatEngine.MAX_MEDIA_BYTES / (1024 * 1024))

    private fun image(open: () -> InputStream): Result {
        val bmp = Media.decodeSampled(open, MAX_SIDE) ?: return Result(null, tl("Foto konnte nicht gelesen werden"))
        return try {
            val data = Media.jpeg(bmp, 82)
            val thumb = scaled(bmp, THUMB_SIDE)?.let { t -> Media.jpeg(t, 70).also { if (t !== bmp) t.recycle() } }
            Result(Prepared(Msg.KIND_IMAGE, data, bmp.width, bmp.height, 0, thumb), null)
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Video neu verpacken (Bild- und Tonspur 1:1 übernehmen), ohne Ort und sonstige Metadaten.
     * Klappt das nicht (ungewöhnliches Format), wird das Original genommen.
     * Die Zwischendateien liegen im privaten Kamera-Ordner, der beim Sperren geleert wird.
     */
    private fun stripVideo(bytes: ByteArray): ByteArray {
        val dir = java.io.File(app.glass.tresor.App.ctx.cacheDir, "cam").apply { mkdirs() }
        val stamp = System.nanoTime()
        val inF = java.io.File(dir, "s_in_$stamp.mp4")
        val outF = java.io.File(dir, "s_out_$stamp.mp4")
        val ex = android.media.MediaExtractor()
        var mux: android.media.MediaMuxer? = null
        return try {
            inF.writeBytes(bytes)
            ex.setDataSource(inF.absolutePath)
            val rot = try {
                android.media.MediaMetadataRetriever().let { r ->
                    try {
                        r.setDataSource(inF.absolutePath)
                        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    } finally { r.release() }
                }
            } catch (e: Exception) { 0 }
            val m = android.media.MediaMuxer(outF.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mux = m
            val map = HashMap<Int, Int>()
            var maxIn = 1024 * 1024
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(android.media.MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("video/") && !mime.startsWith("audio/")) continue
                map[i] = m.addTrack(f)
                ex.selectTrack(i)
                if (f.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) maxIn = maxOf(maxIn, f.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE))
            }
            if (map.isEmpty()) return bytes
            m.setOrientationHint(rot)   // nur die Drehung – kein Ort (setLocation wird nie gesetzt)
            m.start()
            val buf = java.nio.ByteBuffer.allocate(maxOf(maxIn, 4 * 1024 * 1024))
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                val n = ex.readSampleData(buf, 0)
                if (n < 0) break
                val track = map[ex.sampleTrackIndex]
                if (track != null) {
                    info.set(0, n, ex.sampleTime,
                        if (ex.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    m.writeSampleData(track, buf, info)
                }
                ex.advance()
            }
            m.stop()
            val out = outF.readBytes()
            if (out.size > ChatEngine.MAX_MEDIA_BYTES) bytes else out
        } catch (e: Throwable) {
            bytes
        } finally {
            try { mux?.release() } catch (_: Throwable) {}
            try { ex.release() } catch (_: Throwable) {}
            inF.delete(); outF.delete()
        }
    }

    private fun scaled(b: Bitmap, side: Int): Bitmap? = try {
        val longest = maxOf(b.width, b.height)
        if (longest <= side) b else Bitmap.createScaledBitmap(b, (b.width * side / longest).coerceAtLeast(1), (b.height * side / longest).coerceAtLeast(1), true)
    } catch (e: Throwable) {
        null
    }

    /** Aus dem Tresor (Datei bleibt dabei nur im Arbeitsspeicher entschlüsselt). */
    fun fromVault(v: Vault, fid: String, item: Item): Result = try {
        when (item.type) {
            ItemType.IMAGE -> {
                val bytes = ByteArrayOutputStream().also { v.exportTo(fid, item.id, it) }.toByteArray()
                image { ByteArrayInputStream(bytes) }
            }
            ItemType.VIDEO -> {
                if (item.size > ChatEngine.MAX_MEDIA_BYTES) Result(null, tooBig(item.size))
                else {
                    val bytes = ByteArrayOutputStream().also { v.exportTo(fid, item.id, it) }.toByteArray()
                    Result(Prepared(Msg.KIND_VIDEO, stripVideo(bytes), item.width, item.height, item.durationMs, v.readThumb(fid, item.id)), null)
                }
            }
            else -> Result(null, tl("Nur Fotos und Videos"))
        }
    } catch (e: OutOfMemoryError) {
        Result(null, tl("Zu wenig Speicher für diese Datei"))
    } catch (e: Exception) {
        Result(null, tl("Datei konnte nicht gelesen werden"))
    }

    /** Aus der Galerie des Handys (Auswahl über den System-Fotoauswähler, ohne Berechtigung). */
    fun fromUri(ctx: Context, uri: Uri): Result = try {
        val meta = Media.meta(ctx, uri)
        val open = { ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("nicht lesbar") }
        when {
            meta.mime.startsWith("image/") -> image(open)
            meta.mime.startsWith("video/") -> {
                if (meta.size > ChatEngine.MAX_MEDIA_BYTES) Result(null, tooBig(meta.size))
                else {
                    val bytes = open().use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > ChatEngine.MAX_MEDIA_BYTES) throw IllegalArgumentException("zu groß")
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                    val vi = Media.videoInfo(ctx, uri)
                    val thumb = vi.thumb?.let { b -> scaled(b, THUMB_SIDE)?.let { t -> Media.jpeg(t, 70).also { if (t !== b) t.recycle() } }.also { b.recycle() } }
                    Result(Prepared(Msg.KIND_VIDEO, stripVideo(bytes), vi.w, vi.h, vi.durationMs, thumb), null)
                }
            }
            else -> Result(null, tl("Nur Fotos und Videos"))
        }
    } catch (e: IllegalArgumentException) {
        Result(null, tooBig(ChatEngine.MAX_MEDIA_BYTES + 1L))
    } catch (e: OutOfMemoryError) {
        Result(null, tl("Zu wenig Speicher für diese Datei"))
    } catch (e: Exception) {
        Result(null, tl("Datei konnte nicht gelesen werden"))
    }
}

