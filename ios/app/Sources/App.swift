import SwiftUI
import TouchKit

/// The whole app is one Compose screen from the Kotlin framework; Swift only starts it.
@main
struct TouchApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    var body: some Scene {
        WindowGroup {
            Root()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
        }
    }
}

/// iOS starts the app without a screen when its background transfers are through, so the Kotlin
/// side is built here and not with the first window.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        let info = Bundle.main.infoDictionary ?? [:]
        MainKt.launchApp(
            brandName: info["CFBundleDisplayName"] as? String ?? "Aurora",
            version: info["CFBundleShortVersionString"] as? String ?? "0",
            builtInServer: info["BuiltInServer"] as? String ?? "",
            brandKey: info["BrandKey"] as? String ?? "aurora"
        )
        return true
    }

    func application(_ application: UIApplication, handleEventsForBackgroundURLSession identifier: String, completionHandler: @escaping () -> Void) {
        MainKt.transfersWoke(done: completionHandler)
    }
}

struct Root: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { MainKt.MainViewController() }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
