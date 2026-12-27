package app.aurora.phone

import app.aurora.touch.Memo
import app.aurora.touch.clearTheTable
import app.aurora.touch.library.Books
import org.robolectric.TestLifecycleApplication
import java.lang.reflect.Method

/**
 * The app as the tests start it: Robolectric takes the class named like the app's own with Test before it.
 * All classes share one process on CI, so what one test leaves on the table would lie there for the next.
 * After every test the table is cleared, as it is when another person signs in.
 */
class TestPhoneApp : PhoneApp(), TestLifecycleApplication {
    /** Pictures are decoded on the main thread here. On a thread of its own Robolectric's native code ends the whole test process now and then. */
    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader =
        super.newImageLoader(context).newBuilder().decoderCoroutineContext(kotlinx.coroutines.Dispatchers.Main).build()

    override fun beforeTest(method: Method) = Unit
    override fun prepareTest(test: Any) = Unit
    override fun afterTest(method: Method) { clearTheTable(); Memo.clear(); Books.forget() }
}
