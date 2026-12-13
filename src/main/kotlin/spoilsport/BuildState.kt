package spoilsport

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/**
 * What one scheduled run hands to the next. It is published next to the site, so it must never hold
 * anything that could spoil a result (no titles, no scores).
 */
@Serializable
data class BuildState(
    val pairings: List<PairedVideo> = emptyList(),
    val fixtureDays: List<FixtureDay> = emptyList(),
    /** Channel ids already looked up for Sources configured by handle. */
    val channels: Map<String, String> = emptyMap(),
    /** When each Source was last polled, so it's polled once more after a Fixture's upload window closes, then left. */
    val polledAt: Map<String, @Serializable(with = InstantSerializer::class) java.time.Instant> = emptyMap(),
    /** Other qualifying videos per Fixture, to fall back on if its Highlights are Withdrawn. */
    val alternatives: List<PairedVideo> = emptyList(),
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val FILE_NAME = "state.json"
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

        fun fromJson(text: String): BuildState = json.decodeFromString(serializer(), text)
    }
}

/** Reads the previous run's state from the published site; starts empty if there is none yet. */
class PublishedState(private val http: Http, private val url: String) {
    fun load(): BuildState = http.get(url)?.let(BuildState::fromJson) ?: BuildState()
}

object InstantSerializer : KSerializer<java.time.Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: java.time.Instant) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): java.time.Instant = java.time.Instant.parse(decoder.decodeString())
}

object LocalDateSerializer : KSerializer<java.time.LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: java.time.LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): java.time.LocalDate = java.time.LocalDate.parse(decoder.decodeString())
}
