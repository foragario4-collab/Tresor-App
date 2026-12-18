package app.glass.tresor.net

import app.glass.tresor.chat.ChatService
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL

/**
 * Kleine Internet-Verbindungen der App (Update-Prüfung, Wetter, News, Bilder):
 * Läuft Tor gerade, gehen sie über Tor – auch die Namensauflösung (DNS).
 * So sieht der Anbieter nicht einmal, dass die App z. B. GitHub oder einen Wetterdienst fragt.
 * Läuft Tor nicht, geht es direkt (die Inhalte sind trotzdem per HTTPS verschlüsselt) –
 * außer „Internet nur über Tor“ ist eingeschaltet: dann wird Tor gestartet und ohne Tor nichts geladen.
 */
object TorNet {
    /** Einstellung „Internet nur über Tor“: nie direkt verbinden. */
    var strict: Boolean
        get() = try { app.glass.tresor.App.prefs.getBoolean("torStrict", false) } catch (e: Exception) { false }
        set(v) {
            app.glass.tresor.App.prefs.edit().putBoolean("torStrict", v).apply()
            if (!v) {
                ChatService.forApp = false
                val ctx = app.glass.tresor.App.ctx
                if (ChatService.running && !ChatService.forBrowser && app.glass.tresor.chat.ChatSpool.registry(ctx).isEmpty()) ChatService.stop(ctx)
            }
        }

    /** Letzte Nutzung von Tor für App-Abrufe – danach wird Tor nach [IDLE_MS] ohne Nutzung wieder beendet. */
    @Volatile
    private var lastUse = 0L
    private const val IDLE_MS = 5 * 60_000L
    @Volatile
    private var idleWatch: Thread? = null

    /** Ist die App gerade sichtbar? Nur dann darf Android den Tor-Dienst starten (seit Android 12). */
    private fun appVisible(): Boolean = try {
        val info = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(info)
        info.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    } catch (e: Exception) {
        false
    }

    /** Beendet Tor, sobald es 5 Minuten lang nur für App-Abrufe lief und niemand es mehr braucht. */
    @Synchronized
    private fun watchIdle() {
        if (idleWatch?.isAlive == true) return
        idleWatch = Thread {
            while (true) {
                try { Thread.sleep(30_000) } catch (e: InterruptedException) { return@Thread }
                if (!ChatService.forApp) return@Thread
                if (System.currentTimeMillis() - lastUse < IDLE_MS) continue
                ChatService.forApp = false
                val ctx = app.glass.tresor.App.ctx
                if (ChatService.running && !ChatService.forBrowser && app.glass.tresor.chat.ChatSpool.registry(ctx).isEmpty()) ChatService.stop(ctx)
                return@Thread
            }
        }.apply { isDaemon = true; start() }
    }

    /**
     * Wartet (höchstens [maxMs]) bis Tor bereit ist und startet es dafür bei Bedarf.
     * Blockiert – nur aus einem Hintergrund-Thread aufrufen.
     * Im Hintergrund (z. B. Widget) kann Android den Dienst nicht starten: dann sofort aufgeben statt zu warten.
     */
    private fun waitForTor(maxMs: Long): Proxy? {
        lastUse = System.currentTimeMillis()
        if (!ChatService.running) {
            if (!appVisible()) return null
            ChatService.forApp = true
            ChatService.start(app.glass.tresor.App.ctx)
            // Startet der Dienst nicht binnen 5 Sekunden, wird er auch nicht mehr starten
            val startEnd = System.currentTimeMillis() + 5_000
            while (!ChatService.running && System.currentTimeMillis() < startEnd) {
                try { Thread.sleep(250) } catch (e: InterruptedException) { return null }
            }
            if (!ChatService.running) return null
        } else {
            ChatService.forApp = true
        }
        watchIdle()
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            val p = proxy()
            if (p != Proxy.NO_PROXY) return p
            try { Thread.sleep(1000) } catch (e: InterruptedException) { return null }
        }
        return null
    }

    /** Proxy zu Tor, wenn Tor erreichbar ist, sonst direkt. */
    fun proxy(): Proxy {
        val port = ChatService.socksPort
        if (port <= 0) return Proxy.NO_PROXY
        return try {
            Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 300) }
            Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        } catch (e: Exception) {
            Proxy.NO_PROXY
        }
    }

    fun viaTor(): Boolean = proxy() != Proxy.NO_PROXY

    /**
     * Verbindung öffnen – über Tor, wenn möglich. Über Tor etwas längere Zeitlimits.
     * Achtung: kann im Modus „nur über Tor“ bis zu 90 Sekunden warten – nie vom Haupt-Thread aufrufen.
     */
    fun open(url: String): HttpURLConnection {
        // Nur verschlüsselte Verbindungen
        require(url.startsWith("https://")) { "Nur HTTPS erlaubt" }
        var p = proxy()
        if (p != Proxy.NO_PROXY && ChatService.forApp) lastUse = System.currentTimeMillis()
        if (p == Proxy.NO_PROXY && strict) {
            p = waitForTor(90_000) ?: throw java.io.IOException(app.glass.tresor.ui.tl("Tor ist nicht bereit – ohne Tor wird nichts geladen."))
        }
        val c = URL(url).openConnection(p) as HttpURLConnection
        if (p != Proxy.NO_PROXY) {
            c.connectTimeout = 30_000
            c.readTimeout = 60_000
        } else {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
        }
        return c
    }
}
