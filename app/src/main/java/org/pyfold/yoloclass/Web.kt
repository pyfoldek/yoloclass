package org.pyfold.yoloclass

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import org.pyfold.yoloclass.design.*
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

@Composable
fun Welcome() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Spacer(Modifier.height(28.dp))
        AppIcon(0xFF4F378B, 132)
        Text("YoloClass", Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.displaySmall)
        Text("Дневник BilimClass, быстрый и только твой", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Group {
            Line("Пароль остаётся на сайте", text = "Вход идёт на странице bilimclass.kz", icon = R.drawable.ic_lock)
            Line("Работает без интернета", text = "Дневник и оценки лежат в телефоне, зашифрованные", icon = R.drawable.ic_bolt)
            Line("Считает четверть заранее", text = "И скажет, сколько нужно за СОЧ", icon = R.drawable.ic_functions)
        }
        Spacer(Modifier.height(4.dp))
        BigButton("Войти", Modifier.fillMaxWidth(), R.drawable.ic_arrow_forward) { Nav.go(Screen.Login) }
        BigButton("Посмотреть на примере", Modifier.fillMaxWidth(), R.drawable.ic_auto_awesome, quiet = true) { Data.enter(Demo.account()) }
        Text("Неофициальное приложение, с BilimClass не связано", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

/**
 * The site has a check against robots at its door, and a person has to pass it. So the login happens on the real page.
 * The script below runs only on www.bilimclass.kz and hands over one thing: the answer of the site to a login.
 * It never looks at the form, so the password stays between the person and the site.
 */
private const val LISTEN = """
(function () {
  if (window.__yolo) return; window.__yolo = 1;
  function look(t) { try { if (typeof t === 'string' && t.indexOf('"access_token"') >= 0 && t.indexOf('"user_info"') >= 0) yoloLogin.postMessage(t); } catch (e) {} }
  var send = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.send = function () {
    this.addEventListener('load', function () { try { look(this.responseType === 'json' ? JSON.stringify(this.response) : (this.responseType === '' || this.responseType === 'text') ? this.responseText : null); } catch (e) {} });
    return send.apply(this, arguments);
  };
  var ask = window.fetch;
  window.fetch = function () { return ask.apply(this, arguments).then(function (r) { try { r.clone().text().then(look, function () {}); } catch (e) {} return r; }); };
})();
"""

private val spies = listOf(
    "google-analytics.com", "googletagmanager.com", "doubleclick.net", "googlesyndication.com", "googleadservices.com", "mc.yandex.ru", "mc.yandex.com", "mc.yandex.kz", "an.yandex.ru",
    "connect.facebook.net", "facebook.com", "hotjar.com", "clarity.ms", "top-fwz1.mail.ru", "counter.yadro.ru", "amplitude.com", "mixpanel.com", "segment.io", "zero.kz", "analytics.tiktok.com",
)
private fun under(host: String, list: List<String>) = list.any { host == it || host.endsWith(".$it") }
private val home = listOf("bilimclass.kz", "bilimland.kz", "onlinemektep.org", "imektep.kz")

private class Page(val view: WebView) { var back by mutableStateOf(false); var part by mutableFloatStateOf(0f); val stopped = AtomicInteger(); var count by mutableIntStateOf(0) }

@SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
@Composable
private fun rememberPage(caught: ((String) -> Unit)?): Page {
    val host = LocalHost.current
    val page = remember {
        val w = WebView(host)
        val page = Page(w)
        w.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false)
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (!Prefs.trackers || !under(request.url.host.orEmpty().lowercase(), spies)) return null
                val n = page.stopped.incrementAndGet()
                view.post { page.count = n }
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (!request.isForMainFrame || u.scheme == "https" && under(u.host.orEmpty().lowercase(), home)) return false
                if (u.scheme == "https") askLink(host, u.toString())
                return true
            }
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { page.back = view.canGoBack() }
            override fun onPageStarted(view: WebView, url: String?, icon: Bitmap?) { page.part = 0.05f }
            override fun onPageFinished(view: WebView, url: String?) { page.part = 1f }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, n: Int) { page.part = n / 100f }
            override fun onShowFileChooser(view: WebView, done: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean { host.pick { done.onReceiveValue(it.toTypedArray()) }; return true }
        }
        w.setDownloadListener { url, _, _, _, _ -> askLink(host, url) }
        if (caught != null) {
            val only = setOf("https://www.bilimclass.kz")
            WebViewCompat.addWebMessageListener(w, "yoloLogin", only) { _, message, _, main, _ -> if (main) message.data?.let(caught) }
            WebViewCompat.addDocumentStartJavaScript(w, LISTEN, only)
            // a login starts from a clean page, whoever was here before
            Data.clearSite { w.loadUrl(Api.HOME) }
        } else w.loadUrl(Api.HOME)
        page
    }
    DisposableEffect(page) { onDispose { val w = page.view; w.stopLoading(); (w.parent as? ViewGroup)?.removeView(w); Handler(Looper.getMainLooper()).post { w.destroy() } } }
    BackHandler(page.back) { page.view.goBack() }
    return page
}

@Composable
private fun ColumnScope.Show(page: Page) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(4.dp)) { if (page.part < 1f) Box(Modifier.fillMaxHeight().fillMaxWidth(page.part).clip(CircleShape).background(c.primary)) }
    AndroidView({ page.view }, Modifier.weight(1f).fillMaxWidth().clip(RoundedTop()))
}

@Composable
private fun RoundedTop() = LocalForm.current.corner(28).let { androidx.compose.foundation.shape.RoundedCornerShape(topStart = it, topEnd = it) }

private val able get() = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

@Composable
fun LoginScreen() {
    if (!remember { able }) {
        Column(Modifier.fillMaxSize()) { Header("Вход"); Empty(R.drawable.ic_warning, "Обнови Android System WebView", "Без новой версии вход через сайт не сработает") }
        return
    }
    var busy by remember { mutableStateOf(false) }
    val page = rememberPage { text ->
        if (busy) return@rememberPage
        busy = true
        Data.scope.launch {
            val a = withContext(Dispatchers.IO) {
                runCatching { val o = JSONObject(text); Parse.account(o, if (Parse.isParent(o)) runCatching { Api.children(o) }.getOrNull() else null) }.getOrNull()
            }
            if (a == null) { busy = false; Data.say("Подходит только аккаунт ученика или родителя") } else { Data.enter(a); Nav.tab(tabs[Prefs.start.coerceIn(0, 3)]) }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Вход", if (busy) "Вхожу" else "Это страница bilimclass.kz") { RoundButton(R.drawable.ic_refresh, "Обновить") { page.view.reload() } }
        Show(page)
    }
}

@Composable
fun SiteScreen() {
    val page = rememberPage(null)
    Column(Modifier.fillMaxSize().imePadding()) {
        Header("BilimClass", if (page.count > 0) "Остановлено счётчиков: ${page.count}" else null) { RoundButton(R.drawable.ic_refresh, "Обновить") { page.view.reload() } }
        Show(page)
    }
}
