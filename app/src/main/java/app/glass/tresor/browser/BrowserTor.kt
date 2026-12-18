package app.glass.tresor.browser

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import app.glass.tresor.App
import app.glass.tresor.chat.ChatService
import app.glass.tresor.chat.ChatSpool

/**
 * Tor-Modus des Browsers: Alle Webseiten laufen über Tor (SOCKS5, Namensauflösung ebenfalls über Tor).
 * Solange Tor nicht bereit ist, lädt der Browser nichts – so geht nie etwas am Tor vorbei.
 */
object BrowserTor {
    /** Tor-Modus eingeschaltet (Einstellung). */
    var enabled by mutableStateOf(false)
        private set
    /** Weiterleitung über Tor ist aktiv – erst dann darf geladen werden. */
    var ready by mutableStateOf(false)
        private set

    /** Einheitliche Kennung wie beim Tor Browser für Android. */
    const val TOR_UA = "Mozilla/5.0 (Android 10; Mobile; rv:128.0) Gecko/128.0 Firefox/128.0"

    /**
     * Tor-Modus nur, wenn BEIDES geht: Weiterleitung über Tor und der WebRTC-Schutz vor jeder Seite.
     * Ohne den Schutz könnte eine Seite über WebRTC die echte IP herausfinden – dann lieber gar kein Tor-Modus.
     */
    val supported get() = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) &&
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    fun init() {
        enabled = App.prefs.getBoolean("browserTor", false)
    }

    fun turn(on: Boolean) {
        enabled = on
        App.prefs.edit().putBoolean("browserTor", on).apply()
        if (!on) release()
    }

    /** Tor starten (falls nötig) und die Weiterleitung setzen, sobald Tor bereit ist. Aufruf wiederholt. */
    fun ensure(ctx: Context) {
        if (!enabled || !supported) return
        ChatService.forBrowser = true
        if (!ChatService.running) ChatService.start(ctx)
        val port = ChatService.socksPort
        if (port <= 0 || ready) return
        try {
            val cfg = ProxyConfig.Builder().addProxyRule("socks5://127.0.0.1:$port").build()
            ProxyController.getInstance().setProxyOverride(cfg, ContextCompat.getMainExecutor(ctx)) { ready = true }
        } catch (e: Exception) {
            ready = false
        }
    }

    /** Weiterleitung aufheben und Tor beenden, wenn der Chat es nicht braucht. */
    fun release() {
        ready = false
        ChatService.forBrowser = false
        if (supported) try {
            ProxyController.getInstance().clearProxyOverride(ContextCompat.getMainExecutor(App.ctx)) {}
        } catch (_: Exception) {
        }
        if (ChatSpool.registry(App.ctx).isEmpty() && !ChatService.forApp) ChatService.stop(App.ctx)
    }

    /** Läuft gerade ein VPN (z. B. Proton VPN) für das ganze Handy? */
    fun vpnActive(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    } catch (e: Exception) {
        false
    }

    /** Wird vor jeder Seite ausgeführt: WebRTC abschalten (kann sonst die echte IP verraten). */
    const val ANTI_LEAK_JS = """(function(){try{
      var K=['RTCPeerConnection','webkitRTCPeerConnection','RTCDataChannel','RTCSessionDescription','RTCIceCandidate','RTCRtpSender','RTCRtpReceiver','RTCRtpTransceiver','RTCSctpTransport','RTCDtlsTransport','RTCIceTransport','RTCCertificate'];
      function kill(w){try{if(!w||w.__tnk)return;K.forEach(function(k){try{Object.defineProperty(w,k,{value:undefined,writable:false,configurable:false});}catch(e){}});
        try{Object.defineProperty(w.navigator,'mediaDevices',{value:undefined,configurable:false});}catch(e){}
        try{Object.defineProperty(w,'__tnk',{value:true});}catch(e){}}catch(e){}}
      function scan(n){try{if(!n)return;if(n.tagName==='IFRAME'||n.tagName==='FRAME'||n.tagName==='OBJECT'||n.tagName==='EMBED'){try{kill(n.contentWindow);}catch(e){}}
        if(n.querySelectorAll){var l=n.querySelectorAll('iframe,frame,object,embed');for(var i=0;i<l.length;i++){try{kill(l[i].contentWindow);}catch(e){}}}}catch(e){}}
      function all(){try{for(var i=0;i<window.frames.length;i++)kill(window.frames[i]);}catch(e){}}
      kill(window);
      // Auch eingebettete Fenster (iframes, auch about:blank / srcdoc) sofort entschärfen
      [['HTMLIFrameElement','contentWindow'],['HTMLIFrameElement','contentDocument'],['HTMLFrameElement','contentWindow'],['HTMLObjectElement','contentDocument']].forEach(function(p){
        try{var C=window[p[0]];var d=Object.getOwnPropertyDescriptor(C.prototype,p[1]);if(!d||!d.get)return;var g=d.get;
          Object.defineProperty(C.prototype,p[1],{configurable:false,enumerable:d.enumerable,get:function(){var r=g.call(this);try{kill(p[1]==='contentDocument'?(r&&r.defaultView):r);}catch(e){}return r;}});}catch(e){}});
      ['appendChild','insertBefore','replaceChild'].forEach(function(m){try{var o=Node.prototype[m];Object.defineProperty(Node.prototype,m,{configurable:false,writable:false,value:function(){var r=o.apply(this,arguments);scan(arguments[0]);all();return r;}});}catch(e){}});
      ['append','prepend','after','before','replaceWith','insertAdjacentElement','insertAdjacentHTML'].forEach(function(m){try{var o=Element.prototype[m];if(!o)return;Object.defineProperty(Element.prototype,m,{configurable:false,writable:false,value:function(){var r=o.apply(this,arguments);scan(this.parentNode||this);all();return r;}});}catch(e){}});
      ['innerHTML','outerHTML'].forEach(function(p){try{var d=Object.getOwnPropertyDescriptor(Element.prototype,p);if(!d||!d.set)return;Object.defineProperty(Element.prototype,p,{configurable:false,get:d.get,set:function(v){d.set.call(this,v);scan(this);all();}});}catch(e){}});
      ['write','writeln'].forEach(function(m){try{var o=Document.prototype[m];Object.defineProperty(Document.prototype,m,{configurable:false,writable:false,value:function(){var r=o.apply(this,arguments);all();return r;}});}catch(e){}});
      try{new MutationObserver(function(ms){ms.forEach(function(x){for(var i=0;i<x.addedNodes.length;i++)scan(x.addedNodes[i]);});}).observe(document,{childList:true,subtree:true});}catch(e){}
    }catch(e){}})();"""
}
