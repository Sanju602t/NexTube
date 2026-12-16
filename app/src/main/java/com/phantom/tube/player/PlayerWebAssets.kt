package com.phantom.tube.player

import com.phantom.tube.core.config.PhantomConfig

/**
 * In-memory HTML, CSS, and JavaScript payloads injected into the WebView player
 * by [PhantomRenderEngine].
 */
object PlayerWebAssets {

    fun getHtml(): String {
        return if (PhantomConfig.isLocked()) LOCKED_ENGINE_HTML else RAW_ENGINE_HTML
    }

    fun getCssRules(): String {
        return if (PhantomConfig.isLocked()) "" else RAW_CSS_RULES
    }

    fun getCleanEngineScript(): String {
        return if (PhantomConfig.isLocked()) "" else RAW_CLEAN_SCRIPT
    }

    private const val LOCKED_ENGINE_HTML = """
<!DOCTYPE html>
<html>
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <title>Pembaruan Diperlukan</title>
    <style>
        body {
            background-color: #0F0F0F;
            color: #FFFFFF;
            display: flex;
            align-items: center;
            justify-content: center;
            height: 100vh;
            margin: 0;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            text-align: center;
            padding: 24px;
            box-sizing: border-box;
        }
        .box {
            background: #1B1B1E;
            border-radius: 16px;
            padding: 28px 20px;
            max-width: 320px;
            border: 1px solid #333;
        }
        h2 { color: #FF0000; margin: 0 0 10px 0; font-size: 19px; }
        p { color: #AAAAAA; font-size: 13px; line-height: 1.5; margin: 0; }
    </style>
</head>
<body>
    <div class="box">
        <h2>Pembaruan Diperlukan</h2>
        <p>Versi aplikasi ini sudah tidak didukung atau integritas aplikasi telah dimodifikasi.<br><br>Silakan perbarui ke versi resmi untuk melanjutkan.</p>
    </div>
</body>
</html>
"""

