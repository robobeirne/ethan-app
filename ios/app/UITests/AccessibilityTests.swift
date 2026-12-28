import XCTest

/// Apple's own accessibility audit (the one in Xcode's Accessibility Inspector) on every main screen
/// of the demo library: VoiceOver names, touch targets, contrast, clipped text and Dynamic Type.
/// Every finding on every screen is listed before the test fails, so one run shows the whole picture.
/// The audit needs iOS 17; an older simulator skips it.
final class AccessibilityTests: FakeSiloCase {
    private var findings: [String] = []

    private func describe(_ e: XCUIElement?) -> String {
        guard let e else { return "no element" }
        let name = e.label.isEmpty ? (e.identifier.isEmpty ? "unnamed" : e.identifier) : e.label
        let f = e.frame
        return "\(name), \(e.elementType.rawValue) at x \(Int(f.minX)) y \(Int(f.minY)) w \(Int(f.width)) h \(Int(f.height))"
    }

    /// The audit names no element for some findings on Compose screens. For a hit-area finding, list
    /// what could be meant: every tappable element on screen under 44pt, or cut off at the screen edge.
    private func smallOrCut(_ screen: String) -> [String] {
        guard let root = try? app.snapshot() else { return ["\(screen): no snapshot of the screen"] }
        let window = root.frame
        var out: [String] = []
        func walk(_ n: XCUIElementSnapshot) {
            let tappable: Set<XCUIElement.ElementType> = [.button, .link, .cell, .switch, .textField, .secureTextField, .slider, .image]
            if tappable.contains(n.elementType), n.frame.intersects(window) {
                let f = n.frame
                let cut = !window.contains(f)
                if f.width < 44 || f.height < 44 || cut {
                    let name = n.label.isEmpty ? (n.identifier.isEmpty ? "unnamed" : n.identifier) : n.label
                    out.append("  \(screen) candidate: \(name), type \(n.elementType.rawValue), x \(Int(f.minX)) y \(Int(f.minY)) w \(Int(f.width)) h \(Int(f.height))\(cut ? ", cut off by the screen edge" : "")")
                }
            }
            n.children.forEach(walk)
        }
        walk(root)
        return out
    }

    private func audit(_ screen: String) {
        sleep(2)
        snap(screen)
        guard #available(iOS 17.0, *) else { return }
        var unnamedHitArea = false
        // Every kind runs, in three turns. The Dynamic Type audit changes the app's text size, and at a large
        // one the lower posters leave the page: an audit of names in the same turn then asks posters that
        // are gone, and hears nothing. So the names come first, while the page stands still.
        let moving: XCUIAccessibilityAuditType = [.dynamicType, .textClipped]
        for kinds in [XCUIAccessibilityAuditType.all.subtracting(moving), .textClipped, .dynamicType] {
            // Right after a cold start on a slow Mac the audit can run out of its own time. Then it has said nothing about
            // the app: it is asked once more, and has to finish.
            for turn in 1...2 {
                var heard: [String] = []
                do {
                    try app.performAccessibilityAudit(for: kinds) { issue in
                        heard.append("\(screen): \(issue.compactDescription) [\(self.describe(issue.element))] \(issue.detailedDescription)")
                        if issue.auditType == .hitRegion && issue.element == nil { unnamedHitArea = true }
                        return true // collected: the test fails once, at the end, with all of them
                    }
                } catch {
                    if turn == 1 && (error as NSError).code == -56 { print("\(screen): the audit ran out of time, once more"); findings += heard; sleep(5); continue }
                    heard.append("\(screen): the audit did not run: \(error)")
                }
                findings += heard
                break
            }
        }
        if unnamedHitArea { findings += smallOrCut(screen) }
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
        wait("Continue watching", timeout: 30)
        audit("home")
        tap("More info")
        wait("Rate", timeout: 20)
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
        wait("Autoplay")
        audit("settings")
        tap("Search")
        wait("Top picks for you")
        audit("search")
        if !findings.isEmpty {
            XCTFail("\(findings.count) accessibility findings:\n" + findings.joined(separator: "\n"))
        }
    }
}
