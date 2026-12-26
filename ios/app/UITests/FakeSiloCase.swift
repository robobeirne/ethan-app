import XCTest

/// The base of the simulator tests that run against tools/fake-silo/server.py, which CI starts on the
/// Mac. Each test resets the server to its scenario and starts the app with --fresh, so it begins at
/// sign-in with nothing kept. Screenshots go to WALK_OUT/<name>, as in the demo walk.
class FakeSiloCase: XCTestCase {
    var app: XCUIApplication!
    private var step = 0
    let server = ProcessInfo.processInfo.environment["FAKE_SILO"].flatMap { $0.isEmpty ? nil : $0 } ?? "localhost:8099"

    override func setUp() {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
        app = XCUIApplication()
    }

    /// Resets the fake server to [scenario], then starts the app afresh.
    func start(_ scenario: String = "basic", with arguments: [String] = []) {
        _ = call("POST", "/api/v2/fake/reset", body: ["scenario": scenario])
        app.launchArguments = ["--fresh"] + arguments
        app.launch()
    }

    /// Ends the app and starts it again with everything it kept.
    func startAgain(with arguments: [String] = []) {
        app.terminate()
        app.launchArguments = arguments
        app.launch()
    }

    /// Takes the server out of reach, or brings it back. The simulator has no switch for its network.
    func away(_ on: Bool) { _ = call("POST", "/api/v2/fake/away", body: ["on": on]) }

    // ---------- finding and tapping ----------

    func el(_ label: String, exact: Bool = false) -> XCUIElement {
        let p = exact ? NSPredicate(format: "label == %@", label) : NSPredicate(format: "label CONTAINS %@", label)
        return app.descendants(matching: .any).matching(p).firstMatch
    }

    /// The button tapped last, until the page it leads to shows.
    private var tapped: (name: String, button: XCUIElement)?

    /// Waits for [e]. A simulator on a busy machine stalls for seconds at a time, and a tap made in a
    /// stall never reaches the app: the page stands as it was. When half the time is gone and the button
    /// is still there, it is tapped once more, and the log says so. A button that does nothing still fails.
    func arrives(_ e: XCUIElement, timeout: TimeInterval) -> Bool {
        if e.waitForExistence(timeout: timeout / 2) { tapped = nil; return true }
        if let t = tapped, t.button.exists, t.button.isHittable {
            print("LOST TAP: the tap on \"\(t.name)\" was lost, tapping again")
            t.button.tap()
        }
        tapped = nil
        return e.waitForExistence(timeout: timeout / 2 + 5)
    }

    @discardableResult
    func wait(_ label: String, exact: Bool = false, timeout: TimeInterval = 20) -> XCUIElement {
        let e = el(label, exact: exact)
        if !arrives(e, timeout: timeout) {
            snap("failed")
            XCTFail("\"\(label)\" did not show within \(Int(timeout)) s. What was on screen:\n\(app.debugDescription)")
        }
        return e
    }

    func shows(_ label: String) -> Bool { el(label).exists }

    /// A button whose label holds [label] when there is one, else any element that does.
    func tap(_ label: String, exact: Bool = false, timeout: TimeInterval = 20) {
        _ = wait(label, exact: exact, timeout: timeout)
        let p = exact ? NSPredicate(format: "label == %@", label) : NSPredicate(format: "label CONTAINS %@", label)
        let b = app.buttons.matching(p).firstMatch
        let e = b.exists ? b : el(label, exact: exact)
        var swipes = 0
        while !e.isHittable && swipes < 4 { app.swipeUp(); swipes += 1 }
        e.tap()
        tapped = (label, e)
    }

