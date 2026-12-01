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

fun registerTtsBridge(
    listVoices: () -> String,
    speakSystem: (String, String, String, String, String, (Boolean) -> Unit) -> Unit,
    playAudioBase64: (String, String, String, (Boolean) -> Unit) -> Unit,
    control: (String) -> Unit,
    updateNowPlaying: (String, String, Boolean) -> Unit,
) {
    PlatformBridge.setTtsBridge(
        listVoices = listVoices,
        speakSystem = speakSystem,
        playAudioBase64 = playAudioBase64,
        control = control,
        updateNowPlaying = updateNowPlaying,
    )
}

fun notifyTtsRemoteCommand(command: String) {
    PlatformBridge.notifyTtsRemoteCommand(command)
}
