package org.pyfold.yoloclass

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.launch
import org.pyfold.yoloclass.design.Form
import org.pyfold.yoloclass.design.YoloTheme
import java.time.LocalDate

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        it = this
        Prefs.start(this)
        Safe.start(this)
        // the widget and the check for marks start the process without a screen, they read what they need themselves
    }
    companion object { lateinit var it: App private set }
}

sealed interface Screen {
    data object Today : Screen
    data object Diary : Screen
    data object Marks : Screen
    data object Tasks : Screen
    data object More : Screen
    data object Look : Screen
    data object Privacy : Screen
    data object Rules : Screen
    data object Search : Screen
    data object Lessons : Screen
    data object Visits : Screen
    data object Site : Screen
    data object Login : Screen
    data class About(val subject: String, val term: Int) : Screen
}

val tabs = listOf(Screen.Today, Screen.Diary, Screen.Marks, Screen.Tasks)

object Nav {
    val stack = mutableStateListOf<Screen>(Screen.Today)
    val top get() = stack.last()
    var deeper by mutableStateOf(true)
    /** The day the diary opens on. */
    var day by mutableStateOf<LocalDate?>(null)
    fun go(s: Screen) { deeper = true; stack += s }
    fun back() { deeper = false; if (stack.size > 1) stack.removeAt(stack.lastIndex) else tab(tabs[Prefs.start.coerceIn(0, 3)]) }
    fun tab(s: Screen) { deeper = tabs.indexOf(s) > tabs.indexOf(stack.first()); stack.clear(); stack += s }
    fun diary(d: LocalDate) { day = d; tab(Screen.Diary) }
}

fun host(context: Context): MainActivity { var c = context; while (c !is MainActivity) c = (c as ContextWrapper).baseContext; return c }

class MainActivity : ComponentActivity() {
    private var asking = false
    /** Set before a picker is opened: that is not leaving. */
    private var away = false
    var locked by mutableStateOf(true)
    private var told: ((Boolean) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { told?.invoke(it); told = null }
    private var picked: ((List<android.net.Uri>) -> Unit)? = null
    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked?.invoke(it); picked = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        locked = Prefs.lock
        if (savedInstanceState == null) {
            Nav.tab(tabs[Prefs.start.coerceIn(0, 3)])
            take(intent)
        }
        Data.scope.launch { Data.open().join(); Watch.plan() }
        setContent {
            val dark = when (Prefs.mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(bars, bars)
                window.isNavigationBarContrastEnforced = false
            }
            LaunchedEffect(Prefs.secure, Nav.top == Screen.Login) {
                val on = Prefs.secure || Nav.top == Screen.Login
                window.setFlags(if (on) WindowManager.LayoutParams.FLAG_SECURE else 0, WindowManager.LayoutParams.FLAG_SECURE)
            }
            val wall = Prefs.wallpaper && android.os.Build.VERSION.SDK_INT >= 31
            val seed = if (wall) Color(getColor(android.R.color.system_accent1_500)) else Color(Prefs.seed)
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * Prefs.size)) {
                YoloTheme(seed, dark, Prefs.amoled, Form(Prefs.corners, Prefs.density)) { Root(this) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(i: Intent?) { when (i?.action) { "marks" -> Nav.tab(Screen.Marks); "today" -> Nav.tab(Screen.Today) } }

    override fun onStart() { super.onStart(); away = false }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !away && Prefs.lock) locked = true
    }

    fun pick(done: (List<android.net.Uri>) -> Unit) { away = true; picked = done; picker.launch(arrayOf("*/*")) }

    fun askNotify(done: (Boolean) -> Unit) {
        if (Watch.allowed(this)) return done(true)
        told = done
        permission.launch("android.permission.POST_NOTIFICATIONS")
    }

    fun askPerson(title: String, fail: (String) -> Unit = {}, done: () -> Unit) {
        if (asking) return
        asking = true
        val answer = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { asking = false; done() }
            override fun onAuthenticationError(code: Int, text: CharSequence) { asking = false; fail(text.toString()) }
        }
        runCatching {
            BiometricPrompt.Builder(this).setTitle(title).setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()
                .authenticate(CancellationSignal(), mainExecutor, answer)
        }.onFailure { asking = false; fail("Защита экрана не настроена") }
    }

    fun setIcon(name: String) {
        for (n in listOf("Violet", "Black", "Red", "Green")) {
            val on = if (n == name) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            packageManager.setComponentEnabledSetting(ComponentName(packageName, "org.pyfold.yoloclass.Icon$n"), on, PackageManager.DONT_KILL_APP)
        }
        Prefs.icon = name
    }
}
