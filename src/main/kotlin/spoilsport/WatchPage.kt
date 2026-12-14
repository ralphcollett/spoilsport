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
 * hidden. A spoiler shield covers the top of the player, where YouTube shows the title, until the title has gone
 * ([SHIELD_SECONDS] into playback, or [SHIELD_AFTER_PAUSE_SECONDS] after resuming) and comes back on pause, unless
 * the viewer closes it. Playback stops [STOP_BEFORE_END_SECONDS] before the end, when the player is removed and
 * replaced by our own "Finished" panel, so the end screen never shows. If the browser blocks autoplay, a play button
 * appears instead.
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
            |<html lang="en-GB" data-section="${SectionToggle.slug(fixture.section)}">
            |<head>
            |<meta charset="utf-8">
            |<meta name="viewport" content="width=device-width, initial-scale=1">
            |<title>Spoilsport</title>
            |${Favicon.link}
            |<style>
            |body { font-family: system-ui, sans-serif; margin: 0 auto; max-width: 48rem; padding: 1rem; line-height: 1.4; }
            |.warning { background: #fff6d6; border-left: 4px solid #e0b000; padding: 0.5rem 0.75rem; }
            |.player { position: relative; width: 100%; min-width: 200px; min-height: 200px; aspect-ratio: 16 / 9; background: #111;
            |  display: flex; align-items: center; justify-content: center; }
            |.player iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
            |#play { position: absolute; z-index: 1; font-size: 1.25rem; padding: 0.75rem 1.5rem; cursor: pointer; }
            |.shield { position: absolute; z-index: 2; top: 0; left: 0; right: 0; min-height: 4.5rem; height: 22%; box-sizing: border-box;
            |  display: flex; align-items: center; gap: 0.75rem; padding: 0.5rem 0.75rem; background: #111; color: #fff;
            |  font-size: 0.9rem; transition: opacity 0.8s; }
            |.shield p { margin: 0; flex: 1; }
            |.shield button { flex: none; background: transparent; color: #fff; border: 1px solid #fff8; border-radius: 4px; padding: 0.3rem 0.6rem; cursor: pointer; }
            |.shield.faded { opacity: 0; pointer-events: none; }
            |.finished { padding: 2rem 1rem; text-align: center; background: #f2f2f2; }
            |${SectionToggle.css}
            |</style>
            |</head>
            |<body>
            |<p><a href="../index.html">&larr; All Fixtures</a></p>
            |${SectionToggle.nav(listHref = "../index.html")}
            |<main>
            |<h1 class="teams">$teams</h1>
            |<p><span class="competition">${fixture.competition.escaped()}</span> &middot; <span class="kick-off">${fixture.kickOff.atZone(zone).format(kickOffFormat)}</span></p>
            |<p class="warning" id="warning">The highlights start straight away. If YouTube shows anything that gives the result away, it's
            |most likely the title at the top of the player, so we cover it while it's there.</p>
            |<div class="player" id="player" data-video="$encodedVideo">
            |<div id="yt-player"></div>
            |<div class="shield" id="shield" role="note">
            |<p><strong>Hiding spoilers.</strong> YouTube shows the video's title here, and it often includes the score. This fades once the title has gone.</p>
            |<button id="shield-close" type="button">Show title</button>
            |</div>
            |<button id="play" type="button" hidden>Play highlights</button>
            |</div>
            |<template id="finished-template">
            |<div class="finished" id="finished">
            |<p><strong>Finished</strong></p>
            |<p>We stopped just before the end so YouTube's suggestions don't spoil other results.</p>
            |<p><a href="../index.html">Back to all Fixtures</a></p>
            |</div>
            |</template>
            |</main>
            |${SectionToggle.script}
            |<script>
            |$SCRIPT
            |</script>
            |</body>
            |</html>
            |""".trimMargin()
    }

    companion object {
        const val STOP_BEFORE_END_SECONDS = 10

        /** Seconds of playback before the shield fades: YouTube shows the title for the first few seconds. */
        const val SHIELD_SECONDS = 8

        /** Seconds after resuming before the shield fades again: YouTube shows the title on pause and briefly after. */
        const val SHIELD_AFTER_PAUSE_SECONDS = 4

        /** How long to wait for autoplay before offering a play button. */
        const val AUTOPLAY_WAIT_MS = 2000

        private val SCRIPT = """
            |(function () {
            |  var STOP_BEFORE_END = $STOP_BEFORE_END_SECONDS;
            |  var container = document.getElementById('player');
            |  var shield = document.getElementById('shield');
            |  var button = document.getElementById('play');
            |  var player = null;
            |  var timer = null;
            |  var started = false;
            |  var playing = false;
            |  var playingSince = 0;
            |  var shieldFor = $SHIELD_SECONDS;
            |  var shieldClosed = false;
            |
            |  document.getElementById('shield-close').addEventListener('click', function () {
            |    shieldClosed = true;
            |    shield.classList.add('faded');
            |  });
            |
            |  button.addEventListener('click', function () {
            |    button.hidden = true;
            |    if (player) player.playVideo();
            |  });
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
            |          event.target.playVideo();
            |          timer = setInterval(tick, 250);
            |          // Browsers may block autoplay with sound: then the viewer starts it.
            |          setTimeout(function () { if (!started && player) button.hidden = false; }, $AUTOPLAY_WAIT_MS);
            |        },
            |        onStateChange: function (event) {
            |          if (event.data === YT.PlayerState.ENDED) return finish();
            |          if (event.data === YT.PlayerState.PLAYING) {
            |            if (started) shieldFor = $SHIELD_AFTER_PAUSE_SECONDS;
            |            started = true;
            |            playing = true;
            |            button.hidden = true;
            |            playingSince = player.getCurrentTime();
            |          } else if (event.data === YT.PlayerState.PAUSED) {
            |            playing = false;
            |            if (!shieldClosed) shield.classList.remove('faded');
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
            |    if (playing && now - playingSince >= shieldFor) shield.classList.add('faded');
            |    var duration = player.getDuration();
            |    if (duration > STOP_BEFORE_END && now >= duration - STOP_BEFORE_END) finish();
            |  }
            |
            |  // Stop, then take the player off the page entirely before the end screen can show.
            |  function finish() {
            |    if (!player) return;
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
