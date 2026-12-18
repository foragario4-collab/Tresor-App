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

    /** Wartet (höchstens [maxMs]) bis Tor bereit ist und startet es dafür bei Bedarf. */
    private fun waitForTor(maxMs: Long): Proxy? {
        ChatService.forApp = true
        if (!ChatService.running) ChatService.start(app.glass.tresor.App.ctx)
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

    /** Verbindung öffnen – über Tor, wenn möglich. Über Tor etwas längere Zeitlimits. */
    fun open(url: String): HttpURLConnection {
        // Nur verschlüsselte Verbindungen
        require(url.startsWith("https://")) { "Nur HTTPS erlaubt" }
        var p = proxy()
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
