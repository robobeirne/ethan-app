package app.aurora.silo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** An answer nobody waits for any more. */
class LateAnswerTest {
    /** Closing an answer reads what is left of it. On Android a read of the network on the main thread ends the app, so the thread that asked never does it. */
    @Test fun anAnswerThatComesAfterThePageWasLeftIsClosedElsewhere() {
        val closedOn = CompletableFuture<Thread>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val rest = object : ForwardingSource(Buffer().writeUtf8("{}")) { override fun close() { closedOn.complete(Thread.currentThread()); super.close() } }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(rest.buffer().asResponseBody()).build()
        }.build()
        // This thread plays the main thread: it does its work one piece at a time, when the test says so.
        val work = LinkedBlockingQueue<Runnable>()
        val job = CoroutineScope(Executor { work.add(it) }.asCoroutineDispatcher()).launch { http.newCall(Request.Builder().url("http://localhost/").build()).await() }
        work.take().run()
        val answer = work.poll(10, TimeUnit.SECONDS)
        assertNotNull("the answer came", answer)
        job.cancel()
        answer!!.run()
        assertNotEquals("closed on the thread that asked", Thread.currentThread(), closedOn.get(10, TimeUnit.SECONDS))
    }
}
