package app.glass.tresor.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Locale

/**
 * Sprachen der App. Die Texte stehen im Code auf Deutsch; [t] schlägt die Übersetzung
 * in assets/i18n/<sprache>.json nach (Schlüssel = deutscher Text). Fehlt eine, bleibt der deutsche Text.
 */
object I18n {
    class Lang(val code: String, val name: String, val english: String, val locale: Locale, val rtl: Boolean = false, val kbLayout: String = code, val ownKeyboard: Boolean = true)

    val LANGS = listOf(
        Lang("de", "Deutsch", "German", Locale.GERMANY),
        Lang("en", "English", "English", Locale.UK),
        Lang("tr", "Türkçe", "Turkish", Locale("tr", "TR")),
        Lang("bs", "Bosanski · Hrvatski · Srpski", "Bosnian · Croatian · Serbian (Latin)", Locale("bs", "BA")),
        Lang("sr", "Српски", "Serbian (Cyrillic)", Locale("sr", "RS")),
        Lang("ru", "Русский", "Russian", Locale("ru", "RU")),
        Lang("ce", "Нохчийн", "Chechen", Locale("ce", "RU")),
        Lang("ar", "العربية", "Arabic", Locale("ar"), rtl = true),
        // Chinesisch/Japanisch: Zeichen brauchen eine Umwandlung (Pinyin/Kana → Zeichen), die nur die System-Tastatur kann
        Lang("zh", "中文（简体）", "Chinese (Simplified)", Locale.SIMPLIFIED_CHINESE, ownKeyboard = false),
        Lang("ja", "日本語", "Japanese", Locale.JAPAN, ownKeyboard = false),
    )

    /** Aktuelle Sprache (Compose beobachtet sie: Umschalten wirkt sofort überall). */
    var lang by mutableStateOf("de")
        private set

    private var table: Map<String, String> = emptyMap()
    /** Übersetzungen mit Platzhaltern (%1$s …) als Muster – für gespeicherte Texte wie „Anruf · 3:12“. */
    private var templates: List<Pair<Regex, String>> = emptyList()
    private var appCtx: Context? = null

    val current: Lang get() = LANGS.firstOrNull { it.code == lang } ?: LANGS[0]
    val locale: Locale get() = current.locale
    val rtl: Boolean get() = current.rtl

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    /** Wurde beim ersten Start schon eine Sprache gewählt? */
    fun chosen(ctx: Context): Boolean = prefs(ctx).contains("lang")

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        val saved = prefs(ctx).getString("lang", null)
        val code = saved ?: guess()
        apply(code)
    }

    /** Sprache des Handys als Vorschlag für die erste Auswahl. */
    fun guess(): String {
        val l = Locale.getDefault()
        return when (l.language) {
            "de", "en", "tr", "ru", "ar", "zh", "ja", "ce" -> l.language
            "hr", "bs" -> "bs"
            "sr" -> if (l.script == "Latn") "bs" else "sr"
            else -> "de"
        }
    }

    fun choose(ctx: Context, code: String) {
        val first = !chosen(ctx)
        prefs(ctx).edit().putString("lang", code).apply()
        apply(code)
        // Chinesisch/Japanisch: eigene Tastatur kann keine Zeichen umwandeln → System-Tastatur als Standard
        if (first || !current.ownKeyboard) TresorKb.turn(current.ownKeyboard)
    }

    private fun apply(code: String) {
        val l = LANGS.firstOrNull { it.code == code } ?: LANGS[0]
        table = if (l.code == "de") emptyMap() else load(l.code)
        val ph = Regex("%\\d+\\\$s")
        templates = table.filterKeys { ph.containsMatchIn(it) }.map { (k, v) ->
            Regex("^" + k.split(ph).joinToString("(.+?)") { Regex.escape(it.replace("%%", "%")) } + "$") to v
        }
        lang = l.code
        TresorKb.layout = l.kbLayout
    }

    private fun load(code: String): Map<String, String> = try {
        val ctx = appCtx ?: return emptyMap()
        val txt = ctx.assets.open("i18n/$code.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val o = JSONObject(txt)
        val m = HashMap<String, String>(o.length() * 2)
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            val v = o.optString(k)
            if (v.isNotEmpty()) m[k] = v
        }
        m
    } catch (e: Exception) {
        emptyMap()
    }

    /**
     * Für Texte, die schon fertig (auf Deutsch) gespeichert sind, z. B. Anruf-Vermerke im Verlauf:
     * erst genau nachschlagen, dann über die Muster mit Platzhaltern.
     */
    fun dyn(s: String): String {
        if (lang == "de" || s.isEmpty()) return s
        table[s]?.let { return it }
        for ((re, v) in templates) {
            val m = re.matchEntire(s) ?: continue
            var out = v
            m.groupValues.drop(1).forEachIndexed { i, g -> out = out.replace("%${i + 1}\$s", g) }
            return out.replace("%%", "%")
        }
        return s
    }

    private val previewCache = HashMap<String, Map<String, String>>()

    /** Text in einer bestimmten Sprache (für die Sprachauswahl, ohne umzuschalten). */
    fun preview(code: String, de: String): String {
        if (code == "de") return de
        if (code == lang) return table[de] ?: de
        val t = previewCache.getOrPut(code) { load(code) }
        return t[de] ?: de
    }

    /** Übersetzung nachschlagen. Liest [lang], damit sich die Oberfläche bei einem Wechsel neu aufbaut. */
    fun tr(de: String): String {
        if (lang == "de") return de
        return table[de] ?: de
    }
}

/** Text in der gewählten Sprache. Platzhalter %1$s, %2$s … werden mit [args] gefüllt. */
fun tl(de: String, vararg args: Any?): String {
    val s = I18n.tr(de)
    if (args.isEmpty()) return s
    return try {
        String.format(I18n.locale, s, *args)
    } catch (e: Exception) {
        try { String.format(Locale.ROOT, de, *args) } catch (e2: Exception) { de }
    }
}
