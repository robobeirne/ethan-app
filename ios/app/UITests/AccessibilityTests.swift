import XCTest

/// Apple's own accessibility audit (the one in Xcode's Accessibility Inspector) on every main screen
/// of the demo library: VoiceOver names, touch targets, contrast, clipped text and Dynamic Type.
/// Every finding on every screen is listed before the test fails, so one run shows the whole picture.
/// The audit needs iOS 17; an older simulator skips it.
final class AccessibilityTests: FakeSiloCase {
    private var findings: [String] = []

    private func audit(_ screen: String) {
        sleep(2)
        snap(screen)
        guard #available(iOS 17.0, *) else { return }
        do {
            try app.performAccessibilityAudit { issue in
                let who = issue.element.map { e in e.label.isEmpty ? String(describing: e.elementType) : e.label } ?? "?"
                self.findings.append("\(screen): \(issue.compactDescription) [\(who)]")
                return true // collected: the test fails once, at the end, with all of them
            }
        } catch {
            findings.append("\(screen): the audit did not run: \(error)")
        }
    }

    func testDemoScreens() throws {
        guard #available(iOS 17.0, *) else { throw XCTSkip("The accessibility audit needs iOS 17") }
        app.launchArguments = ["--fresh"]
        app.launch()
        wait("Try the demo library", timeout: 30)
        audit("sign-in")
        tap("Try the demo library")
        wait("Alex", timeout: 20)
        audit("profiles")
        tap("Alex")
        wait("Continue Watching", timeout: 30)
        audit("home")
        tap("More info")
        wait("Trailer", timeout: 20)
        audit("title")
        tap("Back")
        tap("Films")
        wait("All films")
        audit("films")
        tap("Series")
        wait("All series")
        audit("series")
        tap("You")
        wait("Leave the demo")
        audit("you")
        tap("Settings")
        wait("Navigation & Cards")
        audit("settings")
        tap("Search")
        wait("Top picks for you")
        audit("search")
        if !findings.isEmpty {
            XCTFail("\(findings.count) accessibility findings:\n" + findings.joined(separator: "\n"))
        }
    }
}