    /// Taps a button laid over the player as soon as it shows, after a screenshot named [snapAs] if given.
    /// Such a button lives only while its marked range plays, so no hit test and no scrolling: both
    /// are slow on a busy simulator, and the range can end while they run.
    func tapPlayer(_ label: String, timeout: TimeInterval = 20, snapAs: String? = nil) {
        let b = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", label)).firstMatch
        guard b.waitForExistence(timeout: timeout), let f = try? b.snapshot().frame else {
            snap("failed")
            XCTFail("\"\(label)\" did not show within \(Int(timeout)) s. What was on screen:\n\(app.debugDescription)")
            return
        }
        if let name = snapAs { snap(name) }
        app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: f.midX, dy: f.midY)).tap()
    }

    /// Types into the field labelled [label]: Compose names a text field after its label.
    /// Either kind of field may carry it: Compose does not always report a hidden-text field as secure.
    func type(_ text: String, into label: String, secure: Bool = false) {
        let p = NSPredicate(format: "label CONTAINS %@ OR placeholderValue CONTAINS %@", label, label)
        let first = (secure ? app.secureTextFields : app.textFields).matching(p).firstMatch
        let other = (secure ? app.textFields : app.secureTextFields).matching(p).firstMatch
        let field = first.waitForExistence(timeout: 5) ? first : other.exists ? other : el(label, exact: true)
        field.tap()
        // Typing before the field has the keyboard fails the test, and a busy simulator may lose the tap.
        // This very field: after a lost tap the one before still has the keyboard, and would take the words.
        let mine = NSCompoundPredicate(andPredicateWithSubpredicates: [NSPredicate(format: "hasKeyboardFocus == true"), p])
        let focused = app.descendants(matching: .any).matching(mine).firstMatch
        for _ in 1...3 where !focused.waitForExistence(timeout: 4) {
            print("LOST TAP: the field \"\(label)\" has no keyboard yet, tapping again")
            field.tap()
        }
        app.typeText(text)
    }

    /// Signs in; with [home] set, waits for Home.
    func signIn(address: String? = nil, home: Bool = true) {
        wait("Try the demo library", timeout: 30)
        type(address ?? server, into: "Server address")
        type("tester", into: "Username")
        // Return on the password field signs in, as Go does on the keyboard; else the button does.
        type("pw\n", into: "Password", secure: true)
        if home {
            if !el("More info").waitForExistence(timeout: 8) && el("Sign in").exists { tap("Sign in") }
            wait("More info", timeout: 30)
        } else {
            sleep(2)
            if el("Sign in", exact: true).exists && el("Try the demo library").exists && !anyMessage() { tap("Sign in", exact: true) }
        }
    }

    private func anyMessage() -> Bool { shows("match") || shows("reach") || shows("PIN") || shows("Grown-up") }

    func playFirstEpisode(_ label: String = "Play S1:E1") {
        tap("More info")
        wait(label)
        snap("title")
        tap(label)
    }

    /// Pauses the film with Apple's own button, shown by a tap on the picture.
    func pausePlayer() {
        XCTAssertTrue(paused(tries: 4), "the film is paused:\n\(app.debugDescription)")
    }

    /// True once Apple's button says Play: the film stands still, and the controls stay up.
    private func paused(tries: Int) -> Bool {
        let pause = app.buttons["Pause"].firstMatch
        let play = app.buttons["Play"].firstMatch
        for _ in 1...tries where !play.exists {
            if !pause.exists { app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.4)).tap() }
            guard pause.waitForExistence(timeout: 3), let f = try? pause.snapshot().frame else { continue }
            app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: f.midX, dy: f.midY)).tap()
            _ = play.waitForExistence(timeout: 2)
        }
        return play.exists
    }

    /// Closes the player with Apple's own button, shown by a tap on the picture.
    /// The film is paused first. It lasts a minute, and at its end the app closes the player itself: on a
    /// slow machine the tap meant for Close then came down on Back, on the page behind.
    func closePlayer() {
        if !paused(tries: 2) { print("STILL PLAYING: the film was not paused before the player closes") }
        let done = app.buttons.matching(NSPredicate(format: "label IN %@", ["Close", "Done", "Dismiss"])).firstMatch
        let video = app.otherElements["Video"]
        for _ in 1...3 {
            // A tap shows Apple's controls when hidden and hides them when shown.
            if !done.exists { app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.4)).tap() }
            // The controls hide by themselves about 3 s after a tap while the film plays: read where the
            // button is in one snapshot and tap there, so a button that just went cannot fail the test.
            guard done.waitForExistence(timeout: 3), let f = try? done.snapshot().frame else { continue }
            app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: f.midX, dy: f.midY)).tap()
            for _ in 0..<10 where video.exists { usleep(300_000) }
            if !video.exists { return }
        }
        app.swipeDown(velocity: .fast)
    }

    func snap(_ name: String) {
        step += 1
        let shot = XCUIScreen.main.screenshot()
        let file = String(format: "%02d-%@", step, name)
        let folder = String(describing: Swift.type(of: self)) + "-" + (self.name.split(separator: " ").last.map { String($0).trimmingCharacters(in: CharacterSet(charactersIn: "]")) } ?? "test")
        if let dir = ProcessInfo.processInfo.environment["WALK_OUT"], !dir.isEmpty {
            let d = URL(fileURLWithPath: dir).appendingPathComponent(folder)
            try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
            try? shot.pngRepresentation.write(to: d.appendingPathComponent(file + ".png"))
        }
        let a = XCTAttachment(screenshot: shot)
        a.name = file
        a.lifetime = .keepAlways
        add(a)
    }

    // ---------- the fake server ----------

    /// What the fake server saw: GET /api/v2/fake/state.
    struct Seen {
        let o: [String: Any]
        var starts: [[String: Any]] { o["starts"] as? [[String: Any]] ?? [] }
        var startFiles: [String] { starts.compactMap { $0["file"] as? String } }
        var stopped: [String] { (o["stops"] as? [[String: Any]] ?? []).compactMap { $0["session"] as? String } }
        var stopPositions: [Double] { (o["stops"] as? [[String: Any]] ?? []).compactMap { $0["position"] as? Double } }
        var open: [String] { starts.compactMap { $0["session"] as? String }.filter { !stopped.contains($0) } }
        var positions: [[String: Any]] { o["positions"] as? [[String: Any]] ?? [] }
        func count(_ key: String) -> Int { o[key] as? Int ?? 0 }
        var completed: Set<String> { Set(o["completed"] as? [String] ?? []) }
        var removed: [String] { o["removed"] as? [String] ?? [] }
        var transfers: [[String: Any]] { o["transfers"] as? [[String: Any]] ?? [] }
        var synced: [[String: Any]] { o["synced"] as? [[String: Any]] ?? [] }
        var pins: [String] { o["pins"] as? [String] ?? [] }
    }

    func seen() -> Seen {
        let data = call("GET", "/api/v2/fake/state") ?? Data()
        return Seen(o: (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:])
    }

    @discardableResult
    func waitSeen(_ what: String, timeout: TimeInterval = 15, _ ok: (Seen) -> Bool) -> Seen {
        let until = Date().addingTimeInterval(timeout)
        var s = seen()
        while !ok(s) && Date() < until { Thread.sleep(forTimeInterval: 0.5); s = seen() }
        XCTAssertTrue(ok(s), "\(what). The server saw: \(s.o)")
        return s
    }

    @discardableResult
    func call(_ method: String, _ path: String, body: [String: Any]? = nil) -> Data? {
        var req = URLRequest(url: URL(string: "http://" + server + path)!)
        req.httpMethod = method
        req.timeoutInterval = 5
        if let b = body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try? JSONSerialization.data(withJSONObject: b)
        }
        var out: Data?
        let done = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: req) { data, _, _ in out = data; done.signal() }.resume()
        _ = done.wait(timeout: .now() + 6)
        return out
    }
}