    private const val RAW_ENGINE_HTML_A = """
<!DOCTYPE html>
<html>
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
    <title>Phantom Engine</title>
    <!-- Warm the player hosts while the engine HTML is still parsing, so the
         iframe API + embed + thumbnail requests skip DNS/TLS setup latency. -->
    <link rel="preconnect" href="https://www.youtube.com">
    <link rel="preconnect" href="https://www.google.com">
    <link rel="preconnect" href="https://i.ytimg.com" crossorigin>
    <link rel="dns-prefetch" href="https://googlevideo.com">
    <link rel="dns-prefetch" href="https://www.gstatic.com">
    <style>
        html, body {
            margin: 0;
            padding: 0;
            width: 100vw;
            height: 100vh;
            background-color: #000000;
            overflow: hidden;
            -webkit-user-select: none;
            user-select: none;
            -webkit-tap-highlight-color: transparent;
        }
        iframe {
            position: fixed !important;
            top: 0 !important;
            left: 0 !important;
            right: 0 !important;
            bottom: 0 !important;
            width: 100vw !important;
            height: 100vh !important;
            border: 0 !important;
            outline: 0 !important;
            pointer-events: none;
        }
        .phantom-active-player {
            position: fixed !important;
            top: 0 !important;
            left: 0 !important;
            right: 0 !important;
            bottom: 0 !important;
            width: 100vw !important;
            height: 100vh !important;
            opacity: 0.999 !important;
            z-index: 1 !important;
            border: 0 !important;
            pointer-events: none;
        }
        .phantom-preload-player {
            position: fixed !important;
            top: 0 !important;
            left: 0 !important;
            right: auto !important;
            bottom: auto !important;
            width: 2px !important;
            height: 2px !important;
            opacity: 0.01 !important;
            pointer-events: none !important;
            z-index: -1 !important;
            border: 0 !important;
        }
        #phantom-fallback-video {
            position: fixed !important;
            top: 0 !important;
            left: 0 !important;
            width: 100vw !important;
            height: 100vh !important;
            background: #000 !important;
            object-fit: contain !important;
            z-index: 5 !important;
        }
        #phantom-fallback-video.phantom-short {
            object-fit: cover !important;
        }
        body.phantom-collapsed iframe {
            width: 1px !important;
            height: 1px !important;
            right: auto !important;
            bottom: auto !important;
            overflow: hidden !important;
            contain: strict !important;
        }
        body.phantom-collapsed #phantom-fallback-video {
            width: 1px !important;
            height: 1px !important;
            opacity: 0 !important;
            pointer-events: none !important;
        }
    </style>
    <script>
        try {
            Object.defineProperty(document, 'hidden', {
                get: function() { return false; },
                configurable: true
            });
            Object.defineProperty(document, 'visibilityState', {
                get: function() { return 'visible'; },
                configurable: true
            });
            Object.defineProperty(document, 'webkitVisibilityState', {
                get: function() { return 'visible'; },
                configurable: true
            });
            Object.defineProperty(document, 'webkitHidden', {
                get: function() { return false; },
                configurable: true
            });
        } catch(e) {}

        window.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
        document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
        window.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
        document.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
        window.addEventListener('blur', function(e) { e.stopImmediatePropagation(); }, true);
        window.addEventListener('pagehide', function(e) { e.stopImmediatePropagation(); }, true);
        window.addEventListener('freeze', function(e) { e.stopImmediatePropagation(); }, true);
    </script>
</head>
<body>
    <div id="player"></div>

    <script>
        var player = null;
        var timeTicker = null;
        var isBackgroundMode = false;
        var keepLightweightTicker = false;
        var lastReportedYtState = -999;
        var desiredPlayState = null;
        var stateSyncTimer = null;
        var currentFadeVolume = 1.0;
        var sleepFadeFactor = 1.0;
        var fadeTimerId = null;
        var activeFadeSeq = 0;
        var pendingFadeInOnPlay = false;

        var urlParams = new URLSearchParams(window.location.search);
        var initialVideoId = urlParams.get('v') || '';
        var initialStartSeconds = parseFloat(urlParams.get('start') || '0');
        var activeVideoId = initialVideoId;
        var pendingVideoId = null;
        var pendingStartSeconds = 0;
        window.__phantomPlayerReady = false;
        var preloadSlots = {};
        var preloadSeq = 0;
        var maxPreviousCache = 2;
        var preloadTtlMs = 180000;
        var pendingPreload = null;
        var preloadCreateTimer = null;
        var fallbackVideo = null;

        var tag = document.createElement('script');
        tag.async = true;
        tag.src = "https://www.youtube.com/iframe_api";
        tag.onerror = function() {
            if (window.PhantomBridge) {
                window.PhantomBridge.onError(999);
            }
        };
        var firstScriptTag = document.getElementsByTagName('script')[0];
        firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

        function activeIframe() {
            try {
                if (player && typeof player.getIframe === 'function') {
                    var f = player.getIframe();
                    if (f) return f;
                }
            } catch(e) {}
            return document.querySelector('iframe.phantom-active-player');
        }

        function markActiveIframe(frame) {
            try {
                if (!frame) return;
                frame.classList.remove('phantom-preload-player');
                frame.classList.add('phantom-active-player');
                frame.style.cssText = '';
            } catch(e) {}
        }

        function markPreloadIframe(frame) {
            try {
                frame.classList.remove('phantom-active-player');
                frame.classList.add('phantom-preload-player');
                frame.style.cssText = 'position:fixed;left:0;top:0;width:2px;height:2px;opacity:0.01;pointer-events:none;';
            } catch(e) {}
        }

        function restoreActiveIframe() {
            try {
                if (fallbackVideo) return;
                markActiveIframe(activeIframe());
            } catch(e) {}
        }

        function destroyFallbackVideo() {
            try {
                var v = fallbackVideo;
                fallbackVideo = null;
                if (v) {
                    try { v.pause(); } catch(e) {}
                    try { v.removeAttribute('src'); v.load(); } catch(e) {}
                    try { if (v.parentNode) v.parentNode.removeChild(v); } catch(e) {}
                }
            } catch(e) {}
        }

        function destroyPreloadSlot(key) {
            var slot = preloadSlots[key];
            if (!slot) return;
            delete preloadSlots[key];
            try { if (slot.player && typeof slot.player.destroy === 'function') slot.player.destroy(); } catch(e) {}
            try { if (slot.iframe && slot.iframe.parentNode) slot.iframe.parentNode.removeChild(slot.iframe); } catch(e) {}
        }

        function createPreloadSlot(id, isPrevious) {
            try {
                if (!window.YT || !YT.Player) return;
                if (preloadSlots[id]) return;
                var seq = ++preloadSeq;
                var el = document.createElement('div');
                el.id = 'phantom-preload-' + seq;
                el.style.cssText = 'position:fixed;left:0;top:0;width:2px;height:2px;opacity:0;pointer-events:none;overflow:hidden;';
                document.body.appendChild(el);
                var slot = { player: null, iframe: null, ready: false, ts: Date.now(), previous: !!isPrevious };
                preloadSlots[id] = slot;
                var p = new YT.Player(el.id, {
                    videoId: id,
                    playerVars: {
                        'autoplay': 0,
                        'controls': 0,
                        'disablekb': 1,
                        'fs': 0,
                        'modestbranding': 1,
                        'rel': 0,
                        'iv_load_policy': 3,
                        'playsinline': 1,
                        'enablejsapi': 1,
                        'mute': 1,
                        'origin': 'https://appassets.androidplatform.net'
                    },
                    events: {
                        'onReady': function(ev) {
                            try {
                                slot.ready = true;
                                if (ev && ev.target) {
                                    var tp = ev.target;
                                    try { tp.mute(); } catch(e) {}
                                    try {
                                        var f = tp.getIframe ? tp.getIframe() : null;
                                        if (f) { slot.iframe = f; markPreloadIframe(f); }
                                    } catch(e) {}
                                    // Do NOT start hidden playback here: it steals bandwidth and
                                    // decoder time from the active reel and makes the visible
                                    // video start later. A ready hidden iframe is enough.
                                }
                            } catch(e) {}
                        },
                        'onStateChange': onPlayerStateChange,
                        'onError': onPlayerError
                    }
                });
                slot.player = p;
                try {
                    var frame = p && p.getIframe ? p.getIframe() : null;
                    if (frame) { slot.iframe = frame; markPreloadIframe(frame); }
                } catch(e) {}
            } catch(e) {}
        }

        window.preloadShorts = function(ids, keepPrev) {
            try {
                maxPreviousCache = (typeof keepPrev === 'number') ? keepPrev : 2;
                var list = ids || [];
                if (!window.YT || !YT.Player || !window.__phantomPlayerReady) {
                    // Player/API not up yet: keep the request and run it once the engine is ready.
                    pendingPreload = { ids: list, keepPrev: maxPreviousCache };
                    return;
                }
                pendingPreload = null;
                applyPreloadShorts(list);
            } catch(e) {}
        };

        window.clearPreloadShorts = function() {
            try {
                if (preloadCreateTimer) { clearTimeout(preloadCreateTimer); preloadCreateTimer = null; }
                pendingPreload = null;
                var keys = Object.keys(preloadSlots);
                for (var i = 0; i < keys.length; i++) destroyPreloadSlot(keys[i]);
            } catch(e) {}
        };

        function applyPreloadShorts(list) {
            if (!window.YT || !YT.Player) return;
            var wanted = {};
            var toCreate = [];
            for (var i = 0; i < list.length; i++) {
                var id = list[i];
                if (!id || id === activeVideoId) continue;
                wanted[id] = true;
                if (preloadSlots[id] && preloadSlots[id].player) {
                    preloadSlots[id].ts = Date.now();
                    preloadSlots[id].previous = false;
                } else {
                    toCreate.push(id);
                }
            }
            var now = Date.now();
            var keys = Object.keys(preloadSlots);
            var prevKept = 0;
            keys.sort(function(a, b) { return (preloadSlots[b].ts || 0) - (preloadSlots[a].ts || 0); });
            for (var k = 0; k < keys.length; k++) {
                var key = keys[k];
                var slot = preloadSlots[key];
                if (!slot) continue;
                if (wanted[key]) continue;
                if (key === activeVideoId) {
                    destroyPreloadSlot(key);
                    continue;
                }
                if (slot.previous && now - (slot.ts || 0) <= preloadTtlMs && prevKept < maxPreviousCache) {
                    prevKept++;
                    continue;
                }
                destroyPreloadSlot(key);
            }
            // Create the hidden players one by one so the active reel keeps the network
            // and CPU first instead of racing four cold iframes at the same moment.
            if (preloadCreateTimer) { clearTimeout(preloadCreateTimer); preloadCreateTimer = null; }
            var nextIndex = 0;
            function createNext() {
                preloadCreateTimer = null;
                if (nextIndex >= toCreate.length) return;
                var nextId = toCreate[nextIndex++];
                if (!preloadSlots[nextId] && nextId !== activeVideoId) createPreloadSlot(nextId, false);
                if (nextIndex < toCreate.length) preloadCreateTimer = setTimeout(createNext, 220);
            }
            if (toCreate.length > 0) preloadCreateTimer = setTimeout(createNext, 80);
        }

        function swapToPreloaded(videoId, startSec) {
            var slot = preloadSlots[videoId];
            if (!slot || !slot.player) return false;
            delete preloadSlots[videoId];
            var oldPlayer = player;
            var oldId = activeVideoId;
            try {
                if (oldPlayer && oldId && oldId !== videoId) {
                    try { if (typeof oldPlayer.pauseVideo === 'function') oldPlayer.pauseVideo(); } catch(e) {}
                    var oldFrame = null;
                    try { oldFrame = oldPlayer.getIframe ? oldPlayer.getIframe() : null; } catch(e) {}
                    if (oldFrame) {
                        oldFrame.classList.remove('phantom-active-player');
                        oldFrame.classList.add('phantom-preload-player');
                    }
                    preloadSlots[oldId] = { player: oldPlayer, iframe: oldFrame, ready: true, ts: Date.now(), previous: true };
                }
            } catch(e) {}
            player = slot.player;
            try {
                var newFrame = slot.iframe || (player.getIframe ? player.getIframe() : null);
                if (newFrame) {
                    slot.iframe = newFrame;
                    markActiveIframe(newFrame);
                }
            } catch(e) {}
            cancelAudioFade();
            sleepFadeFactor = 1.0;
            activeVideoId = videoId;
            lastReportedYtState = -999;
            desiredPlayState = null;
            pendingFadeInOnPlay = true;
            if (stateSyncTimer) {
                clearTimeout(stateSyncTimer);
                stateSyncTimer = null;
            }
            stopTimeTicker();
            try { if (player.setSize) player.setSize(window.innerWidth, window.innerHeight); } catch(e) {}
            try { if (player.unMute) player.unMute(); } catch(e) {}
            try { if (player.seekTo && startSec > 0.5) player.seekTo(startSec, true); } catch(e) {}
            try { if (player.playVideo) player.playVideo(); } catch(e) {}
            applyHostVolume(0.0);
            ensureHostAudioFull();
            startTimeTicker();
            setTimeout(sendStoryboard, 1500);
            lastAudioTracksJson = '';
            setTimeout(reportAudioTracks, 900);
            setTimeout(reportAudioTracks, 2200);
            return true;
        }

        window.playDirectStream = function(url, videoId, startSec, opts) {
            try {
                var isShort = !!(opts && opts.short);
                destroyFallbackVideo();
                try { if (player && typeof player.pauseVideo === 'function') player.pauseVideo(); } catch(e) {}
                try {
                    var af = activeIframe();
                    if (af) {
                        af.classList.remove('phantom-active-player');
                        af.classList.add('phantom-preload-player');
                    }
                } catch(e) {}
                activeVideoId = videoId;
                lastReportedYtState = -999;
                desiredPlayState = true;
                pendingFadeInOnPlay = !isShort;
                cancelAudioFade();
                sleepFadeFactor = 1.0;
                var v = document.createElement('video');
                v.id = 'phantom-fallback-video';
                if (isShort) v.className = 'phantom-short';
                v.setAttribute('playsinline', '');
                v.playsInline = true;
                v.preload = 'auto';
                v.controls = false;
                v.src = url;
                v.volume = Math.max(0, Math.min(1, currentFadeVolume * sleepFadeFactor));
                fallbackVideo = v;
                document.body.appendChild(v);
                v.addEventListener('loadedmetadata', function() {
                    if (fallbackVideo !== v) return;
                    if (startSec > 0.5) { try { v.currentTime = startSec; } catch(e) {} }
                });
                v.addEventListener('playing', function() {
                    if (fallbackVideo !== v) return;
                    try { v.muted = false; } catch(e) {}
                    if (isShort) { v.volume = Math.max(0, Math.min(1, currentFadeVolume * sleepFadeFactor)); }
                    if (window.PhantomBridge) window.PhantomBridge.onStateChange(1);
                    startTimeTicker();
                    if (pendingFadeInOnPlay) {
                        pendingFadeInOnPlay = false;
                        startVolumeFade(1.0, 350);
                    }
                });
                v.addEventListener('waiting', function() {
                    if (fallbackVideo !== v) return;
                    if (window.PhantomBridge) window.PhantomBridge.onStateChange(3);
                });
                v.addEventListener('pause', function() {
                    if (fallbackVideo !== v || v.ended) return;
                    if (window.PhantomBridge) window.PhantomBridge.onStateChange(2);
                });
                v.addEventListener('ended', function() {
                    if (fallbackVideo !== v) return;
                    stopTimeTicker();
                    if (window.PhantomBridge) window.PhantomBridge.onStateChange(0);
                });
                v.addEventListener('error', function() {
                    if (fallbackVideo !== v) return;
                    if (window.PhantomBridge) window.PhantomBridge.onError(150);
                });
                v.addEventListener('timeupdate', function() {
                    if (fallbackVideo === v) syncTimeSnapshot();
                });
                var pr = v.play();
                if (pr && typeof pr.catch === 'function') {
                    pr.catch(function() {
                        if (fallbackVideo !== v) return;
                        if (window.PhantomBridge) window.PhantomBridge.onError(150);
                    });
                }
                startTimeTicker();
            } catch(e) {
                if (window.PhantomBridge) window.PhantomBridge.onError(150);
            }
        };

        function onYouTubeIframeAPIReady() {
            var playerConfig = {
                height: '100%',
                width: '100%',
                playerVars: {
                    'autoplay': 1,
                    'controls': 0,
                    'disablekb': 1,
                    'fs': 0,
                    'modestbranding': 1,
                    'rel': 0,
                    'iv_load_policy': 3,
                    'playsinline': 1,
                    'enablejsapi': 1,
                    'showinfo': 0,
                    'autohide': 1,
                    'cc_load_policy': 0,
                    'cc_lang_pref': 'id',
                    'origin': 'https://appassets.androidplatform.net',
                    'widget_referrer': 'https://appassets.androidplatform.net'
                },
                events: {
                    'onReady': onPlayerReady,
                    'onStateChange': onPlayerStateChange,
                    'onError': onPlayerError
                }
            };

            if (initialVideoId && initialVideoId.length > 2) {
                playerConfig.videoId = initialVideoId;
                if (initialStartSeconds > 0) {
                    playerConfig.playerVars.start = Math.floor(initialStartSeconds);
                }
            }

            player = new YT.Player('player', playerConfig);
            try {
                var mainFrame = player.getIframe();
                if (mainFrame) markActiveIframe(mainFrame);
            } catch(e) {}
        }

        window.addEventListener('resize', function() {
            try {
                if (player && typeof player.setSize === 'function') {
                    player.setSize(window.innerWidth, window.innerHeight);
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({ type: 'PHANTOM_CLEAN' }, '*');
                }
            } catch(e) {}
        });

        var lastAudioTracksJson = '';
        var lastSentAudioJson = '';
        var lastCapturedMediaKey = '';

        function phantomNameText(dn) {
            if (!dn) return '';
            if (typeof dn === 'string') return dn;
            if (dn.simpleText) return dn.simpleText;
            if (dn.runs) return dn.runs.map(function(r) { return r.text || ''; }).join('');
            return '';
        }

        // Newer YouTube audio track ids look like "251;Cg8KBWFjb250...": an itag plus
        // URL-safe base64 protobuf xtags with lang=.. and acont=.. (original/dubbed).
        // Decode them so the app can show real language names (Hindi, English, ...).
        function phantomBase64Bytes(raw) {
            try {
                var t = String(raw || '').replace(/-/g, '+').replace(/_/g, '/').replace(/[^A-Za-z0-9+/=]/g, '');
                if (!t) return [];
                while (t.length % 4) t += '=';
                var bin = atob(t);
                var out = [];
                for (var i = 0; i < bin.length; i++) out.push(bin.charCodeAt(i));
                return out;
            } catch (e) { return []; }
        }
        function phantomBytesText(bytes) {
            var s = '';
            for (var i = 0; i < bytes.length; i++) {
                if (bytes[i] < 32 || bytes[i] > 126) return '';
                s += String.fromCharCode(bytes[i]);
            }
            return s;
        }
        function phantomReadVarint(b, i) {
            var r = 0, m = 1, c;
            do {
                if (i >= b.length) return null;
                c = b[i++];
                r += (c & 127) * m;
                m *= 128;
            } while (c & 128);
            return { value: r, next: i };
        }
        function phantomXtagsInfo(raw) {
            var res = { lang: '', acont: '' };
            if (!raw) return res;
            var s = String(raw).trim();
            var semi = s.indexOf(';');
            if (semi > 0 && /^[0-9A-Za-z]+$/.test(s.substring(0, semi))) s = s.substring(semi + 1);
            if (!s) return res;
            if (s.indexOf('=') >= 0) {
                var parts = s.replace(/^[?]+/, '').split(/[:&,;]/);
                for (var p = 0; p < parts.length; p++) {
                    var kv = parts[p].split('=');
                    if (kv.length !== 2) continue;
                    var k = kv[0].trim().toLowerCase(), v = kv[1].trim();
                    if (k === 'lang' && !res.lang) res.lang = v;
                    if (k === 'acont' && !res.acont) res.acont = v;
                }
                if (res.lang || res.acont) return res;
            }
            var bytes = phantomBase64Bytes(s);
            if (!bytes.length) return res;
            function scan(b, depth) {
                var i = 0;
                while (i < b.length) {
                    var t = phantomReadVarint(b, i);
                    if (!t) break;
                    i = t.next;
                    var wt = t.value & 7, field = Math.floor(t.value / 8);
                    if (wt === 2) {
                        var l = phantomReadVarint(b, i);
                        if (!l) break;
                        i = l.next;
                        if (i + l.value > b.length) break;
                        var sub = b.slice(i, i + l.value);
                        i += l.value;
                        if (field === 1) {
                            // StreamTag { key = 1, value = 2 }
                            var j = 0, key = '', val = '', isPair = false;
                            while (j < sub.length) {
                                var t2 = phantomReadVarint(sub, j);
                                if (!t2) break;
                                j = t2.next;
                                var wt2 = t2.value & 7, f2 = Math.floor(t2.value / 8);
                                if (wt2 === 2) {
                                    var l2 = phantomReadVarint(sub, j);
                                    if (!l2) break;
                                    j = l2.next;
                                    if (j + l2.value > sub.length) break;
                                    var txt = phantomBytesText(sub.slice(j, j + l2.value));
                                    j += l2.value;
                                    if (f2 === 1) key = txt;
                                    else if (f2 === 2) { val = txt; isPair = true; }
                                } else if (wt2 === 0) {
                                    var v2 = phantomReadVarint(sub, j);
                                    if (!v2) break;
                                    j = v2.next;
                                } else if (wt2 === 5) j += 4;
                                else if (wt2 === 1) j += 8;
                                else break;
                            }
                            if (isPair && key && val) {
                                var kl = key.toLowerCase();
                                if (kl === 'lang' && !res.lang) res.lang = val;
                                else if (kl === 'acont' && !res.acont) res.acont = val;
                            } else if (depth < 4) {
                                scan(sub, depth + 1);
                            }
                        } else if (depth < 4) {
                            scan(sub, depth + 1);
                        }
                    } else if (wt === 0) {
                        var v = phantomReadVarint(b, i);
                        if (!v) break;
                        i = v.next;
                    } else if (wt === 5) i += 4;
                    else if (wt === 1) i += 8;
                    else break;
                }
            }
            scan(bytes, 0);
            return res;
        }

        // Real audio language names live on each audio format (audioTrack.displayName).
        function collectAudioMeta(pr) {
            var map = {};
            try {
                var sd = pr && pr.streamingData;
                var af = (sd && sd.adaptiveFormats) || [];
                for (var i = 0; i < af.length; i++) {
                    var f = af[i] || {};
                    if ((f.mimeType || '').indexOf('audio/') !== 0) continue;
                    var at = f.audioTrack || {};
                    var tid = at.id || '';
                    var xt = phantomXtagsInfo(f.xtags || '');
                    var base = (tid.split('.')[0] || f.language || xt.lang || '').toLowerCase();
                    var alt = (xt.lang || '').toLowerCase();
                    if (!base && !alt && !tid) continue;
                    var label = phantomNameText(at.displayName);
                    var keys = [base, alt];
                    for (var k = 0; k < keys.length; k++) {
                        var mk = keys[k];
                        if (!mk) continue;
                        var prev = map[mk] || {};
                        map[mk] = {
                            label: label || prev.label || '',
                            isDefault: prev.isDefault || !!at.audioIsDefault,
                            id: prev.id || tid,
                            acont: xt.acont || prev.acont || ''
                        };
                    }
                }
            } catch(e) {}
            return map;
        }

        // Share the playing stream URLs + track names with the app so downloads use
        // the same signed stream that already plays on this device.
        function reportCapturedMedia() {
            try {
                if (!player || typeof player.getPlayerResponse !== 'function') return;
                var pr = player.getPlayerResponse();
                if (!pr || !pr.streamingData) return;
                var vd = (typeof player.getVideoData === 'function') ? player.getVideoData() : null;
                var vid = (vd && vd.video_id) ? vd.video_id : activeVideoId;
                if (!vid) return;
                var sd = pr.streamingData;
                var af = sd.adaptiveFormats || [];
                var fm = sd.formats || [];
                var meta = collectAudioMeta(pr);
                var audio = [];
                var tracks = [];
                var seenTrack = {};
                for (var i = 0; i < af.length; i++) {
                    var f = af[i] || {};
                    var mime = f.mimeType || '';
                    if (mime.indexOf('audio/') !== 0) continue;
                    var url = f.url || '';
                    if (!url) continue;
                    var at = f.audioTrack || {};
                    var tid = at.id || '';
                    var xt = phantomXtagsInfo(f.xtags || '');
                    var base = ((tid.split('.')[0]) || f.language || xt.lang || '').toLowerCase();
                    var lbl = phantomNameText(at.displayName) || (meta[base] && meta[base].label) || (meta[(xt.lang || '').toLowerCase()] && meta[(xt.lang || '').toLowerCase()].label) || '';
                    audio.push({
                        id: tid,
                        languageCode: base,
                        label: lbl,
                        url: url,
                        mimeType: mime.split(';')[0],
                        contentLength: Number(f.contentLength || 0),
                        bitrate: Number(f.bitrate || 0),
                        isDefault: !!at.audioIsDefault
                    });
                    var bkey = base || tid;
                    if (bkey && !seenTrack[bkey]) {
                        seenTrack[bkey] = true;
                        tracks.push({
                            id: tid || bkey,
                            languageCode: base,
                            label: lbl,
                            isDefault: !!at.audioIsDefault || tracks.length === 0
                        });
                    }
                }
                var video = [];
                for (var j = 0; j < fm.length; j++) {
                    var v = fm[j] || {};
                    if ((v.mimeType || '').indexOf('video/mp4') !== 0) continue;
                    if (!v.url) continue;
                    video.push({
                        itag: Number(v.itag || 0),
                        qualityLabel: v.qualityLabel || '',
                        url: v.url,
                        mimeType: 'video/mp4',
                        contentLength: Number(v.contentLength || 0)
                    });
                }
                if (audio.length === 0 && video.length === 0) return;
                var renderer = pr.captions && pr.captions.playerCaptionsTracklistRenderer;
                var capTracks = (renderer && renderer.audioTracks) || [];
                if (capTracks.length > 0) {
                    var defIdx = (typeof renderer.defaultAudioTrackIndex === 'number') ? renderer.defaultAudioTrackIndex : 0;
                    var named = [];
                    for (var k = 0; k < capTracks.length; k++) {
                        var atk = capTracks[k] || {};
                        var id2 = atk.audioTrackId || atk.id || '';
                        if (!id2) continue;
                        var xt2 = phantomXtagsInfo(id2);
                        var base2 = (xt2.lang || id2.split('.')[0] || '').toLowerCase();
                        var lbl2 = phantomNameText(atk.displayName) || (meta[base2] && meta[base2].label) || '';
                        named.push({ id: id2, languageCode: base2, label: lbl2, isDefault: k === defIdx });
                    }
                    if (named.length > 0) tracks = named;
                }
                var payload = {
                    videoId: vid,
                    userAgent: (typeof navigator !== 'undefined' && navigator.userAgent) ? navigator.userAgent : '',
                    tracks: tracks,
                    audio: audio,
                    video: video
                };
                var json2 = JSON.stringify(payload);
                if (json2 === lastCapturedMediaKey) return;
                lastCapturedMediaKey = json2;
                if (window.PhantomBridge && typeof window.PhantomBridge.onMediaStreams === 'function') {
                    window.PhantomBridge.onMediaStreams(json2);
                }
            } catch(e) {}
        }

        function reportAudioTracks() {
            try {
                if (!player || typeof player.getPlayerResponse !== 'function') return;
                var pr = player.getPlayerResponse();
                if (!pr) return;
                reportCapturedMedia();
                var audioMeta = collectAudioMeta(pr);
                if (!pr.captions || !pr.captions.playerCaptionsTracklistRenderer) return;
                var renderer = pr.captions.playerCaptionsTracklistRenderer;
                var tracks = renderer.audioTracks || [];
                if (!tracks || tracks.length === 0) return;
                var captionTracks = renderer.captionTracks || [];
                var defaultIdx = (typeof renderer.defaultAudioTrackIndex === 'number') ? renderer.defaultAudioTrackIndex : 0;
                var out = [];
                for (var i = 0; i < tracks.length; i++) {
                    var at = tracks[i] || {};
                    var id = at.audioTrackId || at.id || '';
                    if (!id) continue;
                    var xt3 = phantomXtagsInfo(id);
                    var label = phantomNameText(at.displayName);
                    var lang = at.languageCode || xt3.lang || '';
                    if (!lang && id) {
                        var pre2 = id.split('.')[0];
                        if (pre2 && pre2.length <= 8 && /^[A-Za-z]{2,3}/.test(pre2)) lang = pre2;
                    }
                    var metaEntry = audioMeta[(lang || '').toLowerCase()] || audioMeta[(xt3.lang || '').toLowerCase()] || audioMeta[(id.split('.')[0] || '').toLowerCase()];
                    if (!label && metaEntry && metaEntry.label) label = metaEntry.label;
                    if (!label) {
                        var idxs = at.captionTrackIndices || [];
                        if (idxs.length > 0 && captionTracks[idxs[0]]) {
                            var ct = captionTracks[idxs[0]];
                            if (ct.name) {
                                if (ct.name.simpleText) label = ct.name.simpleText;
                                else if (ct.name.runs) label = ct.name.runs.map(function(r){return r.text || '';}).join('');
                            }
                            if (!lang && ct.languageCode) lang = ct.languageCode;
                        }
                    }
                    if (!label) label = lang || id;
                    out.push({ id: id, label: label, languageCode: lang, isDefault: i === defaultIdx });
                }
                if (out.length === 0) return;
                var json = JSON.stringify(out);
                if (json === lastAudioTracksJson) return;
                lastAudioTracksJson = json;
                if (window.PhantomBridge && typeof window.PhantomBridge.onAudioTracks === 'function') {
                    window.PhantomBridge.onAudioTracks(json);
                }
                lastSentAudioJson = json;
            } catch(e) {}
        }

        window.requestAudioTracks = function() {
            try {
                lastAudioTracksJson = '';
                lastSentAudioJson = '';
                lastCapturedMediaKey = '';
                reportAudioTracks();
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({ type: 'PHANTOM_REQUEST_AUDIO_TRACKS' }, '*');
                }
            } catch(e) {}
        };

        window.setAudioTrack = function(trackId) {
            try {
                if (!trackId) return;
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({
                        type: 'PHANTOM_SET_AUDIO_TRACK',
                        id: String(trackId)
                    }, '*');
                }
            } catch(e) {}
        };
"""
    private const val RAW_ENGINE_HTML_B = """

        function sendStoryboard() {
            try {
                if (player && typeof player.getPlayerResponse === 'function') {
                    var pr = player.getPlayerResponse();
                    if (pr && pr.storyboards && pr.storyboards.playerStoryboardSpecRenderer) {
                        var s = pr.storyboards.playerStoryboardSpecRenderer.spec;
                        if (s && window.PhantomBridge && typeof window.PhantomBridge.onStoryboardSpec === 'function') {
                            window.PhantomBridge.onStoryboardSpec(s);
                        }
                    }
                    if (pr) {
                        var es = pr.endscreen || (pr.playerOverlays && pr.playerOverlays.playerOverlayRenderer && pr.playerOverlays.playerOverlayRenderer.endscreen) || (pr.overlay && pr.overlay.playerOverlayRenderer && pr.overlay.playerOverlayRenderer.endscreen);
                        var renderer = es ? (es.endscreenRenderer || es) : null;
                        var elements = renderer ? (renderer.elements || []) : [];
                        if (elements.length > 0) {
                            var items = [];
                            for (var i = 0; i < elements.length; i++) {
                                var elem = elements[i].endscreenElementRenderer || elements[i];
                                var ep = elem.endpoint && elem.endpoint.watchEndpoint;
                                var vidId = ep ? ep.videoId : '';
                                if (!vidId || vidId === activeVideoId) continue;
                                if (items.some(function(it){ return it.id === vidId; })) continue;
                                var title = (elem.title && elem.title.runs) ? elem.title.runs.map(function(r){return r.text;}).join('') : ((elem.title && elem.title.simpleText) ? elem.title.simpleText : '');
                                var channel = (elem.shortBylineText && elem.shortBylineText.runs) ? elem.shortBylineText.runs.map(function(r){return r.text;}).join('') : '';
                                var duration = (elem.videoDuration && elem.videoDuration.simpleText) ? elem.videoDuration.simpleText : '';
                                var thumb = '';
                                if (elem.image && elem.image.thumbnails && elem.image.thumbnails.length > 0) {
                                    thumb = elem.image.thumbnails[elem.image.thumbnails.length - 1].url;
                                }
                                if (!thumb) thumb = 'https://i.ytimg.com/vi/' + vidId + '/hqdefault.jpg';
                                items.push({
                                    id: vidId,
                                    title: title,
                                    channel: channel,
                                    duration: duration,
                                    thumbnail: thumb
                                });
                            }
                            if (items.length > 0 && window.PhantomBridge && typeof window.PhantomBridge.onEndscreenData === 'function') {
                                window.PhantomBridge.onEndscreenData(JSON.stringify(items));
                            }
                        }
                    }
                }
            } catch(e) {}
        }

        function applyHostVolume(vol01) {
            try {
                currentFadeVolume = Math.max(0, Math.min(1, vol01));
                var effective = Math.max(0, Math.min(1, currentFadeVolume * sleepFadeFactor));
                var targetPct = Math.round(effective * 100);
                if (player) {
                    if (typeof player.isMuted === 'function' && player.isMuted()) {
                        if (typeof player.unMute === 'function') player.unMute();
                    }
                    if (typeof player.setVolume === 'function') {
                        player.setVolume(targetPct);
                    }
                }
                if (fallbackVideo) {
                    fallbackVideo.muted = false;
                    fallbackVideo.volume = effective;
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({ type: 'PHANTOM_SET_TARGET_VOLUME', volume: effective }, '*');
                }
            } catch(e) {}
        }

        function cancelAudioFade() {
            activeFadeSeq++;
            if (fadeTimerId) {
                clearInterval(fadeTimerId);
                fadeTimerId = null;
            }
        }

        function startVolumeFade(targetVol, durationMs, onComplete) {
            cancelAudioFade();
            var seq = activeFadeSeq;
            var clampedTarget = Math.max(0, Math.min(1, targetVol));
            var startVol = currentFadeVolume;
            if (Math.abs(clampedTarget - startVol) < 0.02 || durationMs <= 0) {
                applyHostVolume(clampedTarget);
                if (onComplete) onComplete();
                return;
            }
            var startTime = Date.now();
            var isFadeIn = clampedTarget > startVol;
            fadeTimerId = setInterval(function() {
                if (seq !== activeFadeSeq) {
                    if (fadeTimerId) {
                        clearInterval(fadeTimerId);
                        fadeTimerId = null;
                    }
                    return;
                }
                var elapsed = Date.now() - startTime;
                var t = Math.min(1, elapsed / durationMs);
                var eased = isFadeIn ? (t * t) : (1 - Math.pow(1 - t, 1.5));
                var nextVol = startVol + (clampedTarget - startVol) * eased;
                applyHostVolume(nextVol);
                if (t >= 1) {
                    if (fadeTimerId) {
                        clearInterval(fadeTimerId);
                        fadeTimerId = null;
                    }
                    applyHostVolume(clampedTarget);
                    if (onComplete) onComplete();
                }
            }, 30);
        }

        function ensureHostAudioFull() {
            try {
                var effective = Math.max(0, Math.min(1, currentFadeVolume * sleepFadeFactor));
                var targetPct = Math.round(effective * 100);
                if (player) {
                    if (typeof player.isMuted === 'function' && player.isMuted()) {
                        if (typeof player.unMute === 'function') player.unMute();
                    }
                    if (typeof player.getVolume === 'function' && Math.abs(player.getVolume() - targetPct) >= 2) {
                        if (typeof player.setVolume === 'function') player.setVolume(targetPct);
                    }
                }
                if (fallbackVideo) {
                    fallbackVideo.muted = false;
                    fallbackVideo.volume = effective;
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({ type: 'PHANTOM_SET_TARGET_VOLUME', volume: effective }, '*');
                }
            } catch(e) {}
        }

        function onPlayerReady(event) {
            window.__phantomPlayerReady = true;
            if (window.PhantomBridge) {
                window.PhantomBridge.onReady();
            }
            applyHostVolume(0.0);
            pendingFadeInOnPlay = true;
            startTimeTicker();
            setTimeout(sendStoryboard, 1000);
            if (pendingVideoId) {
                // A play request arrived while the engine was still booting
                // (pre-warmed engine): start it now.
                var queuedId = pendingVideoId;
                var queuedStart = pendingStartSeconds;
                pendingVideoId = null;
                pendingStartSeconds = 0;
                window.loadVideo(queuedId, queuedStart);
            } else if (event.target && typeof event.target.playVideo === 'function') {
                event.target.playVideo();
            }
            reportAudioTracks();
            setTimeout(reportAudioTracks, 1200);
            if (pendingPreload) {
                // Preload requests from the short feed waited for the engine: apply them now.
                var pp = pendingPreload;
                pendingPreload = null;
                setTimeout(function() {
                    try { applyPreloadShorts(pp.ids || []); } catch(e) {}
                }, 300);
            }
        }

        function onPlayerStateChange(event) {
            if (player && event && event.target && event.target !== player) return;
            if (desiredPlayState === true && event.data === 2) {
                try {
                    if (player && typeof player.playVideo === 'function') player.playVideo();
                } catch(e) {}
                startTimeTicker();
                return;
            }
            if (desiredPlayState === false && !fadeTimerId && (event.data === 1 || event.data === 3)) {
                try {
                    if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
                } catch(e) {}
                stopTimeTicker();
                return;
            }
            if ((desiredPlayState === true && event.data === 1) ||
                (desiredPlayState === false && event.data === 2)) {
                desiredPlayState = null;
            }
            if (event.data === 1 && pendingFadeInOnPlay) {
                pendingFadeInOnPlay = false;
                startVolumeFade(1.0, 350);
            }
            if (event.data === 1 || event.data === 2 || event.data === 3) {
                reportAudioTracks();
            }
            if (!isBackgroundMode) {
                try {
                    var iframe = activeIframe();
                    if (iframe && iframe.contentWindow) {
                        iframe.contentWindow.postMessage({ type: 'PHANTOM_CLEAN' }, '*');
                    }
                } catch(e) {}
            }
            if (event.data === 1 || event.data === 3) {
                ensureHostAudioFull();
                startTimeTicker();
                if (!isBackgroundMode) {
                    sendStoryboard();
                    try {
                        if (player && typeof player.getAvailableQualityLevels === 'function') {
                            var lvls = player.getAvailableQualityLevels() || [];
                            var cur = (typeof player.getPlaybackQuality === 'function') ? player.getPlaybackQuality() : 'auto';
                            if (window.PhantomBridge && typeof window.PhantomBridge.onQualityChange === 'function') {
                                window.PhantomBridge.onQualityChange(cur || 'auto', JSON.stringify(lvls));
                            }
                        }
                    } catch(e) {}
                }
            } else {
                stopTimeTicker();
            }
            lastReportedYtState = event.data;
            syncTimeSnapshot();
            if (window.PhantomBridge) {
                window.PhantomBridge.onStateChange(event.data);
            }
        }

        function onPlayerError(event) {
            if (player && event && event.target && event.target !== player) return;
            stopTimeTicker();
            if (window.PhantomBridge) {
                window.PhantomBridge.onError(event.data);
            }
        }

        function syncTimeSnapshot() {
            try {
                if (fallbackVideo) {
                    var fCur = fallbackVideo.currentTime || 0;
                    var fDur = (isFinite(fallbackVideo.duration) && fallbackVideo.duration > 0) ? fallbackVideo.duration : 0;
                    var fBuf = 0;
                    try {
                        if (fallbackVideo.buffered && fallbackVideo.buffered.length > 0 && fDur > 0) {
                            fBuf = fallbackVideo.buffered.end(fallbackVideo.buffered.length - 1) / fDur;
                        }
                    } catch(e) {}
                    if (window.PhantomBridge) {
                        window.PhantomBridge.onTimeUpdate(activeVideoId, fCur, fDur, Math.max(0, Math.min(1, fBuf)));
                    }
                    return;
                }
                if (player && typeof player.getCurrentTime === 'function' && typeof player.getDuration === 'function') {
                    var videoData = (typeof player.getVideoData === 'function') ? player.getVideoData() : null;
                    var loadedId = (videoData && videoData.video_id) ? videoData.video_id : activeVideoId;
                    if (activeVideoId && loadedId && loadedId !== activeVideoId) {
                        return;
                    }
                    if (typeof player.getPlayerState === 'function') {
                        var ytState = player.getPlayerState();
                        if (desiredPlayState === true && ytState === 2) {
                            try {
                                if (typeof player.playVideo === 'function') player.playVideo();
                            } catch(e) {}
                        } else if (desiredPlayState === false && (ytState === 1 || ytState === 3)) {
                            try {
                                if (typeof player.pauseVideo === 'function') player.pauseVideo();
                            } catch(e) {}
                        } else if ((ytState === 1 || ytState === 2) && ytState !== lastReportedYtState && window.PhantomBridge) {
                            if ((desiredPlayState === true && ytState === 1) ||
                                (desiredPlayState === false && ytState === 2)) {
                                desiredPlayState = null;
                            }
                            lastReportedYtState = ytState;
                            window.PhantomBridge.onStateChange(ytState);
                        }
                    }
                    var current = player.getCurrentTime() || 0;
                    var duration = player.getDuration() || 0;
                    var loaded = (typeof player.getVideoLoadedFraction === 'function' ? player.getVideoLoadedFraction() : 0) || 0;
                    if (window.PhantomBridge) {
                        window.PhantomBridge.onTimeUpdate(activeVideoId, current, duration, loaded);
                    }
                }
            } catch(e) {}
        }

        function stopTimeTicker() {
            if (timeTicker) {
                clearInterval(timeTicker);
                timeTicker = null;
            }
        }

        function startTimeTicker() {
            if (timeTicker) clearInterval(timeTicker);
            timeTicker = null;
            if (isBackgroundMode) {
                timeTicker = setInterval(syncTimeSnapshot, keepLightweightTicker ? 2500 : 5000);
                return;
            }
            timeTicker = setInterval(function() { syncTimeSnapshot(); reportAudioTracks(); }, 500);
        }

        window.addEventListener('message', function(e) {
            if (e.data && e.data.type === 'PHANTOM_QUALITY_REPORT') {
                if (window.PhantomBridge && typeof window.PhantomBridge.onQualityChange === 'function') {
                    window.PhantomBridge.onQualityChange(e.data.current || 'auto', JSON.stringify(e.data.levels || []));
                }
                if (window.PhantomBridge && typeof window.PhantomBridge.onCaptionsAvailable === 'function' && typeof e.data.hasCaptions !== 'undefined') {
                    window.PhantomBridge.onCaptionsAvailable(!!e.data.hasCaptions);
                }
            } else if (e.data && e.data.type === 'PHANTOM_AUDIO_TRACKS' && e.data.tracks) {
                var fixedTracks = e.data.tracks;
                try {
                    var tArrFix = (typeof fixedTracks === 'string') ? JSON.parse(fixedTracks) : fixedTracks;
                    if (tArrFix && tArrFix.length) {
                        for (var ti = 0; ti < tArrFix.length; ti++) {
                            var tr = tArrFix[ti] || {};
                            var xtr = phantomXtagsInfo(tr.id || '');
                            if (!tr.languageCode && xtr.lang) tr.languageCode = xtr.lang.toLowerCase();
                            if (!tr.label || tr.label === tr.id || String(tr.label).indexOf(';') >= 0) {
                                tr.label = tr.languageCode || xtr.lang || '';
                            }
                        }
                        fixedTracks = JSON.stringify(tArrFix);
                    }
                } catch(errFix) {}
                if (window.PhantomBridge && typeof window.PhantomBridge.onAudioTracks === 'function') {
                    window.PhantomBridge.onAudioTracks(fixedTracks);
                }
            } else if (e.data && e.data.type === 'PHANTOM_ENDSCREEN_DATA' && e.data.items) {
                if (window.PhantomBridge && typeof window.PhantomBridge.onEndscreenData === 'function') {
                    window.PhantomBridge.onEndscreenData(e.data.items);
                }
            }
        });

        function notifyIframeMediaState(active) {
            try {
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({
                        type: active ? 'PHANTOM_MEDIA_WAKE' : 'PHANTOM_MEDIA_SLEEP'
                    }, '*');
                }
            } catch(e) {}
        }

        window.loadVideo = function(videoId, startSec) {
            try {
                try { destroyFallbackVideo(); } catch(e) {}
                try { restoreActiveIframe(); } catch(e) {}
                // A preloaded (next or previous) player already holds this video: switch at once.
                if (preloadSlots[videoId] && preloadSlots[videoId].ready && preloadSlots[videoId].player) {
                    try {
                        if (swapToPreloaded(videoId, startSec || 0)) return;
                    } catch(e) {}
                }
                if (preloadSlots[videoId]) {
                    try { destroyPreloadSlot(videoId); } catch(e) {}
                }
                // Already loading/playing this very video (e.g. it was queued the moment the
                // player screen opened): keep the running load instead of restarting it.
                if (player && typeof player.getVideoData === 'function') {
                    var curData = player.getVideoData();
                    var curState = (typeof player.getPlayerState === 'function') ? player.getPlayerState() : -1;
                    if (curData && curData.video_id === videoId &&
                        (curState === 1 || curState === 2 || curState === 3 || curState === 5)) {
                        activeVideoId = videoId;
                        if (startSec > 0.5) player.seekTo(startSec, true);
                        if (curState === 2 || curState === 5) player.playVideo();
                        return;
                    }
                }
                cancelAudioFade();
                sleepFadeFactor = 1.0;
                lastAudioTracksJson = '';
                lastCapturedMediaKey = '';
                activeVideoId = videoId;
                lastReportedYtState = -999;
                desiredPlayState = null;
                pendingFadeInOnPlay = true;
                if (stateSyncTimer) {
                    clearTimeout(stateSyncTimer);
                    stateSyncTimer = null;
                }
                stopTimeTicker();
                if (!player || typeof player.loadVideoById !== 'function') {
                    // Engine not booted yet: queue the request, onPlayerReady starts it.
                    pendingVideoId = videoId;
                    pendingStartSeconds = startSec || 0;
                    return;
                }
                // A pre-warmed engine boots without a layout, so its player size can
                // still be 0x0. Size it to the real surface before the first frame.
                if (typeof player.setSize === 'function' && window.innerWidth > 1 &&
                    !(document.body && document.body.classList.contains('phantom-collapsed'))) {
                    player.setSize(window.innerWidth, window.innerHeight);
                }
                notifyIframeMediaState(true);
                applyHostVolume(0.0);
                player.loadVideoById({
                    'videoId': videoId,
                    'startSeconds': startSec || 0
                });
                ensureHostAudioFull();
                startTimeTicker();
                setTimeout(sendStoryboard, 1500);
                setTimeout(reportAudioTracks, 900);
                setTimeout(reportAudioTracks, 2200);
                setTimeout(reportAudioTracks, 4000);
            } catch(e) {
                pendingVideoId = videoId;
                pendingStartSeconds = startSec || 0;
                console.error("loadVideo error: " + e);
            }
        };

        // Re-uses an in-flight/playing load of the same video instead of restarting it,
        // so the very first frame is never thrown away by a redundant reload.
        window.ensureVideoActive = function(videoId, startSec) {
            try {
                if (!player) {
                    window.loadVideo(videoId, startSec);
                    return;
                }
                var data = (typeof player.getVideoData === 'function') ? player.getVideoData() : null;
                var loadedId = (data && data.video_id) ? data.video_id : '';
                var state = (typeof player.getPlayerState === 'function') ? player.getPlayerState() : -1;
                if (loadedId === videoId && (state === 1 || state === 3)) {
                    if (startSec > 0.5) {
                        player.seekTo(startSec, true);
                    }
                    return;
                }
                if (loadedId === videoId && state === 2) {
                    if (startSec > 0.5) {
                        player.seekTo(startSec, true);
                    }
                    player.playVideo();
                    return;
                }
                window.loadVideo(videoId, startSec);
            } catch(e) {
                window.loadVideo(videoId, startSec);
            }
        };

        window.requestStoryboard = function() {
            sendStoryboard();
        };

        window.playVideo = function() {
            try {
                if (fallbackVideo) {
                    cancelAudioFade();
                    desiredPlayState = true;
                    pendingFadeInOnPlay = false;
                    try { fallbackVideo.play(); } catch(e) {}
                    startTimeTicker();
                    return;
                }
                cancelAudioFade();
                desiredPlayState = true;
                notifyIframeMediaState(true);
                var pState = (player && typeof player.getPlayerState === 'function') ? player.getPlayerState() : -1;
                if (pState !== 1 && pState !== 3 && currentFadeVolume >= 0.98) {
                    applyHostVolume(0.0);
                } else {
                    applyHostVolume(currentFadeVolume);
                }
                if (player) {
                    if (typeof player.playVideo === 'function') player.playVideo();
                    startTimeTicker();
                }
                if (pState === 1) {
                    pendingFadeInOnPlay = false;
                    startVolumeFade(1.0, 350);
                } else {
                    pendingFadeInOnPlay = true;
                }
                if (stateSyncTimer) clearTimeout(stateSyncTimer);
                stateSyncTimer = setTimeout(syncTimeSnapshot, 350);
            } catch(e) {}
        };

        window.pauseVideo = function(immediate) {
            try {
                if (fallbackVideo) {
                    cancelAudioFade();
                    desiredPlayState = false;
                    try { fallbackVideo.pause(); } catch(e) {}
                    stopTimeTicker();
                    return;
                }
                cancelAudioFade();
                desiredPlayState = false;
                pendingFadeInOnPlay = false;
                stopTimeTicker();
                notifyIframeMediaState(false);
                var pState = (player && typeof player.getPlayerState === 'function') ? player.getPlayerState() : -1;
                if (immediate || (pState !== 1 && pState !== 3) || currentFadeVolume <= 0.02) {
                    if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
                    applyHostVolume(0.0);
                    syncTimeSnapshot();
                    if (stateSyncTimer) clearTimeout(stateSyncTimer);
                    stateSyncTimer = setTimeout(syncTimeSnapshot, 350);
                } else {
                    startVolumeFade(0.0, 360, function() {
                        if (desiredPlayState !== false) return;
                        if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
                        syncTimeSnapshot();
                        if (stateSyncTimer) clearTimeout(stateSyncTimer);
                        stateSyncTimer = setTimeout(syncTimeSnapshot, 350);
                    });
                }
            } catch(e) {}
        };

        window.setFadeVolume = function(ratio) {
            try {
                var r = Number(ratio);
                if (!isNaN(r)) {
                    sleepFadeFactor = Math.max(0, Math.min(1, r));
                    applyHostVolume(currentFadeVolume);
                }
            } catch(e) {}
        };

        window.seekTo = function(seconds) {
            try {
                if (fallbackVideo) {
                    try { fallbackVideo.currentTime = seconds; } catch(e) {}
                    syncTimeSnapshot();
                    return;
                }
                notifyIframeMediaState(true);
                if (player && typeof player.seekTo === 'function') player.seekTo(seconds, true);
                syncTimeSnapshot();
            } catch(e) {}
        };

        window.setBackgroundMode = function(bg, keepSponsorTick) {
            try {
                isBackgroundMode = !!bg;
                keepLightweightTicker = !!keepSponsorTick;
                if (fallbackVideo) {
                    startTimeTicker();
                    return;
                }
                keepLightweightTicker = !!keepSponsorTick;
                if (isBackgroundMode) {
                    syncTimeSnapshot();
                    stopTimeTicker();
                    var pState = (player && typeof player.getPlayerState === 'function') ? player.getPlayerState() : -1;
                    if (pState === 1 || pState === 3) {
                        startTimeTicker();
                    }
                } else {
                    syncTimeSnapshot();
                    var pStateFg = (player && typeof player.getPlayerState === 'function') ? player.getPlayerState() : -1;
                    if (pStateFg === 1 || pStateFg === 3) {
                        startTimeTicker();
                    }
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({
                        type: 'PHANTOM_SET_BACKGROUND_MODE',
                        background: isBackgroundMode
                    }, '*');
                }
            } catch(e) {}
        };

        window.setPlaybackRate = function(rate) {
            try {
                if (fallbackVideo) { fallbackVideo.playbackRate = rate; return; }
                if (player && typeof player.setPlaybackRate === 'function') player.setPlaybackRate(rate);
            } catch(e) {}
        };

        window.setLoop = function(loop) {
            try {
                if (fallbackVideo) { fallbackVideo.loop = !!loop; return; }
                if (player && typeof player.setLoop === 'function') {
                    player.setLoop(loop);
                }
            } catch(e) {}
        };

        window.setPlaybackQuality = function(quality) {
            try {
                if (fallbackVideo) return;
                if (player) {
                    if (typeof player.setPlaybackQualityRange === 'function') {
                        player.setPlaybackQualityRange(quality, quality);
                    }
                    if (typeof player.setPlaybackQuality === 'function') {
                        player.setPlaybackQuality(quality);
                    }
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({ type: 'PHANTOM_SET_QUALITY', quality: quality }, '*');
                }
            } catch(e) {}
        };

        window.setAudioOnly = function(enabled) {
            try {
                if (document.body) {
                    if (enabled) document.body.classList.add('phantom-collapsed');
                    else document.body.classList.remove('phantom-collapsed');
                }
                if (enabled && player) {
                    if (typeof player.setPlaybackQualityRange === 'function') {
                        player.setPlaybackQualityRange('tiny', 'tiny');
                    }
                    if (typeof player.setPlaybackQuality === 'function') {
                        player.setPlaybackQuality('tiny');
                    }
                    if (typeof player.setSize === 'function') {
                        player.setSize(1, 1);
                    }
                } else if (!enabled && player) {
                    if (typeof player.setSize === 'function') {
                        player.setSize(window.innerWidth, window.innerHeight);
                    }
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({ type: 'PHANTOM_SET_AUDIO_ONLY', enabled: !!enabled }, '*');
                }
                ensureHostAudioFull();
            } catch(e) {}
        };

        window.setVideoSurfaceActive = function(active, restoreQuality) {
            try {
                if (document.body) {
                    if (!active) document.body.classList.add('phantom-collapsed');
                    else document.body.classList.remove('phantom-collapsed');
                }
                if (player && typeof player.setSize === 'function') {
                    if (active) {
                        player.setSize(window.innerWidth, window.innerHeight);
                        if (restoreQuality && restoreQuality !== 'auto') {
                            if (typeof player.setPlaybackQualityRange === 'function') {
                                player.setPlaybackQualityRange(restoreQuality, restoreQuality);
                            }
                            if (typeof player.setPlaybackQuality === 'function') {
                                player.setPlaybackQuality(restoreQuality);
                            }
                        }
                    } else {
                        player.setSize(1, 1);
                        if (typeof player.setPlaybackQualityRange === 'function') {
                            player.setPlaybackQualityRange('tiny', 'tiny');
                        }
                        if (typeof player.setPlaybackQuality === 'function') {
                            player.setPlaybackQuality('tiny');
                        }
                    }
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({
                        type: 'PHANTOM_SET_SURFACE_ACTIVE',
                        active: !!active,
                        restoreQuality: restoreQuality || 'auto'
                    }, '*');
                }
                ensureHostAudioFull();
            } catch(e) {}
        };

        window.setCaptionsEnabled = function(enabled, lang) {
            try {
                if (player) {
                    if (enabled) {
                        try { if (typeof player.loadModule === 'function') player.loadModule('captions'); } catch(e) {}
                        try {
                            var tl = (typeof player.getOption === 'function') ? player.getOption('captions', 'tracklist') : null;
                            if (tl && tl.length > 0) {
                                var chosen = null;
                                for (var i = 0; i < tl.length; i++) {
                                    if (tl[i].languageCode === 'id' || tl[i].languageCode === 'in') {
                                        chosen = tl[i]; break;
                                    }
                                }
                                if (!chosen) {
                                    for (var i = 0; i < tl.length; i++) {
                                        if (tl[i].languageCode === 'jv' || tl[i].languageCode === 'en') {
                                            chosen = tl[i]; break;
                                        }
                                    }
                                }
                                if (!chosen) chosen = tl[0];
                                player.setOption('captions', 'track', chosen);
                            } else {
                                player.setOption('captions', 'track', { 'languageCode': lang || 'id' });
                            }
                        } catch(e) {}
                    } else {
                        try {
                            if (typeof player.unloadModule === 'function') player.unloadModule('captions');
                            if (typeof player.setOption === 'function') player.setOption('captions', 'track', {});
                        } catch(e) {}
                    }
                }
                // The API player renders captions in this document. Click the subtitle
                // button when its state differs, then force the caption layer to match.
                var subBtn = document.querySelector('.ytp-subtitles-button');
                if (subBtn) {
                    var pressed = (subBtn.getAttribute('aria-pressed') === 'true');
                    if (enabled && !pressed) subBtn.click();
                    else if (!enabled && pressed) subBtn.click();
                }
                var lockEl = document.getElementById('phantom-caption-lock');
                if (!lockEl) {
                    lockEl = document.createElement('style');
                    lockEl.id = 'phantom-caption-lock';
                    document.head.appendChild(lockEl);
                }
                if (enabled) {
                    lockEl.textContent = '.ytp-caption-window-container, .caption-window, .captions-text, .caption-visual-line, .ytp-caption-segment { display: block !important; visibility: visible !important; opacity: 1 !important; z-index: 2147483647 !important; }';
                } else {
                    lockEl.textContent = '.ytp-caption-window-container, .caption-window, .captions-text, .caption-visual-line, .ytp-caption-segment { display: none !important; visibility: hidden !important; opacity: 0 !important; }';
                }
                var iframe = activeIframe();
                if (iframe && iframe.contentWindow) {
                    iframe.contentWindow.postMessage({
                        type: 'PHANTOM_SET_CAPTIONS',
                        enabled: !!enabled,
                        lang: lang || 'id'
                    }, '*');
                }
            } catch(e) {}
        };
    </script>
</body>
</html>
"""
    private val RAW_ENGINE_HTML = RAW_ENGINE_HTML_A + RAW_ENGINE_HTML_B

