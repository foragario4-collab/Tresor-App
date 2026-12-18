package app.glass.tresor.ui.screens

import app.glass.tresor.ui.tl
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import app.glass.tresor.App
import app.glass.tresor.Disguise
import app.glass.tresor.ui.AppTile
import app.glass.tresor.ui.Auth
import app.glass.tresor.ui.ConfirmSheet
import app.glass.tresor.ui.G
import app.glass.tresor.ui.GlassBackground
import app.glass.tresor.ui.GlassField
import app.glass.tresor.ui.GlassSwitch
import app.glass.tresor.ui.Ic
import app.glass.tresor.ui.PillButton
import app.glass.tresor.ui.RadioDot
import app.glass.tresor.ui.SectionLabel
import app.glass.tresor.ui.SettingRow
import app.glass.tresor.ui.Sheet
import app.glass.tresor.ui.SheetHeader
import app.glass.tresor.ui.TopBar
import app.glass.tresor.ui.glass
import app.glass.tresor.ui.pressable
import app.glass.tresor.ui.sq
import app.glass.tresor.vault.Protection
import app.glass.tresor.vault.FolderKind
import app.glass.tresor.ui.EmptyState
import androidx.compose.foundation.layout.navigationBarsPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GlassGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().glass(sq(24)).padding(horizontal = 16.dp, vertical = 2.dp), content = content)
}

@Composable
private fun ChoiceRow(icon: ImageVector, color: Color, title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(sq(16), onClick = onClick).padding(vertical = 10.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppTile(icon, color, size = 46.dp, radius = 13, iconSize = 24.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = G.headline.copy(fontSize = 16.sp))
            Text(sub, style = G.footnote)
        }
        RadioDot(selected)
    }
}

private enum class PinSheet { NONE, CHANGE, NEWVAULT, PANIC, PANIC_VAULT }

