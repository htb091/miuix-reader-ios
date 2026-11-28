import SwiftUI
import UIKit
import ComposeApp

@main
struct MiuixReaderIOSApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeRootView()
                .ignoresSafeArea(.all)
                .onOpenURL { url in
                    MainViewControllerKt.handleOpenInUrl(urlString: url.absoluteString)
                }
        }
    }
}

struct ComposeRootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
        // State is managed inside Compose Multiplatform
    }
}
