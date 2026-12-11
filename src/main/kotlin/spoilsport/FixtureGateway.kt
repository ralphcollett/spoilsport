package spoilsport

/** Where the Build gets Fixtures from. */
fun interface FixtureGateway {
    fun fixtures(window: CatchUpWindow): List<Fixture>
}