@Composable
fun SettingsScreen() {
    val vault = App.vault ?: return
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()
    var bio by remember { mutableStateOf(vault.bioEnabled()) }
    var pinSheet by remember { mutableStateOf(PinSheet.NONE) }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var p3 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }
    var confirmDeleteThis by remember { mutableStateOf(false) }
    var panicOn by remember { mutableStateOf(App.panicEnabled()) }
    var vaultPanicOn by remember { mutableStateOf(App.vault?.let { App.vaultPanicEnabled(it) } ?: false) }
    var delOrig by remember { mutableStateOf(App.prefs.getBoolean("deleteOriginals", true)) }
    val ctxDial = LocalContext.current
    var dialCode by remember { mutableStateOf(app.glass.tresor.DialCode.current(ctxDial)) }
    var dialSheet by remember { mutableStateOf(false) }
    var dialInput by remember { mutableStateOf("") }
    var dialErr by remember { mutableStateOf<String?>(null) }

    fun closeSheet() {
        pinSheet = PinSheet.NONE; p1 = ""; p2 = ""; p3 = ""; err = null
    }

    GlassBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(onBack = { App.nav.pop() })
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(tl("Einstellungen"), style = G.largeTitle)
                Row(
                    Modifier.fillMaxWidth().pressable(sq(20)) { App.nav.push(app.glass.tresor.Screen.Handbook) }.glass(sq(20)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Ic.info, null, tint = G.accentText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tl("Handbuch"), style = G.headline.copy(fontSize = 16.sp))
                        Text(tl("Alle Funktionen und geheimen Zugänge erklärt"), style = G.footnote)
                    }
                    Icon(Ic.forward, null, tint = G.dim, modifier = Modifier.size(16.dp))
                }

                SectionLabel(tl("Tarnung"))
                Text(tl("So erscheint die App auf dem Startbildschirm."), style = G.footnote, modifier = Modifier.padding(start = 4.dp))
                GlassGroup {
                    ChoiceRow(Ic.lock, Color(0xFF5B4BFF), tl("Keine Tarnung"), tl("App heißt „Tresor“ mit eigenem Logo"), App.disguise == Disguise.TRESOR) { App.applyDisguise(Disguise.TRESOR) }
                    ChoiceRow(Ic.calc, Color(0xFF3A3F4B), tl("Rechner"), tl("Code eintippen, dann ="), App.disguise == Disguise.RECHNER) { App.applyDisguise(Disguise.RECHNER) }
                    ChoiceRow(Ic.calendar, Color(0xFFE5484D), tl("Kalender"), tl("Heutiges Datum lange drücken"), App.disguise == Disguise.KALENDER) { App.applyDisguise(Disguise.KALENDER) }
                    ChoiceRow(Ic.checklist, Color(0xFF2F9E5B), tl("Checkliste"), tl("Eintrag mit deinem Code anlegen"), App.disguise == Disguise.CHECKLISTE) { App.applyDisguise(Disguise.CHECKLISTE) }
                    ChoiceRow(Ic.news, G.blue, tl("News"), tl("Titel „News“ lange drücken"), App.disguise == Disguise.NEWS) { App.applyDisguise(Disguise.NEWS) }
                    ChoiceRow(Ic.music, Color(0xFFF2545B), tl("Musik"), tl("Echter Musikplayer · Code ins Suchfeld, dann Suchen"), App.disguise == Disguise.MUSIK) { App.applyDisguise(Disguise.MUSIK) }
                    ChoiceRow(Ic.note, Color(0xFFE0A21B), tl("Notizen"), tl("Code ins Suchfeld, dann Suchen"), App.disguise == Disguise.NOTIZEN) { App.applyDisguise(Disguise.NOTIZEN) }
                    ChoiceRow(Ic.sun, Color(0xFF2F80ED), tl("Wetter"), tl("Mit Widget · Code in die Städtesuche oder Stadtnamen lange drücken"), App.disguise == Disguise.WETTER) { App.applyDisguise(Disguise.WETTER) }
                    ChoiceRow(Ic.globe, Color(0xFF0E9F8E), tl("Browser"), tl("Echter Browser mit Werbeblocker · Code in die Adresszeile"), App.disguise == Disguise.BROWSER) { App.applyDisguise(Disguise.BROWSER) }
                }
                Text(
                    tl("Das neue Icon erscheint nach ein paar Sekunden. Manche Startbildschirme brauchen einen Neustart des Launchers."),
                    style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(start = 4.dp)
                )
                val codeOk = App.prefs.getBoolean("secretCodeOk", false)
                GlassGroup {
                    SettingRow(tl("App komplett verstecken"), tl("Kein Symbol mehr – öffnen nur über den Telefoncode")) {
                        GlassSwitch(App.appHidden, tl("App verstecken")) { on ->
                            if (on && !App.prefs.getBoolean("secretCodeOk", false)) App.toast(tl("Bitte zuerst den Telefoncode testen"))
                            else App.changeAppHidden(on)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().glass(sq(20)).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tl("Telefoncode"), style = G.caption)
                            Text(app.glass.tresor.DialCode.display(dialCode), style = G.headline.copy(fontSize = 17.sp))
                        }
                        PillButton(tl("Ändern"), height = 38.dp) { dialInput = ""; dialErr = null; dialSheet = true }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (codeOk) tl("Getestet ✓ – du kannst die App jetzt verstecken. Zum Öffnen den Code in der Telefon-App eintippen (kein Anruf nötig). Erscheint nur eine Mitteilung, tippe darauf.")
                        else tl("Noch nicht getestet: Öffne deine Telefon-App und tippe %1\$s ein. Öffnet sich danach der Tresor (oder kommt eine Mitteilung „Tippen zum Öffnen“), funktioniert es auf deinem Handy. Erst dann lässt sich die App verstecken – so sperrst du dich nicht aus.", app.glass.tresor.DialCode.display(dialCode)) +
                            (if (App.appHidden) tl(" Bis dahin funktioniert dein alter Code weiter.") else ""),
                        style = G.footnote
                    )
                }

                SectionLabel(tl("Entsperren"))
                GlassGroup {
                    if (Auth.available(activity)) {
                        SettingRow(tl("Systemsperre"), tl("Fingerabdruck, Gesicht oder Geräte-PIN")) {
                            GlassSwitch(bio, tl("Systemsperre")) { on ->
                                if (on) {
                                    val c = try { vault.bioEncryptCipher() } catch (e: Exception) { null }
                                    if (c == null) { App.toast(tl("Nicht verfügbar")); return@GlassSwitch }
                                    Auth.prompt(activity, tl("Systemsperre aktivieren"), null, c, onSuccess = { ok ->
                                        // Nur ein Tresor kann per Fingerabdruck öffnen – dieser hier
                                        App.vaults.filter { it !== vault }.forEach { if (it.bioEnabled()) it.disableBio() }
                                        vault.enableBio(ok); App.setBioSlot(vault.slot); bio = true
                                    }, onFail = {})
                                } else {
                                    vault.disableBio(); bio = false
                                }
                            }
                        }
                    }
                    SettingRow(tl("Code ändern"), null, showDivider = Auth.available(activity)) {
                        PillButton(tl("Ändern"), height = 38.dp) { pinSheet = PinSheet.CHANGE }
                    }
                    run {
                        SettingRow(
                            tl("Weiterer geheimer Tresor"),
                            tl("Eigener Code öffnet einen eigenen, getrennten Tresor"),
                            showDivider = true
                        ) {
                            PillButton(tl("Anlegen"), height = 38.dp) { pinSheet = PinSheet.NEWVAULT }
                        }
                        SettingRow(
                            tl("Notfall-Löschcode"),
                            if (panicOn) tl("Aktiv – löscht alles und zeigt einen leeren Tresor") else tl("Ein Code, der sofort alles löscht"),
                            showDivider = true
                        ) {
                            PillButton(if (panicOn) tl("Ändern") else tl("Einrichten"), height = 38.dp) { pinSheet = PinSheet.PANIC }
                        }
                        SettingRow(
                            tl("Löschcode nur für diesen Tresor"),
                            if (vaultPanicOn) tl("Aktiv – löscht nur diesen Tresor, andere bleiben") else tl("Löscht nur diesen Tresor, die anderen bleiben"),
                            showDivider = true
                        ) {
                            PillButton(if (vaultPanicOn) tl("Ändern") else tl("Einrichten"), height = 38.dp) { pinSheet = PinSheet.PANIC_VAULT }
                        }
                    }
                }
                run {
                    Text(
                        tl("Jeder Code öffnet nur seinen eigenen Tresor. Von innen sieht man nicht, ob oder wie viele andere es gibt. Der Löschcode funktioniert überall, wo du sonst deinen Code eingibst – auch im Rechner und während einer Sperrzeit. Alles wird sofort unwiderruflich vernichtet."),
                        style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(start = 4.dp)
                    )
                }

                SectionLabel(tl("Sprache"))
                GlassGroup {
                    SettingRow(app.glass.tresor.ui.I18n.current.name, app.glass.tresor.ui.I18n.current.english) {
                        PillButton(tl("Ändern"), height = 36.dp) { App.nav.push(app.glass.tresor.Screen.Language) }
                    }
                }
                SectionLabel(tl("Schutz"))
                GlassGroup {
                    SettingRow(tl("Screenshots blockieren"), tl("Auch Bildschirmaufnahme und Vorschau in „Letzte Apps“")) {
                        GlassSwitch(App.secure, tl("Screenshots")) { App.changeSecure(it) }
                    }
                    SettingRow(tl("Sperre bei Bewegung"), tl("Sperrt sofort bei ruckartiger Bewegung"), showDivider = true) {
                        GlassSwitch(App.motionLock, tl("Bewegung")) { App.setMotion(it) }
                    }
                    if (App.motionLock) {
                        Column(Modifier.padding(vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tl("Empfindlichkeit"), style = G.body.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
                                Text(
                                    when {
                                        App.motionSens < 0.25f -> tl("Nur starkes Rucken")
                                        App.motionSens < 0.55f -> tl("Mittel")
                                        App.motionSens < 0.8f -> tl("Empfindlich")
                                        else -> tl("Sehr empfindlich")
                                    },
                                    style = G.footnote
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            app.glass.tresor.ui.GlassSlider(
                                App.motionSens, { App.setMotionSens(it, persist = false) },
                                onDone = { App.setMotionSens(App.motionSens, persist = true) }
                            )
                            Row {
                                Text(tl("Weniger"), style = G.footnote.copy(color = G.faint), modifier = Modifier.weight(1f))
                                Text(tl("Mehr"), style = G.footnote.copy(color = G.faint))
                            }
                        }
                    }
                    var lockSheet by remember { mutableStateOf(false) }
                    SettingRow(tl("Tresor sperren"), App.lockModeLabel(), showDivider = true) {
                        PillButton(tl("Ändern"), height = 38.dp) { lockSheet = true }
                    }
                    if (lockSheet) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            listOf("now", "screen", "1", "5", "15", "close").forEach { m ->
                                Row(
                                    Modifier.fillMaxWidth().pressable(sq(12)) { App.changeLockMode(m); lockSheet = false }.padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioDot(App.lockMode == m)
                                    Spacer(Modifier.width(10.dp))
                                    Text(App.lockModeLabel(m), style = G.body.copy(fontSize = 15.sp))
                                }
                            }
                            Text(
                                tl("Am sichersten ist „Sofort“. Bei den anderen bleibt der Tresor eine Weile offen, wenn du kurz zu einer anderen App wechselst."),
                                style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    SettingRow(tl("Sperre beim Umdrehen"), tl("Display nach unten legen sperrt sofort"), showDivider = true) {
                        GlassSwitch(App.flipLock, tl("Umdrehen")) { App.changeFlipLock(it) }
                    }
                    SettingRow(tl("Eigene Tastatur"), tl("Alle Eingaben im Tresor über die Tresor-Tastatur – keine fremde Tastatur-App liest mit"), showDivider = true) {
                        GlassSwitch(app.glass.tresor.ui.TresorKb.enabled, tl("Eigene Tastatur")) { app.glass.tresor.ui.TresorKb.turn(it) }
                    }
                    var musicBg by remember { mutableStateOf(App.prefs.getBoolean("musicBackground", false)) }
                    SettingRow(tl("Musik im Hintergrund"), tl("Aktuelles Lied läuft weiter, auch wenn der Tresor sperrt"), showDivider = true) {
                        GlassSwitch(musicBg, tl("Musik im Hintergrund")) {
                            musicBg = it
                            App.prefs.edit().putBoolean("musicBackground", it).apply()
                            if (it && app.glass.tresor.music.MusicPlayer.active) app.glass.tresor.music.MusicService.start(App.ctx)
                            if (!it) app.glass.tresor.music.MusicService.stop(App.ctx)
                        }
                    }
                    SettingRow(tl("Originale nach Import löschen"), tl("Android fragt nach, bevor Fotos aus der Galerie gelöscht werden"), showDivider = true) {
                        GlassSwitch(delOrig, tl("Originale löschen")) { delOrig = it; App.prefs.edit().putBoolean("deleteOriginals", it).apply() }
                    }
                    SettingRow(tl("Nach 10 Fehlversuchen löschen"), tl("Löscht alle Tresore unwiderruflich. Zählt nur Eingaben am Sperrbildschirm – Zahlen in der Tarnung lösen nur die Sperrzeit aus, damit normales Benutzen der Tarn-App nie etwas löscht."), showDivider = true) {
                        GlassSwitch(App.wipeAfter10, tl("Selbstlöschung")) { App.setWipe(it) }
                    }
                }

                SectionLabel("Tor-Verbindung")
                BridgeSection()
                Spacer(Modifier.height(10.dp))
                GlassGroup {
                    var torStrict by remember { mutableStateOf(app.glass.tresor.net.TorNet.strict) }
                    SettingRow(tl("Internet nur über Tor"), tl("Updates, Wetter und News laden nie direkt – ohne Tor wird nichts geladen. Etwas langsamer."), showDivider = false) {
                        GlassSwitch(torStrict, tl("Internet nur über Tor")) { torStrict = it; app.glass.tresor.net.TorNet.strict = it }
                    }
                }

                SectionLabel(tl("Updates"))
                UpdateSection()

                SectionLabel(tl("Sicherheit"))
                GlassGroup {
                    InfoRow(tl("Verschlüsselung"), "AES-256-GCM")
                    InfoRow(tl("Schlüssel aus Code"), tl("PBKDF2-SHA512, 210.000 Runden"), true)
                    val hwLevel = remember { app.glass.tresor.crypto.HwKeys.level() }
                    InfoRow(
                        tl("Hardware-Schutz"),
                        when (hwLevel) {
                            2 -> tl("Sicherheitschip (StrongBox) ✓")
                            1 -> tl("Geschützter Prozessorbereich (TEE)")
                            0 -> tl("Nur Software")
                            else -> tl("Android Keystore")
                        },
                        true
                    )
                    InfoRow(tl("Internet"), tl("Nur Browser, Chat (Tor), News, Updates"), true)
                }

                Spacer(Modifier.height(6.dp))
                PillButton(tl("Diesen Tresor löschen"), textColor = G.red, modifier = Modifier.fillMaxWidth()) { confirmDeleteThis = true }
                PillButton(tl("Alles löschen (alle Tresore)"), textColor = G.red, modifier = Modifier.fillMaxWidth()) { confirmWipe = true }
            }
        }

        Sheet(pinSheet != PinSheet.NONE, { closeSheet() }) {
            val decoy = pinSheet == PinSheet.NEWVAULT
            val vaultPanic = pinSheet == PinSheet.PANIC_VAULT
            val panic = pinSheet == PinSheet.PANIC || vaultPanic
            val newOnly = decoy || panic
            SheetHeader(
                if (panic) Ic.trash else Ic.keypad,
                when { decoy -> tl("Neuer geheimer Tresor"); vaultPanic -> tl("Löschcode für diesen Tresor"); panic -> tl("Notfall-Löschcode"); else -> tl("Code ändern") },
                err ?: when {
                    decoy -> tl("Mit diesem Code öffnet sich ein eigener, leerer Tresor. Nutze ihn z. B. als harmlosen Schein-Tresor.")
                    vaultPanic -> tl("Wer diesen Code eingibt, löscht sofort nur diesen Tresor. Danach erscheint er leer. Andere Tresore bleiben.")
                    panic -> tl("Wer diesen Code eingibt, löscht sofort alle Tresore. Danach erscheint ein leerer Tresor.")
                    else -> null
                }
            )
            // Immer erst den Code dieses Tresors verlangen – auch für Schein-Tresor und Löschcode
            GlassField(p1, { p1 = it; err = null }, tl("Aktueller Code"), password = true, numeric = true, autoFocus = true)
            Spacer(Modifier.height(10.dp))
            GlassField(
                p2, { p2 = it; err = null },
                when { decoy -> tl("Code für den neuen Tresor"); panic -> tl("Löschcode"); else -> tl("Neuer Code") },
                password = true, numeric = true, autoFocus = false
            )
            Spacer(Modifier.height(10.dp))
            GlassField(p3, { p3 = it; err = null }, tl("Wiederholen"), password = true, numeric = true)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                else PillButton(tl("Speichern"), primary = true, modifier = Modifier.fillMaxWidth(), enabled = p1.length >= 6 && p2.length >= (if (panic) 4 else 6) && p3.isNotEmpty()) {
                    if (p2 != p3) { err = tl("Stimmt nicht überein."); return@PillButton }
                    if (!p2.all { it.isDigit() } || p2.length > 12) { err = if (panic) tl("4 bis 12 Ziffern.") else tl("6 bis 12 Ziffern."); return@PillButton }
                    busy = true
                    scope.launch {
                        // Nie verraten, WOFÜR ein Code schon vergeben ist (anderer Tresor? Löschcode?) –
                        // nur eine neutrale Meldung, und jeder Treffer zählt als Fehlversuch.
                        val unusable = tl("Dieser Code kann nicht verwendet werden.")
                        var failed = false
                        val msg = withContext(Dispatchers.Default) {
                            if (App.lockoutRemainingMs() > 0) return@withContext tl("Zu viele Versuche – bitte später erneut.")
                            if (!vault.verifyPin(p1.toCharArray())) {
                                failed = true
                                return@withContext tl("Aktueller Code ist falsch.")
                            }
                            val c = p2.toCharArray()
                            val taken = App.vaults.any { it !== vault && it.exists() && it.verifyPin(c) } ||
                                (panic && vault.verifyPin(c)) ||
                                (App.isPanicCode(c) && (vaultPanic || !panic)) ||
                                App.vaultPanicTarget(c).let { it != null && !(vaultPanic && it === vault) }
                            if (taken) {
                                failed = true
                                unusable
                            } else if (vaultPanic) { App.setVaultPanicCode(vault, c); null }
                            else if (panic) { App.setPanicCode(c); null }
                            else if (decoy) {
                                if (App.createVault(c) == null) { failed = true; unusable } else null
                            } else {
                                if (vault.changePin(p1.toCharArray(), c)) null
                                else tl("Aktueller Code ist falsch.")
                            }
                        }
                        busy = false
                        // Fehlversuch erst hier zählen (Haupt-Thread) – kann Sperrzeit oder Selbstlöschung auslösen
                        if (failed) App.settingsCodeFailed()
                        if (msg != null) err = msg else {
                            if (vaultPanic) vaultPanicOn = true else if (panic) panicOn = true
                            closeSheet()
                            App.toast(when { decoy -> tl("Neuer Tresor angelegt"); panic -> tl("Löschcode eingerichtet"); else -> tl("Code geändert") })
                        }
                    }
                }
            }
            if ((pinSheet == PinSheet.PANIC && panicOn) || (vaultPanic && vaultPanicOn)) {
                Spacer(Modifier.height(10.dp))
                PillButton(tl("Löschcode entfernen"), textColor = G.red, modifier = Modifier.fillMaxWidth()) {
                    if (vaultPanic) { App.removeVaultPanicCode(vault); vaultPanicOn = false } else { App.removePanicCode(); panicOn = false }
                    closeSheet()
                    App.toast(tl("Löschcode entfernt"))
                }
            }
        }

        ConfirmSheet(
            visible = confirmDeleteThis,
            title = tl("Diesen Tresor löschen?"),
            text = tl("Alles in diesem Tresor wird unwiderruflich gelöscht. Andere Tresore bleiben unberührt."),
            confirm = tl("Löschen"),
            onDismiss = { confirmDeleteThis = false }
        ) {
            confirmDeleteThis = false
            if (vault === App.vaultA) {
                scope.launch {
                    withContext(Dispatchers.IO) { vault.resetContents() }
                    App.toast(tl("Tresor geleert"))
                    App.nav.pop()
                }
            } else App.deleteCurrentVault()
        }

        ConfirmSheet(
            visible = confirmWipe,
            title = tl("Alles löschen?"),
            text = tl("Alle Tresore mit allen Fotos, Videos, Dateien, Notizen und Chats werden unwiderruflich gelöscht."),
            confirm = tl("Endgültig löschen"),
            onDismiss = { confirmWipe = false }
        ) {
            confirmWipe = false
            App.wipeEverything()
        }

        // ── Eigener Telefoncode ──
        Sheet(dialSheet, { dialSheet = false }) {
            SheetHeader(Ic.keypad, tl("Eigener Telefoncode"), tl("Wähle 4–12 Ziffern. Geöffnet wird dann mit *#*#ZAHL#*#* in der Telefon-App. Die App prüft, ob der Code schon vom System oder einer anderen App belegt ist."))
            GlassField(dialInput, { v -> dialInput = v.filter { it.isDigit() }.take(12); dialErr = null }, "z. B. 2580", numeric = true, autoFocus = dialSheet)
            Spacer(Modifier.height(8.dp))
            Text(
                if (dialInput.isNotEmpty()) tl("Wird zu: ") + app.glass.tresor.DialCode.display(dialInput) else tl("Tipp: nicht deinen Tresor-Code nehmen."),
                style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(start = 4.dp)
            )
            dialErr?.let { Spacer(Modifier.height(6.dp)); Text(it, style = G.footnote.copy(color = G.red), modifier = Modifier.padding(start = 4.dp)) }
            Spacer(Modifier.height(12.dp))
            PillButton(tl("Prüfen & speichern"), primary = true, enabled = dialInput.length >= 4, modifier = Modifier.fillMaxWidth()) {
                val err = app.glass.tresor.DialCode.check(ctxDial, dialInput)
                if (err != null) dialErr = err
                else {
                    app.glass.tresor.DialCode.set(ctxDial, dialInput)
                    dialCode = app.glass.tresor.DialCode.current(ctxDial)
                    dialSheet = false
                    App.toast(tl("Gespeichert – jetzt einmal in der Telefon-App testen"))
                }
            }
            Spacer(Modifier.height(10.dp))
            PillButton(tl("Abbrechen"), modifier = Modifier.fillMaxWidth()) { dialSheet = false }
        }
    }
}

