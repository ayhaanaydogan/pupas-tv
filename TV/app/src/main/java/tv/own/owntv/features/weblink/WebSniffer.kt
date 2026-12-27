package tv.own.owntv.features.weblink

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Loads a page in a hidden WebView — which runs the site's JavaScript and passes a Cloudflare
 * challenge a plain HTTP client cannot — and returns the first media request (`.m3u8`/`.mpd`/`.mp4`)
 * the page makes, with the headers the player must repeat.
 *
 * The page is nudged to start its player: a JS click on common play buttons, then a tap at the centre of
 * the 1280x720 layout (a cross-origin player iframe cannot be scripted, but it can be tapped).
 */
class WebSniffer(private val context: Context) {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniff(pageUrl: String, timeoutMs: Long = 60_000L): SniffedStream? = withContext(Dispatchers.Main.immediate) {
        val found = Channel<SniffedStream>(Channel.UNLIMITED)
        val web = WebView(context.applicationContext)
        try {
            val s = web.settings
            s.javaScriptEnabled = true
            s.domStorageEnabled = true
            s.mediaPlaybackRequiresUserGesture = false
            s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            s.javaScriptCanOpenWindowsAutomatically = false
            // A stock WebView announces itself ("; wv", "Version/4.0"); challenge pages treat that as a bot.
            val userAgent = s.userAgentString.replace("; wv", "").replace(" Version/4.0", "")
            s.userAgentString = userAgent
            val cookies = CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
            web.layout(0, 0, 1280, 720)
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val url = request.url.toString()
                    val kind = classifyMediaUrl(url)
                    if (kind != null && !isLikelyAd(url)) {
                        found.trySend(SniffedStream(url, kind, playbackHeaders(pageUrl, request.requestHeaders, userAgent, cookies.getCookie(url))))
                    }
                    return null
                }

                // A site that tries to navigate the top frame away (ad redirect) is ignored.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && request.url.toString() != pageUrl && !request.hasGesture()
            }
            web.loadUrl(pageUrl)

            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            var mp4: SniffedStream? = null
            var mp4Until = 0L
            var result: SniffedStream? = null
            var done = false
            while (!done) {
                val hit = withTimeoutOrNull(2_000L) { found.receive() }
                val now = SystemClock.elapsedRealtime()
                if (hit != null) {
                    if (hit.kind != SniffKind.MP4) {
                        result = hit
                        done = true
                    } else if (mp4 == null) {
                        mp4 = hit
                        mp4Until = now + 4_000L
                    }
                }
                if (!done && (now >= deadline || (mp4 != null && now >= mp4Until))) {
                    result = mp4
                    done = true
                }
                if (!done) {
                    web.evaluateJavascript(CLICK_PLAY_JS, null)
                    tapCentre(web)
                    delay(300)
                }
            }
            result
        } finally {
            found.close()
            web.stopLoading()
            web.loadUrl("about:blank")
            web.destroy()
        }
    }

    private fun tapCentre(web: View) {
        val t = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val e = MotionEvent.obtain(t, t, action, 640f, 360f, 0)
            web.dispatchTouchEvent(e)
            e.recycle()
        }
    }

    private companion object {
        const val CLICK_PLAY_JS = """(function(){
var sel=['.jw-icon-display','.vjs-big-play-button','.plyr__control--overlaid','.play-button','.btn-play','#play','[class*=play-btn]','[class*=play_btn]','button[aria-label*=lay]'];
for(var i=0;i<sel.length;i++){var el=document.querySelector(sel[i]);if(el){try{el.click()}catch(e){}}}
var v=document.querySelector('video');if(v){try{v.muted=true;v.play()}catch(e){}}
})()"""
    }
}
