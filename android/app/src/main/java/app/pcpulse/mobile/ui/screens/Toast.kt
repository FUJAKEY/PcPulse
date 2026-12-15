package app.pcpulse.mobile.ui.screens

import androidx.compose.runtime.compositionLocalOf

class ToastHost(val show: (String, Boolean) -> Unit)

val LocalToast = compositionLocalOf { ToastHost { _, _ -> } }
