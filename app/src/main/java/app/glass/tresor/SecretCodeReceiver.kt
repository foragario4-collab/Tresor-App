package app.glass.tresor

import app.glass.tresor.ui.tl
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * Geheimer Telefoncode *#*#ZAHL#*#* (Standard 8737 = T-R-E-S, in den Einstellungen änderbar).
 * Die Telefon-App meldet den Code an Apps, die ihn kennen – so lässt sich der Tresor
 * öffnen, auch wenn sein Symbol komplett versteckt ist.
 */
class SecretCodeReceiver : BroadcastReceiver() {
    companion object {
        private const val CH = "open"
        private const val ID = 7020
    }

    override fun onReceive(ctx: Context, intent: Intent?) {
        // Jeder Geheimcode kommt hier an – nur der eigene öffnet die App
        val code = intent?.data?.host ?: return
        // Schutz gegen Durchprobieren durch andere Apps: nach 5 falschen Codes Wartezeit
        // (30 s, verdoppelt bis 15 Min.) – in der Zeit öffnet auch der richtige Code nicht.
        val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now < p.getLong("dcLock", 0L)) return
        if (!DialCode.matches(ctx, code)) {
            val n = p.getInt("dcFail", 0) + 1
            val e = p.edit().putInt("dcFail", n)
            if (n >= 5) e.putLong("dcLock", now + (30_000L shl (n - 5).coerceAtMost(5)).coerceAtMost(15 * 60_000L))
            e.apply()
            return
        }
        p.edit().putInt("dcFail", 0).putLong("dcLock", 0L).apply()
        App.init(ctx)
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            ctx.startActivity(open)
        } catch (_: Exception) {
        }
        // Falls Android das direkte Öffnen aus dem Hintergrund blockiert: Mitteilung zum Antippen
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH, tl("Öffnen"), NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(ctx, 2, open, PendingIntent.FLAG_IMMUTABLE)
            nm.notify(
                ID, NotificationCompat.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_sync)
                    .setContentTitle(tl("Tippen zum Öffnen"))
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setTimeoutAfter(30_000)
                    .setContentIntent(pi)
                    .build()
            )
        } catch (_: Exception) {
        }
    }
}
