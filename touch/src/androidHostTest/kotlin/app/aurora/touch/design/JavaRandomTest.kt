package app.aurora.touch.design

import kotlin.test.Test
import kotlin.test.assertEquals

/** The demo art must match the TV's, so the shared generator must match java.util.Random. */
class JavaRandomTest {
    @Test fun sameSequenceAsTheJvm() {
        for (seed in listOf(0L, 17L, 7919L * 5 + 17, -42L, 123456789L)) {
            val ours = JavaRandom(seed); val jvm = java.util.Random(seed)
            repeat(500) {
                assertEquals(jvm.nextFloat(), ours.nextFloat())
                assertEquals(jvm.nextInt(180), ours.nextInt(180))
                assertEquals(jvm.nextInt(64), ours.nextInt(64))
                assertEquals(jvm.nextBoolean(), ours.nextBoolean())
            }
        }
    }

    @Test fun titleHashMatchesTheJvm() {
        for (t in listOf("", "The Last Lighthouse", "Saga: Part Two", "Ünïcode")) assertEquals(t.hashCode(), DemoScenes.javaHash(t))
    }
}
