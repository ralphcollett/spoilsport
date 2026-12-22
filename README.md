# Spoilsport

Spoiler-free football highlights for UK viewers: **https://ralphcollett.github.io/spoilsport/**

Spoilsport lists the past week's Fixtures of every Premier League and WSL team, and of England's men's and women's teams. When official highlights appear on YouTube it links to them, without showing the score, the video title, or anything else that gives the result away.

## How it works

A Kotlin job runs every 15 minutes in GitHub Actions. Each run:

1. **Fetches Fixtures** from ESPN's public scoreboard JSON for every configured Competition in the Catch-up Window: the past 7 days plus today, UK time.
2. **Polls Sources.** These are official YouTube channels, read through the YouTube Data API.
3. **Pairs** each Fixture with its Highlights video, using the Source's Pairing Rule.
4. **Generates a static site** and publishes it to GitHub Pages.

A spoiler-leak check runs before anything is written. If any page contains a scoreline or a video title, the run fails and the last good site stays up.

The watch page starts the highlights straight away, with the controls and timeline hidden. A "Hiding spoilers" shield covers the video's title, which often includes the score, while YouTube shows it. The highlights play right to the end, then the player is removed so YouTube's related videos don't stay on the page. The shield goes against YouTube's embed rules on purpose; see ADR 0002.

State between runs, such as Pairings and settled Fixture dates, lives in `state.json`. It is published alongside the site and never holds scores or titles.

## Configuration

Everything that changes season to season is reviewable JSON in `src/main/resources/`:

| File | What it holds |
| --- | --- |
| `sections.json` | Each Section (men's and women's): its Competitions, with their ESPN league, and its Featured Teams, by ESPN team ID |
| `sources.json` | The YouTube channels watched for Highlights: the Competitions (or, for a club channel, the team) each one covers, its Sections, tier and Pairing Rule. A channel can be given by handle; its ID is looked up once and kept in `state.json` |
| `aliases.json` | Other names teams go by in video titles, such as "Spurs" or "Man Utd" |

When teams are promoted or relegated, update `sections.json`. Add an Alias for any team whose name ends in a suffix like "Town" or "City", or a test will fail.

## Running locally

You need Java 21.

```bash
./gradlew test
```

```bash
./gradlew run --args="build/site"
```

Then open `build/site/index.html`. Without `YOUTUBE_API_KEY` set, the run skips polling Sources, so no Highlights appear. Fixtures need no key.

The browser tests use Playwright, and Chromium is installed automatically on the first run.

## Deployment

`.github/workflows/publish.yml` builds, tests and deploys on every push to `main`, every 15 minutes, and on manual dispatch. It needs one repository secret:

```bash
gh secret set YOUTUBE_API_KEY --repo ralphcollett/spoilsport
```

## Docs

- [GLOSSARY.md](GLOSSARY.md): the domain language. Use these words in code, issues and commits. For example, say "Fixture", not "match".
- [docs/adr/](docs/adr/): decisions and why they were made, such as the UK-only audience, the spoiler-reducing player, the static scheduled build, and Fixtures from ESPN.
- Work is tracked in [GitHub Issues](https://github.com/ralphcollett/spoilsport/issues). The v1 spec is [#1](https://github.com/ralphcollett/spoilsport/issues/1).
