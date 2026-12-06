# Spoilsport: plan to grill

Working name: **Spoilsport**, a spoiler-free football highlights site.

> Starting brief for a `/grill-with-docs` session. It is deliberately unfinished: the
> decisions already made are under **Settled**, and everything the session should
> work through is under **Open questions**. Expect the session to write `GLOSSARY.md`
> and `docs/adr/`; run `/to-spec` afterwards to turn the outcome into a spec.

## Problem

Fans who can't watch a match live want to catch up on the highlights later without
learning the result first. The official highlights are usually on YouTube, but the
route to them gives the score away: video titles ("Arsenal 2–1 Chelsea"), thumbnails
with the scoreline, video length, results in search, and recommendations at the end.

## Goal

A website that lists every fixture in the competitions below and, once highlights
are available, lets the user watch them without the site revealing the result.

## Settled

- **Competitions (men's):** Premier League (all fixtures) and England men's national
  team (all fixtures).
- **Competitions (women's):** Women's Super League (all fixtures) and England women's
  national team, the Lionesses (all fixtures).
- **Men's/women's toggle:** one switch moves the whole site between the two sets.
- **No "is it worth watching?" rating** or other judgement on match quality.
- **Highlights are linked or embedded, never hosted.** No video is copied or stored.
- Only official sources (leagues, clubs, broadcasters, the FA).

## Constraints already known

- **YouTube's developer policies:** for embedded players, the title and thumbnail
  must stay visible and unmodified, and standard parts of the player must not be
  blocked or covered. Hiding the title with an overlay is not allowed.
  - Allowed: showing no video metadata on our own pages; loading the player only
    when the user clicks; the official `controls=0` parameter (hides the progress
    bar and duration).
  - So the title may still appear in the player. The site reduces spoilers rather
    than guaranteeing none, and should say so.
- **YouTube Data API quota:** search is expensive. Prefer each channel's uploads
  playlist or RSS feed.
- **Geo-restrictions:** some highlights are blocked in some countries.

## Spoiler channels to close (on our side)

| Leak | Example |
|---|---|
| Score or result text | "FT 2–1", "AET", "won on penalties" |
| Video metadata | title, thumbnail, duration, view count |
| Clip counts | "3 goal clips" implies the number of goals |
| Timing and ordering | a later "extended highlights" upload suggests drama |
| Tables and form | updated league position, form guide (W/L/D) |
| End screen | YouTube recommendations with scores in thumbnails |
| Notifications and shares | share previews (Open Graph) carrying the video title |
| Next fixture | "next round" or knockout progress shows who won a cup tie |

## Rough shape (to be challenged)

1. **Fixture ingestion:** fixtures and kick-off times per competition.
2. **Highlights discovery:** poll official channels after the expected end of a match.
3. **Matching:** connect an uploaded video to a fixture (team names, aliases, upload time).
4. **Readiness:** a fixture becomes "highlights ready" once a matching video is found.
5. **Viewing:** a spoiler-safe watch page with the player loaded on click.
6. **Front end:** fixture list by matchday or date; men's/women's toggle.

Leaning towards a Kotlin backend (Ktor) because it's my day-to-day language. Not decided.

## Open questions (for the grill)

### Domain language
- Fixture vs match vs game: which term, and does it change once played?
- What exactly is a "highlights package": one video, or several (short, extended,
  full replay)?
- "Source" vs "channel" vs "broadcaster": what is the unit we track?
- What does "ready" mean, and can a fixture stop being ready (video removed or blocked)?
- Naming for the toggle: "men's/women's", "Premier League/WSL", or something else?

### Scope
- England national teams: friendlies, qualifiers and tournament matches all in?
  U21s? Club cup competitions (FA Cup, League Cup, Champions League) are presumably out.
- How far back: this season only, or an archive?
- One season's worth of fixtures at a time, or rolling?

### Data sources
- Which fixture source covers all four competitions, including WSL and Lionesses
  matches, with kick-off times? One source or several?
- Which official channels publish highlights for each competition, and which put the
  score in their titles? Does this differ between UK and overseas audiences?
- What happens when highlights aren't on YouTube at all (e.g. a broadcaster's own app)?
  Link out with a warning, or leave them out?

### Spoiler safety
- How do we handle the title still showing in the embedded player?
  Accept and warn, prefer score-free channels, or link out instead of embedding?
- Do we stop playback before the end screen?
- How do we handle extra time and penalties so neither the list nor the watch page
  gives them away?
- Should "ready" appear at a fixed delay after kick-off for every match, so the
  timing doesn't hint at anything?
- What counts as a spoiler in our own UI (postponed or abandoned matches, red-card
  replays, cup progression)?

### Users and features
- Accounts or none? Favourite team without an account (local storage)?
- Do we track "watched" per fixture?
- Notifications ("Brighton highlights are ready"): in scope, or later?
- Mobile-first web, or does any of this need an app?

### Operations
- Polling schedule and quota budget per matchday.
- What happens when matching fails: manual override, or show "not found"?
- Hosting and cost ceiling for a side project.
- Legal and terms review: YouTube API terms, club and league terms, the
  Football DataCo position on fixture lists.

## Out of scope (for now)

- Match-quality ratings or recommendations.
- Live scores, stats, tables, news.
- Any non-official or unlicensed video source.
- Competitions beyond the four above.
