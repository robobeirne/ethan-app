@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.aurora.ios

import kotlinx.cinterop.CValue
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemLegibleOutput
import platform.AVFoundation.AVPlayerItemLegibleOutputPushDelegateProtocol
import platform.AVFoundation.AVPlayerItemOutput
import platform.AVFoundation.AVTextStyleRule
import platform.AVFoundation.addOutput
import platform.AVFoundation.removeOutput
import platform.AVFoundation.textStyleRules
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.kCMTextMarkupAttribute_CharacterBackgroundColorARGB
import platform.CoreMedia.kCMTextMarkupAttribute_CharacterEdgeStyle
import platform.CoreMedia.kCMTextMarkupAttribute_ForegroundColorARGB
import platform.CoreMedia.kCMTextMarkupAttribute_OrthogonalLinePositionPercentageRelativeToWritingDirection
import platform.CoreMedia.kCMTextMarkupAttribute_RelativeFontSize
import platform.CoreMedia.kCMTextMarkupCharacterEdgeStyle_DropShadow
import platform.CoreMedia.kCMTextMarkupCharacterEdgeStyle_None
import platform.CoreMedia.kCMTextMarkupCharacterEdgeStyle_Uniform
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSAttributedString
import platform.UIKit.UIControl
import platform.UIKit.UIView
import platform.darwin.dispatch_get_main_queue
import app.aurora.silo.Cues
import app.aurora.silo.languageName
import app.aurora.silo.offline.LocalSubtitle
import app.aurora.touch.Prefs
import app.aurora.touch.subColour
import platform.UIKit.NSLayoutConstraint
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
 * What this app adds to Apple's player for subtitles, and its own buttons. The files kept beside a
 * download are drawn here, for Apple's player offers only the tracks inside the film. A stream's own
 * lines wear the look chosen in Settings too, and take the viewer's timing. The buttons come and go
 * with Apple's controls. [chosen] hears what the viewer picked: a language, or null for none.
 */
