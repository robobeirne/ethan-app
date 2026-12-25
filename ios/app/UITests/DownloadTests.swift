import XCTest

/// Downloads against tools/fake-silo/server.py: iOS's own background session brings the files over in
/// pieces, the player plays them with the server out of reach, and each fault of a server ends the way
/// it should. The Android phone runs the same scenarios.
final class DownloadTests: FakeSiloCase {
    /// The clip is small: cut this way it still comes over in three pieces, as a film does.
    private let pieces = ["--small-pieces"]

    /// An episode comes over in pieces, then plays with no connection, with the subtitles kept beside it. Its place goes up once the server is back.
    func testAnEpisodePlaysWithNoConnection() {
        start("dl", with: pieces); signIn(); tap("More info")
        tap("Download S1:E1")
        let s = waitSeen("the server heard it arrived", timeout: 60) { $0.completed == ["dl-e1"] }
        XCTAssertEqual(Set(s.transfers.compactMap { $0["from"] as? Int }), [0, 150_000, 300_000], "three pieces")
        wait("S1:E1: Downloaded")
        snap("downloaded")
        away(true)
        startAgain(with: ["--no-network"])
        wait("You are offline", timeout: 45)
        snap("offline-start")
        tap("Open Test Pattern")
        tap("Play S1:E1")
        wait("Recap skipped", timeout: 30)
        snap("playing-offline")
        pickSubtitles("English")
        wait("A line from the kept subtitle file")
        snap("subtitles")
        sleep(2)
        closePlayer()
        wait("S1:E1", timeout: 20)
        away(false)
        startAgain()
        let end = waitSeen("the place went up once the server was back", timeout: 60) { s in s.synced.contains { $0["item"] as? String == "e1" } }
        XCTAssertTrue(end.starts.isEmpty, "no stream was opened: \(end.starts)")
    }

    /// The whole season with the app out of sight, then the next episode follows the first from the device.
    func testASeasonArrivesWithTheAppOutOfSight() {
        start("dl", with: pieces); signIn(); tap("More info")
        tap("Options for Season 1"); tap("Download the season"); tap("Original file")
        wait("Downloading")
        XCUIDevice.shared.press(.home)
        waitSeen("both episodes arrived", timeout: 120) { $0.completed == ["dl-e1", "dl-e2"] }
        app.activate()
        wait("S1:E2: Downloaded")
        snap("season")
    }

    /// The app ends while its files are on their way: iOS goes on, and the next start finds what landed.
    func testTheAppEndsAndTheFilesStillCome() {
        start("dl", with: pieces); signIn(); tap("More info")
        tap("Options for Season 1"); tap("Download the season"); tap("Original file")
        waitSeen("a piece is on its way", timeout: 30) { !$0.transfers.isEmpty }
        app.terminate()
        sleep(12)
        startAgain(with: pieces)
        let s = waitSeen("both episodes arrived", timeout: 120) { $0.completed == ["dl-e1", "dl-e2"] }
        snap("after-restart")
        XCTAssertLessThanOrEqual(s.transfers.count, 12, "hardly anything came twice: \(s.transfers)")
    }

    /// The link drops in the middle and the sign-in runs out: the file still comes over whole.
    func testACutTransferGoesOn() {
        start("dl-cut", with: pieces); signIn(); tap("More info")
        tap("Download S1:E1")
        let s = waitSeen("it arrived in the end", timeout: 120) { $0.completed == ["dl-e1"] }
        XCTAssertGreaterThanOrEqual(s.count("refreshes"), 1, "the sign-in was renewed")
        wait("S1:E1: Downloaded")
    }

    /// The server cleaned its file up: the app asks for it again and fetches it.
    func testACleanedUpFileIsAskedForAgain() {
        start("dl-gone", with: pieces); signIn(); tap("More info")
        tap("Download S1:E1")
        let s = waitSeen("it arrived in the end", timeout: 120) { $0.completed == ["dl-e1"] }
        XCTAssertEqual(s.count("prepared_again"), 1, "asked for again once")
    }

    /// A file larger than the device: it says so, and nothing comes over.
    func testAFileTooLargeSaysSo() {
        start("dl-huge"); signIn(); tap("More info")
        tap("Download S1:E1")
        wait("Not enough free space", timeout: 45)
        snap("no-space")
        XCTAssertTrue(seen().transfers.isEmpty, "no byte was sent")
    }

    /// The administrator takes a download back: it leaves the device when the app opens next, and the server hears so.
    func testADownloadTakenBackLeavesTheDevice() {
        start("dl-back"); signIn(); tap("More info")
        tap("Download S1:E1")
        waitSeen("it arrived", timeout: 60) { $0.completed == ["dl-e1"] }
        startAgain()
        waitSeen("the entry was confirmed gone", timeout: 45) { $0.removed == ["dl-e1"] }
        tap("More info")
        wait("Download S1:E1")
    }

    /// A film in a smaller copy: the size is asked, the server makes the file, it comes over and plays from the device.
    func testASmallerCopyIsMadeAndPlays() {
        start("dl-film", with: pieces); signIn(); tap("More info")
        wait("Night Signal")
        tap("Download", exact: true)
        wait("Original file")
        snap("quality")
        tap("5 Mbps")
        waitSeen("the copy arrived", timeout: 120) { $0.completed == ["dl-m1"] }
        wait("Downloaded", exact: true)
        tap("Play", exact: true)
        sleep(5)
        snap("playing")
        XCTAssertFalse(shows("Can't play this"), "no player error")
        closePlayer()
        wait("Night Signal", timeout: 20)
        XCTAssertTrue(seen().starts.isEmpty, "the device's own copy plays, with no stream")
    }

    /// Opens Options, then the list of kept subtitles, and picks one. The button leaves four seconds after the
    /// last touch, also between a look and the tap: a tap on the picture brings it back, as a viewer does.
    private func pickSubtitles(_ name: String) {
        let button = app.buttons["Options"].firstMatch
        let list = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Subtitles'")).firstMatch
        let line = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", name)).firstMatch
        for _ in 0..<6 where !line.exists {
            if button.exists, let f = try? button.snapshot().frame {
                app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: f.midX, dy: f.midY)).tap()
                if list.waitForExistence(timeout: 3) { list.tap() }
                _ = line.waitForExistence(timeout: 3)
            } else {
                app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.4)).tap()
                _ = button.waitForExistence(timeout: 2)
            }
        }
        XCTAssertTrue(line.waitForExistence(timeout: 10), "the list of subtitles shows \(name):\n\(app.debugDescription)")
        line.tap()
    }
}
