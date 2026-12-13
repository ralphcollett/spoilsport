package spoilsport

import kotlinx.serialization.Serializable

/** One Section of the site (men's or women's): its Competitions and Featured Teams. Held in sections.json. */
@Serializable
data class SectionConfig(
    val section: String,
    val competitions: List<CompetitionFeed>,
    val featuredTeams: List<FeaturedTeam>,
)

/** A Competition as the site names it, and the ESPN league it is read from. */
@Serializable
data class CompetitionFeed(val name: String, val espn: String)

/** A Featured Team, identified by ESPN's team id: names alone can't tell a club's men's and women's teams apart. */
@Serializable
data class FeaturedTeam(val espnId: String, val name: String)
