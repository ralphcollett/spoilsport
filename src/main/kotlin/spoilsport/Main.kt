package spoilsport

import java.nio.file.Path
import java.time.Clock

fun main(args: Array<String>) {
    val outputDir = Path.of(args.firstOrNull() ?: "build/site")
    val clock = Clock.systemUTC()
    val http = JavaHttp()

    val apiKey = System.getenv("YOUTUBE_API_KEY")?.takeIf { it.isNotBlank() }
    val videos = if (apiKey != null) YouTubeDataApi(http, apiKey) else {
        System.err.println("YOUTUBE_API_KEY not set: skipping Source Polling, keeping existing Highlights.")
        VideoGateway.None
    }
    val stateUrl = System.getenv("SPOILSPORT_STATE_URL")?.takeIf { it.isNotBlank() }

    Build(
        fixtures = EspnFixtures(http, Config.sections(), clock),
        clock = clock,
        videos = videos,
        sources = Config.sources(),
        aliases = Config.aliases(),
        previousState = { if (stateUrl != null) PublishedState(http, stateUrl).load() else BuildState() },
    ).run(outputDir)
    println("Site written to ${outputDir.toAbsolutePath()}")
}
