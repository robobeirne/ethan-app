package app.aurora.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import app.aurora.tv.ui.components.DemoArtFetcher
import coil3.BitmapImage
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Size
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders a contact sheet of the demo artwork, for checking it by eye. Writes build/demo-art.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DemoArtSheet {
    private fun draw(spec: String): Bitmap = runBlocking {
        val o = Options(ApplicationProvider.getApplicationContext(), Size.ORIGINAL)
        ((DemoArtFetcher(spec, o).fetch() as ImageFetchResult).image as BitmapImage).bitmap
    }

    @Test fun sheet() {
        val titles = listOf("Ninefold", "The Lantern Keeper", "A Quiet Harbour", "Glass Orchard", "Undercurrent", "Northbound", "Salt & Static", "Paper Moons", "The Long Field")
        val out = Bitmap.createBitmap(1920, 1600, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF111111.toInt())
        titles.forEachIndexed { i, t ->
            val x = (i % 3) * 640f; val y = (i / 3) * 360f
            c.drawBitmap(Bitmap.createScaledBitmap(draw("backdrop/$i/$t"), 630, 354, true), x, y, null)
            c.drawBitmap(Bitmap.createScaledBitmap(draw("logo/$i/$t"), 300, 100, true), x + 20, y + 240, null)
        }
        for (i in 0 until 6) {
            c.drawBitmap(Bitmap.createScaledBitmap(draw("poster/${i + 9}/${titles[i]}"), 200, 300, true), i * 210f, 1090f, null)
            c.drawBitmap(Bitmap.createScaledBitmap(draw("face/$i/x"), 140, 140, true), 1300f + (i % 3) * 150f, 1090f + (i / 3) * 150f, null)
        }
        File("build").mkdirs()
        File("build/demo-art.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
