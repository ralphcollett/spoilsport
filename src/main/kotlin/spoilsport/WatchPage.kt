package spoilsport

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/** File name of a Fixture's watch page, safe for any Fixture id. */
val Fixture.watchPage: String get() = "fixtures/" + id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".html"

/**
 * A Fixture's watch page: only the teams, Competition and kick-off. Implements the spoiler-reducing player
 * (ADR 0002): the Highlights start playing as the page loads, with controls=0 so the progress bar and duration stay
 * hidden. The Shield, which also carries the page's spoiler warning, covers the top of the player, where YouTube shows the title, until the title has gone
 * ([SHIELD_SECONDS] into playback, or [SHIELD_AFTER_PAUSE_SECONDS] after resuming) and comes back on pause, unless
 * the viewer closes it. The Highlights play right to the end, when the player is removed and replaced by our own
 * "Finished" panel, so YouTube's suggestions after the video don't stay on the page. Until the Highlights are actually playing, the
 * Curtain covers the whole player, hiding YouTube's cover image (which often shows the score). It holds a play button
 * from the start, in case the browser blocks autoplay, and says what's happening while the Highlights load and start. Once playing, a see-through layer over the player takes every click, tap and
 * hover, so YouTube never shows its title on hover. The Shield also comes back when the pointer leaves the player or
 * another window or tab takes focus, staying until the viewer is back; clicking, Space and K play and pause, and our own button puts the
 * whole player (Shield included) in full screen. A patch hides YouTube's "More videos" strip, whose cover images can
 * give away other results, whenever the title may be showing. While YouTube plays an advert, the Curtain and the layer step aside so
 * the viewer can see and skip it, and the Shield says what it is.
 */