internal class SubtitleLayer(
    private val vc: AVPlayerViewController,
    private val scope: CoroutineScope,
    private val position: () -> Double,
    /** True while the film rests: Apple's controls then stay up. */
    private val resting: () -> Boolean,
    /** Options, at the top. */
    private val more: UIButton,
    /** Next, beside Apple's skip buttons. It shows only where [follows] says that something can come next. */
    private val next: UIButton,
    private val chosen: (LocalSubtitle?) -> Unit,
) {
    private var files: List<LocalSubtitle> = emptyList()
    private var cues: Cues? = null
    var on: LocalSubtitle? = null; private set
    private var clock: Job? = null
    private var hide: Job? = null
    /** How much later the lines show than their file says, in milliseconds. */
    var delayMs = 0
    var follows = false
    /** The download has files to choose from. */
    val any: Boolean get() = files.isNotEmpty()
    private var up = false
    private val taps = Taps { onButton -> if (up && !onButton) fold() else peek() }
    /** The lines of a stream, taken from Apple's player while they are to come sooner or later than it shows them. */
    private var lines: StreamLines? = null
    private var linesOf: AVPlayerItem? = null
    private var linesClock: Job? = null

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
        more.hidden = true
        next.hidden = true
        vc.view.addSubview(more)
        more.centerXAnchor.constraintEqualToAnchor(vc.view.centerXAnchor).active = true
        more.topAnchor.constraintEqualToAnchor(vc.view.safeAreaLayoutGuide.topAnchor, constant = 12.0).active = true
        val tap = UITapGestureRecognizer(taps, NSSelectorFromString("tapped:"))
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

    /** Shows the buttons as Apple shows its own: for a few seconds after the last touch, and for as long as the film rests. */
    private fun peek() {
        up = true
        more.hidden = false
        next.hidden = !follows
        hide?.cancel()
        hide = scope.launch { do { delay(HIDE_MS) } while (resting()); fold() }
    }

    private fun fold() { up = false; hide?.cancel(); more.hidden = true; next.hidden = true }

    /**
     * Dresses the lines that Apple's player draws from the stream as Settings says. With a timing of the
     * viewer's own they are taken from it, and drawn here at their new time.
     */
    fun onStream(item: AVPlayerItem?) {
        item?.textStyleRules = listOfNotNull(AVTextStyleRule.textStyleRuleWithTextMarkupAttributes(look()))
        val wanted = item != null && delayMs != 0
        if (!wanted || linesOf !== item) {
            linesClock?.cancel(); linesClock = null
            lines?.let { l -> linesOf?.removeOutput(l.output) }
            lines = null; linesOf = null
            if (on == null) words.hidden = true
        }
        if (!wanted || item == null) return
        val l = lines ?: StreamLines().also { lines = it; linesOf = item; item.addOutput(it.output) }
        // Lines that come sooner have to be read ahead by as much.
        l.output.advanceIntervalForDelegateInvocation = maxOf(0, -delayMs) / 1000.0 + 1.0
        if (linesClock == null) linesClock = scope.launch {
            while (isActive) {
                if (on == null) {
                    val now = l.at(position() - delayMs / 1000.0)
                    if (now != null && words.text != now) words.text = now
                    words.hidden = now == null
                }
                delay(100)
            }
        }
    }

    /** The look of Settings in the terms of Apple's own subtitles. */
    private fun look(): Map<Any?, Any?> = buildMap {
        fun put(key: CFStringRef?, v: Any?) { CFBridgingRelease(CFRetain(key ?: return))?.let { put(it, v) } }
        val ink = subColour(Prefs.subColor)
        put(kCMTextMarkupAttribute_RelativeFontSize, Prefs.subSize)
        put(kCMTextMarkupAttribute_ForegroundColorARGB, listOf(1.0, ink.red.toDouble(), ink.green.toDouble(), ink.blue.toDouble()))
        put(kCMTextMarkupAttribute_CharacterBackgroundColorARGB, listOf(if (Prefs.subGround == "box") 0.8 else 0.0, 0.0, 0.0, 0.0))
        put(kCMTextMarkupAttribute_CharacterEdgeStyle, (if (Prefs.subGround == "outline") kCMTextMarkupCharacterEdgeStyle_Uniform else if (Prefs.subGround == "box") kCMTextMarkupCharacterEdgeStyle_None else kCMTextMarkupCharacterEdgeStyle_DropShadow)?.let { CFBridgingRelease(CFRetain(it)) })
        // Low is Apple's own place, at the foot of the picture.
        when (Prefs.subHeight) { "high" -> 74.0; "middle" -> 82.0; else -> null }?.let { put(kCMTextMarkupAttribute_OrthogonalLinePositionPercentageRelativeToWritingDirection, it) }
    }

    fun ask() {
        val sheet = UIAlertController.alertControllerWithTitle("Subtitles", null, UIAlertControllerStyleActionSheet)
        fun line(name: String, s: LocalSubtitle?) = sheet.addAction(UIAlertAction.actionWithTitle(if (s === on) "$name ✓" else name, UIAlertActionStyleDefault) { _ -> show(s); chosen(s) })
        line("Off", null)
        files.forEach { line(name(it), it) }
        sheet.addAction(UIAlertAction.actionWithTitle("Cancel", UIAlertActionStyleCancel, null))
        // On an iPad the sheet hangs from the button.
        sheet.popoverPresentationController?.let { it.sourceView = more; it.sourceRect = more.bounds }
        vc.presentViewController(sheet, animated = true, completion = null)
    }

    fun name(s: LocalSubtitle): String = s.about.let { a ->
        val language = languageName(a.language).ifBlank { a.language }
        a.title?.takeIf { it.isNotBlank() } ?: (language.ifBlank { "Subtitles" } + (if (a.forced) " (forced)" else "") + if (a.hearingImpaired) " (SDH)" else "")
    }

    fun close() { clock?.cancel(); hide?.cancel(); linesClock?.cancel(); lines = null; linesOf = null; files = emptyList() }

    private companion object {
        /** As long as Apple's own controls stay after a touch. */
        const val HIDE_MS = 4_000L
    }

    /** Hears each tap on the player and takes none away from Apple's own controls. [heard] is told whether it fell on a button. */
    private class Taps(private val heard: (Boolean) -> Unit) : NSObject(), UIGestureRecognizerDelegateProtocol {
        @ObjCAction fun tapped(of: UITapGestureRecognizer) {
            val root = of.view
            var v: UIView? = root?.hitTest(of.locationInView(root), withEvent = null)
            while (v != null && v !is UIControl) v = v.superview
            heard(v != null)
        }
        override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer): Boolean = true
    }
}

/** A stream's subtitle lines as Apple's player reads them, each with its second, in place of the ones it would draw. */
private class StreamLines : NSObject(), AVPlayerItemLegibleOutputPushDelegateProtocol {
    val output = AVPlayerItemLegibleOutput().also { it.suppressesPlayerRendering = true; it.setDelegate(this, queue = dispatch_get_main_queue()) }
    private val read = ArrayList<Pair<Double, String?>>()

    /** What stands on the screen at [second], or null for nothing. */
    fun at(second: Double): String? = read.lastOrNull { it.first <= second }?.second

    override fun legibleOutput(output: AVPlayerItemLegibleOutput, didOutputAttributedStrings: List<*>, nativeSampleBuffers: List<*>, forItemTime: CValue<CMTime>) {
        val at = CMTimeGetSeconds(forItemTime)
        if (at.isNaN()) return
        val said = didOutputAttributedStrings.filterIsInstance<NSAttributedString>().joinToString("\n") { it.string }.trim().ifBlank { null }?.split('\n')?.joinToString("\n") { " ${it.trim()} " }
        read.removeAll { it.first >= at }
        read += at to said
        while (read.size > 200) read.removeAt(0)
    }

    override fun outputSequenceWasFlushed(output: AVPlayerItemOutput) { read.clear() }
}
