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
        tap("Version: 1080p")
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

    /// A stream that stops sending data: the prompt comes, Try again opens a fresh stream where it was.
    func testStalledStreamOffersTryAgain() {
        start("stall"); signIn(); playFirstEpisode()
        wait("The stream stopped loading", timeout: 75)
        snap("stalled")
        app.alerts.buttons["Try again"].tap()
        wait("Skip Intro", timeout: 45)
        snap("recovered")
        let s = waitSeen("a second stream opened and the stuck one closed") { s in
            s.starts.count == 2 && s.stopped.contains(s.starts[0]["session"] as? String ?? "")
        }
        let at = s.starts[1]["start_position"] as? Double ?? 0
        XCTAssertGreaterThanOrEqual(at, 10, "the second stream starts where the first stuck, not at 0")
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

    /// A wrong password says so, and keeps the sign-in screen.
    func testWrongPasswordSaysSo() {
        start("badlogin"); signIn(home: false)
        wait("That username and password don't match.", timeout: 20)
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
        type("0000", into: "PIN", secure: false)
        tap("Open", exact: true)
        wait("That PIN is not right.")
        snap("wrong-pin")
        type("1234", into: "PIN", secure: false)
        tap("Open", exact: true)
        wait("More info", timeout: 30)
        XCTAssertEqual(seen().pins, ["0000", "1234"])
    }

    /// Home's first call fails and every call is slow: the app offers Try again, and Home comes.
    func testFlakyServerRecovers() {
        start("flaky"); signIn(home: false)
        let until = Date().addingTimeInterval(40)
        while Date() < until && !shows("More info") {
            if el("Try again", exact: true).exists { snap("problem"); tap("Try again", exact: true) }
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

    /// Leaving mid-episode pauses it and tells Silo; coming back finds the player. After the app is
    /// ended and opened again, it starts signed in.
    func testLeavingAndComingBackMidEpisode() {
        start(); signIn(); playFirstEpisode()
        wait("Recap skipped", timeout: 45)
        XCUIDevice.shared.press(.home)
        waitSeen("a paused report when the app left the screen") { s in s.positions.contains { $0["paused"] as? Bool == true } }
        app.activate()
        sleep(2)
        snap("back-in-player")
        closePlayer()
        wait("First Light", timeout: 20)
        waitSeen("the stream closed") { $0.open.isEmpty }

        app.terminate()
        app.launchArguments = []
        app.launch()
        wait("More info", timeout: 30)
        XCTAssertFalse(shows("Try the demo library"), "still signed in after a restart")
        snap("signed-in-after-restart")
    }
}