@Composable
private fun InfoRow(title: String, value: String, divider: Boolean = false) {
    SettingRow(title, null, showDivider = divider) { Text(value, style = G.footnote) }
}

// ───────────────────────── Ordner-Einstellungen ─────────────────────────

@Composable
fun FolderSettingsScreen(fid: String) {
    val vault = App.vault ?: return
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()
    val f = vault.folder(fid)
    var target by remember { mutableStateOf<Protection?>(null) }
    var s1 by remember { mutableStateOf("") }
    var s2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    if (f == null || !vault.isFolderUnlocked(fid)) {
        GlassBackground { TopBar(onBack = { App.nav.pop() }) }
        return
    }

    fun close() { target = null; s1 = ""; s2 = ""; err = null }
    val isChat = f.kind == app.glass.tresor.vault.FolderKind.CHAT
    val what = if (isChat) tl("Konto") else tl("Ordner")

    fun apply(p: Protection, secret: String?, sys: javax.crypto.Cipher?) {
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { vault.setProtection(fid, p, secret?.toCharArray(), sys) }
            busy = false
            if (ok) {
                close()
                App.toast(tl("Schutz geändert"))
            } else err = if (p == Protection.PASSWORD) tl("Passwort ungültig.") else tl("Tresor-Code ist falsch.")
        }
    }

    GlassBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(onBack = { App.nav.pop() })
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(tl("Schutz für „%1\$s“", f.name), style = G.largeTitle.copy(fontSize = 30.sp))
                Text(if (isChat) tl("Wie dieses Chat-Konto geöffnet wird.") else tl("Wie dieser Ordner geöffnet wird."), style = G.callout.copy(color = G.dim))
                Spacer(Modifier.height(4.dp))
                GlassGroup {
                    ProtRow(Ic.folder, tl("Kein extra Schutz"), tl("Offen, sobald der Tresor offen ist"), f.protection == Protection.NONE) {
                        if (f.protection != Protection.NONE) apply(Protection.NONE, null, null)
                    }
                    ProtRow(Ic.keypad, tl("Tresor-PIN"), tl("Derselbe Code wie beim Öffnen"), f.protection == Protection.PIN) { target = Protection.PIN }
                    ProtRow(Ic.keyboard, tl("Eigenes Passwort"), tl("Buchstaben, Zahlen, Zeichen"), f.protection == Protection.PASSWORD) { target = Protection.PASSWORD }
                    if (Auth.available(activity)) {
                        ProtRow(Ic.fingerprint, tl("Systemsperre"), tl("Fingerabdruck oder Gesicht – PIN geht immer als Notfall"), f.protection == Protection.SYSTEM) { target = Protection.SYSTEM }
                    }
                }
                GlassGroup {
                    SettingRow(tl("%1\$s verstecken", what), if (isChat) tl("Unsichtbar. Im Chat lange auf „Chat“ drücken und Code eingeben") else tl("Unsichtbar. Erscheint nur mit seinem Code oder Fingerabdruck")) {
                        GlassSwitch(f.hidden, tl("Ausblenden")) { vault.setHidden(fid, it) }
                    }
                    if (f.isProtected) {
                        SettingRow(tl("Sofort wieder sperren"), tl("Beim Verlassen des Ordners"), showDivider = true) {
                            GlassSwitch(f.relock, tl("Wieder sperren")) { vault.setRelock(fid, it) }
                        }
                    }
                }
                Text(
                    tl("Geschützte Ordner haben einen eigenen Schlüssel. Auch bei offenem Tresor bleiben die Dateien verschlüsselt, bis der Ordner entsperrt wird.\n\nVersteckte Ordner hervorholen: in der Ordner-Übersicht lange auf den Titel drücken und den Code eingeben. Es erscheinen genau die Ordner mit diesem Code. Ordner mit gleichem Passwort öffnen sich zusammen, „Mit Fingerabdruck“ öffnet alle mit Systemsperre. Versteckte Ordner ohne extra Schutz erscheinen mit dem Tresor-Code."),
                    style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.height(6.dp))
                PillButton(tl("Umbenennen"), modifier = Modifier.fillMaxWidth()) { newName = f.name; rename = true }
                PillButton(tl("%1\$s löschen", what), textColor = G.red, modifier = Modifier.fillMaxWidth()) { confirmDelete = true }
            }
        }

        Sheet(target != null, { close() }) {
            val t = target ?: Protection.PIN
            val isPw = t == Protection.PASSWORD
            SheetHeader(
                if (isPw) Ic.keyboard else if (t == Protection.SYSTEM) Ic.fingerprint else Ic.keypad,
                if (isPw) tl("Ordner-Passwort") else tl("Mit Tresor-Code bestätigen"),
                err ?: if (isPw) tl("Ohne dieses Passwort kann niemand den Ordner öffnen – auch du nicht. Gut merken!") else null
            )
            GlassField(s1, { s1 = it; err = null }, if (isPw) tl("Neues Passwort") else tl("Tresor-Code"), password = true, numeric = !isPw, autoFocus = true)
            if (isPw) {
                Spacer(Modifier.height(10.dp))
                GlassField(s2, { s2 = it; err = null }, tl("Wiederholen"), password = true)
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                else PillButton(tl("Übernehmen"), primary = true, modifier = Modifier.fillMaxWidth(), enabled = s1.length >= 4) {
                    if (isPw && s1 != s2) { err = tl("Stimmt nicht überein."); return@PillButton }
                    if (t == Protection.SYSTEM) {
                        val c = vault.sysGroupCipher()
                        if (c == null) { err = tl("Systemsperre nicht verfügbar."); return@PillButton }
                        val secret = s1
                        Auth.prompt(activity, tl("Systemsperre für Ordner"), null, c,
                            onSuccess = { ok -> apply(Protection.SYSTEM, secret, ok) }, onFail = {})
                    } else apply(t, s1, null)
                }
            }
        }

        Sheet(rename, { rename = false }) {
            SheetHeader(Ic.edit, tl("Umbenennen"), null)
            GlassField(newName, { newName = it }, tl("Name"), autoFocus = rename)
            Spacer(Modifier.height(14.dp))
            PillButton(tl("Speichern"), primary = true, enabled = newName.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                vault.renameFolder(fid, newName.trim()); rename = false
            }
        }

        ConfirmSheet(
            visible = confirmDelete,
            title = tl("%1\$s löschen?", what),
            text = if (isChat) tl("Alle Kontakte und Nachrichten dieses Kontos werden endgültig gelöscht.") else tl("Der Ordner und sein gesamter Inhalt werden endgültig gelöscht."),
            confirm = tl("Löschen"),
            onDismiss = { confirmDelete = false }
        ) {
            confirmDelete = false
            App.nav.pop()
            if (App.nav.top is app.glass.tresor.Screen.FolderView) App.nav.pop()
            if (isChat) {
                app.glass.tresor.chat.ChatEngine.forgetAccount(vault, fid)
                app.glass.tresor.chat.ChatAccounts.reset()
            }
            scope.launch { withContext(Dispatchers.IO) { vault.deleteFolder(fid) } }
        }
    }
}

