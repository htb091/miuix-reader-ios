import SwiftUI
import UIKit
import ComposeApp

@main
struct MiuixReaderIOSApp: App {
    init() {
        LegadoJsRuntime.install()
        FolioTtsRuntime.install()
    }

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

/// Edge-to-edge UIViewController host that supports dynamic iOS 16 status bar light/dark syncing
/// so dark reading themes render crisp white status bar icons and light themes render dark icons.
final class StatusBarAwareHostController: UIViewController {
    private let composeController: UIViewController
    private var useDarkStatusBarIcons: Bool = true {
        didSet {
            if oldValue != useDarkStatusBarIcons {
                setNeedsStatusBarAppearanceUpdate()
            }
        }
    }

    init() {
        self.composeController = MainViewControllerKt.MainViewController()
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        useDarkStatusBarIcons ? .darkContent : .lightContent
    }

    override var childForStatusBarStyle: UIViewController? {
        nil
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        addChild(composeController)
        composeController.view.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(composeController.view)
        NSLayoutConstraint.activate([
            composeController.view.topAnchor.constraint(equalTo: view.topAnchor),
            composeController.view.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            composeController.view.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            composeController.view.trailingAnchor.constraint(equalTo: view.trailingAnchor),
        ])
        composeController.didMove(toParent: self)

        MainViewControllerKt.registerStatusBarHandler { [weak self] darkIcons in
            self?.useDarkStatusBarIcons = darkIcons.boolValue
        }
    }
}

struct ComposeRootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        StatusBarAwareHostController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
        // State is managed inside Compose Multiplatform
    }
}
