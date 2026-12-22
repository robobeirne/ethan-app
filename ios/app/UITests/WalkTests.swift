import XCTest

/// A walk through the demo library on a simulator, as a person taps it: sign-in, Home, a title,
/// Films, Series, My List, You, Settings, Search and a request. Each step saves a screenshot to
/// the folder in WALK_OUT (CI sets it), or attaches it to the test result when none is set.
final class WalkTests: XCTestCase {
    private var app: XCUIApplication!
    private var step = 0

    override func setUp() {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launch()
    }

    /// The first element whose accessibility label is [label], or contains it when [part] is set.
    private func el(_ label: String, part: Bool = false) -> XCUIElement {
        let p = part ? NSPredicate(format: "label CONTAINS %@", label) : NSPredicate(format: "label == %@", label)
        return app.descendants(matching: .any).matching(p).firstMatch
    }

    @discardableResult
    private func wait(_ label: String, part: Bool = true, timeout: TimeInterval = 20) -> XCUIElement {
        let e = el(label, part: part)
        if !e.waitForExistence(timeout: timeout) {
            XCTFail("\"\(label)\" did not show. What was on screen:\n\(app.debugDescription)")
        }
        return e
    }

    /// A button first: Compose merges a tappable row's texts into one label, so a row named
    /// "Playback" reads "Playback, Quality, skipping…" while a heading of the same name stays apart.
    private func button(_ label: String, part: Bool) -> XCUIElement? {
        let ps = part ? [NSPredicate(format: "label CONTAINS %@", label)]
            : [NSPredicate(format: "label == %@", label), NSPredicate(format: "label BEGINSWITH %@", label + ",")]
        for p in ps {
            let b = app.buttons.matching(p).firstMatch
            if b.exists { return b }
        }
        return nil
    }

    private func tap(_ label: String, part: Bool = false) {
        _ = wait(label, part: true)
        let e = button(label, part: part) ?? wait(label, part: part)
        var swipes = 0
        while !e.isHittable && swipes < 6 { app.swipeUp(); swipes += 1 }
        e.tap()
    }

    private func snap(_ name: String) {
        sleep(2) // art and fades settle
        step += 1
        let shot = XCUIScreen.main.screenshot()
        let file = String(format: "%02d-%@", step, name)
        if let dir = ProcessInfo.processInfo.environment["WALK_OUT"], !dir.isEmpty {
            let url = URL(fileURLWithPath: dir).appendingPathComponent(file + ".png")
            try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
            try? shot.pngRepresentation.write(to: url)
        }
        let a = XCTAttachment(screenshot: shot)
        a.name = file
        a.lifetime = .keepAlways
        add(a)
    }

    private func back() { tap("Back") }

    func testDemoWalk() {
        // A fresh install starts on sign-in. A simulator that kept the demo starts further in.
        if el("Try the demo library").waitForExistence(timeout: 25) {
            snap("sign-in")
            tap("Try the demo library")
            // A simulator fresh from boot may lose the first tap: the page then stands as it was.
            if !el("Alex", part: true).waitForExistence(timeout: 10) && el("Try the demo library").exists { tap("Try the demo library") }
        }
        if el("Alex", part: true).waitForExistence(timeout: 10) && !el("Continue Watching", part: true).exists {
            snap("profiles")
            tap("Alex")
        }
        wait("Continue Watching", timeout: 30)
        snap("home")

        tap("More info")
        // Home has a Resume button too, so only the title page's Back shows the page opened.
        let backButton = app.buttons.matching(NSPredicate(format: "label == %@ OR label BEGINSWITH %@", "Back", "Back,")).firstMatch
        XCTAssertTrue(backButton.waitForExistence(timeout: 20), "The title page did not open.\n\(app.debugDescription)")
        snap("title")
        back()

        tap("Films")
        wait("All films")
        snap("films")
        tap("Series")
        wait("All series")
        snap("series")

        tap("You")
        wait("Leave the demo")
        snap("you")
        tap("My List")
        wait("Saved")
        snap("my-list")
        // A phone opens My List from You, with a Back button. A tablet has it on the rail.
        if el("Back").exists { back() } else { tap("You") }

        tap("Settings")
        wait("Navigation & Cards")
        snap("settings")
        tap("Playback")
        wait("Preferred quality")
        snap("settings-playback")

        tap("Search")
        wait("Top picks for you")
        snap("search")
        let field = app.textFields.firstMatch
        if field.waitForExistence(timeout: 5) { field.tap() } else { tap("Titles, people, genres", part: true) }
        // Return is the keyboard's search key: it puts the keyboard away, so the results under it can be tapped.
        app.typeText("salt\n")
        wait("Not on your server")
        XCTAssertTrue(app.keyboards.firstMatch.waitForNonExistence(timeout: 5), "The search key left the keyboard up.")
        snap("search-salt")
        tap("Salt Flats", part: true)
        wait("Downloading 43%")
        snap("request")
    }
}
