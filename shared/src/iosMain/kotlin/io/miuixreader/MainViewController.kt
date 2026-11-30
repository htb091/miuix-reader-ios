package io.miuixreader

import androidx.compose.ui.window.ComposeUIViewController
import io.miuixreader.platform.PlatformBridge
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    MiuixReaderApp()
}

fun handleOpenInUrl(urlString: String) {
    PlatformBridge.notifyOpenInUrl(urlString)
}

fun registerStatusBarHandler(handler: (Boolean) -> Unit) {
    PlatformBridge.setStatusBarStyleHandler(handler)
}

fun registerJsEvaluator(
    evaluator: (String, String, String, String, String, String, (String, String) -> String) -> String?,
) {
    PlatformBridge.setJsEvaluator(evaluator)
}
