# Fixtures from ESPN's public scoreboard JSON

API-Football's free plan only serves seasons 2022–2024, so it can't supply current Fixtures, and the site must not cost money. Fixture Ingestion therefore reads ESPN's public scoreboard JSON (`site.api.espn.com/.../soccer/<league>/scoreboard?dates=yyyyMMdd`). It needs no key and covers every Competition we list: the Premier League, WSL, the men's and women's domestic cups, the UEFA club competitions and England's qualifiers and tournaments. Featured Teams are identified by ESPN team id, because names can't tell a club's men's and women's teams apart. The endpoint is undocumented and could change without notice; if it does, the scheduled run fails and the last good site stays up until we fix it.

The endpoint takes one league and one date per request, so each date's Fixtures are cached in the published state and reused once that date is settled (12 hours after it ends). A normal run only asks about today, and about yesterday until midday.

## Considered Options

- **API-Football paid plan**: the original design, but it costs money.
- **football-data.org free tier**: official, with a key, but has no WSL or domestic cups.
- **Per-team calendar (ICS) feeds**: also unofficial, about 35 feeds to keep track of, and no reliable Postponed or Abandoned status.
- **ESPN's all-leagues scoreboard**: one request per date, but it is capped (100 events by default) and mixes in every league worldwide.
