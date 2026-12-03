import SwiftUI
import ARKit
import Shared

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
        }
    }
}

/// De hele interface is Compose (Kotlin, gedeeld met Android). Swift levert enkel ARKit.
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        // In de simulator (of op een toestel zonder ARKit) krijgt Kotlin nil: de route komt dan als tekst.
        let ar: IosAr? = ARWorldTrackingConfiguration.isSupported ? ArScherm() : nil
        return MainViewControllerKt.MainViewController(ar: ar)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
