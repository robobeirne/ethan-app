import XCTest

/// The player on a simulator against tools/fake-silo/server.py, which CI starts on the Mac: sign in,
/// open the one series, play its first episode and act on the marks, then let Next Up carry on to the
/// second. The script around it (.github/scripts/ios-player.sh) then asks the fake server whether
/// both streams were closed again. Screenshots go to WALK_OUT, as in the demo walk.
final class PlayerTests: XCTestCase {
    private var app: XCUIApplication!
    private var step = 0

    override func setUp() {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launch()
    }

    private func el(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", label)).firstMatch
    }

    @discardableResult
    private func wait(_ label: String, timeout: TimeInterval = 20) -> XCUIElement {
        let e = el(label)
        if !e.waitForExistence(timeout: timeout) {
            snap("failed")
            XCTFail("\"\(label)\" did not show within \(Int(timeout)) s. What was on screen:\n\(app.debugDescription)")
        }
        return e
    }

    /// A button whose label holds [label] when there is one, else any element that does.
    private func tap(_ label: String, timeout: TimeInterval = 20) {
        _ = wait(label, timeout: timeout)
        let b = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", label)).firstMatch
        let e = b.exists ? b : el(label)
        var swipes = 0
        while !e.isHittable && swipes < 4 { app.swipeUp(); swipes += 1 }
        e.tap()
    }

    /// Types into the field labelled [label]: Compose names a text field after its label.
    private func type(_ text: String, into label: String, secure: Bool = false) {
        let p = NSPredicate(format: "label CONTAINS %@ OR placeholderValue CONTAINS %@", label, label)
        let field = (secure ? app.secureTextFields : app.textFields).matching(p).firstMatch
        if field.waitForExistence(timeout: 5) { field.tap() } else { el(label).tap() }
        app.typeText(text)
    }

    private func snap(_ name: String) {
        step += 1
        let shot = XCUIScreen.main.screenshot()
        let file = String(format: "%02d-%@", step, name)
        if let dir = ProcessInfo.processInfo.environment["WALK_OUT"], !dir.isEmpty {
            try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
            try? shot.pngRepresentation.write(to: URL(fileURLWithPath: dir).appendingPathComponent(file + ".png"))
        }
        let a = XCTAttachment(screenshot: shot)
        a.name = file
        a.lifetime = .keepAlways
        add(a)
    }

    func testTwoEpisodesWithSkipsUndoAndNextUp() {
        let server = ProcessInfo.processInfo.environment["FAKE_SILO"].flatMap { $0.isEmpty ? nil : $0 } ?? "localhost:8099"
        wait("Try the demo library", timeout: 30)
        type(server, into: "Server address")
        type("tester", into: "Username")
        // Return on the password field signs in, as Go does on the keyboard; else the button does.
        type("pw\n", into: "Password", secure: true)
        if !el("More info").waitForExistence(timeout: 8) && el("Sign in").exists { tap("Sign in") }

        wait("More info", timeout: 30)
        snap("home")
        tap("More info")
        wait("Play S1:E1")
        snap("title")
        tap("Play S1:E1")

        // 2 to 15 s is a recap the profile skips itself: the pill says so and offers it back.
        wait("Recap skipped", timeout: 45)
        snap("recap-skipped")
        tap("Watch the recap")
        // Given back once, the recap plays and offers a Skip button instead.
        tap("Skip Recap", timeout: 15)
        // 18 to 38 s is the intro: a button, never a skip by itself.
        wait("Skip Intro", timeout: 20)
        snap("skip-intro")
        tap("Skip Intro")

        // The credits from 45 s open Next Up with its countdown.
        wait("Next episode in", timeout: 45)
        wait("Second Wind")
        snap("next-up")
        tap("Play next episode")

        // The second episode plays from its start, so its recap is skipped again.
        wait("Recap skipped", timeout: 45)
        snap("second-episode")

        // Close the player with Apple's own button, shown by a tap on the picture.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.4)).tap()
        let done = app.buttons.matching(NSPredicate(format: "label IN %@", ["Close", "Done", "Dismiss"])).firstMatch
        if done.waitForExistence(timeout: 5) { done.tap() } else { app.swipeDown(velocity: .fast) }
        wait("First Light", timeout: 20)
        snap("back-on-title")
    }
}
