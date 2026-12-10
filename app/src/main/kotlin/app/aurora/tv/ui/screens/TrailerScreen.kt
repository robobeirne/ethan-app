package app.aurora.tv.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay

/** YouTube's player states, as its IFrame API reports them. */
internal object YtState { const val ENDED = 0; const val PLAYING = 1; const val PAUSED = 2; const val BUFFERING = 3 }

/** A YouTube video id is 11 letters, digits, dashes or underscores. Anything else never reaches the page. */
internal fun safeVideoId(id: String): String? = id.trim().takeIf { Regex("[A-Za-z0-9_-]{6,20}").matches(it) }

/**
 * The page that plays one trailer through YouTube's embedded player. The address it loads
 * from gives YouTube the origin it asks embeds for; without one it refuses to play.
 */
internal fun trailerPage(id: String): String = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style>
</head><body><div id="p"></div>
<script>
var player;
function onYouTubeIframeAPIReady(){
  player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',host:'https://www.youtube.com',
    playerVars:{autoplay:1,controls:0,rel:0,playsinline:1,iv_load_policy:3,fs:0,disablekb:1,cc_load_policy:0,origin:'$TRAILER_ORIGIN'},
    events:{
      onReady:function(e){e.target.playVideo();Aura.ready();},
      onStateChange:function(e){Aura.state(e.data);},
      onError:function(e){Aura.error(e.data);}
    }});
}
function toggle(){if(!player)return;if(player.getPlayerState()==1){player.pauseVideo();}else{player.playVideo();}}
function seek(d){if(!player)return;player.seekTo(Math.max(0,player.getCurrentTime()+d),true);}
</script>
<script src="https://www.youtube.com/iframe_api"></script>
</body></html>
""".trimIndent()

internal const val TRAILER_ORIGIN = "https://app.aurora.tv"

/**
 * A trailer from YouTube, played inside Aurora. OK or Play pauses, Left and Right
 * jump ten seconds, Back returns to the title. When YouTube won't play it here, the
 * YouTube app opens instead.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerScreen(video: String, title: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val id = remember(video) { safeVideoId(video) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var state by remember { mutableIntStateOf(-1) }
    var failed by remember { mutableStateOf<Int?>(null) }
    // Bumped on each key, so the title and hints show for a moment and then step aside.
    var poke by remember { mutableIntStateOf(0) }
    var chrome by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }

    BackHandler { nav.back() }
    LaunchedEffect(poke, state) { chrome = true; if (state == YtState.PLAYING) { delay(3_000); chrome = false } }
    LaunchedEffect(state) { if (state == YtState.ENDED) nav.back() }
    LaunchedEffect(failed) {
        val code = failed ?: return@LaunchedEffect
        // 101 and 150: the owner allows no embeds. Their app still plays it.
        delay(1_800)
        nav.back()
        if (id != null && code != 2) openYouTube(context, id)
    }
    LaunchedEffect(Unit) { focus.focusSoon() }
    // YouTube's player never arrived: a blocked or slow network. The YouTube app may still manage.
    LaunchedEffect(Unit) { delay(20_000); if (!ready && failed == null) failed = -1 }
    if (id == null) LaunchedEffect(Unit) { failed = 2 }

    fun js(code: String) { web?.evaluateJavascript(code, null) }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent e.key in TRAILER_KEYS
                poke++
                when (e.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> { js("toggle()"); true }
                    Key.MediaPlay -> { js("if(player)player.playVideo()"); true }
                    Key.MediaPause -> { js("if(player)player.pauseVideo()"); true }
                    Key.DirectionLeft, Key.MediaRewind -> { js("seek(-10)"); true }
                    Key.DirectionRight, Key.MediaFastForward -> { js("seek(10)"); true }
                    Key.DirectionUp, Key.DirectionDown -> true
                    else -> false
                }
            },
    ) {
        if (id != null) AndroidView(
            factory = { ctx ->
                val main = Handler(Looper.getMainLooper())
                WebView(ctx).apply {
                    // Keys stay with Compose: the page never takes focus, so Back and OK reach this screen.
                    isFocusable = false
                    isFocusableInTouchMode = false
                    keepScreenOn = true
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    addJavascriptInterface(object {
                        @JavascriptInterface fun ready() { main.post { ready = true } }
                        @JavascriptInterface fun state(s: Int) { main.post { state = s; if (s == YtState.PLAYING) ready = true } }
                        @JavascriptInterface fun error(code: Int) { main.post { failed = code } }
                    }, "Aura")
                    loadDataWithBaseURL("$TRAILER_ORIGIN/trailer", trailerPage(id), "text/html", "utf-8", null)
                    web = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.stopLoading(); it.loadUrl("about:blank"); it.destroy() },
        )

        if (!ready && failed == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner(36.dp, G.muted) }

        AnimatedVisibility(chrome || state == YtState.PAUSED || failed != null, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.normal))) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .padding(start = G.safeX, end = G.safeX, top = G.safeTop, bottom = 40.dp)) {
                    T("Trailer", Type.caption, color = G.muted)
                    T(title, Type.title)
                }
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .padding(start = G.safeX, end = G.safeX, bottom = G.safeBottom, top = 40.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    val f = failed
                    if (f != null) T(if (id == null) "This trailer can't be played." else "YouTube won't play this trailer here. Opening the YouTube app…", Type.body, align = TextAlign.Start)
                    else {
                        T(if (state == YtState.PAUSED) "OK  Play" else "OK  Pause", Type.meta)
                        T("◀ ▶  10 seconds", Type.meta)
                        T("Back  Return to ${title.ifBlank { "the title" }}", Type.meta)
                    }
                }
            }
        }
        DisposableEffect(Unit) { onDispose { web = null } }
    }
}

private val TRAILER_KEYS = setOf(
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar, Key.MediaPlay, Key.MediaPause,
    Key.DirectionLeft, Key.MediaRewind, Key.DirectionRight, Key.MediaFastForward, Key.DirectionUp, Key.DirectionDown,
)
