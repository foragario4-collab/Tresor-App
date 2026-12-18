package app.glass.tresor.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Zwischenablage für Vertrauliches: als „sensibel“ markiert (Android blendet die Vorschau aus,
 * Tastaturen speichern es nicht im Verlauf) und nach [seconds] Sekunden wieder geleert –
 * aber nur, wenn inzwischen nichts anderes kopiert wurde.
 */
object Clip {
    fun copySensitive(ctx: Context, label: String, text: String, seconds: Int = 45) {
        if (text.isEmpty()) return
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        try { cm.setPrimaryClip(clip) } catch (_: Exception) { return }
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                val cur = try { cm.primaryClip } catch (e: Exception) { null }
                val same = cur == null || (cur.itemCount > 0 && cur.getItemAt(0).text?.toString() == text)
                if (same) cm.clearPrimaryClip()
            } catch (_: Exception) {
            }
        }, seconds * 1000L)
    }
}
