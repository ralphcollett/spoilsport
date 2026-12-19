# Static site rebuilt on a schedule

The site has no accounts and no admin page, and the only viewer choice it remembers (the Section) is kept in the browser, so it holds no per-user state on a server. A scheduled Kotlin job fetches Fixtures (from ESPN, see 0004), polls Sources on YouTube, matches Highlights, and regenerates a static site served from free static hosting. We accept that Highlights may appear 10–20 minutes after upload in exchange for no server to run or pay for.

## Considered Options

- **Ktor server with a database**: faster updates and room for accounts and notifications, but costs money and needs looking after. Revisit if notifications or accounts come into scope.
- **Serverless functions with a key-value store**: cheap, but more vendor-specific parts for no gain over a static build.
