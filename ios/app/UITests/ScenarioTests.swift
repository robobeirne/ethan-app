import XCTest

/// The iPhone app against each scenario of tools/fake-silo/server.py: what a real server does on a
/// bad day as well as a good one. Each test starts afresh at sign-in and checks what the server saw
/// as well as what the screen shows. The Android phone runs the same scenarios.
final class ScenarioTests: FakeSiloCase {

    /// An episode left at 30 s: the page offers Resume and the player starts there, less the 5 s rewind.
    func testResumeStartsWhereTheEpisodeWasLeft() {
        start("resume"); signIn()
        playFirstEpisode("Resume S1:E1")
        // 25 s is inside the intro (18 to 38 s), past the recap.
        wait("Skip Intro", timeout: 30)
        XCTAssertFalse(shows("Recap skipped"), "no recap pill when playback starts past the recap")
        snap("resumed")
        closePlayer()
        wait("First Light", timeout: 20)
        let s = waitSeen("the stream closed") { $0.open.isEmpty }
        XCTAssertTrue(s.stopPositions.allSatisfy { $0 >= 18 }, "the stream stopped past 18 s: \(s.stopPositions)")
    }

    /// A film in two versions: the one picked under More plays, and Play without saving keeps the pick and leaves no trace.
    func testPickedVersionAndIncognitoReachTheServer() {
        start("film"); signIn()
        tap("More info")
        wait("Night Signal")
        tap("More", exact: true)
        tap("Version")
        wait("720p")
        snap("versions")
        tap("720p")
        tap("Play", exact: true)
        waitSeen("the 720p file started", timeout: 30) { $0.startFiles == ["fm1a"] }
        sleep(3)
        closePlayer()
        wait("Night Signal", timeout: 20)
        waitSeen("the stream closed") { $0.open.isEmpty }

        tap("More", exact: true)
        tap("Play without saving to history")
        let s = waitSeen("a second start, of the picked file", timeout: 30) { $0.starts.count == 2 }
        XCTAssertEqual(s.startFiles.last, "fm1a", "the picked version again")
        XCTAssertEqual(s.starts.last?["progress_persistence"] as? String, "client", "Silo keeps no place for an incognito stream")
        sleep(3)
        closePlayer()
        wait("Night Signal", timeout: 20)
        waitSeen("both streams closed") { $0.open.isEmpty }
    }

    /// A stream that stops sending data: the app opens a fresh one where it was, without a question.
    func testStalledStreamOpensAgainByItself() {
        start("stall"); signIn(); playFirstEpisode()
        let s = waitSeen("a second stream opened and the stuck one closed", timeout: 90) { s in
            s.starts.count == 2 && s.stopped.contains(s.starts[0]["session"] as? String ?? "")
        }
        let at = s.starts[1]["start_position"] as? Double ?? 0
        XCTAssertGreaterThanOrEqual(at, 10, "the second stream starts where the first stuck, not at 0")
        wait("Skip Intro", timeout: 45)
        XCTAssertFalse(app.alerts.firstMatch.exists, "nobody was asked")
        snap("recovered-by-itself")
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("every stream closed") { $0.open.isEmpty }
    }

    /// The fresh stream stops as well: now the prompt comes, and Try again opens a third where it was.
    func testStreamStalledTwiceOffersTryAgain() {
        start("stall-twice"); signIn(); playFirstEpisode()
        wait("The stream stopped loading", timeout: 150)
        snap("stalled")
        app.alerts.buttons["Try again"].tap()
        wait("Skip Intro", timeout: 45)
        snap("recovered")
        let s = waitSeen("a third stream opened and the stuck ones closed") { s in
            s.starts.count == 3 && s.starts.prefix(2).allSatisfy { s.stopped.contains($0["session"] as? String ?? "") }
        }
        let at = s.starts[2]["start_position"] as? Double ?? 0
        XCTAssertGreaterThanOrEqual(at, 10, "the third stream starts where the others stuck, not at 0")
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("every stream closed") { $0.open.isEmpty }
    }

    /// The account has used its streams: Silo's own words show, and nothing is left open.
    func testStreamLimitShowsSilosMessage() {
        start("limit"); signIn(); playFirstEpisode()
        wait("as many videos at once", timeout: 30)
        snap("limit")
        app.alerts.buttons["Close"].tap()
        wait("Play S1:E1", timeout: 20)
        let s = seen()
        XCTAssertTrue(s.count("refused_starts") >= 1 && s.starts.isEmpty, "the start was refused: \(s.o)")
    }

