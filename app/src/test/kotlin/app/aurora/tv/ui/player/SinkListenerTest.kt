@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.tv.ui.player

import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class SinkListenerTest {
    // 0.45.2 dropped every call with a body of its own, the news of what the set takes among them.
    @Test fun everyCallOfTheSoundOutputReachesThePlayer() {
        val reached = mutableListOf<String>()
        val inner = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink.Listener::class.java)) { _, m, _ -> reached += m.name; null } as AudioSink.Listener
        var opened = 0
        var closed = 0
        val relay = relayingListener(inner, { opened++ }, { closed++ })
        val all = AudioSink.Listener::class.java.methods.filter { !it.isSynthetic }
        for (m in all) {
            val args = m.parameterTypes.map { t ->
                when (t) {
                    java.lang.Long.TYPE -> 0L
                    java.lang.Integer.TYPE -> 0
                    java.lang.Boolean.TYPE -> false
                    Exception::class.java -> IllegalStateException("x")
                    AudioSink.AudioTrackConfig::class.java -> AudioSink.AudioTrackConfig(2, 48_000, 12, false, false, 1024)
                    else -> error("a new kind of argument in ${m.name}: $t")
                }
            }
            m.invoke(relay, *args.toTypedArray())
        }
        assertEquals(all.map { it.name }.sorted(), reached.sorted())
        assertEquals(1, opened); assertEquals(1, closed)
    }
}
