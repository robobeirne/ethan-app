import XCTest

/// Apple's own accessibility audit (the one in Xcode's Accessibility Inspector) on every main screen
/// of the demo library: VoiceOver names, touch targets, contrast, clipped text and Dynamic Type.
/// Every finding on every screen is listed before the test fails, so one run shows the whole picture.
/// The audit needs iOS 17; an older simulator skips it.
final class AccessibilityTests: FakeSiloCase {
    private var findings: [String] = []
    /// Hit-area findings on elements the screen edge cuts off: the audit measures the sliver in view,
    /// and VoiceOver scrolls the whole element into view before it acts. Listed, not counted.
    private var clipped: [String] = []

    private func describe(_ e: XCUIElement?) -> String {
        guard let e else { return "no element" }
        let name = e.label.isEmpty ? (e.identifier.isEmpty ? "unnamed" : e.identifier) : e.label
        let f = e.frame
        return "\(name), \(e.elementType.rawValue) at x \(Int(f.minX)) y \(Int(f.minY)) w \(Int(f.width)) h \(Int(f.height))"
    }

    private func audit(_ screen: String) {
        sleep(2)
        snap(screen)
        guard #available(iOS 17.0, *) else { return }
        let window = app.windows.firstMatch.frame
        do {
            try app.performAccessibilityAudit { issue in
                let line = "\(screen): \(issue.compactDescription) [\(self.describe(issue.element))]"
                if issue.auditType == .hitRegion, let e = issue.element, !window.isEmpty, !window.contains(e.frame) {
                    self.clipped.append(line)
                } else {
                    self.findings.append(line)
                }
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
        if !clipped.isEmpty {
            print("Cut off by the screen edge, not counted:\n" + clipped.joined(separator: "\n"))
        }
        if !findings.isEmpty {
            XCTFail("\(findings.count) accessibility findings:\n" + findings.joined(separator: "\n"))
        }
    }
}
