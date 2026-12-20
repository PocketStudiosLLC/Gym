import Shared
import SwiftUI
import UIKit

/// The iOS shell: everything on screen is the shared Compose app.
@main
struct GymApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeView()
                // Compose draws edge to edge and handles the notch, home bar and keyboard itself.
                .ignoresSafeArea()
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
