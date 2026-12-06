# Spoiler-reducing YouTube player

YouTube's policies forbid hiding or covering the player's title, and most official Sources put the score in it. They also give no way to turn off the end screen, whose recommendations carry scores. So instead of guaranteeing no spoilers, we reduce them: our pages show no video metadata, the player loads only on click with `controls=0` (no progress bar or duration), a pre-play warning says the title may flash up, Sources without scores in their titles rank first, and the player is stopped about 10 seconds before the end and removed from the page (never overlaid) before the end screen can show.

## Considered Options

- **Overlay the title or end screen**: breaks YouTube's Required Minimum Functionality rules.
- **Link out to YouTube**: the watch page shows the title, description, comments and recommendations.
- **Only Sources with score-free titles**: most Premier League and WSL Fixtures would have no Highlights.
- **Play to the end, then remove the player**: end-screen cards often appear in the last 5–20 seconds anyway.

## Consequences

The last ~10 seconds of every Highlights video are never shown. Someone "fixing" this will bring the end screen back.
