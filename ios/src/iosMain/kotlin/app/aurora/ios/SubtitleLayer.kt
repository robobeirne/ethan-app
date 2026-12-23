@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.aurora.ios

import app.aurora.silo.Cues
import app.aurora.silo.languageName
import app.aurora.silo.offline.LocalSubtitle
import kotlinx.cinterop.ObjCAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import platform.AVKit.AVPlayerViewController
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSSelectorFromString
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleActionSheet
import platform.UIKit.UIButton
import platform.UIKit.UIColor
import platform.UIKit.UIDevice
import platform.UIKit.UIFont
import platform.UIKit.UIFontWeightSemibold
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UILabel
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

/**
 * The subtitle files kept beside a download, drawn over the picture. Apple's player offers only the
 * tracks inside the film, so these get a button of their own, which comes and goes with a tap as
 * Apple's controls do. [chosen] hears what the viewer picked: a language, or null for none.
 */
internal class SubtitleLayer(
    private val vc: AVPlayerViewController,
    private val scope: CoroutineScope,
    private val position: () -> Double,
    private val button: UIButton,
    private val chosen: (LocalSubtitle?) -> Unit,
) {
    private var files: List<LocalSubtitle> = emptyList()
    private var cues: Cues? = null
    var on: LocalSubtitle? = null; private set
    private var clock: Job? = null
    private var hide: Job? = null
    private val taps = Taps { peek() }

    private val words = UILabel().apply {
        val pad = UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad
        font = UIFont.systemFontOfSize(if (pad) 30.0 else 20.0, UIFontWeightSemibold)
        textColor = UIColor.whiteColor
        textAlignment = NSTextAlignmentCenter
        numberOfLines = 0
        shadowColor = UIColor.blackColor
        shadowOffset = CGSizeMake(1.0, 1.0)
        backgroundColor = UIColor.colorWithWhite(0.0, alpha = 0.45)
        translatesAutoresizingMaskIntoConstraints = false
        hidden = true
    }

    init {
        // Under Apple's controls, over the picture.
        vc.contentOverlayView?.let { o ->
            o.addSubview(words)
            words.centerXAnchor.constraintEqualToAnchor(o.centerXAnchor).active = true
            words.bottomAnchor.constraintEqualToAnchor(o.safeAreaLayoutGuide.bottomAnchor, constant = -28.0).active = true
            words.widthAnchor.constraintLessThanOrEqualToAnchor(o.widthAnchor, multiplier = 0.86).active = true
        }
        button.hidden = true
        vc.view.addSubview(button)
        button.centerXAnchor.constraintEqualToAnchor(vc.view.centerXAnchor).active = true
        button.topAnchor.constraintEqualToAnchor(vc.view.safeAreaLayoutGuide.topAnchor, constant = 12.0).active = true
        val tap = UITapGestureRecognizer(taps, NSSelectorFromString("tapped"))
        tap.cancelsTouchesInView = false
        tap.delegate = taps
        vc.view.addGestureRecognizer(tap)
    }

    /** The files of the title that starts, with the one to show first. Empty for a stream. */
    fun offer(list: List<LocalSubtitle>, first: LocalSubtitle?) {
        files = list
        show(first)
        if (list.isEmpty()) { hide?.cancel(); button.hidden = true } else peek()
    }

    fun off() = show(null)

    private fun show(s: LocalSubtitle?) {
        on = s; cues = null
        words.hidden = true
        clock?.cancel()
        if (s == null) return
        clock = scope.launch {
            val read = withContext(Dispatchers.IO) { runCatching { Cues.read(SystemFileSystem.source(Path(s.path)).buffered().use { it.readByteArray() }.decodeToString()) }.getOrNull() } ?: return@launch
            cues = read
            while (isActive) {
                val now = read.at(position())
                if (now != null) { val t = now.split('\n').joinToString("\n") { " $it " }; if (words.text != t) words.text = t }
                words.hidden = now == null
                delay(100)
            }
        }
    }

    /** Shows the button for a few seconds. */
    private fun peek() {
        if (files.isEmpty()) return
        button.hidden = false
        hide?.cancel()
        hide = scope.launch { delay(6_000); button.hidden = true }
    }

    fun ask() {
        val sheet = UIAlertController.alertControllerWithTitle("Subtitles", null, UIAlertControllerStyleActionSheet)
        fun line(name: String, s: LocalSubtitle?) = sheet.addAction(UIAlertAction.actionWithTitle(if (s === on) "$name ✓" else name, UIAlertActionStyleDefault) { _ -> show(s); chosen(s) })
        line("Off", null)
        files.forEach { line(name(it), it) }
        sheet.addAction(UIAlertAction.actionWithTitle("Cancel", UIAlertActionStyleCancel, null))
        // On an iPad the sheet hangs from the button.
        sheet.popoverPresentationController?.let { it.sourceView = button; it.sourceRect = button.bounds }
        vc.presentViewController(sheet, animated = true, completion = null)
    }

    private fun name(s: LocalSubtitle): String = s.about.let { a ->
        val language = languageName(a.language).ifBlank { a.language }
        a.title?.takeIf { it.isNotBlank() } ?: (language.ifBlank { "Subtitles" } + (if (a.forced) " (forced)" else "") + if (a.hearingImpaired) " (SDH)" else "")
    }

    fun close() { clock?.cancel(); hide?.cancel(); files = emptyList() }

    /** Hears each tap on the player and takes none away from Apple's own controls. */
    private class Taps(private val heard: () -> Unit) : NSObject(), UIGestureRecognizerDelegateProtocol {
        @ObjCAction fun tapped() = heard()
        override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer): Boolean = true
    }
}
