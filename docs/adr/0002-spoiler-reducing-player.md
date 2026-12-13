# Spoiler-reducing YouTube player

Most official Sources put the score in the video title, and YouTube gives no way to turn off the end screen, whose recommendations carry scores. So instead of guaranteeing no spoilers, we reduce them:

- Our pages show no video metadata.
- The Highlights start playing as the watch page loads, with `controls=0` (no progress bar or duration).
- A "Hiding spoilers" shield covers the top of the player, where YouTube shows the title. It stays for the first 8 seconds of playback and 4 seconds after resuming, comes back on pause, and explains why it's there. The viewer can close it for good.
- Sources without scores in their titles rank first.
- The player is stopped about 10 seconds before the end and removed from the page before the end screen can show.

The shield is drawn over the player, which breaks YouTube's Required Minimum Functionality rules for embedded players. That was a deliberate choice (December 2026): hiding the title matters more to the site than strict compliance. The risk is that YouTube acts against the site, for example by revoking the API key used to find Highlights. If that happens, remove the shield and go back to a warning above the player.

## Considered Options

- **Warning above the player only, no overlay** (the original decision): within the rules, but the title, often with the score, shows at the start and on every pause.
- **Link out to YouTube**: the watch page shows the title, description, comments and recommendations.
- **Only Sources with score-free titles**: most Premier League and WSL Fixtures would have no Highlights.
- **Play to the end, then remove the player**: end-screen cards often appear in the last 5–20 seconds anyway.

## Consequences

The last ~10 seconds of every Highlights video are never shown. Someone "fixing" this will bring the end screen back. If the browser blocks autoplay, a play button appears instead.