@Composable
private fun ProtRow(icon: ImageVector, title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(sq(16), onClick = onClick).padding(vertical = 12.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).glass(sq(12), Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = G.headline.copy(fontSize = 16.sp))
            Text(sub, style = G.footnote)
        }
        RadioDot(selected)
    }
}


// ───────────────────────── Updates ─────────────────────────

/** Tor-Brücken: Snowflake oder eigene Brücken, damit der Anbieter Tor nicht erkennt. */
@Composable
private fun BridgeSection() {
    val ctx = LocalContext.current
    val B = app.glass.tresor.chat.Bridges
    var mode by remember { mutableStateOf(B.mode(ctx)) }
    var editing by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(B.customLines(ctx)) }
    var err by remember { mutableStateOf<String?>(null) }

    fun apply(m: String, custom: String? = null) {
        B.setMode(ctx, m, custom)
        mode = m
        if (app.glass.tresor.chat.ChatService.running) app.glass.tresor.chat.ChatService.reload(ctx)
        App.toast(
            when (m) {
                B.SNOWFLAKE -> tl("Snowflake an – Tor verbindet neu (kann 1–2 Minuten dauern)")
                B.CUSTOM -> tl("Eigene Brücken aktiv – Tor verbindet neu")
                else -> tl("Brücken aus – Tor verbindet neu")
            }
        )
    }

    GlassGroup {
        ChoiceRow(Ic.globe, Color(0xFF6B7280), tl("Direkt"), tl("Schnellste Verbindung. Dein Anbieter sieht, dass du Tor nutzt – aber nicht wofür."), mode == B.OFF) {
            if (mode != B.OFF) apply(B.OFF)
        }
        ChoiceRow(Ic.flake, Color(0xFF2F80ED), tl("Snowflake"), tl("Tor sieht aus wie ein Videoanruf. Niemand erkennt, dass du Tor nutzt. Etwas langsamer."), mode == B.SNOWFLAKE) {
            if (!B.available) App.toast(tl("In dieser Version nicht verfügbar")) else if (mode != B.SNOWFLAKE) apply(B.SNOWFLAKE)
        }
        ChoiceRow(Ic.shield, Color(0xFF7A4CFF), tl("Eigene Brücken"), tl("obfs4 oder webtunnel von bridges.torproject.org – für Länder mit starker Zensur."), mode == B.CUSTOM) {
            if (!B.available) App.toast(tl("In dieser Version nicht verfügbar")) else { editing = true; err = null }
        }
    }
    if (editing) {
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().glass(sq(20)).padding(14.dp)) {
            Text(tl("Brücken einfügen (eine pro Zeile)"), style = G.headline.copy(fontSize = 15.sp))
            Text(tl("Auf bridges.torproject.org oder per E-Mail an bridges@torproject.org bekommst du Brücken."), style = G.footnote)
            Spacer(Modifier.height(10.dp))
            GlassField(lines, { lines = it; err = null }, tl("obfs4 1.2.3.4:443 … cert=… iat-mode=0"), singleLine = false)
            err?.let { Spacer(Modifier.height(6.dp)); Text(it, style = G.footnote.copy(color = G.red)) }
            Spacer(Modifier.height(10.dp))
            Row {
                PillButton(tl("Abbrechen"), modifier = Modifier.weight(1f)) { editing = false; lines = B.customLines(ctx) }
                Spacer(Modifier.width(10.dp))
                PillButton(tl("Speichern"), primary = true, modifier = Modifier.weight(1f)) {
                    val e = B.check(lines)
                    if (e != null) err = e else { editing = false; apply(B.CUSTOM, lines) }
                }
            }
        }
    }
    Text(
        tl("Gilt für Chat, Anrufe und den Tor-Modus im Browser. Inhalte sind immer Ende-zu-Ende-verschlüsselt – Brücken verstecken nur, dass du Tor benutzt."),
        style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

@Composable
private fun UpdateSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var release by remember { mutableStateOf<app.glass.tresor.Updater.Release?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var showToken by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf(app.glass.tresor.Updater.token()) }
    val up = app.glass.tresor.Updater

    fun check() {
        checking = true; status = null; release = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { up.latest() } }
            checking = false
            r.onSuccess { rel ->
                if (rel != null && up.isNewer(rel)) release = rel
                else status = tl("Du hast die neueste Version.")
            }.onFailure { status = it.message ?: tl("Keine Verbindung.") }
        }
    }

    fun installNow(rel: app.glass.tresor.Updater.Release) {
        if (!up.canInstall(ctx)) {
            App.toast(tl("Bitte „Apps installieren“ erlauben und zurückkehren"))
            up.openInstallPermission(ctx)
            return
        }
        progress = 0f
        scope.launch {
            val f = withContext(Dispatchers.IO) {
                runCatching { up.download(ctx, rel) { p -> scope.launch { progress = p } } }
            }
            progress = null
            f.onSuccess { apk ->
                if (!up.apkIsNewer(ctx, apk)) {
                    apk.delete()
                    release = null
                    status = tl("Du hast die neueste Version.")
                } else if (up.sameSigner(ctx, apk)) up.install(ctx, apk)
                else {
                    release = null
                    apk.delete()
                    status = tl("Update abgelehnt: Die Datei ist nicht mit dem Schlüssel dieser App signiert. Zur Sicherheit wurde sie gelöscht.")
                }
            }.onFailure { status = it.message ?: tl("Download fehlgeschlagen.") }
        }
    }

    GlassGroup {
        SettingRow(tl("Version"), tl("Build %1\$s", up.currentBuild)) {
            Text(up.currentName, style = G.footnote)
        }
        val rel = release
        SettingRow(
            if (rel != null) tl("Neue Version %1\$s", rel.name.ifBlank { "1.${rel.build}" }) else tl("Nach Updates suchen"),
            when {
                progress != null -> tl("Wird geladen … %1\$s %%", ((progress ?: 0f) * 100).toInt())
                rel != null -> tl("Bereit zum Installieren · %1\$s", app.glass.tresor.ui.formatSize(rel.size))
                else -> status
            },
            showDivider = true
        ) {
            when {
                checking || progress != null -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                rel != null -> PillButton(tl("Installieren"), primary = true, height = 38.dp) { installNow(rel) }
                else -> PillButton(tl("Prüfen"), height = 38.dp) { check() }
            }
        }
        SettingRow(tl("Privates Repo"), if (token.isBlank()) tl("Nur nötig, wenn dein GitHub-Repo privat ist") else tl("Token hinterlegt"), showDivider = true) {
            PillButton(if (showToken) tl("Fertig") else tl("Token"), height = 38.dp) {
                if (showToken) up.setToken(token)
                showToken = !showToken
            }
        }
        if (showToken) {
            GlassField(token, { token = it }, tl("GitHub-Token (nur Lesen)"), password = true, onDone = { up.setToken(token); showToken = false })
            Spacer(Modifier.height(12.dp))
        }
    }
}


