import SwiftUI
import TouchKit

/// The whole app is one Compose screen from the Kotlin framework; Swift only starts it.
@main
struct TouchApp: App {
    var body: some Scene {
        WindowGroup {
            Root()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
        }
    }
}

struct Root: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let info = Bundle.main.infoDictionary ?? [:]
        return MainKt.MainViewController(
            brandName: info["CFBundleDisplayName"] as? String ?? "Aurora",
            version: info["CFBundleShortVersionString"] as? String ?? "0",
            builtInServer: info["BuiltInServer"] as? String ?? "",
            brandKey: info["BrandKey"] as? String ?? "aurora"
        )
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