    private const val RAW_CSS_RULES = """
/* 0. Force full-bleed responsive video container & stream across portrait and landscape fullscreen */
html, body, #player, #movie_player, .html5-video-player, .html5-video-container {
    width: 100% !important;
    height: 100% !important;
    max-width: 100% !important;
    max-height: 100% !important;
    margin: 0 !important;
    padding: 0 !important;
    top: 0 !important;
    left: 0 !important;
    background-color: #000000 !important;
}
video.html5-main-video, .html5-video-container video {
    width: 100% !important;
    height: 100% !important;
    max-width: 100% !important;
    max-height: 100% !important;
    top: 0 !important;
    left: 0 !important;
    right: 0 !important;
    bottom: 0 !important;
    object-fit: contain !important;
}

/* 1. Endscreen elements & annotations (video cards, playlists, videowall) */
.ytp-ce-element,
.ytp-ce-element *,
.ytp-ce-video,
.ytp-ce-channel,
.ytp-ce-playlist,
.ytp-ce-website,
.ytp-ce-merchandise,
.ytp-ce-covering-overlay,
.ytp-ce-covering-image,
.ytp-ce-expanding-overlay,
.ytp-ce-expanding-image,
.ytp-ce-element-show,
.ytp-ce-shown,
.ytp-ce-element-shadow,
.ytp-ce-hide-button-container,
.html5-endscreen,
.html5-endscreen *,
.html5-ypc-endscreen,
.html5-ypc-endscreen *,
.modern-videowall-endscreen,
.modern-videowall-endscreen *,
.video-annotations,
.video-annotations *,
.video-legacy-annotations,
.video-legacy-annotations *,
.ytp-endscreen-content,
.ytp-endscreen-content *,
.ytp-endscreen-next,
.ytp-endscreen-paginate,
.ytp-endscreen-previous,
.ytp-endscreen-takeover,
.ytp-videowall-still,
.ytp-videowall-still *,
.iv-card,
.iv-card *,
.iv-promo,
.iv-promo *,
[class*="ytp-ce"],
[class*="ytp-ce"] *,
[class*="endscreen"],
[class*="endscreen"] *,
[class*="annotation"],
[class*="annotation"] *,
[class*="videowall"],
[class*="videowall"] *,
[class*="iv-card"],
[class*="iv-card"] *,
[class*="iv-promo"],
[class*="iv-promo"] * {
    display: none !important;
    opacity: 0 !important;
    visibility: hidden !important;
    pointer-events: none !important;
    width: 0 !important;
    height: 0 !important;
    position: absolute !important;
    top: -9999px !important;
    left: -9999px !important;
    z-index: -9999 !important;
}

/* 2. Play/Pause bezel animation, large play button & center overlays */
.ytp-bezel,
.ytp-bezel *,
.ytp-bezel-icon,
.ytp-bezel-icon *,
.ytp-bezel-text,
.ytp-bezel-text-wrapper,
.ytp-large-play-button,
.ytp-large-play-button *,
.ytp-large-play-button-bg,
.ytp-play-button,
.ytp-play-button *,
button.ytp-play-button,
.ytp-pause-overlay,
.ytp-pause-overlay *,
.ytp-pause-overlay-backdrop,
.ytp-pause-overlay-container,
.ytp-cued-thumbnail-overlay,
.ytp-cued-thumbnail-overlay-image,
.ytp-spinner,
.ytp-paid-content-overlay,
[class*="ytp-bezel"],
[class*="ytp-bezel"] *,
[class*="ytp-large-play"],
[class*="ytp-large-play"] *,
[class*="ytp-play-button"],
[class*="ytp-play-button"] *,
[class*="ytp-pause"],
[class*="ytp-pause"] *,
button[aria-label*="Play"],
button[aria-label*="Putar"],
button[aria-label*="Pause"],
button[aria-label*="Jeda"],
button[aria-label*="Share"],
button[aria-label*="Bagikan"] {
    display: none !important;
    opacity: 0 !important;
    visibility: hidden !important;
    pointer-events: none !important;
    animation: none !important;
    -webkit-animation: none !important;
    width: 0 !important;
    height: 0 !important;
    position: absolute !important;
    top: -9999px !important;
    left: -9999px !important;
    z-index: -9999 !important;
}

/* 3. Bottom controls, progress bar & gradient */
.ytp-chrome-bottom,
.ytp-chrome-bottom *,
.ytp-progress-bar-container,
.ytp-progress-bar-container *,
.ytp-progress-bar,
.ytp-progress-bar *,
.ytp-play-progress,
.ytp-load-progress,
.ytp-gradient-bottom,
[class*="ytp-chrome-bottom"],
[class*="ytp-chrome-bottom"] * {
    display: none !important;
    opacity: 0 !important;
    visibility: hidden !important;
    pointer-events: none !important;
    width: 0 !important;
    height: 0 !important;
    position: absolute !important;
    top: -9999px !important;
    left: -9999px !important;
    z-index: -9999 !important;
}

/* 4. Top bar, titles, channel logo/avatar & share button */
.ytp-chrome-top,
.ytp-chrome-top *,
.ytp-title,
.ytp-title *,
.ytp-title-channel,
.ytp-title-channel *,
.ytp-title-channel-logo,
.ytp-title-channel-name,
span.ytp-title-channel-name,
a.ytp-title-channel,
.ytp-title-link,
.ytp-title-subtext,
.ytp-title-expanded,
.ytp-title-show-expanded,
.ytp-share-button,
.ytp-share-button *,
.ytp-share-panel,
.ytp-share-panel *,
.ytp-gradient-top,
.ytp-cards-teaser,
.ytp-cards-teaser *,
.ytp-cards-button,
.ytp-cards-button *,
[class*="ytp-chrome-top"],
[class*="ytp-chrome-top"] *,
[class*="ytp-title"],
[class*="ytp-title"] *,
[class*="ytp-share"],
[class*="ytp-share"] *,
[class*="cards-teaser"],
[class*="cards-teaser"] *,
[class*="channel"],
[class*="channel"] *,
[class*="avatar"],
[class*="avatar"] *,
a[href*="/@"],
a[href*="/channel/"],
a[href*="/user/"],
a[href*="/c/"],
img[src*="ggpht.com"],
img[src*="googleusercontent.com"],
[style*="ggpht.com"],
[style*="googleusercontent.com"] {
    display: none !important;
    opacity: 0 !important;
    visibility: hidden !important;
    pointer-events: none !important;
    width: 0 !important;
    height: 0 !important;
    position: absolute !important;
    top: -9999px !important;
    left: -9999px !important;
    z-index: -9999 !important;
}

/* 5. Watermarks, YouTube logo & impression links */
.ytp-watermark,
.ytp-watermark *,
.ytp-youtube-button,
.ytp-youtube-button *,
.ytp-impression-link,
.ytp-impression-link *,
[class*="ytp-watermark"],
[class*="ytp-watermark"] *,
[class*="ytp-youtube"],
[class*="ytp-youtube"] *,
[class*="ytp-impression"],
[class*="ytp-impression"] *,
a[href*="youtube.com/watch"] {
    display: none !important;
    opacity: 0 !important;
    visibility: hidden !important;
    pointer-events: none !important;
    width: 0 !important;
    height: 0 !important;
    position: absolute !important;
    top: -9999px !important;
    left: -9999px !important;
    z-index: -9999 !important;
}
"""

