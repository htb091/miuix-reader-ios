import Foundation
import AVFoundation
import MediaPlayer
import ComposeApp

/// Native iOS 16+ Audio & TTS Runtime for Folio MultiTTS:
/// - Background & Lock-Screen audiobook playback via `AVAudioSession(.playback, mode: .spokenAudio)`.
/// - Plays synthesized MP3/WAV/AAC audio from Baidu BDoTTS / HTTP TTS / Legado httpTTS via `AVAudioPlayer`.
/// - Speaks offline via Apple's native `AVSpeechSynthesizer` (supporting Enhanced & Premium system voices).
/// - Publishes book & chapter metadata to iOS Lock Screen / Control Center (`MPNowPlayingInfoCenter`)
///   and forwards Play / Pause / Next / Previous hardware & lock-screen commands back to Kotlin.
final class FolioTtsRuntime: NSObject, AVSpeechSynthesizerDelegate, AVAudioPlayerDelegate {

    static let shared = FolioTtsRuntime()

    private let synthesizer = AVSpeechSynthesizer()
    private var audioPlayer: AVAudioPlayer?
    private var activeSpeechDone: ((KotlinBoolean) -> Void)?
    private var activeAudioDone: ((KotlinBoolean) -> Void)?
    private var remoteCommandInstalled = false
    private var audioSessionActivated = false

    private override init() {
        super.init()
        synthesizer.delegate = self
    }

    static func install() {
        let rt = FolioTtsRuntime.shared
        MainViewControllerKt.registerTtsBridge(
            listVoices: {
                return rt.listSystemVoicesJson()
            },
            speakSystem: { text, voiceId, rateStr, pitchStr, volumeStr, onDone in
                DispatchQueue.main.async {
                    rt.speakSystem(
                        text: text,
                        voiceId: voiceId,
                        rate: Float(rateStr) ?? 1.0,
                        pitch: Float(pitchStr) ?? 1.0,
                        volume: Float(volumeStr) ?? 1.0,
                        onDone: { ok in _ = onDone(ok) }
                    )
                }
            },
            playAudioBase64: { base64Str, rateStr, volumeStr, onDone in
                DispatchQueue.main.async {
                    rt.playAudioBase64(
                        base64Str: base64Str,
                        rate: Float(rateStr) ?? 1.0,
                        volume: Float(volumeStr) ?? 1.0,
                        onDone: { ok in _ = onDone(ok) }
                    )
                }
            },
            control: { action in
                DispatchQueue.main.async {
                    switch action {
                    case "pause":
                        rt.pause()
                    case "resume":
                        rt.resume()
                    case "stop":
                        rt.stopAll()
                    default:
                        break
                    }
                }
            },
            updateNowPlaying: { title, subtitle, isPlaying in
                DispatchQueue.main.async {
                    rt.updateNowPlaying(title: title, subtitle: subtitle, isPlaying: isPlaying.boolValue)
                }
            }
        )
    }

