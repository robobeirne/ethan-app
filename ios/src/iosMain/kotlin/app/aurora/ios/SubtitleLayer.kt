@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.aurora.ios

import app.aurora.silo.Cues
import app.aurora.silo.languageName
import app.aurora.silo.offline.LocalSubtitle
import app.aurora.touch.Prefs
import app.aurora.touch.subColour
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UILayoutConstraintAxisHorizontal
import platform.UIKit.UIStackView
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
    /** The player's own button, beside this one and shown with it. */
    private val more: UIButton,
    private val chosen: (LocalSubtitle?) -> Unit,
) {
    private var files: List<LocalSubtitle> = emptyList()
    private var cues: Cues? = null
    var on: LocalSubtitle? = null; private set
    private var clock: Job? = null
    private var hide: Job? = null
    /** How much later the lines show than their file says, in milliseconds. */
    var delayMs = 0
    private val taps = Taps { peek() }

    private var low: NSLayoutConstraint? = null
    private val words = UILabel().apply {
        textAlignment = NSTextAlignmentCenter
        numberOfLines = 0
        translatesAutoresizingMaskIntoConstraints = false
        hidden = true
    }

    init {
        // Under Apple's controls, over the picture.
        vc.contentOverlayView?.let { o ->
            o.addSubview(words)
            words.centerXAnchor.constraintEqualToAnchor(o.centerXAnchor).active = true
            low = words.bottomAnchor.constraintEqualToAnchor(o.safeAreaLayoutGuide.bottomAnchor, constant = -28.0).apply { active = true }
            words.widthAnchor.constraintLessThanOrEqualToAnchor(o.widthAnchor, multiplier = 0.86).active = true
        }
        dress()
        button.hidden = true
        more.hidden = true
        val row = UIStackView(arrangedSubviews = listOf(button, more)).apply { axis = UILayoutConstraintAxisHorizontal; spacing = 10.0; translatesAutoresizingMaskIntoConstraints = false }
        vc.view.addSubview(row)
        row.centerXAnchor.constraintEqualToAnchor(vc.view.centerXAnchor).active = true
        row.topAnchor.constraintEqualToAnchor(vc.view.safeAreaLayoutGuide.topAnchor, constant = 12.0).active = true
        val tap = UITapGestureRecognizer(taps, NSSelectorFromString("tapped"))
        tap.cancelsTouchesInView = false
        tap.delegate = taps
        vc.view.addGestureRecognizer(tap)
    }

    /** Size, colour, ground and height as chosen in Settings or in the player. */
    fun dress() {
        val pad = UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad
        words.font = UIFont.systemFontOfSize((if (pad) 30.0 else 20.0) * Prefs.subSize / 100.0, UIFontWeightSemibold)
        val ink = subColour(Prefs.subColor)
        words.textColor = UIColor.colorWithRed(ink.red.toDouble(), green = ink.green.toDouble(), blue = ink.blue.toDouble(), alpha = 1.0)
        val box = Prefs.subGround == "box"
        words.backgroundColor = if (box) UIColor.colorWithWhite(0.0, alpha = 0.8) else UIColor.clearColor
        // A label has no outline of its own; a tight, dark glow all round stands in for one.
        words.shadowColor = null
        words.layer.shadowColor = UIColor.blackColor.CGColor
        words.layer.shadowOffset = if (Prefs.subGround == "outline") CGSizeMake(0.0, 0.0) else CGSizeMake(1.5, 1.5)
        words.layer.shadowRadius = if (Prefs.subGround == "outline") 1.5 else 2.5
        words.layer.shadowOpacity = if (box) 0f else 1f
        low?.constant = when (Prefs.subHeight) { "high" -> -110.0; "middle" -> -68.0; else -> -28.0 }
    }

    /** The files of the title that starts, with the one to show first. Empty for a stream. */
    fun offer(list: List<LocalSubtitle>, first: LocalSubtitle?) {
        files = list
        show(first)
        button.hidden = true
        peek()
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
                val now = read.at(position() - delayMs / 1000.0)
                if (now != null) { val t = now.split('\n').joinToString("\n") { " $it " }; if (words.text != t) words.text = t }
                words.hidden = now == null
                delay(100)
            }
        }
    }

    /** Shows the buttons for a few seconds. */
    private fun peek() {
        button.hidden = files.isEmpty()
        more.hidden = false
        hide?.cancel()
        hide = scope.launch { delay(6_000); button.hidden = true; more.hidden = true }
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
