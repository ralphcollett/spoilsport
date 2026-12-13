package spoilsport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant

/** A video a Source has published. */
data class Upload(val videoId: String, val title: String, val publishedAt: Instant, val sourceId: String)

/** What the YouTube Data API says about a video's length and where it can be watched. */
data class VideoDetails(
    val videoId: String,
    val duration: Duration,
    val embeddable: Boolean,
    val isPublic: Boolean,
    val playableInUk: Boolean,
)

interface VideoGateway {
    /** The channel's uploads, newest first, reaching back at least to [since] where the channel allows. */
    fun uploads(source: Source, channelId: String, since: Instant): List<Upload>
    fun details(videoIds: Collection<String>): Map<String, VideoDetails>

    /** The channel id behind a handle such as "@ITVSport", or null if there's no such channel. */
    fun channelId(handle: String): String?

    /** Used when no YouTube API key is configured: finds nothing, so existing Pairings are kept as they are. */
    object None : VideoGateway {
        override fun uploads(source: Source, channelId: String, since: Instant) = emptyList<Upload>()
        override fun details(videoIds: Collection<String>) = emptyMap<String, VideoDetails>()
        override fun channelId(handle: String): String? = null
    }
}

/**
 * Source Polling via the YouTube Data API v3. Reads a channel's uploads playlist (1 quota unit per page of 50)
 * rather than its RSS feed, which holds only 15 entries and is too shallow on a busy matchday. Usually one page is
 * enough; when catching up on older Fixtures it pages back, up to [MAX_PAGES].
 */
class YouTubeDataApi(
    private val http: Http,
    private val apiKey: String,
    private val baseUrl: String = "https://www.googleapis.com/youtube/v3",
) : VideoGateway {
    private val json = Json { ignoreUnknownKeys = true }

    override fun uploads(source: Source, channelId: String, since: Instant): List<Upload> {
        val playlistId = "UU" + channelId.removePrefix("UC")
        val uploads = mutableListOf<Upload>()
        var pageToken: String? = null
        for (page in 1..MAX_PAGES) {
            val url = "$baseUrl/playlistItems?part=snippet,contentDetails&maxResults=50&playlistId=$playlistId&key=${enc(apiKey)}" +
                (pageToken?.let { "&pageToken=${enc(it)}" } ?: "")
            val body = http.get(url) ?: break
            uploads += items(body).map { item ->
                val snippet = item.obj("snippet")
                val content = item.obj("contentDetails")
                Upload(
                    videoId = content.str("videoId"),
                    title = snippet.str("title"),
                    publishedAt = Instant.parse(content.strOrNull("videoPublishedAt") ?: snippet.str("publishedAt")),
                    sourceId = source.id,
                )
            }
            pageToken = json.parseToJsonElement(body).jsonObject.strOrNull("nextPageToken")
            if (pageToken == null || uploads.isEmpty() || uploads.minOf { it.publishedAt }.isBefore(since)) break
        }
        return uploads
    }

    override fun details(videoIds: Collection<String>): Map<String, VideoDetails> =
        videoIds.distinct().chunked(50).flatMap { batch ->
            val body = http.get("$baseUrl/videos?part=contentDetails,status&id=${batch.joinToString(",")}&key=${enc(apiKey)}")
                ?: return@flatMap emptyList()
            items(body).map { item ->
                val content = item.obj("contentDetails")
                val status = item.obj("status")
                val region = content["regionRestriction"]?.jsonObject
                val allowed = region?.get("allowed")?.jsonArray?.map { it.jsonPrimitive.content }
                val blocked = region?.get("blocked")?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                VideoDetails(
                    videoId = item.str("id"),
                    duration = Duration.parse(content.str("duration")),
                    embeddable = status["embeddable"]?.jsonPrimitive?.boolean ?: false,
                    isPublic = status.strOrNull("privacyStatus") == "public",
                    playableInUk = (allowed == null || "GB" in allowed) && "GB" !in blocked,
                )
            }
        }.associateBy { it.videoId }

    override fun channelId(handle: String): String? {
        val body = http.get("$baseUrl/channels?part=id&forHandle=${enc(handle)}&key=${enc(apiKey)}") ?: return null
        return items(body).firstOrNull()?.str("id")
    }

    private fun items(body: String): List<JsonObject> =
        (json.parseToJsonElement(body).jsonObject["items"] as? JsonArray).orEmpty().map { it.jsonObject }

    private fun JsonObject.obj(key: String) = getValue(key).jsonObject
    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.strOrNull(key: String) = get(key)?.jsonPrimitive?.content
    private fun enc(value: String) = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        /** How many pages of 50 uploads to read at most, when catching up on older Fixtures. */
        const val MAX_PAGES = 5
    }
}
