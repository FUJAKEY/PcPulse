package app.pcpulse.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalView
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.AppBackground
import app.pcpulse.mobile.ui.screens.*
import app.pcpulse.mobile.ui.theme.PcPulseTheme
import app.pcpulse.mobile.ui.theme.Palettes
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import android.graphics.Color as AColor
import androidx.activity.SystemBarStyle

enum class Screen { WELCOME, SCAN, MANUAL, PAIRING, MAIN, DIAG, ABOUT }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as PcPulseApp
        val ctrl = app.controller
        // auto-connect to the last used PC
        if (ctrl.session == null) app.store.active()?.let { ctrl.connect(it) }
        setContent { Root(ctrl) }
    }
}

@Composable
private fun Root(ctrl: Controller) {
    val store = ctrl.store
    val palette = Palettes.byId(store.theme)
    val lang = store.resolvedLang()
    LocalLangHolder.lang = lang
    val activity = (LocalView.current.context as? ComponentActivity)
    SideEffect {
        activity?.enableEdgeToEdge(
            statusBarStyle = if (palette.dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = if (palette.dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
        )
    }
    CompositionLocalProvider(LocalLang provides lang) {
        PcPulseTheme(palette) { AppBackground { Nav(ctrl) } }
    }
}

@Composable
private fun Nav(ctrl: Controller) {
    val store = ctrl.store
    var stack by rememberSaveable { mutableStateOf(listOf(if (ctrl.session != null || store.pcs.isNotEmpty()) Screen.MAIN else Screen.WELCOME)) }
    val cur = stack.last()
    fun push(s: Screen) { stack = stack + s }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun reset(s: Screen) { stack = listOf(s) }
    fun goMain() { reset(Screen.MAIN) }

    // If the user has nothing paired, MAIN doesn't make sense.
    LaunchedEffect(ctrl.session, store.pcs.size, cur) {
        if (cur == Screen.MAIN && ctrl.session == null) {
            val a = store.active()
            if (a != null) ctrl.connect(a) else reset(Screen.WELCOME)
        }
    }
    val keepOn = cur == Screen.MAIN && store.keepScreenOn
    val view = LocalView.current
    SideEffect { view.keepScreenOn = keepOn }

    BackHandler(enabled = stack.size > 1 || cur == Screen.MAIN && false) {
        if (cur == Screen.PAIRING) { ctrl.resetPair(); reset(if (ctrl.session != null) Screen.MAIN else Screen.WELCOME) } else back()
    }

    AnimatedContent(cur, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "nav") { s ->
        when (s) {
            Screen.WELCOME -> WelcomeScreen(ctrl, { push(Screen.SCAN) }, { push(Screen.MANUAL) }, { pc -> ctrl.connect(pc); goMain() })
            Screen.SCAN -> ScanScreen(ctrl, { back() }, { push(Screen.MANUAL) }, { stack = stack.dropLast(1) + Screen.PAIRING })
            Screen.MANUAL -> ManualScreen(ctrl, { back() }, { stack = stack.dropLast(1) + Screen.PAIRING })
            Screen.PAIRING -> PairingScreen(ctrl, onDone = { goMain() }, onRescan = { ctrl.resetPair(); stack = stack.dropLast(1) + Screen.SCAN }, onBack = { ctrl.resetPair(); if (ctrl.session != null) goMain() else reset(Screen.WELCOME) }, onDiag = { push(Screen.DIAG) })
            Screen.DIAG -> DiagScreen(ctrl) { back() }
            Screen.ABOUT -> AboutScreen { back() }
            Screen.MAIN -> {
                val session = ctrl.session
                if (session != null) MainShell(ctrl, session, onAddPc = { push(Screen.SCAN) }, onDiag = { push(Screen.DIAG) }, onAbout = { push(Screen.ABOUT) }, onPcs = { reset(Screen.WELCOME) }, onRescan = { push(Screen.SCAN) })
            }
        }
    }
}
