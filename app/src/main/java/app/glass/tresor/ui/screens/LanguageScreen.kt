package app.glass.tresor.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glass.tresor.App
import app.glass.tresor.ui.G
import app.glass.tresor.ui.GlassBackground
import app.glass.tresor.ui.GlassIconButton
import app.glass.tresor.ui.I18n
import app.glass.tresor.ui.Ic
import app.glass.tresor.ui.PillButton
import app.glass.tresor.ui.glass
import app.glass.tresor.ui.pressable
import app.glass.tresor.ui.sq
import app.glass.tresor.ui.tl

/**
 * Sprache wählen – beim ersten Start (vor dem Einrichten) und später in den Einstellungen.
 * Jede Sprache steht in ihrer eigenen Schrift, darunter auf Englisch.
 */
@Composable
fun LanguagePicker(firstStart: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var sel by remember { mutableStateOf(I18n.lang) }
    GlassBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (!firstStart) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                GlassIconButton(Ic.back, tl("Zurück")) { App.nav.pop() }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(if (firstStart) 36.dp else 8.dp))
                Box(Modifier.size(72.dp).glass(CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Ic.globe, null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.height(16.dp))
                // Überschrift in der gerade markierten Sprache – so findet sich jeder sofort zurecht
                Text(I18n.preview(sel, "Sprache wählen"), style = G.largeTitle.copy(fontSize = 30.sp), textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text("Language", style = G.callout.copy(color = G.dim))
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth().glass(sq(24)).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    I18n.LANGS.forEachIndexed { i, l ->
                        Row(
                            Modifier.fillMaxWidth().pressable(sq(14)) { sel = l.code }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(l.name, style = G.headline.copy(fontSize = 17.sp))
                                if (l.english != l.name) Text(l.english, style = G.footnote)
                            }
                            Box(
                                Modifier.size(24.dp).clip(CircleShape)
                                    .background(if (sel == l.code) G.accent else Color.Transparent)
                                    .border(2.dp, if (sel == l.code) G.accent else Color.White.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) { if (sel == l.code) Icon(Ic.check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                        }
                        if (i < I18n.LANGS.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (I18n.LANGS.firstOrNull { it.code == sel }?.ownKeyboard == false) {
                    Text(
                        I18n.preview(sel, "Für Chinesisch und Japanisch wird die Tastatur des Handys verwendet, weil dafür Zeichen umgewandelt werden müssen."),
                        style = G.footnote, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            PillButton(I18n.preview(sel, "Weiter"), primary = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                val changed = sel != I18n.lang || !I18n.chosen(ctx)
                I18n.choose(ctx, sel)
                onDone()
                // Neu aufbauen, damit wirklich alles (auch Schreibrichtung) in der neuen Sprache erscheint
                if (changed && !firstStart) { App.suppressLock = true; (ctx as? Activity)?.recreate() }
            }
        }
    }
}

@Composable
fun LanguageScreen() = LanguagePicker(firstStart = false) { App.nav.pop() }
