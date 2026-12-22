# Spoiler-reducing YouTube player

Most official Sources put the score in the video title, and YouTube gives no way to turn off the end screen, whose recommendations carry scores. So instead of guaranteeing no spoilers, we reduce them:

- Our pages show no video metadata.
- The Highlights start playing as the watch page loads, with `controls=0` (no progress bar or duration).
- The **Curtain** covers the whole player until the Highlights are actually playing, hiding YouTube's cover image, which often shows the score. If the browser blocks autoplay, the play button appears on it.
- The **Shield** covers the top of the player, where YouTube shows the title. It stays for the first 8 seconds of playback and 4 seconds after resuming, comes back on pause, and explains why it's there. The viewer can close it for good.
- A patch in the bottom right corner covers YouTube's "More videos" strip, whose cover images can give away other results. It comes and goes with the Shield, but the viewer closes each one separately.
- Once playing, a see-through layer over the player takes every click, tap and hover, so YouTube never sees the pointer and never shows the title on hover. Our own controls replace YouTube's: click or tap, Space and K play and pause, and our own button puts the whole player, Shield included, in full screen. YouTube's player can't take keyboard focus.
- YouTube often plays an advert before the Highlights. While it does, the Curtain and the layer step aside so the viewer can see and skip it, and the Shield says it's an advert. For the first 5.5 seconds of each advert a patch covers the bottom right corner, where YouTube's skip countdown includes a small copy of the video's cover image. The Curtain comes back just before the advert ends, to hide the cover image until the Highlights play. YouTube doesn't officially tell the page about adverts; we compare the length its player reports in its progress messages with the video's. If that stops working, the Curtain stays down through adverts and says one may be playing.
- Sources without scores in their titles rank first.
- The Highlights play right to the end. The player is then removed from the page, so YouTube's suggestions after the video don't stay there.

The Curtain, the Shield and the layer are all drawn over the player, which breaks YouTube's Required Minimum Functionality rules for embedded players: they hide YouTube's branding and title and stop viewers using YouTube's own controls. That was a deliberate choice (December 2026): hiding the score matters more to the site than strict compliance. The risk is that YouTube acts against the site, for example by revoking the API key used to find Highlights. If that happens, remove all three and go back to a warning above the player.

The Curtain doesn't come back on pause. A check in December 2026 (headless Chrome, `controls=0`, `rel=0`) showed YouTube displays only the paused frame there, with no "More videos" strip and no title. If that changes, the Curtain should cover pauses too.

## Considered Options

- **Keeping the Curtain down during adverts** (dropped December 2026): the wait looked like slow loading, 20 seconds in one check, and the viewer couldn't skip.
- **Warning above the player only, no overlay** (the original decision): within the rules, but the title, often with the score, shows at the start and on every pause.
- **Blurring the cover image instead of the Curtain**: the player comes from another site, so a blur only works in some browsers, and large score digits stay readable through it.
- **Bringing the Shield back while the pointer is over the player**, instead of the layer: leaves YouTube's controls alone, but covers the top of the picture whenever the mouse is there.
- **Link out to YouTube**: the watch page shows the title, description, comments and recommendations.
- **Only Sources with score-free titles**: most Premier League and WSL Fixtures would have no Highlights.
- **Stopping about 10 seconds before the end** (the original decision, dropped December 2026): kept most end-screen cards off the page, but cut off the end of the Highlights.

## Consequences

End-screen cards that a Source adds to the last 5–20 seconds of a video can show, and may give away other results. If the browser blocks autoplay, a play button appears on the Curtain. Viewers lose YouTube's own controls (captions, quality, the YouTube link); volume is left to the device, and there's deliberately no progress bar.
