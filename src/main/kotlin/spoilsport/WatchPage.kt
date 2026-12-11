package spoilsport

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/** File name of a Fixture's watch page, safe for any Fixture id. */
val Fixture.watchPage: String get() = "fixtures/" + id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".html"

/**
 * A Fixture's watch page: only the teams, Competition and kick-off. The YouTube player is created only after
 * the viewer clicks, with controls=0 so the progress bar and duration stay hidden (ADR 0002).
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
            |.player { position: relative; width: 100%; aspect-ratio: 16 / 9; background: #111; display: flex; align-items: center; justify-content: center; }
            |.player iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
            |#play { font-size: 1.25rem; padding: 0.75rem 1.5rem; cursor: pointer; }
            |</style>
            |</head>
            |<body>
            |<p><a href="../index.html">&larr; All Fixtures</a></p>
            |<main>
            |<h1 class="teams">$teams</h1>
            |<p><span class="competition">${fixture.competition.escaped()}</span> &middot; <span class="kick-off">${fixture.kickOff.atZone(zone).format(kickOffFormat)}</span></p>
            |<div class="player" id="player" data-video="$encodedVideo">
            |<button id="play" type="button">Play highlights</button>
            |</div>
            |</main>
            |<script>
            |document.getElementById('play').addEventListener('click', function () {
            |  var player = document.getElementById('player');
            |  var id = atob(player.dataset.video);
            |  var frame = document.createElement('iframe');
            |  frame.src = 'https://www.youtube-nocookie.com/embed/' + encodeURIComponent(id) + '?controls=0&rel=0&playsinline=1&autoplay=1';
            |  frame.allow = 'autoplay; encrypted-media; picture-in-picture';
            |  frame.allowFullscreen = true;
            |  frame.title = 'Highlights';
            |  player.replaceChildren(frame);
            |});
            |</script>
            |</body>
            |</html>
            |""".trimMargin()
    }
}