    /// Home's first call meets an expired token: the app refreshes it and Home shows.
    func testExpiredTokenIsRefreshed() {
        start("expired"); signIn()
        snap("home")
        let s = seen()
        XCTAssertGreaterThanOrEqual(s.count("refreshes"), 1, "the app refreshed its token")
        XCTAssertEqual(s.count("logins"), 1, "one sign-in only")
    }

    /// Every label on screen, read in one go. Apple's controls hide about 3 s after a tap while the
    /// film plays, so a slow query can miss them.
    private func labelsNow() -> [String] {
        guard let root = try? app.snapshot() else { return ["no snapshot"] }
        var out: [String] = []
        func walk(_ n: XCUIElementSnapshot) {
            if !n.label.isEmpty || !n.identifier.isEmpty { out.append("\(n.elementType.rawValue) \(n.label) [\(n.identifier)]") }
            n.children.forEach(walk)
        }
        walk(root)
        return out
    }

    /// A file with two sound tracks and two subtitle tracks: Apple's track menu lists both languages,
    /// and picking French keeps the stream playing. The Android phone runs the same check.
    func testSoundAndSubtitleTracksAreOffered() {
        start("tracks"); signIn(); playFirstEpisode()
        wait("Recap skipped", timeout: 45)
        // Apple's controls hold the sound and subtitle choices in More Controls (iOS 26), or in a button
        // of their own on older versions. On a miss, the failure lists every label the player showed.
        let words = ["subtitle", "audio", "language", "caption", "media", "track"]
        let byWord = NSPredicate(format: words.map { _ in "label CONTAINS[c] %@ OR identifier CONTAINS[c] %@" }.joined(separator: " OR "), argumentArray: words.flatMap { [$0, $0] })
        let more = NSPredicate(format: "identifier == 'Overflow Menu' OR label == 'More Controls'")
        let menu = app.buttons.matching(NSCompoundPredicate(orPredicateWithSubpredicates: [byWord, more])).firstMatch
        var shown: [String] = []
        for attempt in 1...3 where !menu.exists {
            // A tap shows the controls when hidden and hides them when shown, so look before each tap.
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.4)).tap()
            // Paused, the controls stay up.
            let pause = app.buttons["Pause"]
            if pause.waitForExistence(timeout: 2) { pause.tap() }
            _ = menu.waitForExistence(timeout: 2)
            shown.append("after tap \(attempt): " + labelsNow().joined(separator: "; "))
        }
        guard menu.exists else {
            XCTFail("no track menu in the player:\n" + shown.joined(separator: "\n"))
            return
        }
        snap("controls")
        menu.tap()
        let french = el("French")
        if !french.waitForExistence(timeout: 5) {
            // Newer versions open a menu of Audio and Subtitles first.
            for w in ["Audio", "Languages", "Subtitles"] where !french.exists {
                let item = el(w)
                if item.exists { item.tap(); _ = french.waitForExistence(timeout: 3) }
            }
        }
        guard french.exists else {
            XCTFail("the track menu shows no French: " + labelsNow().joined(separator: "; "))
            return
        }
        XCTAssertTrue(el("English").exists, "the track menu lists English too: " + labelsNow().joined(separator: "; "))
        snap("track-menu")
        french.tap()
        sleep(3)
        snap("french-picked")
        XCTAssertTrue(seen().open.count == 1, "the stream keeps going after a track change: \(seen().o)")
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("the stream closed") { $0.open.isEmpty }
    }

    /// A wrong password says so, and keeps the sign-in screen.
    func testWrongPasswordSaysSo() {
        start("badlogin"); signIn(home: false)
        wait("That username and password don’t match.", timeout: 20)
        snap("refused")
    }

    /// No server at the address: the app says it can't reach it.
    func testUnreachableServerSaysSo() {
        start(); signIn(address: "localhost:9", home: false)
        wait("reach your server", timeout: 30)
        snap("unreachable")
    }

    /// Two profiles, one behind a PIN: a wrong PIN is refused, the right one opens Home.
    func testPinProfileRefusesWrongPinThenOpens() {
        start("pin"); signIn(home: false)
        wait("Little one", timeout: 30)
        snap("profiles")
        tap("Grown-up")
        wait("PIN for Grown-up")
        pad("0000")
        tap("Open", exact: true)
        wait("Wrong PIN")
        snap("wrong-pin")
        pad("1234")
        tap("Open", exact: true)
        wait("More info", timeout: 30)
        XCTAssertEqual(seen().pins, ["0000", "1234"])
    }

    /// A PIN goes in on the app's own pad, a key for each digit.
    private func pad(_ pin: String) { for d in pin { tap(String(d), exact: true) } }

    /// Home's first call fails and every call is slow: the app offers Try again, and Home comes.
    func testFlakyServerRecovers() {
        start("flaky"); signIn(home: false)
        let until = Date().addingTimeInterval(40)
        while Date() < until && !shows("More info") {
            if el("Try again", exact: true).exists {
                snap("problem")
                // The button leaves by itself once a tap has worked, also while the picture was taken.
                if el("Try again", exact: true).exists { tap("Try again", exact: true) }
            }
            sleep(1)
        }
        wait("More info", timeout: 5)
        snap("home")
    }

    func testHlsStreamPlays() { playsThrough("hls") }

    func testHevcFilePlays() { playsThrough("hevc") }

    private func playsThrough(_ scenario: String) {
        start(scenario); signIn(); playFirstEpisode()
        wait("Recap skipped", timeout: 45)
        wait("Skip Intro", timeout: 30)
        snap("playing")
        XCTAssertFalse(shows("This video stopped"), "no player error")
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("the stream closed") { $0.open.isEmpty }
    }

    /// Turning the phone on the title page and in the player: the page stays, the stream carries on.
    func testRotationKeepsPageAndStream() {
        start(); signIn()
        tap("More info")
        wait("Play S1:E1")
        XCUIDevice.shared.orientation = .landscapeLeft
        wait("Play S1:E1", timeout: 10)
        snap("title-landscape")
        XCUIDevice.shared.orientation = .portrait
        tap("Play S1:E1")
        wait("Recap skipped", timeout: 45)
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(2)
        snap("player-landscape")
        XCUIDevice.shared.orientation = .landscapeRight
        wait("Skip Intro", timeout: 30)
        XCTAssertEqual(seen().starts.count, 1, "one stream, never reopened by a turn")
        XCUIDevice.shared.orientation = .portrait
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("the stream closed") { $0.open.isEmpty }
    }

    /// Leaving a paused episode gives the stream back to Silo at once; coming back opens a fresh stream
    /// at the same second, still paused. One that plays goes on in the corner of the screen instead. Ended mid-episode while out of sight, the app leaves
    /// nothing open and starts again signed in.
    func testLeavingAndComingBackMidEpisode() {
        start(); signIn(); playFirstEpisode()
        wait("Recap skipped", timeout: 45)
        pausePlayer()
        XCUIDevice.shared.press(.home)
        let left = waitSeen("the stream closed when the app left the screen") { $0.starts.count == 1 && $0.open.isEmpty }
        let at = left.stopPositions.last ?? -1
        XCTAssertGreaterThanOrEqual(at, 15, "the stream stopped past the recap")
        app.activate()
        let back = waitSeen("a fresh stream at the second the viewer left", timeout: 30) { $0.starts.count == 2 }
        let from = back.starts.last?["start_position"] as? Double ?? -1
        XCTAssertGreaterThanOrEqual(from, at - 1, "the second stream starts where the first stopped")
        sleep(3)
        snap("back-in-player")
        let session = back.starts.last?["session"] as? String ?? ""
        let moved = seen().positions.filter { $0["session"] as? String == session }.compactMap { $0["position"] as? Double }.filter { $0 > from + 2 }
        XCTAssertTrue(moved.isEmpty, "paused on return: no progress past the place, saw \(moved)")
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("the stream closed") { $0.open.isEmpty }

        // Out of sight mid-episode, then ended, as iOS does to make room: nothing stays open.
        tap("Play S1:E1")
        wait("Recap skipped", timeout: 45)
        pausePlayer()
        XCUIDevice.shared.press(.home)
        waitSeen("the third stream closed when the app left the screen") { $0.starts.count == 3 && $0.open.isEmpty }
        app.terminate()
        app.launchArguments = []
        app.launch()
        wait("More info", timeout: 30)
        XCTAssertFalse(shows("Try the demo library"), "still signed in after a restart")
        let after = seen()
        XCTAssertTrue(after.starts.count == 3 && after.open.isEmpty, "no stream opened by the restart: \(after.o)")
        snap("signed-in-after-restart")
    }
}