/** Container-Schutz für eine ganze Kategorie (lange auf die Kachel drücken). */
@Composable
fun CategorySettingsScreen(kind: FolderKind) {
    val vault = App.vault ?: return
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<Protection?>(null) }
    var s1 by remember { mutableStateOf("") }
    var s2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf(vault.categoryProtection(kind)) }
    val title = categoryTitle(kind)

    fun close() { target = null; s1 = ""; s2 = ""; err = null }
    fun apply(p: Protection, secret: String?, sys: javax.crypto.Cipher?) {
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { vault.setCategoryProtection(kind, p, secret?.toCharArray(), sys) }
            busy = false
            if (ok) { close(); current = vault.categoryProtection(kind); App.toast(tl("Schutz für „%1\$s“ geändert", title)) }
            else err = if (p == Protection.PASSWORD) tl("Passwort ungültig.") else tl("Tresor-Code ist falsch oder ein Ordner ist noch gesperrt.")
        }
    }

    GlassBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(onBack = { App.nav.pop() })
            if (!vault.isCategoryOpen(kind)) {
                EmptyState(Ic.lock, tl("Gesperrt"), tl("Öffne „%1\$s“ zuerst.", title))
                return@Column
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(tl("Container „%1\$s“", title), style = G.largeTitle.copy(fontSize = 30.sp))
                Text(tl("Ein eigener Schlüssel für alles in „%1\$s“ – wie ein eigener Tresor im Tresor.", title), style = G.callout.copy(color = G.dim))
                Spacer(Modifier.height(4.dp))
                GlassGroup {
                    ProtRow(Ic.folder, tl("Kein extra Schutz"), tl("Offen, sobald der Tresor offen ist"), current == Protection.NONE) {
                        if (current != Protection.NONE) apply(Protection.NONE, null, null)
                    }
                    ProtRow(Ic.keypad, tl("Tresor-PIN"), tl("Noch einmal den Tresor-Code eingeben"), current == Protection.PIN) { target = Protection.PIN }
                    ProtRow(Ic.keyboard, tl("Eigenes Passwort"), tl("Eigener Schlüssel nur für „%1\$s“", title), current == Protection.PASSWORD) { target = Protection.PASSWORD }
                    if (Auth.available(activity)) {
                        ProtRow(Ic.fingerprint, tl("Systemsperre"), tl("Fingerabdruck oder Gesicht – PIN geht immer als Notfall"), current == Protection.SYSTEM) { target = Protection.SYSTEM }
                    }
                }
                Text(
                    tl("Ist der Container geschützt, sind alle Ordner darin – auch versteckte – ohne diesen Schlüssel nicht lesbar und nicht sichtbar. Ordner mit eigenem Schutz behalten ihn zusätzlich. Beim Verlassen von „%1\$s“ schließt sich der Container wieder.", title),
                    style = G.footnote.copy(color = G.faint), modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        Sheet(target != null, { close() }) {
            val t = target ?: Protection.PIN
            val isPw = t == Protection.PASSWORD
            SheetHeader(
                if (isPw) Ic.keyboard else if (t == Protection.SYSTEM) Ic.fingerprint else Ic.keypad,
                if (isPw) tl("Passwort für „%1\$s“", title) else tl("Mit Tresor-Code bestätigen"),
                err ?: if (isPw) tl("Ohne dieses Passwort kann niemand „%1\$s“ öffnen – auch du nicht. Gut merken!", title) else null
            )
            GlassField(s1, { s1 = it; err = null }, if (isPw) tl("Neues Passwort") else tl("Tresor-Code"), password = true, numeric = !isPw, autoFocus = true)
            if (isPw) {
                Spacer(Modifier.height(10.dp))
                GlassField(s2, { s2 = it; err = null }, tl("Wiederholen"), password = true)
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                else PillButton(tl("Übernehmen"), primary = true, modifier = Modifier.fillMaxWidth(), enabled = s1.length >= 4) {
                    if (isPw && s1 != s2) { err = tl("Stimmt nicht überein."); return@PillButton }
                    if (t == Protection.SYSTEM) {
                        val c = vault.sysGroupCipher()
                        if (c == null) { err = tl("Systemsperre nicht verfügbar."); return@PillButton }
                        val secret = s1
                        Auth.prompt(activity, tl("Systemsperre für „%1\$s“", title), null, c,
                            onSuccess = { ok -> apply(Protection.SYSTEM, secret, ok) }, onFail = {})
                    } else apply(t, s1, null)
                }
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

fun categoryTitle(kind: FolderKind) = when (kind) {
    FolderKind.MEDIA -> tl("Fotos & Videos")
    FolderKind.FILES -> tl("Dateien")
    FolderKind.NOTES -> tl("Notizen")
    FolderKind.MUSIC -> tl("Musik")
    FolderKind.CHAT -> tl("Chat")
    FolderKind.BROWSER -> tl("Browser")
}
