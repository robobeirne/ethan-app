import XCTest

/// The player on a simulator against tools/fake-silo/server.py, which CI starts on the Mac: sign in,
/// open the one series, play its first episode and act on the marks, then let Next Up carry on to the
/// second. CI runs it on an iPhone and on an iPad. The test then asks the fake server whether both
/// streams were closed again.
final class PlayerTests: FakeSiloCase {

    func testTwoEpisodesWithSkipsUndoAndNextUp() {
        start()
        signIn()
        snap("home")
        playFirstEpisode()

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

        closePlayer()
        wait("First Light", timeout: 20)
        snap("back-on-title")
        let s = waitSeen("both streams closed") { $0.startFiles == ["f1", "f2"] && $0.open.isEmpty }
        XCTAssertGreaterThan(s.count("progress"), 0, "progress reported while playing")
    }
}
