package com.phantom.tube.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.AttributeSet
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.widget.FrameLayout
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.phantom.tube.core.config.PhantomConfig
import com.phantom.tube.core.network.HttpCacheControl
import com.phantom.tube.core.network.HttpRequest
import com.phantom.tube.core.network.PhantomHttpClient

class PhantomBackgroundWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : WebView(context, attrs, defStyleAttr) {

    @Volatile
    var allowBackgroundExecution: Boolean = true

    private var isIdleSuspended: Boolean = false

    init {
        // Render directly to the hardware-accelerated window surface without allocating a duplicate offscreen FBO texture
        setLayerType(View.LAYER_TYPE_NONE, null)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)
        }
    }

    fun updateRendererPriority(important: Boolean, waivedWhenNotVisible: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val priority = if (important) RENDERER_PRIORITY_IMPORTANT else RENDERER_PRIORITY_BOUND
            setRendererPriorityPolicy(priority, waivedWhenNotVisible)
        }
    }

    fun suspendForIdleBackground() {
        allowBackgroundExecution = false
        if (isIdleSuspended) return
        isIdleSuspended = true
        updateRendererPriority(important = false, waivedWhenNotVisible = true)
        try {
            super.onWindowVisibilityChanged(View.GONE)
            super.onPause()
        } catch (_: Exception) {
        }
    }

    fun resumeFromIdleBackground() {
        if (!isIdleSuspended) return
        isIdleSuspended = false
        try {
            super.onWindowVisibilityChanged(View.VISIBLE)
            super.onResume()
            resumeTimers()
        } catch (_: Exception) {
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        // Keep WebContents visible while background playback session is allowed so Chromium does not
        // suspend WebMediaPlayer or MSE decoding on background pause/track transitions.
        if (visibility == View.VISIBLE || allowBackgroundExecution) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onPause() {
        if (allowBackgroundExecution) {
            resumeTimers()
        } else {
            super.onPause()
        }
    }
}

class PhantomPlayerController(context: Context) {
    private val appContext: Context = context.applicationContext
    private var webView: WebView? = null
    private var isReady = false
    private var pendingVideoId: String? = null
    private var pendingStartSeconds: Float = 0f
    private var pendingPreloadIds: List<String> = emptyList()
    private var pendingPreloadKeepPrevious: Int = 2
    private var pendingDirectUrl: String? = null
    private var pendingDirectVideoId: String? = null
    private var pendingDirectStart: Float = 0f
    private var pendingDirectShort: Boolean = false
    private var isSurfaceCollapsed = false

    private var isRendererProtected: Boolean? = null

    /** True when this session changed player state that would leak into the next pooled session. */
    internal var dirty = false

    fun attachWebView(view: WebView) {
        this.webView = view
        isRendererProtected = null
    }

    fun onRendererGone() {
        webView = null
        isReady = false
        isRendererProtected = null
    }

    fun setBackgroundExecutionAllowed(allowed: Boolean) {
        val target = webView as? PhantomBackgroundWebView ?: return
        target.allowBackgroundExecution = allowed
        if (allowed) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                target.resumeFromIdleBackground()
            } else {
                target.post { target.resumeFromIdleBackground() }
            }
        }
    }

    fun setIdleSuspended(suspended: Boolean) {
        val target = webView as? PhantomBackgroundWebView ?: return
        val applyAction = {
            if (suspended) {
                isRendererProtected = false
                target.suspendForIdleBackground()
                com.phantom.tube.core.util.PhantomMemoryOptimizer.trimNow(
                    context = appContext,
                    aggressiveGraphicsPurge = false
                )
            } else {
                target.resumeFromIdleBackground()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyAction()
        } else {
            target.post(applyAction)
        }
    }

    fun setBackgroundPriorityProtected(protected: Boolean) {
        if (isRendererProtected == protected) return
        isRendererProtected = protected
        val target = webView as? PhantomBackgroundWebView ?: return
        val applyPriority = {
            try {
                if (protected) {
                    target.resumeFromIdleBackground()
                    target.updateRendererPriority(important = true, waivedWhenNotVisible = false)
                } else {
                    target.updateRendererPriority(important = false, waivedWhenNotVisible = true)
                }
            } catch (_: Exception) {
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyPriority()
        } else {
            target.post(applyPriority)
        }
    }

    fun playDirectStream(
        url: String,
        videoId: String,
        startSeconds: Float = 0f,
        shortForm: Boolean = false
    ) {
        setIdleSuspended(false)
        setBackgroundPriorityProtected(true)
        dirty = true
        if (!isReady || webView == null) {
            // Engine/page still booting: keep the request and run it on ready.
            pendingDirectUrl = url
            pendingDirectVideoId = videoId
            pendingDirectStart = startSeconds
            pendingDirectShort = shortForm
            pendingVideoId = null
            return
        }
        val opts = if (shortForm) "{short:true}" else "{short:false}"
        evaluateJs("if (window.playDirectStream) window.playDirectStream('${escapeJsArg(url)}','${escapeJsArg(videoId)}',$startSeconds,$opts);")
    }

    fun preloadShorts(videoIds: List<String>, keepPrevious: Int = 2) {
        if (videoIds.isEmpty()) return
        if (isReady && webView != null) {
            val json = org.json.JSONArray(videoIds).toString()
            evaluateJs("if (window.preloadShorts) window.preloadShorts($json, $keepPrevious);")
        } else {
            // Engine still booting: remember the request and send it when ready.
            pendingPreloadIds = videoIds
            pendingPreloadKeepPrevious = keepPrevious
        }
    }

    fun setBackgroundMode(backgrounded: Boolean, keepSponsorTick: Boolean) {
        PhantomRenderEngine.isBackgroundMode = backgrounded
        evaluateJs("if (window.setBackgroundMode) window.setBackgroundMode($backgrounded, $keepSponsorTick);")
    }

    fun onReady() {
        isReady = true
        val directUrl = pendingDirectUrl
        val directId = pendingDirectVideoId
        if (directUrl != null && directId != null) {
            pendingDirectUrl = null
            pendingDirectVideoId = null
            val start = pendingDirectStart
            val shortForm = pendingDirectShort
            pendingDirectStart = 0f
            pendingDirectShort = false
            playDirectStream(directUrl, directId, start, shortForm)
        }
        val targetId = pendingVideoId
        if (targetId != null) {
            loadVideo(targetId, pendingStartSeconds)
            pendingVideoId = null
            pendingStartSeconds = 0f
        }
        val preloadIds = pendingPreloadIds
        if (preloadIds.isNotEmpty()) {
            pendingPreloadIds = emptyList()
            preloadShorts(preloadIds, pendingPreloadKeepPrevious)
        }
    }

    fun setPhysicalViewportCollapsed(collapsed: Boolean) {
        if (isSurfaceCollapsed == collapsed) return
        isSurfaceCollapsed = collapsed
        val target = webView ?: return
        target.post {
            try {
                val lp = target.layoutParams
                if (lp != null) {
                    val targetSize = if (collapsed) 1 else ViewGroup.LayoutParams.MATCH_PARENT
                    if (lp.width != targetSize || lp.height != targetSize) {
                        lp.width = targetSize
                        lp.height = targetSize
                        target.layoutParams = lp
                        target.requestLayout()
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun loadVideo(videoId: String, startSeconds: Float = 0f) {
        setIdleSuspended(false)
        setBackgroundPriorityProtected(true)
        if (isReady && webView != null) {
            evaluateJs("window.loadVideo('${escapeJsArg(videoId)}', $startSeconds);")
        } else {
            pendingVideoId = videoId
            pendingStartSeconds = startSeconds
        }
    }

    fun play() {
        setIdleSuspended(false)
        setBackgroundPriorityProtected(true)
        evaluateJs("window.playVideo();")
    }

    fun pause() {
        evaluateJs("window.pauseVideo(false);")
    }

    fun pauseImmediate() {
        evaluateJs("window.pauseVideo(true);")
    }

    fun setFadeVolume(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        evaluateJs("if (window.setFadeVolume) window.setFadeVolume($clamped);")
    }

    fun seekTo(seconds: Float) {
        setIdleSuspended(false)
        evaluateJs("window.seekTo($seconds);")
    }

    fun setPlaybackRate(rate: Float) {
        if (rate != 1f) dirty = true
        evaluateJs("window.setPlaybackRate($rate);")
    }

    fun setLoop(loop: Boolean) {
        if (loop) dirty = true
        evaluateJs("window.setLoop($loop);")
    }

    fun setPlaybackQuality(quality: String) {
        dirty = true
        evaluateJs("window.setPlaybackQuality('${escapeJsArg(quality)}');")
    }

    fun setCaptionsEnabled(enabled: Boolean, languageCode: String = "id") {
        if (enabled) dirty = true
        evaluateJs("if (window.setCaptionsEnabled) window.setCaptionsEnabled($enabled, '${escapeJsArg(languageCode)}');")
    }

    fun requestAudioTracks() {
        evaluateJs("if (window.requestAudioTracks) window.requestAudioTracks();")
    }

    fun setAudioTrack(trackId: String) {
        if (trackId.isBlank()) return
        dirty = true
        evaluateJs("if (window.setAudioTrack) window.setAudioTrack('${escapeJsArg(trackId)}');")
    }

    fun setAudioOnly(enabled: Boolean) {
        if (enabled) dirty = true
        setPhysicalViewportCollapsed(enabled)
        evaluateJs("if (window.setAudioOnly) window.setAudioOnly($enabled);")
    }

    fun setVideoSurfaceActive(active: Boolean, restoreQuality: String = "auto") {
        if (!active) dirty = true
        setPhysicalViewportCollapsed(!active)
        evaluateJs("if (window.setVideoSurfaceActive) window.setVideoSurfaceActive($active, '${escapeJsArg(restoreQuality)}');")
    }

    fun requestStoryboard() {
        evaluateJs("if (window.requestStoryboard) window.requestStoryboard();")
    }

    private fun escapeJsArg(value: String): String {
        val sb = StringBuilder(value.length + 4)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '\'' -> sb.append("\\'")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '<' -> sb.append("\\u003C")
                '>' -> sb.append("\\u003E")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun evaluateJs(script: String) {
        val target = webView ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            target.evaluateJavascript(script, null)
        } else {
            target.post { target.evaluateJavascript(script, null) }
        }
    }

    fun release() {
        val wv = webView
        val wasDirty = dirty
        webView = null
        isReady = false
        pendingVideoId = null
        pendingPreloadIds = emptyList()
        pendingDirectUrl = null
        pendingDirectVideoId = null
        isSurfaceCollapsed = false
        dirty = false
        PhantomRenderEngine.isBackgroundMode = false
        // The WebView is NOT destroyed any more: it goes back to the warm pool so the next
        // video starts instantly instead of cold-booting WebView + iframe API + embed again.
        PhantomPlayerPool.recycle(this, wv, wasDirty)
        com.phantom.tube.core.util.PhantomMemoryOptimizer.trimNow(
            context = appContext,
            aggressiveGraphicsPurge = true
        )
    }
}

/**
 * Hosts the pooled WebView inside a small, Compose-owned FrameLayout.
 *
 * Compose never receives the WebView itself, so Compose never adds or removes it while a frame
 * is drawn. The pool moves the WebView on the next main-loop turn, outside the draw pass.
 * This prevents the Android 10 crash "ViewGroup.dispatchGetDisplayList ... mViewFlags on a null
 * object reference", which comes from reparenting a child view during a traversal.
 */
@Composable
fun PhantomGhostSurface(
    videoId: String,
    startSeconds: Float = 0f,
    modifier: Modifier = Modifier,
    controller: PhantomPlayerController,
    bridge: PhantomPlayerBridge
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }
        },
        update = { container ->
            PhantomPlayerPool.attachToContainer(container, videoId, startSeconds, controller, bridge)
        },
        onRelease = { container ->
            PhantomPlayerPool.detachFromContainer(container)
        }
    )
}

/**
 * JS bridge that lives as long as the pooled WebView and forwards to whichever
 * session (PhantomPlayerBridge) currently owns the player.
 */
class PhantomBridgeForwarder {
    @Volatile var target: PhantomPlayerBridge? = null
    @Volatile var ready: Boolean = false

    @JavascriptInterface
    fun onReady() {
        ready = true
        target?.onReady()
    }

    @JavascriptInterface
    fun onStateChange(state: Int) {
        target?.onStateChange(state)
    }

    @JavascriptInterface
    fun onTimeUpdate(videoId: String, currentTime: Float, duration: Float, bufferedFraction: Float) {
        target?.onTimeUpdate(videoId, currentTime, duration, bufferedFraction)
    }

    @JavascriptInterface
    fun onQualityChange(currentQuality: String, availableQualitiesJson: String) {
        target?.onQualityChange(currentQuality, availableQualitiesJson)
    }

    @JavascriptInterface
    fun onStoryboardSpec(spec: String) {
        target?.onStoryboardSpec(spec)
    }

    @JavascriptInterface
    fun onCaptionsAvailable(available: Boolean) {
        target?.onCaptionsAvailable(available)
    }

    @JavascriptInterface
    fun onAudioTracks(tracksJson: String) {
        target?.onAudioTracks(tracksJson)
    }

    @JavascriptInterface
    fun onMediaStreams(json: String) {
        target?.onMediaStreams(json)
    }

    @JavascriptInterface
    fun onEndscreenData(itemsJson: String) {
        target?.onEndscreenData(itemsJson)
    }

    @JavascriptInterface
    fun onError(errorCode: Int) {
        target?.onError(errorCode)
    }
}

/**
 * Keeps ONE fully initialised player WebView alive (YouTube iframe API loaded, embed page
 * fetched/patched, player ready, no video). Opening a video then only needs loadVideoById.
 *
 * The idle WebView is parked 1x1 / almost transparent inside the activity decor view so Chromium
 * treats the page as visible and finishes initialising the iframe player.
 */
object PhantomPlayerPool {
    private val main = Handler(Looper.getMainLooper())
    private val forwarder = PhantomBridgeForwarder()

    private var webView: PhantomBackgroundWebView? = null
    private var owner: PhantomPlayerController? = null
    private var host: java.lang.ref.WeakReference<Activity>? = null
    private var appContext: Context? = null

    /** Maps each Compose host container to the session key it currently shows. */
    private val containerKeys = java.util.WeakHashMap<FrameLayout, String>()

    private const val RESET_JS = """
        try {
            if (typeof player !== 'undefined' && player && typeof player.stopVideo === 'function') player.stopVideo();
            if (window.setBackgroundMode) window.setBackgroundMode(false, false);
            if (window.clearPreloadShorts) window.clearPreloadShorts();
            activeVideoId = '';
            stopTimeTicker();
            if (document.body) document.body.classList.remove('phantom-collapsed');
        } catch (e) {}
    """

    // ---- lifecycle hooks (called from MainActivity / PhantomApp) -------------------------

    fun onActivityStart(activity: Activity) {
        host = java.lang.ref.WeakReference(activity)
        val warm = Runnable {
            if (!activity.isFinishing && !activity.isDestroyed) {
                try { prewarm(activity) } catch (_: Exception) {}
            }
        }
        val decor = activity.window?.decorView
        if (decor == null) {
            main.post(warm)
            return
        }
        // Window is already on screen (returning to the app): start warming right away.
        if (decor.width > 0 && decor.height > 0) {
            main.post(warm)
            return
        }
        // Cold start: warm one frame after the first frame is drawn instead of waiting for
        // the whole message queue to go idle, so the player is ready much sooner.
        val vto = decor.viewTreeObserver
        vto.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (vto.isAlive) vto.removeOnPreDrawListener(this)
                decor.postOnAnimation {
                    try { warm.run() } catch (_: Exception) {}
                }
                return true
            }
        })
    }

    fun onActivityDestroyed(activity: Activity) {
        if (host?.get() === activity) host = null
        val v = webView ?: return
        if (owner == null && v.parent != null) {
            (v.parent as? ViewGroup)?.removeView(v)
            (v.context as? MutableContextWrapper)?.baseContext = appContext ?: return
        }
    }

    /** Free the idle WebView on memory pressure / app hidden. Active sessions are untouched. */
    fun trimIdle() {
        if (owner == null) discard()
    }

    // ---- core ---------------------------------------------------------------------------

    private fun prewarm(activity: Activity) {
        if (webView == null) {
            webView = create(activity.applicationContext, "", 0f)
        }
        val v = webView ?: return
        if (owner == null && v.parent == null) park(v, activity)
    }

    fun acquire(
        ctx: Context,
        videoId: String,
        startSeconds: Float,
        controller: PhantomPlayerController,
        bridge: PhantomPlayerBridge
    ): WebView {
        // A previous session was never released: drop its WebView, start clean.
        if (owner != null && owner !== controller) discard()

        var v = webView
        val reusedWarmView = v != null
        if (v == null) {
            // Cold path (prewarm did not happen): load the requested video straight away.
            v = create(ctx.applicationContext, videoId, startSeconds)
            webView = v
        }
        (v.parent as? ViewGroup)?.removeView(v)
        (v.context as? MutableContextWrapper)?.baseContext = ctx
        v.alpha = 1f
        v.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        v.updateRendererPriority(important = true, waivedWhenNotVisible = false)

        owner = controller
        forwarder.target = bridge
        controller.attachWebView(v)
        // Kick the load straight into the page: the engine queues it and starts the video
        // the instant the player reports ready, without a round trip through Kotlin.
        if (reusedWarmView && videoId.isNotBlank()) {
            val safeId = videoId.replace("'", "").replace("\\", "")
            v.evaluateJavascript(
                "try{if(typeof window.loadVideo==='function')window.loadVideo('$safeId',$startSeconds);}catch(e){}",
                null
            )
        }
        if (forwarder.ready) {
            // Player is already initialised: tell the session right away so it loads its video.
            main.post { if (owner === controller) bridge.onReady() }
        }
        return v
    }

    fun recycle(controller: PhantomPlayerController, view: WebView?, dirty: Boolean) {
        if (view == null) return
        if (owner !== controller || view !== webView) {
            destroyView(view)
            return
        }
        owner = null
        forwarder.target = null

        // Detach and re-park on the next loop turn: reparenting a view while the window draws
        // leaves a null child slot inside ViewGroup and crashes dispatchGetDisplayList.
        main.post {
            (view.parent as? ViewGroup)?.removeView(view)

            if (dirty || !forwarder.ready) {
                // Quality / audio-only / captions etc. changed: don't leak that into the next video.
                discard()
                val act = host?.get()
                if (act != null && !act.isFinishing && !act.isDestroyed) {
                    main.post { try { prewarm(act) } catch (_: Exception) {} }
                }
                return@post
            }

            (view as? PhantomBackgroundWebView)?.updateRendererPriority(important = false, waivedWhenNotVisible = true)
            view.evaluateJavascript(RESET_JS, null)
            val act = host?.get()
            if (act != null && !act.isFinishing && !act.isDestroyed) {
                park(view as PhantomBackgroundWebView, act)
            } else {
                (view.context as? MutableContextWrapper)?.baseContext = appContext
            }
        }
    }

    /**
     * Shows [videoId] inside [container]. All view moves happen on a later main-loop turn, so a
     * Compose attach/release never reparents the WebView in the middle of a draw pass.
     */
    fun attachToContainer(
        container: FrameLayout,
        videoId: String,
        startSeconds: Float,
        controller: PhantomPlayerController,
        bridge: PhantomPlayerBridge
    ) {
        val key = "${System.identityHashCode(controller)}|$videoId|$startSeconds"
        if (containerKeys[container] == key && container.childCount > 0) return
        containerKeys[container] = key
        main.post { attachIntoContainer(container, key, videoId, startSeconds, controller, bridge, retries = 5) }
    }

    private fun attachIntoContainer(
        container: FrameLayout,
        key: String,
        videoId: String,
        startSeconds: Float,
        controller: PhantomPlayerController,
        bridge: PhantomPlayerBridge,
        retries: Int
    ) {
        if (containerKeys[container] != key) return
        if (!container.isAttachedToWindow) {
            if (retries <= 0) return
            container.postOnAnimation {
                attachIntoContainer(container, key, videoId, startSeconds, controller, bridge, retries - 1)
            }
            return
        }
        val current = webView
        if (current != null && owner === controller && current.parent === container) return

        val v = acquire(container.context, videoId, startSeconds, controller, bridge)
        (v.parent as? ViewGroup)?.removeView(v)
        while (container.childCount > 0) container.removeViewAt(0)
        container.addView(
            v,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    /** Forgets a released Compose container and detaches its child on a later loop turn. */
    fun detachFromContainer(container: FrameLayout) {
        containerKeys.remove(container)
        main.post {
            if (containerKeys.containsKey(container)) return@post
            if (container.childCount > 0) container.removeViewAt(0)
        }
    }

    private fun park(v: PhantomBackgroundWebView, activity: Activity) {
        val decor = activity.window?.decorView as? ViewGroup ?: return
        (v.parent as? ViewGroup)?.removeView(v)
        (v.context as? MutableContextWrapper)?.baseContext = activity
        v.alpha = 0.01f
        v.isClickable = false
        v.isFocusable = false
        v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        decor.addView(v, FrameLayout.LayoutParams(1, 1))
    }

    private fun discard() {
        val v = webView
        webView = null
        owner = null
        forwarder.target = null
        forwarder.ready = false
        if (v != null) destroyView(v)
    }

    private fun destroyView(v: WebView) {
        // Always post: a destroy caused by a renderer crash must not remove a child while the
        // window tree is being drawn.
        main.post {
            try {
                (v.parent as? ViewGroup)?.removeView(v)
                v.stopLoading()
                v.loadUrl("about:blank")
                v.removeAllViews()
                v.destroy()
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(app: Context, videoId: String, startSeconds: Float): PhantomBackgroundWebView {
        appContext = app
        forwarder.ready = false
        val view = PhantomBackgroundWebView(MutableContextWrapper(app)).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = false
                offscreenPreRaster = false
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                setGeolocationEnabled(false)
                setNeedInitialFocus(false)
                textZoom = 100
                layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                useWideViewPort = false
                loadWithOverviewMode = false
                setSupportMultipleWindows(false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
                // Keep the video colours true: no system/WebView algorithmic darkening.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setAlgorithmicDarkeningAllowed(false)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    forceDark = WebSettings.FORCE_DARK_OFF
                }
                // Clean device WebView User-Agent while preserving native OS and Chromium versions
                userAgentString = PhantomConfig.buildCleanWebViewUserAgent(userAgentString)
            }

            webChromeClient = WebChromeClient()

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val uri = request.url ?: return true
                    val scheme = uri.scheme?.lowercase() ?: ""
                    if (uri.toString() == "about:blank") return false
                    if (scheme != "https") return true
                    val host = uri.host?.lowercase() ?: return true
                    val isAllowedHost = host == "appassets.androidplatform.net" ||
                        host == "youtube.com" ||
                        host.endsWith(".youtube.com") ||
                        host == "youtube-nocookie.com" ||
                        host.endsWith(".youtube-nocookie.com") ||
                        host == "youtu.be" ||
                        host.endsWith(".googlevideo.com") ||
                        host == "accounts.google.com" ||
                        host == "www.google.com"
                    return !isAllowedHost
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    val cleanResp = PhantomRenderEngine.intercept(request)
                    if (cleanResp != null) return cleanResp
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: android.webkit.RenderProcessGoneDetail?
                ): Boolean {
                    android.util.Log.w(
                        "PhantomPlayerView",
                        "WebView renderer gone (didCrash=${detail?.didCrash()}, priority=${detail?.rendererPriorityAtExit()})"
                    )
                    val ctrl = owner
                    val tgt = forwarder.target
                    ctrl?.onRendererGone()
                    tgt?.onErrorCallback?.invoke(5)
                    // This WebView is dead; drop it. The next acquire()/prewarm builds a fresh one.
                    if (view != null && view === webView) {
                        webView = null
                        owner = null
                        forwarder.target = null
                        forwarder.ready = false
                        destroyView(view)
                    }
                    return true
                }
            }

            addJavascriptInterface(forwarder, "PhantomBridge")
            val origin = PhantomConfig.getOrigin()
            val vid = if (videoId.isBlank()) "" else Uri.encode(videoId)
            loadUrl("$origin/engine/render?v=$vid&start=${startSeconds.toInt()}")
        }
        return view
    }
}

object PhantomRenderEngine {
    private var customHttpClient: PhantomHttpClient? = null
    private val EMPTY_BYTES = ByteArray(0)
    private val NO_CONTENT_HEADERS = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Cache-Control" to "no-store"
    )

    fun init(client: PhantomHttpClient) {
        customHttpClient = client
    }

    private val defaultHttpClient by lazy {
        PhantomHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val httpClient: PhantomHttpClient
        get() = customHttpClient ?: defaultHttpClient

    private const val MAX_CSS_CACHE_ENTRIES = 10
    private val cssCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    @Volatile
    var isBackgroundMode: Boolean = false

    fun clearCache() {
        cssCache.clear()
    }

    val CSS_RULES: String get() = PlayerWebAssets.getCssRules()


    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url.toString()
        val reqType = PhantomConfig.classifyRequestUrl(url, isBackgroundMode)
        if (reqType == 0) return null

        if (reqType == 4) {
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                204,
                "No Content",
                NO_CONTENT_HEADERS,
                java.io.ByteArrayInputStream(EMPTY_BYTES)
            )
        }

        if (request.method != "GET") return null

        if (reqType == 1) {
            val html = PlayerWebAssets.getHtml()
            val bytes = html.toByteArray(Charsets.UTF_8)
            val headers = mapOf(
                "Content-Type" to "text/html; charset=utf-8",
                "Access-Control-Allow-Origin" to "*",
                "Cache-Control" to "no-store, no-cache, must-revalidate"
            )
            return WebResourceResponse("text/html", "utf-8", 200, "OK", headers, java.io.ByteArrayInputStream(bytes))
        }

        val isEmbedHtml = (reqType == 2)
        val isPlayerCss = (reqType == 3)

        try {
            if (isPlayerCss) {
                val cached = cssCache[url]
                if (cached != null) {
                    val headers = mapOf(
                        "Content-Type" to "text/css; charset=utf-8",
                        "Access-Control-Allow-Origin" to "*"
                    )
                    return WebResourceResponse("text/css", "utf-8", 200, "OK", headers, java.io.ByteArrayInputStream(cached))
                }
            }

            val reqBuilder = HttpRequest.Builder()
                .url(url)
                .cacheControl(HttpCacheControl.FORCE_NETWORK)
            for ((k, v) in request.requestHeaders) {
                // Strip Accept-Encoding and conditional cache headers so YouTube always returns 200 OK body
                val lower = k.lowercase()
                if (lower != "accept-encoding" &&
                    lower != "if-none-match" &&
                    lower != "if-modified-since" &&
                    lower != "cache-control" &&
                    lower != "pragma"
                ) {
                    reqBuilder.header(k, v)
                }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null

                if (isPlayerCss) {
                    val rawCss = resp.body?.string() ?: ""
                    val modifiedCss = rawCss + "\n\n/* Phantom Clean Engine */\n" + CSS_RULES
                    val bytes = modifiedCss.toByteArray(Charsets.UTF_8)
                    if (cssCache.size >= MAX_CSS_CACHE_ENTRIES) {
                        cssCache.clear()
                    }
                    cssCache[url] = bytes
                    val headers = mapOf(
                        "Content-Type" to "text/css; charset=utf-8",
                        "Access-Control-Allow-Origin" to "*"
                    )
                    return WebResourceResponse("text/css", "utf-8", 200, "OK", headers, java.io.ByteArrayInputStream(bytes))
                }

                if (isEmbedHtml) {
                    val rawHtml = resp.body?.string() ?: ""
                    val styleNonceMatch = Regex("""<style[^>]*nonce=["']([^"']+)["']""").find(rawHtml)
                        ?: Regex("""nonce=["']([^"']+)["']""").find(rawHtml)
                    val styleNonce = styleNonceMatch?.groupValues?.get(1) ?: ""
                    val styleNonceAttr = if (styleNonce.isNotEmpty()) " nonce=\"$styleNonce\"" else ""

                    val scriptNonceMatch = Regex("""<script[^>]*nonce=["']([^"']+)["']""").find(rawHtml)
                        ?: Regex("""nonce=["']([^"']+)["']""").find(rawHtml)
                    val scriptNonce = scriptNonceMatch?.groupValues?.get(1) ?: ""
                    val scriptNonceAttr = if (scriptNonce.isNotEmpty()) " nonce=\"$scriptNonce\"" else ""

                    val styleToInject = "<style id=\"phantom-clean-engine\"$styleNonceAttr>$CSS_RULES</style>"
                    val scriptBody = PlayerWebAssets.getCleanEngineScript()
                    val scriptToInject = "<script id=\"phantom-clean-script\"$scriptNonceAttr>$scriptBody</script>"

                    val payload = styleToInject + scriptToInject
                    val headOpenMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(rawHtml)
                    val modifiedHtml = when {
                        headOpenMatch != null ->
                            rawHtml.replaceRange(headOpenMatch.range, "${headOpenMatch.value}$payload")
                        rawHtml.contains("</head>") -> rawHtml.replace("</head>", "$payload</head>")
                        rawHtml.contains("<body") -> rawHtml.replace("<body", "$payload<body")
                        else -> payload + rawHtml
                    }

                    val bytes = modifiedHtml.toByteArray(Charsets.UTF_8)
                    val headers = mutableMapOf<String, String>()
                    for ((k, v) in resp.headers) {
                        val lower = k.lowercase()
                        // Strip CSP and encoding headers so injected styles and scripts run unhindered
                        if (lower != "content-encoding" &&
                            lower != "content-length" &&
                            !lower.contains("content-security-policy") &&
                            !lower.contains("x-content-security-policy") &&
                            !lower.contains("x-webkit-csp")
                        ) {
                            headers[k] = v
                        }
                    }
                    headers["Content-Type"] = "text/html; charset=utf-8"
                    headers["Access-Control-Allow-Origin"] = "*"
                    return WebResourceResponse("text/html", "utf-8", 200, "OK", headers, java.io.ByteArrayInputStream(bytes))
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("PhantomCleanEngine", "Intercept error for $url", e)
        }

        return null
    }
}