    private func ensureAudioSession() {
        if audioSessionActivated { return }
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(
                .playback,
                mode: .spokenAudio,
                options: [.allowBluetooth, .allowBluetoothA2DP, .duckOthers]
            )
            try session.setActive(true)
            audioSessionActivated = true
        } catch {
            // Best-effort fallback without duckOthers
            let session = AVAudioSession.sharedInstance()
            try? session.setCategory(.playback, mode: .spokenAudio)
            try? session.setActive(true)
            audioSessionActivated = true
        }
        installRemoteCommandsIfNeeded()
    }

    private func installRemoteCommandsIfNeeded() {
        if remoteCommandInstalled { return }
        remoteCommandInstalled = true
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.isEnabled = true
        center.playCommand.addTarget { _ in
            MainViewControllerKt.notifyTtsRemoteCommand(command: "play")
            return .success
        }
        center.pauseCommand.isEnabled = true
        center.pauseCommand.addTarget { _ in
            MainViewControllerKt.notifyTtsRemoteCommand(command: "pause")
            return .success
        }
        center.togglePlayPauseCommand.isEnabled = true
        center.togglePlayPauseCommand.addTarget { _ in
            MainViewControllerKt.notifyTtsRemoteCommand(command: "toggle")
            return .success
        }
        center.nextTrackCommand.isEnabled = true
        center.nextTrackCommand.addTarget { _ in
            MainViewControllerKt.notifyTtsRemoteCommand(command: "next")
            return .success
        }
        center.previousTrackCommand.isEnabled = true
        center.previousTrackCommand.addTarget { _ in
            MainViewControllerKt.notifyTtsRemoteCommand(command: "prev")
            return .success
        }
    }

    private func listSystemVoicesJson() -> String {
        let voices = AVSpeechSynthesisVoice.speechVoices().filter { v in
            let lang = v.language.lowercased()
            return lang.hasPrefix("zh") || lang.hasPrefix("en")
        }.sorted { a, b in
            let aZh = a.language.lowercased().hasPrefix("zh")
            let bZh = b.language.lowercased().hasPrefix("zh")
            if aZh != bZh { return aZh }
            if a.quality.rawValue != b.quality.rawValue { return a.quality.rawValue > b.quality.rawValue }
            return a.name < b.name
        }

        let items: [[String: Any]] = voices.map { v in
            let qualityRank: Int
            if #available(iOS 16.0, *), v.quality == .premium {
                qualityRank = 3
            } else if v.quality == .enhanced {
                qualityRank = 2
            } else {
                qualityRank = 1
            }
            let genderVal: Int
            if #available(iOS 13.0, *) {
                switch v.gender {
                case .male: genderVal = 1
                case .female: genderVal = 0
                default: genderVal = 2
                }
            } else {
                genderVal = 2
            }
            return [
                "id": v.identifier,
                "name": v.name,
                "locale": v.language,
                "quality": qualityRank,
                "gender": genderVal,
            ]
        }
        guard let data = try? JSONSerialization.data(withJSONObject: items, options: []),
              let json = String(data: data, encoding: .utf8) else {
            return "[]"
        }
        return json
    }

    private func speakSystem(
        text: String,
        voiceId: String,
        rate: Float,
        pitch: Float,
        volume: Float,
        onDone: @escaping (KotlinBoolean) -> Void
    ) {
        stopInternal(notifyCancelled: false)
        ensureAudioSession()

        let utterance = AVSpeechUtterance(string: text)
        if !voiceId.isEmpty, let matched = AVSpeechSynthesisVoice(identifier: voiceId) {
            utterance.voice = matched
        } else {
            utterance.voice = AVSpeechSynthesisVoice(language: "zh-CN")
        }
        // Map user multiplier (0.5x..2.5x, default 1.0x) cleanly to AVSpeechUtterance rate range
        let baseRate = AVSpeechUtteranceDefaultSpeechRate // ~0.50 on iOS
        let mappedRate = baseRate * max(0.5, min(2.2, rate))
        utterance.rate = max(AVSpeechUtteranceMinimumSpeechRate, min(AVSpeechUtteranceMaximumSpeechRate, mappedRate))
        utterance.pitchMultiplier = max(0.5, min(2.0, pitch))
        utterance.volume = max(0.05, min(1.0, volume))
        utterance.postUtteranceDelay = 0.04

        activeSpeechDone = onDone
        synthesizer.speak(utterance)
    }

    private func playAudioBase64(
        base64Str: String,
        rate: Float,
        volume: Float,
        onDone: @escaping (KotlinBoolean) -> Void
    ) {
        stopInternal(notifyCancelled: false)
        ensureAudioSession()

        guard let data = Data(base64Encoded: base64Str), !data.isEmpty else {
            onDone(KotlinBoolean(bool: false))
            return
        }
        do {
            let player = try AVAudioPlayer(data: data)
            player.delegate = self
            player.enableRate = true
            player.rate = max(0.5, min(2.5, rate))
            player.volume = max(0.05, min(1.0, volume))
            player.prepareToPlay()
            audioPlayer = player
            activeAudioDone = onDone
            if !player.play() {
                activeAudioDone = nil
                audioPlayer = nil
                onDone(KotlinBoolean(bool: false))
            }
        } catch {
            audioPlayer = nil
            onDone(KotlinBoolean(bool: false))
        }
    }

    private func pause() {
        if let p = audioPlayer, p.isPlaying {
            p.pause()
        }
        if synthesizer.isSpeaking && !synthesizer.isPaused {
            synthesizer.pauseSpeaking(at: .immediate)
        }
    }

    private func resume() {
        ensureAudioSession()
        if let p = audioPlayer, !p.isPlaying {
            p.play()
        }
        if synthesizer.isPaused {
            synthesizer.continueSpeaking()
        }
    }

    private func stopAll() {
        stopInternal(notifyCancelled: true)
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
    }

    private func stopInternal(notifyCancelled: Bool) {
        if let p = audioPlayer {
            p.delegate = nil
            p.stop()
            audioPlayer = nil
        }
        if synthesizer.isSpeaking || synthesizer.isPaused {
            synthesizer.stopSpeaking(at: .immediate)
        }
        let sDone = activeSpeechDone
        let aDone = activeAudioDone
        activeSpeechDone = nil
        activeAudioDone = nil
        if notifyCancelled {
            sDone?(KotlinBoolean(bool: false))
            aDone?(KotlinBoolean(bool: false))
        }
    }

    private func updateNowPlaying(title: String, subtitle: String, isPlaying: Bool) {
        if title.isEmpty && !isPlaying {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title,
            MPMediaItemPropertyArtist: subtitle.isEmpty ? "Folio 听书" : subtitle,
            MPMediaItemPropertyAlbumTitle: "Folio MultiTTS",
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        if let p = audioPlayer, p.duration > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = p.duration
            info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = p.currentTime
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    // MARK: - AVSpeechSynthesizerDelegate
    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        let cb = activeSpeechDone
        activeSpeechDone = nil
        cb?(KotlinBoolean(bool: true))
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        let cb = activeSpeechDone
        activeSpeechDone = nil
        cb?(KotlinBoolean(bool: false))
    }

    // MARK: - AVAudioPlayerDelegate
    func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        audioPlayer = nil
        let cb = activeAudioDone
        activeAudioDone = nil
        cb?(KotlinBoolean(bool: flag))
    }

    func audioPlayerDecodeErrorDidOccur(_ player: AVAudioPlayer, error: Error?) {
        audioPlayer = nil
        let cb = activeAudioDone
        activeAudioDone = nil
        cb?(KotlinBoolean(bool: false))
    }
}
