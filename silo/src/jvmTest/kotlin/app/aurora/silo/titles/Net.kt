package app.aurora.silo.titles

import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport

/** Answers from [say], and remembers each question. Null from [say]: no network. */
internal class Net(val say: (SiloRequest) -> Triple<Int, String, Map<String, String>>?) : SiloTransport {
    val asked = mutableListOf<SiloRequest>()
    override suspend fun send(request: SiloRequest): SiloResponse {
        asked += request
        val (c, b, h) = say(request) ?: throw java.io.IOException("no net for ${request.url}")
        return object : SiloResponse {
            override val code = c
            override fun header(name: String) = h[name]
            override fun string() = b
            override fun read(buffer: ByteArray) = -1
            override fun close() {}
        }
    }
}

internal class Shelf : ScoreShelf { var t: String? = null; override fun read() = t; override fun write(text: String?) { t = text } }
