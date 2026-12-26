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

    /// The button tapped last, until the page it leads to shows.
    private var tapped: (name: String, button: XCUIElement)?

    /// Waits for [e]. A simulator on a busy machine stalls for seconds at a time, and a tap made in a
    /// stall never reaches the app: the page stands as it was. When half the time is gone and the button
    /// is still there, it is tapped once more, and the log says so. A button that does nothing still fails.
    private func arrives(_ e: XCUIElement, timeout: TimeInterval) -> Bool {
        if e.waitForExistence(timeout: timeout / 2) { tapped = nil; return true }
        if let t = tapped, t.button.exists, t.button.isHittable {
            print("LOST TAP: the tap on \"\(t.name)\" was lost, tapping again")
            t.button.tap()
        }
        tapped = nil
        return e.waitForExistence(timeout: timeout / 2 + 5)
    }

    @discardableResult
    private func wait(_ label: String, part: Bool = true, timeout: TimeInterval = 20) -> XCUIElement {
        let e = el(label, part: part)
        if !arrives(e, timeout: timeout) {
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
        tapped = (label, e)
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
        }
        if arrives(el("Alex", part: true), timeout: 20) && !el("Continue watching", part: true).exists {
            snap("profiles")
            tap("Alex")
        }
        wait("Continue watching", timeout: 30)
        snap("home")

        tap("More info")
        // Home has a Resume button too, so only the title page's Back shows the page opened.
        let backButton = app.buttons.matching(NSPredicate(format: "label == %@ OR label BEGINSWITH %@", "Back", "Back,")).firstMatch
        XCTAssertTrue(arrives(backButton, timeout: 20), "The title page did not open.\n\(app.debugDescription)")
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
        wait("Titles")
        snap("my-list")
        // A phone opens My List from You, with a Back button. A tablet has it on the rail.
        if el("Back").exists { back() } else { tap("You") }

        tap("Settings")
        wait("Autoplay")
        snap("settings")
        tap("Playback")
        wait("Preferred quality")
        snap("settings-playback")

        tap("Search")
        wait("Top picks for you")
        snap("search")
        let field = app.textFields.firstMatch
        if field.waitForExistence(timeout: 5) { field.tap() } else { tap("Titles, people, genres", part: true) }
        // Typing before the field has the keyboard fails the test, and a busy simulator may lose the tap.
        let focused = app.descendants(matching: .any).matching(NSPredicate(format: "hasKeyboardFocus == true")).firstMatch
        for _ in 1...3 where !focused.waitForExistence(timeout: 4) {
            print("LOST TAP: the search field has no keyboard yet, tapping again")
            if field.exists { field.tap() }
        }
        // Return is the keyboard's search key: it puts the keyboard away, so the results under it can be tapped.
        app.typeText("salt\n")
        wait("Not on your server")
        XCTAssertTrue(app.keyboards.firstMatch.waitForNonExistence(timeout: 5), "The search key left the keyboard up.")
        snap("search-salt")
        tap("Salt Flats", part: true)
        // The card under the sheet says how far it is as well. Only the sheet has the way to take it back.
        wait("On its way to your server, 43%")
        wait("Cancel request")
        snap("request")
    }
}
