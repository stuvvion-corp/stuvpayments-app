import SharedUI
import SwiftUI

/// Toda la interfaz está en Kotlin (sharedUI); aquí solo se muestra.
@main
struct StuvpaymentsApp: App {
    var body: some Scene {
        WindowGroup { ComposeView().ignoresSafeArea() }
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { MainViewControllerKt.MainViewController() }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
