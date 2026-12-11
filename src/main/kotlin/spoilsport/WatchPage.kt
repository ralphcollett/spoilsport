package spoilsport

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/** File name of a Fixture's watch page, safe for any Fixture id. */
val Fixture.watchPage: String get() = "fixtures/" + id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".html"

/**
 * A Fixture's watch page: only the teams, Competition and kick-off. Implements the spoiler-reducing player
 * (ADR 0002): a pre-play warning, the YouTube IFrame API loaded only after the viewer clicks, controls=0 so the
 * progress bar and duration stay hidden, and playback stopped [STOP_BEFORE_END_SECONDS] before the end, when the
 * player is removed (never covered) and replaced by our own "Finished" panel, so the end screen never shows.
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
            |<style>
            |body { font-family: system-ui, sans-serif; margin: 0 auto; max-width: 48rem; padding: 1rem; line-height: 1.4; }
            |.warning { background: #fff6d6; border-left: 4px solid #e0b000; padding: 0.5rem 0.75rem; }
            |.player { position: relative; width: 100%; min-width: 200px; min-height: 200px; aspect-ratio: 16 / 9; background: #111;
            |  display: flex; align-items: center; justify-content: center; }
            |.player iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
            |#play { font-size: 1.25rem; padding: 0.75rem 1.5rem; cursor: pointer; }
            |.finished { padding: 2rem 1rem; text-align: center; background: #f2f2f2; }
            |</style>
            |</head>
            |<body>
            |<p><a href="../index.html">&larr; All Fixtures</a></p>
            |<main>
            |<h1 class="teams">$teams</h1>
            |<p><span class="competition">${fixture.competition.escaped()}</span> &middot; <span class="kick-off">${fixture.kickOff.atZone(zone).format(kickOffFormat)}</span></p>
            |<p class="warning" id="warning">Heads up: YouTube may briefly show the video's title, which can include the score.
            |Look away from the top of the player when it starts and if you pause.</p>
            |<div class="player" id="player" data-video="$encodedVideo">
            |<button id="play" type="button">Play highlights</button>
            |</div>
            |<template id="finished-template">
            |<div class="finished" id="finished">
            |<p><strong>Finished</strong></p>
            |<p>We stopped just before the end so YouTube's suggestions don't spoil other results.</p>
            |<p><a href="../index.html">Back to all Fixtures</a></p>
            |</div>
            |</template>
            |</main>
            |<script>
            |$SCRIPT
            |</script>
            |</body>
            |</html>
            |""".trimMargin()
    }

    companion object {
        const val STOP_BEFORE_END_SECONDS = 10

        private val SCRIPT = """
            |(function () {
            |  var STOP_BEFORE_END = $STOP_BEFORE_END_SECONDS;
            |  var container = document.getElementById('player');
            |  var button = document.getElementById('play');
            |  var player = null;
            |  var timer = null;
            |
            |  button.addEventListener('click', function () {
            |    button.disabled = true;
            |    var slot = document.createElement('div');
            |    slot.id = 'yt-player';
            |    container.replaceChildren(slot);
            |    window.onYouTubeIframeAPIReady = function () {
            |      player = new YT.Player('yt-player', {
            |        host: 'https://www.youtube-nocookie.com',
            |        videoId: atob(container.dataset.video),
            |        width: '100%',
            |        height: '100%',
            |        playerVars: { controls: 0, rel: 0, playsinline: 1, autoplay: 1 },
            |        events: {
            |          onReady: function (event) {
            |            event.target.playVideo();
            |            timer = setInterval(checkNearEnd, 250);
            |          },
            |          onStateChange: function (event) {
            |            if (event.data === YT.PlayerState.ENDED) finish();
            |          }
            |        }
            |      });
            |    };
            |    var api = document.createElement('script');
            |    api.src = 'https://www.youtube.com/iframe_api';
            |    document.head.appendChild(api);
            |  });
            |
            |  function checkNearEnd() {
            |    var duration = player && player.getDuration();
            |    if (duration > STOP_BEFORE_END && player.getCurrentTime() >= duration - STOP_BEFORE_END) finish();
            |  }
            |
            |  // Stop, then take the player off the page entirely: nothing is ever drawn over it.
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