class WatchPage(private val zone: ZoneId = UK) {
    private val kickOffFormat = DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.UK)

    fun render(fixture: Fixture, video: PairedVideo): String {
        val teams = "${fixture.homeTeam} v ${fixture.awayTeam}".escaped()
        // Base64 keeps the video id out of plain sight and away from the spoiler-leak check
        // (an id such as "a1-2bC" would otherwise look like a scoreline).
        val encodedVideo = Base64.getEncoder().encodeToString(video.videoId.toByteArray())
        return """
            |<!DOCTYPE html>
            |<html lang="en-GB">
            |<head>
            |<meta charset="utf-8">
            |<meta name="viewport" content="width=device-width, initial-scale=1">
            |<title>Spoilsport</title>
            |${Favicon.link}
            |<link rel="preconnect" href="https://www.youtube.com">
            |<link rel="preconnect" href="https://www.youtube-nocookie.com">
            |<link rel="preconnect" href="https://i.ytimg.com">
            |${SiteNotices.shareMetadata}
            |<style>
            |body { font-family: system-ui, sans-serif; margin: 0 auto; max-width: 48rem; padding: 1rem; line-height: 1.4; }
            |.player { position: relative; width: 100%; min-width: 200px; min-height: 200px; aspect-ratio: 16 / 9; background: #111;
            |  display: flex; align-items: center; justify-content: center; }
            |.player iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
            |.layer { position: absolute; z-index: 1; inset: 0; cursor: pointer; }
            |.fullscreen { position: absolute; z-index: 2; right: 0.5rem; bottom: 0.5rem; padding: 0.3rem 0.6rem; font-size: 0.85rem;
            |  background: #1d1d1dcc; color: #fff6d6; border: 1px solid #e0b000; border-radius: 4px; cursor: pointer; }
            |.fullscreen[hidden] { display: none; }
            |.player:fullscreen { aspect-ratio: auto; width: 100%; height: 100%; }
            |.player:-webkit-full-screen { aspect-ratio: auto; width: 100%; height: 100%; }
            |.curtain { position: absolute; z-index: 3; inset: 0; box-sizing: border-box; display: flex; flex-direction: column;
            |  align-items: center; justify-content: center; gap: 1rem; padding: 1rem; text-align: center;
            |  background: #fff6d6; color: #1d1d1d; border: 4px solid #e0b000; }
            |.curtain[hidden] { display: none; }
            |.curtain p { margin: 0; max-width: 28rem; }
            |.curtain .status { font-weight: 600; }
            |#play { font-size: 1.25rem; padding: 0.75rem 1.5rem; cursor: pointer; background: #1d1d1d; color: #fff6d6; border: 0; border-radius: 4px; }
            |#play[hidden] { display: none; }
            |.shield { position: absolute; z-index: 2; top: 0; left: 0; right: 0; min-height: max(4.5rem, 22%); box-sizing: border-box;
            |  display: flex; align-items: center; gap: 0.75rem; padding: 0.5rem 0.75rem; background: #fff6d6; color: #1d1d1d;
            |  border-bottom: 4px solid #e0b000; font-size: 0.9rem; transition: opacity 0.8s; }
            |.shield p { margin: 0; flex: 1; }
            |.shield button { flex: none; background: transparent; color: #1d1d1d; border: 1px solid #e0b000; border-radius: 4px; padding: 0.3rem 0.6rem; cursor: pointer; }
            |.shield.faded { opacity: 0; pointer-events: none; }
            |@media (max-width: 30rem) { .shield { font-size: 0.78rem; line-height: 1.3; padding: 0.4rem 0.6rem; } }
            |.advert-note { display: none; flex: 1; }
            |.player.advert .layer, .player.advert .fullscreen, .player.advert .shield p, .player.advert .shield button { display: none; }
            |.more-videos { position: absolute; z-index: 2; right: 0; bottom: 0; width: min(22.5rem, 100%); height: 4.5rem; box-sizing: border-box;
            |  display: flex; align-items: center; gap: 0.5rem; padding: 0.2rem 8rem 0.2rem 0.6rem; background: #fff6d6; color: #1d1d1d;
            |  border: 2px solid #e0b000; font-size: 0.75rem; line-height: 1.2; pointer-events: none; transition: opacity 0.8s, visibility 0.8s; }
            |.more-videos span { flex: 1; }
            |.more-videos button { flex: none; pointer-events: auto; background: transparent; color: #1d1d1d; border: 1px solid #e0b000;
            |  border-radius: 4px; padding: 0.3rem 0.6rem; cursor: pointer; }
            |.more-videos.faded { opacity: 0; visibility: hidden; }
            |.more-videos.faded button { pointer-events: none; }
            |.player.advert .more-videos { display: none; }
            |.advert-corner { display: none; position: absolute; z-index: 2; right: 0; bottom: 0; width: 13rem; height: 5rem; box-sizing: border-box;
            |  align-items: center; justify-content: center; padding: 0.5rem; text-align: center; background: #fff6d6; color: #1d1d1d;
            |  border: 2px solid #e0b000; font-size: 0.85rem; }
            |.player.advert .advert-corner { display: flex; }
            |.player.advert.skippable .advert-corner { display: none; }
            |.player.advert .advert-note { display: block; }
            |.player.advert .shield { opacity: 1; transition: none; }
            |.finished { padding: 2rem 1rem; text-align: center; background: #f2f2f2; }
            |${SiteNotices.css}
            |</style>
            |</head>
            |<body>
            |<p><a href="../index.html">&larr; All Fixtures</a></p>
            |<main>
            |<h1 class="teams">$teams</h1>
            |<p><span class="competition">${fixture.competition.escaped()}</span> &middot; <span class="kick-off">${fixture.kickOff.atZone(zone).format(kickOffFormat)}</span></p>
            |<div class="player" id="player" data-video="$encodedVideo">
            |<div id="yt-player"></div>
            |<div class="layer" id="layer" aria-hidden="true"></div>
            |<div class="more-videos" id="more-videos" role="note"><span><strong>Hiding other videos.</strong> Their pictures can show other scores.</span><button id="more-videos-show" type="button">Show</button></div>
            |<button class="fullscreen" id="fullscreen" type="button" hidden>Full screen</button>
            |<div class="advert-corner" id="advert-corner">Hiding the score until you can skip</div>
            |<div class="shield" id="shield" role="note">
            |<p><strong>Hiding spoilers.</strong> The highlights start straight away. YouTube shows the video's title here, and it often includes the score, so we cover it. This fades once the title has gone.</p>
            |<div class="advert-note"><strong>Advert from YouTube.</strong> Highlights next.</div>
            |<button id="shield-close" type="button">Show title</button>
            |</div>
            |<div class="curtain" id="curtain">
            |<p><strong>Hiding spoilers.</strong> YouTube's cover image often shows the score, so it stays hidden until the highlights are playing.</p>
            |<p class="status" id="curtain-status" role="status">Loading the highlights&hellip;</p>
            |<button id="play" type="button">Play highlights</button>
            |</div>
            |</div>
            |<template id="finished-template">
            |<div class="finished" id="finished">
            |<p><strong>Finished</strong></p>
            |<p><a href="../index.html">Back to all Fixtures</a></p>
            |</div>
            |</template>
            |</main>
            |${SiteNotices.footer}
            |<script>
            |$SCRIPT
            |</script>
            |</body>
            |</html>
            |""".trimMargin()
    }

    companion object {
        /** Seconds of playback before the shield fades: YouTube shows the title for the first few seconds. */
        const val SHIELD_SECONDS = 8

        /** Seconds after resuming before the shield fades again: YouTube shows the title on pause and briefly after. */
        const val SHIELD_AFTER_PAUSE_SECONDS = 4

        /** How long to wait for autoplay before the Curtain asks the viewer to press play. */
        const val AUTOPLAY_WAIT_MS = 2000

        /** How long after pressing play before the Curtain says YouTube may be playing an advert. */
        const val ADVERT_WAIT_MS = 4000

        /** Seconds into an advert before the corner is uncovered: YouTube offers its skip button after 5. */
        const val ADVERT_SKIP_SECONDS = 5.5

        /** How long before an advert ends the Curtain comes back down. YouTube reports progress about 3 times a second. */
        const val ADVERT_END_SECONDS = 0.7

        private val SCRIPT = """
            |(function () {
            |  var container = document.getElementById('player');
            |  var shield = document.getElementById('shield');
            |  var moreVideos = document.getElementById('more-videos');
            |  var button = document.getElementById('play');
            |  var curtain = document.getElementById('curtain');
            |  var curtainStatus = document.getElementById('curtain-status');
            |  var ready = false;
            |  var asked = false;
            |  function say(text) { curtainStatus.textContent = text; }
            |  var fullscreenButton = document.getElementById('fullscreen');
            |  var player = null;
            |  var timer = null;
            |  var started = false;
            |  var playing = false;
            |  var playingSince = 0;
            |  var shieldFor = $SHIELD_SECONDS;
            |  var away = false;
            |  var shieldClosed = false;
            |  var moreVideosShown = false;
            |  var frame = null;
            |  var advert = false;
            |
            |  document.getElementById('shield-close').addEventListener('click', function () {
            |    shieldClosed = true;
            |    shield.classList.add('faded');
            |  });
            |
            |  document.getElementById('more-videos-show').addEventListener('click', function () {
            |    moreVideosShown = true;
            |    moreVideos.classList.add('faded');
            |  });
            |
            |  // The play button is there from the start: if autoplay works the Curtain lifts by itself, and if the browser
            |  // blocks it the viewer needn't wait. A click before YouTube's player is ready plays as soon as it is.
            |  button.addEventListener('click', function () {
            |    asked = true;
            |    button.hidden = true;
            |    say('Starting the highlights\u2026');
            |    if (player && ready) { player.playVideo(); explainWait(); }
            |  });
            |
            |  // Only seen if an advert plays without us noticing (see onAdvertNews).
            |  function explainWait() {
            |    setTimeout(function () {
            |      if (!started && !advert) say('Still starting. YouTube may be playing an advert first.');
            |    }, $ADVERT_WAIT_MS);
            |  }
            |
            |  // While an advert plays, the Curtain and the layer step aside, so the viewer can see it and skip it.
            |  function startAdvert() {
            |    if (advert) return;
            |    advert = true;
            |    container.classList.add('advert');
            |    curtain.hidden = true;
            |    button.hidden = true;
            |    if (frame) frame.removeAttribute('tabindex');
            |  }
            |  function endAdvert() {
            |    if (!advert) return;
            |    advert = false;
            |    container.classList.remove('advert', 'skippable');
            |    // Back over YouTube's cover image until the highlights are playing.
            |    if (!started) { say('Starting the highlights\u2026'); curtain.hidden = false; }
            |    if (frame) {
            |      frame.setAttribute('tabindex', '-1');
            |      // Skipping an advert leaves keyboard focus inside YouTube's player.
            |      if (document.activeElement === frame) { frame.blur(); window.focus(); }
            |    }
            |    away = document.hidden || !document.hasFocus();
            |    shieldAgain();
            |  }
            |
            |  // YouTube has no official sign that an advert is playing, but the progress its player reports is then the
            |  // advert's: its length differs from the video's. If YouTube changes that, the Curtain just stays down.
            |  function onAdvertNews(event) {
            |    if (!player || !ready || !frame || event.source !== frame.contentWindow) return;
            |    var progress;
            |    try { progress = JSON.parse(event.data).info.progressState; } catch (e) { return; }
            |    if (!progress || !(progress.duration > 0)) return;
            |    var length = player.getDuration();
            |    if (!(length > 0)) return;
            |    var left = progress.duration - progress.current;
            |    // Cover up just before an advert ends, so the cover image never flashes up. This goes by the advert's own
            |    // progress, not a timer, as the viewer may pause it.
            |    if (Math.abs(progress.duration - length) <= 2 || left <= $ADVERT_END_SECONDS) endAdvert();
            |    else if (progress.current > 0) {
            |      startAdvert();
            |      // Until an advert can be skipped, YouTube counts down beside a small copy of the video's cover image.
            |      container.classList.toggle('skippable', progress.current >= $ADVERT_SKIP_SECONDS);
            |    }
            |  }
            |  window.addEventListener('message', onAdvertNews);
            |
            |  // YouTube shows its "More videos" strip along with the title, so the patch over it comes and goes with the
            |  // Shield, except that the viewer closes each one separately.
            |  function coverUp() {
            |    if (!moreVideosShown) moreVideos.classList.remove('faded');
            |    if (!shieldClosed) shield.classList.remove('faded');
            |  }
            |  function uncover() {
            |    moreVideos.classList.add('faded');
            |    shield.classList.add('faded');
            |  }
            |
            |  // YouTube can show its title again when the viewer's attention leaves the player: the pointer moving off it,
            |  // another window or tab taking focus. The Shield comes back, stays while they're away, and fades again
            |  // $SHIELD_AFTER_PAUSE_SECONDS seconds of playback after they return.
            |  function shieldAgain() {
            |    if (!started) return;
            |    coverUp();
            |    shieldFor = $SHIELD_AFTER_PAUSE_SECONDS;
            |    if (player) playingSince = player.getCurrentTime();
            |  }
            |  function leave() { away = true; shieldAgain(); }
            |  function comeBack() { away = false; shieldAgain(); }
            |  container.addEventListener('mouseleave', shieldAgain);
            |  window.addEventListener('blur', leave);
            |  window.addEventListener('focus', comeBack);
            |  document.addEventListener('visibilitychange', function () { if (document.hidden) leave(); else comeBack(); });
            |
            |  // The layer over the player takes every click, tap and hover, so YouTube never shows its title on hover.
            |  function playPause() {
            |    if (!player || !started) return;
            |    if (playing) player.pauseVideo(); else player.playVideo();
            |  }
            |  document.getElementById('layer').addEventListener('click', playPause);
            |  document.addEventListener('keydown', function (event) {
            |    if (event.ctrlKey || event.metaKey || event.altKey) return;
            |    var target = event.target;
            |    if (target && (target.tagName === 'BUTTON' || target.tagName === 'A' || target.tagName === 'INPUT' || target.isContentEditable)) return;
            |    if (event.key === ' ' || event.key === 'k' || event.key === 'K') {
            |      event.preventDefault();
            |      playPause();
            |    }
            |  });
            |
            |  // Full screen enlarges our whole player, so the Shield and the layer keep working.
            |  var canFullscreen = document.fullscreenEnabled || document.webkitFullscreenEnabled;
            |  fullscreenButton.hidden = !canFullscreen;
            |  fullscreenButton.addEventListener('click', function () {
            |    var current = document.fullscreenElement || document.webkitFullscreenElement;
            |    if (current) (document.exitFullscreen || document.webkitExitFullscreen).call(document);
            |    else (container.requestFullscreen || container.webkitRequestFullscreen).call(container);
            |  });
            |  function onFullscreenChange() {
            |    var current = document.fullscreenElement || document.webkitFullscreenElement;
            |    fullscreenButton.textContent = current ? 'Exit full screen' : 'Full screen';
            |  }
            |  document.addEventListener('fullscreenchange', onFullscreenChange);
            |  document.addEventListener('webkitfullscreenchange', onFullscreenChange);
            |
            |  window.onYouTubeIframeAPIReady = function () {
            |    player = new YT.Player('yt-player', {
            |      host: 'https://www.youtube-nocookie.com',
            |      videoId: atob(container.dataset.video),
            |      width: '100%',
            |      height: '100%',
            |      playerVars: { controls: 0, rel: 0, playsinline: 1, autoplay: 1 },
            |      events: {
            |        onReady: function (event) {
            |          // Keyboard focus stays on our page too, so YouTube's own shortcuts can't bring up its title.
            |          frame = event.target.getIframe && event.target.getIframe();
            |          if (frame) frame.setAttribute('tabindex', '-1');
            |          ready = true;
            |          event.target.playVideo();
            |          if (asked) explainWait();
            |          timer = setInterval(tick, 250);
            |          // Browsers may block autoplay with sound: then the viewer starts it.
            |          setTimeout(function () { if (!started && !asked && !advert) say('Press play to start the highlights.'); }, $AUTOPLAY_WAIT_MS);
            |        },
            |        onStateChange: function (event) {
            |          if (event.data === YT.PlayerState.ENDED) return finish();
            |          if (event.data === YT.PlayerState.BUFFERING && !started) say('Starting the highlights\u2026');
            |          if (event.data === YT.PlayerState.PLAYING) {
            |            endAdvert();
            |            if (started) shieldFor = $SHIELD_AFTER_PAUSE_SECONDS;
            |            started = true;
            |            playing = true;
            |            button.hidden = true;
            |            curtain.hidden = true;
            |            playingSince = player.getCurrentTime();
            |          } else if (event.data === YT.PlayerState.PAUSED) {
            |            playing = false;
            |            coverUp();
            |          }
            |        }
            |      }
            |    });
            |  };
            |  var api = document.createElement('script');
            |  api.src = 'https://www.youtube.com/iframe_api';
            |  document.head.appendChild(api);
            |
            |  function tick() {
            |    if (!player) return;
            |    var now = player.getCurrentTime();
            |    if (playing && !advert && !away && now - playingSince >= shieldFor) uncover();
            |  }
            |
            |  // The video has ended: take the player off the page so YouTube's suggestions don't stay there.
            |  function finish() {
            |    if (!player) return;
            |    if (document.fullscreenElement || document.webkitFullscreenElement) (document.exitFullscreen || document.webkitExitFullscreen).call(document);
            |    clearInterval(timer);
            |    player.stopVideo();
            |    player.destroy();
            |    player = null;
            |    container.replaceWith(document.getElementById('finished-template').content.cloneNode(true));
            |  }
            |})();
        """.trimMargin()
    }
}
