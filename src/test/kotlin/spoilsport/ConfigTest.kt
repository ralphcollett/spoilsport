package spoilsport

import kotlin.test.Test
import kotlin.test.assertEquals

class ConfigTest {
    /** Video titles drop suffixes like "Town" or "City", so each Featured Team named with one needs an Alias without it. */
    @Test
    fun `every Featured Team with a suffixed name has a short Alias`() {
        val suffixes = listOf("Town", "City", "United", "Hotspur", "Albion", "Athletic", "Wanderers", "Rovers", "County", "Lionesses")
        val aliases = Config.aliases()
        val missing = Config.sections().flatMap { it.featuredTeams }.map { it.name }.distinct().filter { team ->
            suffixes.any { team.endsWith(" $it") } && aliases.namesFor(team).size == 1
        }
        assertEquals(emptyList(), missing)
    }
}
