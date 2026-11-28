import pathlib

root = pathlib.Path("/workspace/chats/22a3d28d679b5c93bdd271a9")

def resolve_side(path, side):
    p = root / path
    text = p.read_text(encoding="utf-8")
    out, state = [], None
    for line in text.splitlines(keepends=True):
        if line.startswith("<<<<<<<"):
            state = "ours"
            continue
        if line.startswith("=======") and state == "ours":
            state = "theirs"
            continue
        if line.startswith(">>>>>>>") and state == "theirs":
            state = None
            continue
        if state is None:
            out.append(line)
        elif state == side:
            out.append(line)
    p.write_text("".join(out), encoding="utf-8")
    print("resolved", path, "->", side)

resolve_side("app/src/main/java/com/phantom/tube/player/PhantomPlayerView.kt", "ours")
resolve_side("app/src/main/java/com/phantom/tube/ui/components/BubbleBottomNav.kt", "theirs")
resolve_side("app/src/main/java/com/phantom/tube/ui/components/PhantomTopBar.kt", "theirs")
resolve_side("app/src/main/res/drawable/ic_launcher_foreground.xml", "ours")
resolve_side("app/src/main/java/com/phantom/tube/ui/screens/player/PlayerSessionState.kt", "theirs")

p = root / "app/src/main/java/com/phantom/tube/ui/screens/player/PlayerSessionState.kt"
t = p.read_text(encoding="utf-8")
old = """                    1 -> {
                        isPlaybackStalled = false
                        isResumePending = false
                        lastProgressElapsedRealtime = SystemClock.elapsedRealtime()"""
new = """                    1 -> {
                        isPlaybackStalled = false
                        isResumePending = false
                        hasStartedFirstFrame = true
                        lastProgressElapsedRealtime = SystemClock.elapsedRealtime()"""
assert t.count(old) == 1, t.count(old)
p.write_text(t.replace(old, new), encoding="utf-8")

p = root / "app/src/main/java/com/phantom/tube/player/PlayerWebAssets.kt"
t = p.read_text(encoding="utf-8")
start = t.index("        window.loadVideo = function(videoId, startSec) {")
end_marker = "\n        // Re-uses an in-flight/playing load of the same video instead of restarting it,"
end = t.index(end_marker)
merged = """        window.loadVideo = function(videoId, startSec) {
            try {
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
            } catch(e) {
                pendingVideoId = videoId;
                pendingStartSeconds = startSec || 0;
                console.error("loadVideo error: " + e);
            }
        };
"""
t = t[:start] + merged + t[end:]
p.write_text(t, encoding="utf-8")
print("merged PlayerWebAssets loadVideo")

p = root / "app/src/main/java/com/phantom/tube/player/PhantomPlayerView.kt"
t = p.read_text(encoding="utf-8")
old = """                userAgentString = PhantomConfig.getUserAgent()"""
new = """                // Clean device WebView User-Agent while preserving native OS and Chromium versions
                userAgentString = PhantomConfig.buildCleanWebViewUserAgent(userAgentString)"""
assert t.count(old) == 1, t.count(old)
p.write_text(t.replace(old, new), encoding="utf-8")
print("patched pool user agent")

p = root / "app/build.gradle.kts"
t = p.read_text(encoding="utf-8")
t = t.replace('versionCode = 8', 'versionCode = 9', 1).replace('versionName = "2.11.26"', 'versionName = "2.11.27"', 1)
p.write_text(t, encoding="utf-8")
print("bumped version")
