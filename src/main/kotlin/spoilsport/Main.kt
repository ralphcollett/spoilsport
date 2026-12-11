package spoilsport

import java.nio.file.Path
import java.time.Clock

fun main(args: Array<String>) {
    val outputDir = Path.of(args.firstOrNull() ?: "build/site")
    val clock = Clock.systemUTC()
    Build(fixtures = DemoFixtureGateway(clock), clock = clock).run(outputDir)
    println("Site written to ${outputDir.toAbsolutePath()}")
}