    private const val RAW_CLEAN_SCRIPT = """
(function() {
    var isIframeBackground = false;
    var isIframeMediaActive = false;
    var isIframePlaybackDesired = true;

    try {
        Object.defineProperty(document, 'hidden', {
            get: function() { return false; },
            configurable: true
        });
        Object.defineProperty(document, 'visibilityState', {
            get: function() { return 'visible'; },
            configurable: true
        });
        Object.defineProperty(document, 'webkitVisibilityState', {
            get: function() { return 'visible'; },
            configurable: true
        });
        Object.defineProperty(document, 'webkitHidden', {
            get: function() { return false; },
            configurable: true
        });
    } catch(e) {}

    window.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
    document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
    window.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
    document.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
    window.addEventListener('blur', function(e) { e.stopImmediatePropagation(); }, true);
    window.addEventListener('pagehide', function(e) { e.stopImmediatePropagation(); }, true);
    window.addEventListener('freeze', function(e) { e.stopImmediatePropagation(); }, true);

    var bgRafTimers = Object.create(null);
    var deferredRafQueue = [];
    function clearBgRafTimers() {
        for (var k in bgRafTimers) {
            if (Object.prototype.hasOwnProperty.call(bgRafTimers, k)) {
                clearTimeout(bgRafTimers[k]);
                delete bgRafTimers[k];
            }
        }
    }
    function flushDeferredRafs() {
        if (!deferredRafQueue.length) return;
        var pending = deferredRafQueue;
        deferredRafQueue = [];
        var ts = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
        for (var i = 0; i < pending.length; i++) {
            try { pending[i](ts); } catch(err) {}
        }
    }

    try {
        var origRAF = window.requestAnimationFrame ? window.requestAnimationFrame.bind(window) : null;
        var origCAF = window.cancelAnimationFrame ? window.cancelAnimationFrame.bind(window) : null;
        var bgRafSeq = 1;
        window.requestAnimationFrame = function(cb) {
            if (!isIframeBackground && origRAF) {
                return origRAF(cb);
            }
            if (isIframeBackground && !isIframeMediaActive && !isIframePlaybackDesired) {
                if (deferredRafQueue.length < 16) {
                    deferredRafQueue.push(cb);
                }
                return -bgRafSeq++;
            }
            var fakeId = -bgRafSeq++;
            var rafDelayMs = 16;
            if (isIframeBackground) {
                rafDelayMs = isIframeMediaActive ? 1000 : 250;
            }
            bgRafTimers[fakeId] = setTimeout(function() {
                delete bgRafTimers[fakeId];
                try {
                    cb((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now());
                } catch(err) {}
            }, rafDelayMs);
            return fakeId;
        };
        window.cancelAnimationFrame = function(id) {
            if (id < 0 && bgRafTimers[id]) {
                clearTimeout(bgRafTimers[id]);
                delete bgRafTimers[id];
                return;
            }
            if (origCAF && id >= 0) {
                try { origCAF(id); } catch(err) {}
            }
        };
    } catch(e) {}

    document.addEventListener('play', function() {
        isIframeMediaActive = true;
        isIframePlaybackDesired = true;
        flushDeferredRafs();
    }, true);
    document.addEventListener('playing', function() {
        isIframeMediaActive = true;
        isIframePlaybackDesired = true;
        flushDeferredRafs();
    }, true);
    document.addEventListener('waiting', function() {
        isIframePlaybackDesired = true;
        flushDeferredRafs();
    }, true);
    document.addEventListener('loadstart', function() {
        isIframePlaybackDesired = true;
        flushDeferredRafs();
    }, true);
    document.addEventListener('seeking', function() {
        isIframePlaybackDesired = true;
        flushDeferredRafs();
    }, true);
    document.addEventListener('pause', function() {
        isIframeMediaActive = false;
        isIframePlaybackDesired = false;
        if (isIframeBackground) clearBgRafTimers();
    }, true);
    document.addEventListener('ended', function() {
        isIframeMediaActive = false;
        isIframePlaybackDesired = false;
        if (isIframeBackground) clearBgRafTimers();
    }, true);

    try {
        if (window.MediaSource && typeof window.MediaSource.isTypeSupported === 'function') {
            var origIsTypeSupported = window.MediaSource.isTypeSupported.bind(window.MediaSource);
            window.MediaSource.isTypeSupported = function(mimeType) {
                if (typeof mimeType === 'string' && mimeType.toLowerCase().indexOf('av01') !== -1) {
                    return false;
                }
                return origIsTypeSupported(mimeType);
            };
        }
        if (navigator.mediaCapabilities && typeof navigator.mediaCapabilities.decodingInfo === 'function') {
            var origDecodingInfo = navigator.mediaCapabilities.decodingInfo.bind(navigator.mediaCapabilities);
            navigator.mediaCapabilities.decodingInfo = function(config) {
                if (config && config.video) {
                    var ct = (config.video.contentType || '').toLowerCase();
                    if (ct.indexOf('av01') !== -1) {
                        return Promise.resolve({ supported: false, smooth: false, powerEfficient: false });
                    }
                    if (isIframeBackground &&
                        ((config.video.height || 0) > 240 ||
                         (config.video.width || 0) > 426 ||
                         (config.video.framerate || 0) > 30)) {
                        return Promise.resolve({ supported: true, smooth: false, powerEfficient: false });
                    }
                }
                return origDecodingInfo(config);
            };
        }
    } catch(e) {}

    var selectors = [
        '.ytp-ce-element', '.ytp-ce-video', '.ytp-ce-channel', '.ytp-ce-playlist',
        '.ytp-ce-website', '.ytp-ce-merchandise', '.ytp-ce-covering-overlay',
        '.ytp-ce-covering-image', '.ytp-ce-expanding-overlay', '.ytp-ce-expanding-image',
        '.ytp-ce-element-show', '.ytp-ce-shown', '.ytp-ce-element-shadow',
        '.ytp-ce-hide-button-container', '.ytp-ce-size-medium', '.ytp-ce-size-large',
        '.ytp-ce-bottom-right-quad', '.ytp-ce-bottom-left-quad', '.ytp-ce-top-right-quad', '.ytp-ce-top-left-quad',
        '[class*="ytp-ce"]', '.html5-endscreen', '.html5-ypc-endscreen',
        '.modern-videowall-endscreen', '.ytp-endscreen-content', '.ytp-endscreen-next',
        '.ytp-endscreen-paginate', '.ytp-endscreen-previous', '.ytp-endscreen-takeover',
        '.ytp-videowall-still', '[class*="endscreen"]',
        '.iv-card', '.iv-promo', '[class*="iv-card"]', '[class*="iv-promo"]',
        '.video-annotations', '.video-legacy-annotations', '[class*="annotation"]', '[class*="videowall"]',

        '.ytp-bezel', '.ytp-bezel-icon', '.ytp-bezel-text', '.ytp-bezel-text-wrapper', '[class*="ytp-bezel"]',
        '.ytp-large-play-button', '.ytp-large-play-button-bg', '[class*="ytp-large-play"]',
        '.ytp-play-button', 'button.ytp-play-button', '[class*="ytp-play-button"]',
        '.ytp-pause-overlay', '.ytp-pause-overlay-backdrop', '.ytp-pause-overlay-container', '[class*="ytp-pause"]',
        '.ytp-cued-thumbnail-overlay', '.ytp-cued-thumbnail-overlay-image', '.ytp-spinner',
        'button[aria-label*="Play"]', 'button[aria-label*="Putar"]',
        'button[aria-label*="Pause"]', 'button[aria-label*="Jeda"]',

        '.ytp-chrome-bottom', '.ytp-progress-bar-container', '.ytp-progress-bar',
        '.ytp-play-progress', '.ytp-load-progress', '.ytp-gradient-bottom',
        '[class*="ytp-chrome-bottom"]',

        '.ytp-chrome-top', '.ytp-chrome-top-buttons',
        '.ytp-title', '.ytp-title-text', '.ytp-title-channel', '.ytp-title-channel-logo',
        '.ytp-title-channel-name', 'span.ytp-title-channel-name', 'a.ytp-title-channel',
        '.ytp-title-link', '.ytp-title-subtext', '.ytp-title-expanded', '.ytp-title-show-expanded',
        '.ytp-share-button', '.ytp-share-panel', '.ytp-share-icon',
        'button[aria-label*="Share"]', 'button[aria-label*="Bagikan"]', '[class*="ytp-share"]',
        '.ytp-gradient-top', '.ytp-cards-button', '.ytp-cards-teaser',
        '.ytp-cards-teaser-channel-avatar', '.ytp-cards-teaser-box', '.ytp-cards-teaser-text', '.ytp-cards-teaser-label',
        '[class*="ytp-chrome-top"]', '[class*="ytp-title"]', '[class*="cards-teaser"]',
        '[class*="channel"]', '[class*="avatar"]', '[class*="author"]',
        'a[href*="/@"]', 'a[href*="/channel/"]', 'a[href*="/user/"]', 'a[href*="/c/"]',
        'img[src*="ggpht.com"]', 'img[src*="googleusercontent.com"]',
        '[style*="ggpht.com"]', '[style*="googleusercontent.com"]',

        '.ytp-watermark', '.ytp-youtube-button', '.ytp-watch-on-youtube-button',
        '.ytp-impression-link', '.ytp-impression-link-logo', '.ytp-impression-link-text',
        '[class*="ytp-watermark"]', '[class*="ytp-youtube"]', '[class*="ytp-impression"]',
        'a[aria-label*="YouTube"]', 'a[href*="youtube.com/watch"]'
    ];
    var combinedSelector = selectors.join(',');

    var lastSentEndscreenIds = '';
    var rafPending = false;
    var cleanTimerId = null;
    var qualityReportInterval = null;

    function hideNode(node) {
        if (!node || !node.style) return;
        node.style.setProperty('display', 'none', 'important');
        node.style.setProperty('opacity', '0', 'important');
        node.style.setProperty('visibility', 'hidden', 'important');
        node.style.setProperty('pointer-events', 'none', 'important');
    }

    var initialFullSweepDone = false;

    function clean() {
        rafPending = false;
        try {
            var ceEls = document.querySelectorAll('.ytp-ce-element, .ytp-ce-video');
            if (ceEls && ceEls.length > 0) {
                var items = [];
                for (var i = 0; i < ceEls.length; i++) {
                    var el = ceEls[i];
                    var a = (el.tagName && el.tagName.toLowerCase() === 'a') ? el : el.querySelector('a');
                    var href = a ? (a.getAttribute('href') || a.href || '') : '';
                    var match = href.match(/[?&]v=([^&]+)/) || href.match(/\/watch\/([^?&]+)/) || href.match(/\/shorts\/([^?&]+)/);
                    var vidId = match ? match[1] : '';
                    if (!vidId) continue;
                    if (items.some(function(it){ return it.id === vidId; })) continue;

                    var titleEl = el.querySelector('.ytp-ce-video-title, .ytp-ce-element-title, [class*="title"]');
                    var title = titleEl ? (titleEl.textContent || '').trim() : '';

                    var durEl = el.querySelector('.ytp-ce-video-duration, [class*="duration"]');
                    var duration = durEl ? (durEl.textContent || '').trim() : '';

                    var chanEl = el.querySelector('.ytp-ce-channel-title, [class*="channel"]');
                    var channel = chanEl ? (chanEl.textContent || '').trim() : '';

                    var imgEl = el.querySelector('img');
                    var thumb = imgEl ? (imgEl.src || imgEl.getAttribute('src') || '') : '';
                    if (!thumb || thumb.indexOf('data:') === 0) {
                        thumb = 'https://i.ytimg.com/vi/' + vidId + '/hqdefault.jpg';
                    }

                    items.push({
                        id: vidId,
                        title: title,
                        channel: channel,
                        duration: duration,
                        thumbnail: thumb
                    });
                }
                var currentIds = items.map(function(it){ return it.id; }).join(',');
                if (currentIds && currentIds !== lastSentEndscreenIds) {
                    lastSentEndscreenIds = currentIds;
                    window.parent.postMessage({
                        type: 'PHANTOM_ENDSCREEN_DATA',
                        items: JSON.stringify(items)
                    }, '*');
                }
            }
        } catch(e) {}

        if (!initialFullSweepDone && document.querySelector('.html5-video-player')) {
            try {
                var els = document.querySelectorAll(combinedSelector);
                for (var i = 0; i < els.length; i++) {
                    hideNode(els[i]);
                }
                initialFullSweepDone = true;
            } catch(e) {}
        }

        try {
            var player = document.querySelector('.html5-video-player');
            if (player) {
                player.style.setProperty('width', '100%', 'important');
                player.style.setProperty('height', '100%', 'important');
                if (player.children) {
                    var kids = player.children;
                    for (var k = 0; k < kids.length; k++) {
                        var child = kids[k];
                        var cName = (child.className || '').toString().toLowerCase();
                        if (child.classList.contains('html5-video-container') ||
                            child.tagName.toLowerCase() === 'video' ||
                            cName.indexOf('caption') !== -1 ||
                            cName.indexOf('subtitle') !== -1) {
                            continue;
                        }
                        hideNode(child);
                    }
                }
            }
            var container = document.querySelector('.html5-video-container');
            if (container && container.style) {
                container.style.setProperty('width', '100%', 'important');
                container.style.setProperty('height', '100%', 'important');
                container.style.setProperty('top', '0px', 'important');
                container.style.setProperty('left', '0px', 'important');
            }
            var vid = document.querySelector('video.html5-main-video') || document.querySelector('video');
            if (vid && vid.style) {
                vid.style.setProperty('width', '100%', 'important');
                vid.style.setProperty('height', '100%', 'important');
                vid.style.setProperty('top', '0px', 'important');
                vid.style.setProperty('left', '0px', 'important');
                vid.style.setProperty('object-fit', 'contain', 'important');
            }
            var deadNodes = document.querySelectorAll('.ytp-pause-overlay, .ytp-share-panel, .ytp-watermark, .ytp-paid-content-overlay, .ytp-cued-thumbnail-overlay');
            for (var d = 0; d < deadNodes.length; d++) {
                try { deadNodes[d].remove(); } catch(err) {}
            }
        } catch(e) {}
    }

    function scheduleClean() {
        if (isIframeBackground || rafPending) return;
        rafPending = true;
        cleanTimerId = setTimeout(clean, 550);
    }

    clean();
    var obs = new MutationObserver(scheduleClean);
    if (document.documentElement) {
        obs.observe(document.documentElement, {
            childList: true,
            subtree: true
        });
    }
    document.addEventListener('DOMContentLoaded', clean);
    window.addEventListener('load', clean);

    window.addEventListener('message', function(e) {
        if (e.data && e.data.type === 'PHANTOM_SET_QUALITY') {
            var q = e.data.quality;
            var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
            if (p) {
                try { if (typeof p.setPlaybackQualityRange === 'function') p.setPlaybackQualityRange(q, q); } catch(err) {}
                try { if (typeof p.setPlaybackQuality === 'function') p.setPlaybackQuality(q); } catch(err) {}
            }
        } else if (e.data && e.data.type === 'PHANTOM_SET_AUDIO_TRACK') {
            try {
                var trackId = e.data.id || '';
                var applyTrack = function(attempt) {
                    try {
                        var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                        if (!p || typeof p.setAudioTrack !== 'function') {
                            if (attempt < 8) setTimeout(function(){ applyTrack(attempt + 1); }, 400);
                            return;
                        }
                        var list = (typeof p.getAvailableAudioTracks === 'function') ? p.getAvailableAudioTracks() : null;
                        var target = null;
                        if (list && list.length) {
                            for (var i = 0; i < list.length; i++) {
                                var t = list[i];
                                var tid = t ? (t.audioTrackId || t.id || t.trackId || '') : '';
                                if (tid === trackId) { target = t; break; }
                            }
                            if (!target && trackId) {
                                var tidPre = (String(trackId).indexOf(';') >= 0) ? '' : trackId.split('.')[0];
                                var wantLang = tidPre.toLowerCase().split('-')[0];
                                for (var j = 0; j < list.length && wantLang; j++) {
                                    var t2 = list[j];
                                    var l2 = t2 ? (t2.languageCode || (t2.language && t2.language.languageCode) || '') : '';
                                    if (l2 && l2.toLowerCase().split('-')[0] === wantLang) { target = t2; break; }
                                }
                            }
                        }
                        if (target) {
                            p.setAudioTrack(target);
                            setTimeout(reportIframeAudioTracks, 350);
                            return;
                        }
                        if (attempt < 8) setTimeout(function(){ applyTrack(attempt + 1); }, 450);
                    } catch(err) {
                        if (attempt < 8) setTimeout(function(){ applyTrack(attempt + 1); }, 450);
                    }
                };
                if (trackId) applyTrack(0);
            } catch(err) {}
        } else if (e.data && e.data.type === 'PHANTOM_SET_CAPTIONS') {
            try {
                var isEnabled = !!e.data.enabled;
                var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                if (p) {
                    if (isEnabled) {
                        try { if (typeof p.loadModule === 'function') p.loadModule('captions'); } catch(err) {}
                        try {
                            var tl = (typeof p.getOption === 'function') ? p.getOption('captions', 'tracklist') : null;
                            if (tl && tl.length > 0) {
                                var chosen = null;
                                for (var i = 0; i < tl.length; i++) {
                                    if (tl[i].languageCode === 'id' || tl[i].languageCode === 'in') {
                                        chosen = tl[i]; break;
                                    }
                                }
                                if (!chosen) {
                                    for (var i = 0; i < tl.length; i++) {
                                        if (tl[i].languageCode === 'jv' || tl[i].languageCode === 'en') {
                                            chosen = tl[i]; break;
                                        }
                                    }
                                }
                                if (!chosen) chosen = tl[0];
                                p.setOption('captions', 'track', chosen);
                            } else {
                                p.setOption('captions', 'track', { 'languageCode': 'id' });
                            }
                        } catch(err) {}
                    } else {
                        try {
                            if (typeof p.unloadModule === 'function') p.unloadModule('captions');
                            if (typeof p.setOption === 'function') p.setOption('captions', 'track', {});
                        } catch(err) {}
                    }
                }
                var subBtn = document.querySelector('.ytp-subtitles-button');
                if (subBtn) {
                    var pressed = (subBtn.getAttribute('aria-pressed') === 'true');
                    if (isEnabled && !pressed) {
                        subBtn.click();
                    } else if (!isEnabled && pressed) {
                        subBtn.click();
                    }
                }
                var sEl = document.getElementById('phantom-caption-lock');
                if (!sEl) {
                    sEl = document.createElement('style');
                    sEl.id = 'phantom-caption-lock';
                    document.head.appendChild(sEl);
                }
                if (isEnabled) {
                    sEl.textContent = '.ytp-caption-window-container, .caption-window, .captions-text, .caption-visual-line, .ytp-caption-segment { display: block !important; visibility: visible !important; opacity: 1 !important; z-index: 2147483647 !important; }';
                } else {
                    sEl.textContent = '.ytp-caption-window-container, .caption-window, .captions-text, .caption-visual-line, .ytp-caption-segment { display: none !important; visibility: hidden !important; opacity: 0 !important; }';
                }
            } catch(err) {}
        } else if (e.data && e.data.type === 'PHANTOM_SET_AUDIO_ONLY') {
            try {
                var audioOnly = !!e.data.enabled;
                var aEl = document.getElementById('phantom-audio-only-lock');
                if (!aEl) {
                    aEl = document.createElement('style');
                    aEl.id = 'phantom-audio-only-lock';
                    (document.head || document.documentElement).appendChild(aEl);
                }
                if (audioOnly) {
                    aEl.textContent = 'html, body, #player, #movie_player, .html5-video-player { width: 1px !important; height: 1px !important; overflow: hidden !important; contain: strict !important; } .html5-video-container, video.html5-main-video, video { visibility: hidden !important; opacity: 0 !important; pointer-events: none !important; width: 1px !important; height: 1px !important; }';
                    var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    if (p) {
                        try { if (typeof p.setPlaybackQualityRange === 'function') p.setPlaybackQualityRange('tiny', 'tiny'); } catch(err) {}
                        try { if (typeof p.setPlaybackQuality === 'function') p.setPlaybackQuality('tiny'); } catch(err) {}
                    }
                } else {
                    aEl.textContent = '';
                }
            } catch(err) {}
        } else if (e.data && e.data.type === 'PHANTOM_SET_SURFACE_ACTIVE') {
            try {
                var isActive = !!e.data.active;
                var sLock = document.getElementById('phantom-surface-suspend-lock');
                if (!sLock) {
                    sLock = document.createElement('style');
                    sLock.id = 'phantom-surface-suspend-lock';
                    (document.head || document.documentElement).appendChild(sLock);
                }
                var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                if (!isActive) {
                    sLock.textContent = 'html, body, #player, #movie_player, .html5-video-player { width: 1px !important; height: 1px !important; overflow: hidden !important; contain: strict !important; } .html5-video-container, video.html5-main-video, video { visibility: hidden !important; opacity: 0 !important; pointer-events: none !important; width: 1px !important; height: 1px !important; }';
                    if (p) {
                        try { if (typeof p.setPlaybackQualityRange === 'function') p.setPlaybackQualityRange('tiny', 'tiny'); } catch(err) {}
                        try { if (typeof p.setPlaybackQuality === 'function') p.setPlaybackQuality('tiny'); } catch(err) {}
                    }
                } else {
                    sLock.textContent = '';
                    var rq = e.data.restoreQuality;
                    if (p && rq && rq !== 'auto') {
                        try { if (typeof p.setPlaybackQualityRange === 'function') p.setPlaybackQualityRange(rq, rq); } catch(err) {}
                        try { if (typeof p.setPlaybackQuality === 'function') p.setPlaybackQuality(rq); } catch(err) {}
                    }
                }
            } catch(err) {}
        } else if (e.data && e.data.type === 'PHANTOM_MEDIA_WAKE') {
            isIframePlaybackDesired = true;
            flushDeferredRafs();
        } else if (e.data && e.data.type === 'PHANTOM_MEDIA_SLEEP') {
            isIframePlaybackDesired = false;
            if (isIframeBackground && !isIframeMediaActive) {
                clearBgRafTimers();
            }
        } else if (e.data && e.data.type === 'PHANTOM_REQUEST_AUDIO_TRACKS') {
            lastIframeAudioKey = '';
            
                lastIframeAudioKey = '';
                lastSentIframeAudioKey = '';
                reportIframeAudioTracks();
        } else if (e.data && e.data.type === 'PHANTOM_CLEAN') {
            if (!isIframeBackground) {
                clean();
                reportIframeAudioTracks();
            }
        } else if (e.data && e.data.type === 'PHANTOM_SET_BACKGROUND_MODE') {
            try {
                isIframeBackground = !!e.data.background;
                if (isIframeBackground) {
                    obs.disconnect();
                    if (cleanTimerId) {
                        clearTimeout(cleanTimerId);
                        cleanTimerId = null;
                    }
                    rafPending = false;
                    if (qualityReportInterval) {
                        clearInterval(qualityReportInterval);
                        qualityReportInterval = null;
                    }
                    if (!isIframeMediaActive && !isIframePlaybackDesired) {
                        clearBgRafTimers();
                    }
                } else {
                    flushDeferredRafs();
                    if (document.documentElement) {
                        obs.observe(document.documentElement, {
                            childList: true,
                            subtree: true
                        });
                    }
                    clean();
                    reportIframeQuality();
                    if (!qualityReportInterval) {
                        qualityReportInterval = setInterval(reportIframeQuality, 4000);
                    }
                }
            } catch(err) {}
        } else if (e.data && e.data.type === 'PHANTOM_SET_TARGET_VOLUME') {
            var tv = Number(e.data.volume);
            if (!isNaN(tv)) {
                phantomTargetVolume = Math.max(0, Math.min(1, tv));
                applyTargetVolumeDirect();
            }
        } else if (e.data && e.data.type === 'PHANTOM_ENSURE_AUDIO_HEALTH') {
            enforceAudioHealth();
        }
    });

    var lastIframeAudioKey = '';
    var lastSentIframeAudioKey = '';
    function reportIframeAudioTracks() {
        try {
            var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
            if (!p || typeof p.getAvailableAudioTracks !== 'function') return;
            var list = p.getAvailableAudioTracks();
            if (!list || !list.length) return;
            var curId = '';
            try {
                var cur = (typeof p.getAudioTrack === 'function') ? p.getAudioTrack() : null;
                if (cur) curId = cur.audioTrackId || cur.id || cur.trackId || '';
            } catch(err) {}
            var out = [];
            for (var i = 0; i < list.length; i++) {
                var t = list[i] || {};
                var tid = t.audioTrackId || t.id || t.trackId || '';
                if (!tid) continue;
                var label = '';
                var dn = t.displayName || t.name;
                if (dn) {
                    if (typeof dn === 'string') label = dn;
                    else if (dn.simpleText) label = dn.simpleText;
                    else if (dn.runs) label = dn.runs.map(function(r){ return r.text || ''; }).join('');
                }
                var lang = t.languageCode || (t.language && t.language.languageCode) || '';
                if (!lang && tid) { var pre = tid.split('.')[0]; if (pre && pre.length <= 8) lang = pre; }
                if (!label) label = lang || tid;
                out.push({ id: tid, label: label, languageCode: lang, isDefault: curId ? (tid === curId) : i === 0 });
            }
            if (!out.length) return;
            var json = JSON.stringify(out);
            if (json === lastIframeAudioKey) return;
            lastIframeAudioKey = json;
            window.parent.postMessage({ type: 'PHANTOM_AUDIO_TRACKS', tracks: json }, '*');
            lastSentIframeAudioKey = json;
        } catch(e) {}
    }

    var lastQualityReportKey = '';
    function reportIframeQuality() {
        reportIframeAudioTracks();
        try {
            var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
            if (p) {
                var levels = (typeof p.getAvailableQualityLevels === 'function') ? p.getAvailableQualityLevels() : [];
                var current = (typeof p.getPlaybackQuality === 'function') ? p.getPlaybackQuality() : 'auto';
                var tracks = (typeof p.getOption === 'function') ? p.getOption('captions', 'tracklist') : [];
                var subBtn = document.querySelector('.ytp-subtitles-button');
                var hasCaps = !!(tracks && tracks.length > 0) || (subBtn != null && subBtn.style.display !== 'none');
                var key = current + '|' + (levels ? levels.join(',') : '') + '|' + (hasCaps ? '1' : '0');
                if (key !== lastQualityReportKey) {
                    lastQualityReportKey = key;
                    window.parent.postMessage({
                        type: 'PHANTOM_QUALITY_REPORT',
                        current: current,
                        levels: levels,
                        hasCaptions: hasCaps
                    }, '*');
                }
            }
        } catch(e) {}
    }

    var phantomTargetVolume = 1.0;
    var isEnforcingAudio = false;
    var audioFixWindowStart = 0;
    var audioFixBurstCount = 0;
    function applyTargetVolumeDirect() {
        if (isEnforcingAudio) return false;
        isEnforcingAudio = true;
        var changed = false;
        try {
            var targetVol = phantomTargetVolume;
            var targetPct = Math.round(targetVol * 100);
            var vid = document.querySelector('video.html5-main-video') || document.querySelector('video');
            if (vid) {
                if (vid.muted) {
                    vid.muted = false;
                    changed = true;
                }
                if (typeof vid.volume === 'number' && Math.abs(vid.volume - targetVol) > 0.015) {
                    vid.volume = targetVol;
                    changed = true;
                }
            }
            var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
            if (p) {
                if (typeof p.isMuted === 'function' && p.isMuted()) {
                    if (typeof p.unMute === 'function') {
                        p.unMute();
                        changed = true;
                    }
                }
                if (typeof p.getVolume === 'function' && Math.abs(p.getVolume() - targetPct) >= 2) {
                    if (typeof p.setVolume === 'function') {
                        p.setVolume(targetPct);
                        changed = true;
                    }
                }
            }
        } catch(e) {
        } finally {
            isEnforcingAudio = false;
        }
        return changed;
    }

    function enforceAudioHealth() {
        if (isEnforcingAudio) return;
        var now = Date.now();
        if (now - audioFixWindowStart > 2000) {
            audioFixWindowStart = now;
            audioFixBurstCount = 0;
        }
        if (audioFixBurstCount >= 8) return;
        if (applyTargetVolumeDirect()) {
            audioFixBurstCount++;
        }
    }
    document.addEventListener('play', enforceAudioHealth, true);
    document.addEventListener('playing', enforceAudioHealth, true);
    document.addEventListener('loadeddata', enforceAudioHealth, true);
    document.addEventListener('canplay', enforceAudioHealth, true);
    document.addEventListener('volumechange', enforceAudioHealth, true);

    qualityReportInterval = setInterval(reportIframeQuality, 4000);
    document.addEventListener('DOMContentLoaded', reportIframeQuality);
    window.addEventListener('load', reportIframeQuality);
})();
"""
}
